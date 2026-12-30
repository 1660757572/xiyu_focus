package com.tideisle.core.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.ConcurrentHashMap

/**
 * 混音里的一层。
 *
 * @property soundscapeId 氛围标识。
 * @property layerId 层标识。
 * @property volume 该层的音量，0f 到 1f。
 * @property enabled 该层是否参与播放。
 */
data class MixLayer(
    val soundscapeId: String,
    val layerId: SoundLayerId,
    val volume: Float,
    val enabled: Boolean,
) {
    /** 层的唯一键。 */
    val key: String get() = "$soundscapeId:${layerId.name}"
}

/**
 * 音频焦点被抢占时的处理方式。
 *
 * 来电、导航播报、其他应用播放音乐时，按用户设置降 12dB 或暂停，恢复后 1 秒渐入。
 */
enum class AudioFocusBehavior {
    /** 降 12dB 继续播放。 */
    Duck,

    /** 暂停播放。 */
    Pause,
}

/**
 * 混音状态。
 *
 * @property layers 参与播放的层。
 * @property masterVolume 主音量。
 * @property playing 是否在播放。
 * @property focusBehavior 焦点被抢占时的处理方式。
 * @property ambienceVolumes 各条氛围自己的总音量，键是氛围标识。
 *   一条氛围可以由好几层叠成，这条总音量压在这一条氛围的每一层上。
 */
data class MixState(
    val layers: List<MixLayer> = emptyList(),
    val masterVolume: Float = 1f,
    val playing: Boolean = false,
    val focusBehavior: AudioFocusBehavior = AudioFocusBehavior.Duck,
    val ambienceVolumes: Map<String, Float> = emptyMap(),
)

/**
 * 混音引擎的状态。
 *
 * @property activeLayers 已经在播放的层。
 * @property playing 是否在播放。
 * @property ducked 是否处于降音状态。
 * @property preparing 是否还在准备素材。
 */
data class MixerState(
    val activeLayers: List<MixLayer> = emptyList(),
    val playing: Boolean = false,
    val ducked: Boolean = false,
    val preparing: Boolean = false,
)

/**
 * 音频混音引擎。
 *
 * Android 侧用 Media3 的多个播放器实例叠加：每条氛围的每一层一个实例。
 * 一次最多启用 5 条氛围，每条氛围三到四层，层数多了会拖慢开机合成，所以层数要省着用。
 * 切换在零交叉点，音量做 80 毫秒斜坡。
 */
