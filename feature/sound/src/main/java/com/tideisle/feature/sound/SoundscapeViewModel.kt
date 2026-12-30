package com.tideisle.feature.sound

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.tideisle.core.audio.AudioMixer
import com.tideisle.core.audio.MixLayer
import com.tideisle.core.audio.MixState
import com.tideisle.core.audio.Soundscape
import com.tideisle.core.audio.SoundscapeCatalog
import com.tideisle.core.data.model.MixEq
import com.tideisle.core.data.model.SoundLayerConfig
import com.tideisle.core.data.model.SoundPreset
import com.tideisle.core.data.util.TideisleClock
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.util.UUID

/**
 * 氛围库与混音台的状态持有者。
 *
 * 页面本身是纯函数：状态进、回调出。所有副作用（播放、存预设）都收在这里，
 * app 模块只要构造它并把两个 StateFlow 接到界面上即可。
 *
 * 组合里最多 [MAX_ACTIVE_AMBIENCES] 条氛围，每条各带自己的音量与层。
 *
 * @param soundscapes 可选的氛围目录，不传时用内置目录。
 * @param presets 用户预设的来源，通常接仓库的 Flow。
 * @param onSavePreset 保存一个预设，由 app 层接仓库。
 * @param onDeletePreset 删除一个预设，由 app 层接仓库。
 * @param userId 预设归属的用户。
 * @param audioMixer 播放引擎，传入后混音台才能真正试听。
 */