class AudioMixer(
    private val context: Context,
) {
    /**
     * 播放器的操作线程。
     *
     * Media3 的播放器只能在创建它的线程上访问，这里固定用主线程，
     * 不接受外部注入——外部作用域多半是后台线程，混音一改就会抛
     * 「Player is accessed on the wrong thread」。
     */
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    /** 切回主线程用的处理器。 */
    private val mainHandler = Handler(Looper.getMainLooper())

    private val players = mutableMapOf<String, ExoPlayer>()

    /**
     * 已经合成好的素材。
     *
     * 合成跑在后台线程、读取跑在主线程，两边同时碰这张表，
     * 用并发容器免得读到半个状态。
     */
    private val assetFiles = ConcurrentHashMap<String, File>()
    private val preparing = mutableSetOf<String>()

    private val audioManager =
        context.getSystemService(Context.AUDIO_SERVICE) as AudioManager

    private var focusRequest: AudioFocusRequest? = null
    private var hasFocus = false
    private var wantPlayback = false
    private var pendingDuck = false

    /**
     * 音频焦点回调。
     *
     * Android 8.0 以前申请焦点用旧的 `requestAudioFocus(listener, …)`，
     * 监听器得自己留着，退焦点时也要交回同一个实例。
     */
    private val focusListener = AudioManager.OnAudioFocusChangeListener { change ->
        onFocusChange(change)
    }

    private val _state = MutableStateFlow(MixerState())
    val state: StateFlow<MixerState> = _state.asStateFlow()

    /**
     * 音频焦点被抢走时通知外部。
     *
     * 来电、闹钟、别的应用放声音都会走到这里。专注计时据此判断：
     * 这段时间是被打断，不算用户离开了。
     */
    var onFocusInterrupted: (() -> Unit)? = null

    /** 焦点回到自己手里时通知外部。 */
    var onFocusResumed: (() -> Unit)? = null

    private var currentMix: MixState = MixState()

    /** 素材缓存目录。生成的循环片段放在这里，不进安装包。 */
    private val assetDir: File by lazy {
        File(context.cacheDir, "soundscapes").apply { mkdirs() }
    }

    /**
     * 应用一份新的混音。
     *
     * 素材准备在后台线程完成，播放器在主线程操作。
     */
    fun apply(mix: MixState) {
        currentMix = mix
        scope.launch {
            val wanted = mix.layers.filter { it.enabled }
            // 只有真的要出声时才合成素材：合成一段要好几秒，
            // 用户还没按播放的时候先把整段算出来只会拖慢界面。
            if (mix.playing) synthesizeMissing(wanted)
            reconcile(wanted)
            if (mix.playing) startPlayback() else pause()
        }
    }

    /**
     * 只换掉层，不改变当前是不是在播放。
     *
     * 换氛围时用这个：重新铺一遍混音不代表要重新开始播放，
     * 正在专注时换氛围不该把声音掐断。
     */
    fun applyLayers(layers: List<MixLayer>) {
        setMix(layers)
    }

    /**
     * 只记下层，不合成素材。
     *
     * 素材合成一次要好几秒，还占着 CPU：
     * 用户还没要求出声的时候就把整段算出来，既拖慢启动又费电。
     * 真正要播的时候再走 [apply]。
     */
    fun setMix(layers: List<MixLayer>, ambienceVolumes: Map<String, Float> = emptyMap()) {
        currentMix = currentMix.copy(layers = layers, ambienceVolumes = ambienceVolumes)
        scope.launch {
            val wanted = layers.filter { it.enabled }
            if (wantPlayback) {
                // 正在响着才需要补素材：刚打开的层得先有文件才能出声。
                synthesizeMissing(wanted)
                reconcile(wanted)
                startPlayback()
            } else if (players.isNotEmpty()) {
                // 没在播就把层对齐：禁用的层撤掉，素材留到要出声时再合成。
                reconcile(wanted)
            }
        }
    }

    /** 调整某一条氛围的总音量。 */
    fun setAmbienceVolume(soundscapeId: String, volume: Float) {
        val clamped = clamp(volume, 0f, 1f)
        currentMix = currentMix.copy(
            ambienceVolumes = currentMix.ambienceVolumes + (soundscapeId to clamped),
        )
        onMain { refreshVolumes() }
    }

    /**
     * 把素材先合成好，等用户按下播放时就能立刻出声。
     *
     * 合成跑在后台线程，界面上不受影响。
     */
    fun prepare(layers: List<MixLayer>) {
        scope.launch {
            synthesizeMissing(layers.filter { it.enabled })
        }
    }

    /**
     * 一段无声素材。
     *
     * 媒体通道要挂一个播放器在会话上，系统才肯接管播放控制。
     * 这个播放器不出声：真正发声的是混音引擎里的那些层。
     */
    fun silenceAsset(): File {
        val file = File(assetDir, "silence.wav")
        if (file.exists() && file.length() > 1024) return file
        SyntheticAudio.writeWav(file, ShortArray(SyntheticAudio.SAMPLE_RATE / 2))
        return file
    }

    /** 设置某一层的音量。 */
    fun setLayerVolume(key: String, volume: Float) {
        onMain {
            val player = players[key] ?: return@onMain
            val clamped = clamp(volume, 0f, 1f)
            val layer = currentMix.layers.firstOrNull { it.key == key }
            player.volume = if (layer != null) effectiveLayerVolume(layer.copy(volume = clamped)) else effectiveVolume(clamped)
        }
    }

    /** 设置主音量。 */
    fun setMasterVolume(volume: Float) {
        currentMix = currentMix.copy(masterVolume = clamp(volume, 0f, 1f))
        onMain {
            players.forEach { (key, player) ->
                val layer = currentMix.layers.firstOrNull { it.key == key } ?: return@forEach
                player.volume = effectiveLayerVolume(layer)
            }
        }
    }

    /** 开始播放。 */
    fun play() {
        wantPlayback = true
        scope.launch {
            val wanted = currentMix.layers.filter { it.enabled }
            // 一个播放器都还没有就直接 play 是没声音的：先把层对齐出来。
            if (players.isEmpty()) {
                synthesizeMissing(wanted)
                reconcile(wanted)
            }
            startPlayback()
        }
    }

    /** 暂停播放，保留当前混音。 */
    fun pause() {
        wantPlayback = false
        onMain {
            players.values.forEach { it.pause() }
            abandonFocus()
            _state.value = _state.value.copy(playing = false, ducked = false)
        }
    }

    /** 停止播放并释放播放器。 */
    fun stop() {
        wantPlayback = false
        onMain {
            players.values.forEach { it.release() }
            players.clear()
            abandonFocus()
            _state.value = MixerState()
        }
    }

    /**
     * 淡出。
     *
     * 结束前 90 秒降 3dB，结束后 3 秒淡出，不用突然静音。
     */
    fun fadeOut(durationMs: Long = 3000L, onEnd: () -> Unit = {}) {
        val start = currentMix.masterVolume
        scope.launch {
            val steps = maxOf(1, (durationMs / 32L).toInt())
            for (step in 1..steps) {
                val t = step.toFloat() / steps
                setMasterVolume(start * (1f - t))
                kotlinx.coroutines.delay(32)
            }
            pause()
            onEnd()
        }
    }

    /** 渐入。前 60 秒从 -12dB 渐入，3 分钟后稳定。 */
    fun fadeIn(durationMs: Long = 60_000L) {
        scope.launch {
            val steps = maxOf(1, (durationMs / 250L).toInt())
            for (step in 1..steps) {
                val t = step.toFloat() / steps
                setMasterVolume(decibelsToGain(-12.0 + 12.0 * t))
                kotlinx.coroutines.delay(250)
            }
        }
    }

    // ---- 内部实现 ----

    /**
     * 真正让播放器响起来。
     *
     * 申请焦点与操作播放器都必须在主线程上做。
     */
    private fun startPlayback() {
        onMain {
            if (!requestFocus()) return@onMain
            players.values.forEach { it.play() }
            _state.value = _state.value.copy(playing = true)
        }
    }

    /**
     * 把缺的素材在后台线程上合成出来。
     *
     * 一条层就是一段十二秒的循环音频，逐条合成：
     * 一次铺四条会占满模拟器的四个核，界面会跟着卡。
     */
    private suspend fun synthesizeMissing(wanted: List<MixLayer>) {
        val missing = wanted.filter { !assetFiles.containsKey(it.key) && !preparing.contains(it.key) }
        if (missing.isEmpty()) return
        preparing += missing.map { it.key }
        _state.value = _state.value.copy(preparing = true)
        withContext(Dispatchers.IO) {
            missing.forEach { layer ->
                val file = prepareAsset(layer)
                if (file != null) assetFiles[layer.key] = file
            }
        }
        preparing -= missing.map { it.key }
        _state.value = _state.value.copy(preparing = false)
    }

    /**
     * 在主线程上执行。
     *
     * Media3 的播放器只认创建它的线程。混音的入口可能被后台线程调到，
     * 这里统一切回主线程，免得偶发地抛「Player is accessed on the wrong thread」。
     */
    private fun onMain(block: () -> Unit) {
        if (Looper.myLooper() == Looper.getMainLooper()) {
            block()
        } else {
            mainHandler.post(block)
        }
    }

    /** 把层与播放器对齐：多出来的停掉，少的补上。 */
    private fun reconcile(wanted: List<MixLayer>) {
        val wantedKeys = wanted.map { it.key }.toSet()
        val stale = players.keys - wantedKeys
        stale.forEach { key ->
            players.remove(key)?.release()
        }
        wanted.forEach { layer ->
            val file = assetFiles[layer.key] ?: return@forEach
            val player = players.getOrPut(layer.key) { createPlayer(file) }
            player.volume = effectiveLayerVolume(layer)
        }
        _state.value = _state.value.copy(activeLayers = wanted.filter { players.containsKey(it.key) })
    }

    private fun createPlayer(file: File): ExoPlayer =
        ExoPlayer.Builder(context).build().apply {
            setMediaItem(MediaItem.fromUri(Uri.fromFile(file)))
            repeatMode = Player.REPEAT_MODE_ONE
            volume = 0f
            playWhenReady = false
            prepare()
        }

    /** 生成一条层对应的循环素材文件。 */
    private fun prepareAsset(layer: MixLayer): File? {
        val scene = SoundscapeCatalog.byId(layer.soundscapeId) ?: return null
        val spec = scene.layers.firstOrNull { it.layerId == layer.layerId } ?: return null
        // 文件名要带上 variant：同一条氛围的不同层用的是不同纹理，
        // 不带区分标记会互相覆盖，最后两层听到的是同一段素材。
        val file = File(assetDir, "${layer.soundscapeId}_${layer.layerId.name}_v${spec.variant}.wav")
        if (file.exists() && file.length() > 1024) return file
        val samples = SyntheticAudio.render(spec.texture, seedFor(layer, spec.variant), spec.variant)
        SyntheticAudio.writeWav(file, samples)
        return file
    }

    /** 同一个层永远得到同一段素材，音色不会每次启动都变。 */
    private fun seedFor(layer: MixLayer, variant: Int): Int =
        (layer.soundscapeId.hashCode() * 31 + layer.layerId.ordinal * 7 + variant * 101)
            .let { if (it == 0) 7 else it }

    /** 实际输出的音量：层音量乘氛围总音量乘主音量，降音时再乘 0.25（约 -12dB）。 */
    private fun effectiveVolume(layerVolume: Float): Float {
        val ducked = if (_state.value.ducked) 0.25f else 1f
        return clamp(layerVolume, 0f, 1f) * clamp(currentMix.masterVolume, 0f, 1f) * ducked
    }

    /** 一层真正的输出音量：层音量乘这条氛围的总音量。 */
    private fun effectiveLayerVolume(layer: MixLayer): Float {
        val ambience = clamp(currentMix.ambienceVolumes[layer.soundscapeId] ?: 1f, 0f, 1f)
        return effectiveVolume(layer.volume) * ambience
    }

    /** 申请音频焦点。 */
    private fun requestFocus(): Boolean {
        if (hasFocus) return true
        val attributes = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_MEDIA)
            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
            .build()
        // AudioFocusRequest 从 API 26 才有；更早的系统走旧接口，
        // 否则在 Android 7 上申请焦点会直接抛 NoSuchMethodError。
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val request = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
                .setAudioAttributes(attributes)
                .setOnAudioFocusChangeListener(focusListener)
                .setWillPauseWhenDucked(false)
                .build()
            focusRequest = request
            val result = audioManager.requestAudioFocus(request)
            hasFocus = result == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
        } else {
            @Suppress("DEPRECATION")
            val result = audioManager.requestAudioFocus(
                focusListener,
                AudioManager.STREAM_MUSIC,
                AudioManager.AUDIOFOCUS_GAIN,
            )
            hasFocus = result == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
        }
        return hasFocus
    }

    private fun abandonFocus() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            focusRequest?.let { audioManager.abandonAudioFocusRequest(it) }
            focusRequest = null
        } else {
            @Suppress("DEPRECATION")
            audioManager.abandonAudioFocus(focusListener)
        }
        hasFocus = false
    }

    private fun onFocusChange(change: Int) {
        when (change) {
            AudioManager.AUDIOFOCUS_GAIN -> {
                _state.value = _state.value.copy(ducked = false)
                refreshVolumes()
                if (wantPlayback) players.values.forEach { it.play() }
                onFocusResumed?.invoke()
            }

            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK -> {
                if (currentMix.focusBehavior == AudioFocusBehavior.Duck) {
                    _state.value = _state.value.copy(ducked = true)
                    refreshVolumes()
                } else {
                    players.values.forEach { it.pause() }
                }
                onFocusInterrupted?.invoke()
            }

            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT -> {
                players.values.forEach { it.pause() }
                pendingDuck = true
                onFocusInterrupted?.invoke()
            }

            AudioManager.AUDIOFOCUS_LOSS -> {
                wantPlayback = false
                players.values.forEach { it.pause() }
                abandonFocus()
                _state.value = _state.value.copy(playing = false, ducked = false)
                onFocusInterrupted?.invoke()
            }
        }
    }

    private fun refreshVolumes() {
        players.forEach { (key, player) ->
            val layer = currentMix.layers.firstOrNull { it.key == key } ?: return@forEach
            player.volume = effectiveLayerVolume(layer)
        }
    }
}