class SoundscapeViewModel(
    soundscapes: List<Soundscape>,
    presets: Flow<List<SoundPreset>>,
    private val onSavePreset: suspend (SoundPreset) -> Unit,
    private val onDeletePreset: suspend (String) -> Unit = {},
    private val userId: String = LOCAL_USER_ID,
    private val audioMixer: AudioMixer? = null,
) : ViewModel() {

    private val catalog: List<Soundscape> = soundscapes.ifEmpty { SoundscapeCatalog.all }

    private val _uiState = MutableStateFlow(SoundLibraryUiState())
    val uiState: StateFlow<SoundLibraryUiState> = _uiState.asStateFlow()

    private val _mixerState = MutableStateFlow(MixerUiState())
    val mixerState: StateFlow<MixerUiState> = _mixerState.asStateFlow()

    /**
     * 当前选中的氛围。
     *
     * 岛屿天气跟着它变：app 层订阅这个 StateFlow，取 [Soundscape.weather] 即可，
     * 氛围模块不需要知道岛屿是怎么画的。
     */
    private val _selectedSoundscape = MutableStateFlow<Soundscape?>(null)
    val selectedSoundscape: StateFlow<Soundscape?> = _selectedSoundscape.asStateFlow()

    /** 当前组合里的氛围标识，顺序即混音的顺序。 */
    private val active = mutableListOf<String>()

    /** 拖动滑块时的待推送音量，等节流窗口到了再交给播放引擎。 */
    private val pendingVolumes = mutableMapOf<String, Float>()

    /** 音量推送的节流任务。 */
    private var volumePushJob: Job? = null

    init {
        viewModelScope.launch {
            presets.collect { list ->
                _uiState.value = _uiState.value.copy(presets = list)
                _mixerState.value = _mixerState.value.copy(savedPresets = list)
            }
        }
        refreshLibrary()
    }

    /** 切换分类。 */
    fun setCategory(category: String) {
        _uiState.value = _uiState.value.copy(category = category)
        refreshLibrary()
    }

    /**
     * 把一条氛围加进组合，或从组合里移出。
     *
     * 组合最多 [MAX_ACTIVE_AMBIENCES] 条；只剩一条时不再往外拿，
     * 否则组合会空掉。
     */
    fun toggleSoundscape(soundscape: Soundscape) {
        if (active.contains(soundscape.id)) {
            if (active.size == 1) return
            active.remove(soundscape.id)
        } else {
            if (active.size >= MAX_ACTIVE_AMBIENCES) return
            active.add(soundscape.id)
        }
        _selectedSoundscape.value = active.firstOrNull()?.let { id -> catalog.firstOrNull { it.id == id } }
        _uiState.value = _uiState.value.copy(
            selectedId = active.firstOrNull() ?: "",
            activeIds = active.toList(),
        )
        rebuildMixer()
        refreshLibrary()
    }

    /** 打开混音台，顺带把预设名字清空，避免上一条氛围的名字被误用。 */
    fun openMixer(soundscape: Soundscape) {
        toggleSoundscape(soundscape)
        _mixerState.value = _mixerState.value.copy(presetName = "")
    }

    /** 调整某条氛围自己的总音量。 */
    fun setAmbienceVolume(soundscapeId: String, volume: Float) {
        val clamped = volume.coerceIn(0f, 1f)
        _mixerState.value = _mixerState.value.copy(
            ambiences = _mixerState.value.ambiences.map { ambience ->
                if (ambience.id == soundscapeId) ambience.copy(volume = clamped) else ambience
            },
        )
    }

    /**
     * 调整某层音量。
     *
     * 界面上的数值立刻更新，交给播放引擎的动作按固定间隔合并一次，
     * 避免拖动时每帧都去碰播放器。
     */
    fun setLayerVolume(soundscapeId: String, layerId: String, volume: Float) {
        val clamped = volume.coerceIn(0f, 1f)
        _mixerState.value = _mixerState.value.copy(
            ambiences = _mixerState.value.ambiences.map { ambience ->
                if (ambience.id != soundscapeId) {
                    ambience
                } else {
                    ambience.copy(
                        layers = ambience.layers.map { layer ->
                            if (layer.layerId.name == layerId) layer.copy(volume = clamped) else layer
                        },
                    )
                }
            },
        )
        pushVolumeThrottled(soundscapeId, layerId, clamped)
    }

    /** 开关某层。层是否参与播放会改变，需要重新下发一份混音。 */
    fun toggleLayer(soundscapeId: String, layerId: String) {
        _mixerState.value = _mixerState.value.copy(
            ambiences = _mixerState.value.ambiences.map { ambience ->
                if (ambience.id != soundscapeId) {
                    ambience
                } else {
                    ambience.copy(
                        layers = ambience.layers.map { layer ->
                            if (layer.layerId.name == layerId) {
                                layer.copy(enabled = !layer.enabled)
                            } else {
                                layer
                            }
                        },
                    )
                }
            },
        )
        applyMix(playing = _mixerState.value.playing)
    }

    /**
     * 设置均衡与混响。
     *
     * core:audio 的播放器还没有做均衡，这一版先把参数存下来，
     * 存预设和后续接入时才有值可传。
     */
    fun setEq(eq: MixEq) {
        _mixerState.value = _mixerState.value.copy(eq = eq)
    }

    /** 修改预设名称。 */
    fun setPresetName(name: String) {
        _mixerState.value = _mixerState.value.copy(presetName = name)
    }

    /**
     * 保存当前混音为预设。
     *
     * 名字留空就用第一条氛围的名字，省得用户还要给每一组起一次名。
     */
    fun savePreset() {
        val state = _mixerState.value
        val first = state.ambiences.firstOrNull() ?: return
        if (state.savedPresets.size >= state.freePresetQuota) return
        val preset = SoundPreset(
            id = "preset-${UUID.randomUUID()}",
            userId = userId,
            name = state.presetName.trim().ifEmpty { first.title },
            layers = state.ambiences.flatMap { ambience ->
                ambience.layers.map { layer ->
                    SoundLayerConfig(
                        soundscapeId = ambience.id,
                        layerId = layer.layerId.name,
                        volume = layer.volume,
                        enabled = layer.enabled,
                    )
                }
            },
            eq = state.eq,
            shared = false,
        )
        viewModelScope.launch {
            onSavePreset(preset)
            _mixerState.value = _mixerState.value.copy(presetName = "")
        }
    }

    /** 删除一个已保存的预设。 */
    fun deletePreset(presetId: String) {
        viewModelScope.launch { onDeletePreset(presetId) }
    }

    /** 开始或停止试听。 */
    fun togglePreview() {
        val state = _mixerState.value
        if (state.ambiences.isEmpty()) return
        val next = !state.playing
        _mixerState.value = state.copy(playing = next)
        applyMix(playing = next)
    }

    override fun onCleared() {
        // 页面没了就不该继续出声。
        audioMixer?.stop()
    }

    // ---- 内部实现 ----

    /** 按当前分类重新生成列表，并标记推荐项。 */
    private fun refreshLibrary() {
        val current = _uiState.value
        val recommended = SoundscapeCatalog.recommend(
            hour = TideisleClock.currentHour(),
            weather = _selectedSoundscape.value?.weather ?: "",
            limit = RECOMMENDED_LIMIT,
        ).map { it.id }.toSet()
        val visible = if (current.category == SoundscapeCatalog.CATEGORY_ALL) {
            catalog
        } else {
            catalog.filter { it.category == current.category }
        }
        _uiState.value = current.copy(
            items = visible.map { scene ->
                SoundscapeItemUi(
                    id = scene.id,
                    title = scene.title,
                    category = scene.category,
                    weather = scene.weather,
                    description = scene.description,
                    offline = scene.offline,
                    unlocked = scene.offline,
                    recommended = scene.id in recommended,
                    active = scene.id in active,
                )
            },
        )
    }

    /** 按组合重建混音台的每一格。 */
    private fun rebuildMixer() {
        val ambiences = active.mapNotNull { id ->
            val scene = catalog.firstOrNull { it.id == id } ?: return@mapNotNull null
            MixerAmbienceUi(
                id = scene.id,
                title = scene.title,
                description = scene.description,
                volume = 1f,
                layers = scene.layers.map { spec ->
                    val layerId = spec.layerId
                    MixerLayerUi(
                        soundscapeId = scene.id,
                        layerId = layerId,
                        label = layerId.label,
                        // 氛围里的增益是在层默认音量之上的相对值，两个相乘才是实际听感。
                        volume = (layerId.defaultVolume * spec.gain).coerceIn(0f, 1f),
                        enabled = spec.enabled,
                        defaultVolume = layerId.defaultVolume,
                    )
                },
            )
        }
        _mixerState.value = _mixerState.value.copy(ambiences = ambiences)
    }

    /** 把当前组合下发成一份混音。 */
    private fun applyMix(playing: Boolean) {
        val mixer = audioMixer ?: return
        val state = _mixerState.value
        val layers = state.ambiences.flatMap { ambience ->
            ambience.layers.map { layer ->
                MixLayer(
                    soundscapeId = ambience.id,
                    layerId = layer.layerId,
                    volume = layer.volume,
                    enabled = layer.enabled,
                )
            }
        }
        mixer.apply(
            MixState(
                layers = layers,
                masterVolume = 1f,
                playing = playing,
                ambienceVolumes = state.ambiences.associate { it.id to it.volume },
            ),
        )
    }

    /** 合并拖动产生的音量变化，按固定间隔推给播放引擎。 */
    private fun pushVolumeThrottled(soundscapeId: String, layerId: String, volume: Float) {
        val mixer = audioMixer ?: return
        pendingVolumes["$soundscapeId:$layerId"] = volume
        if (volumePushJob?.isActive == true) return
        volumePushJob = viewModelScope.launch {
            while (pendingVolumes.isNotEmpty()) {
                val snapshot = pendingVolumes.toMap()
                pendingVolumes.clear()
                snapshot.forEach { (key, value) -> mixer.setLayerVolume(key, value) }
                delay(VOLUME_PUSH_INTERVAL_MS)
            }
        }
    }

    companion object {
        /** 未指定用户时的本地用户。 */
        const val LOCAL_USER_ID: String = "local"

        /** 列表里最多标几条推荐。 */
        private const val RECOMMENDED_LIMIT: Int = 4

        /** 音量推送的合并间隔，毫秒。 */
        private const val VOLUME_PUSH_INTERVAL_MS: Long = 60L
    }
}
