package com.tideisle.focus

import android.content.Context
import com.tideisle.core.audio.AudioMixer
import com.tideisle.core.data.db.TideisleDatabase
import com.tideisle.core.data.repository.AchievementRepository
import com.tideisle.core.data.repository.FocusRepository
import com.tideisle.core.data.repository.IslandRepository
import com.tideisle.core.data.repository.SoundPresetRepository
import com.tideisle.core.data.repository.TaskRepository
import com.tideisle.core.data.session.FocusDraftStore
import com.tideisle.core.data.settings.TideisleSettings
import com.tideisle.feature.focus.FocusEngine
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * 应用的依赖装配。
 *
 * 壳工程负责导航、依赖注入与启动流程。模块之间只通过接口通信，
 * 这里把实现装配起来，页面拿到的仍然是各自模块暴露的类型。
 */
class AppContainer(context: Context) {

    private val appContext = context.applicationContext

    /** 应用级协程作用域。数据层与音频层的长期任务跑在这里。 */
    val applicationScope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    /** 本地库。 */
    val database: TideisleDatabase = TideisleDatabase.get(appContext)

    /** 设置。 */
    val settings: TideisleSettings = TideisleSettings(appContext)

    /** 会话与生长事件。 */
    val focusRepository: FocusRepository =
        FocusRepository(database.focusSessionDao(), database.dailyStatDao())

    /** 岛屿状态与装饰。 */
    val islandRepository: IslandRepository = IslandRepository(database.islandDao())

    /** 任务。 */
    val taskRepository: TaskRepository = TaskRepository(database.taskDao())

    /** 混音预设。 */
    val presetRepository: SoundPresetRepository = SoundPresetRepository(database.soundPresetDao())

    /** 岛志。 */
    val achievementRepository: AchievementRepository = AchievementRepository(database.achievementDao())

    /** 进行中的专注会话草稿。 */
    val draftStore: FocusDraftStore = FocusDraftStore(appContext)

    /** 混音引擎。播放器的操作线程由引擎自己定在主线程，不要往这里注入后台作用域。 */
    val audioMixer: AudioMixer = AudioMixer(appContext)

    /** 计时状态机。 */
    val focusEngine: FocusEngine = FocusEngine(draftStore, applicationScope)

    /**
     * 专注期间的运行时：前后台、熄屏、被来电打断，以及前台保活服务。
     *
     * 混音被抢占焦点时就是被打断的信号，接到计时状态机上，
     * 这段时间不算用户离开。
     */
    val focusRuntime: com.tideisle.focus.focus.FocusRuntime =
        com.tideisle.focus.focus.FocusRuntime(appContext, focusEngine, applicationScope)

    /**
     * 当前专注设置。
     *
     * 上次使用的模式、时长与音景作为默认值保留，熟练用户一次点击即可开始。
     */
    val focusPlan: kotlinx.coroutines.flow.MutableStateFlow<com.tideisle.feature.focus.FocusPlan> =
        kotlinx.coroutines.flow.MutableStateFlow(com.tideisle.feature.focus.FocusPlan())

    /** 当前混音的层音量，供专注页做分层控制。 */
    val layerVolumes: kotlinx.coroutines.flow.MutableStateFlow<Map<String, Float>> =
        kotlinx.coroutines.flow.MutableStateFlow(emptyMap())

    /** 当前混音的各层状态。 */
    val mixLayers: kotlinx.coroutines.flow.MutableStateFlow<List<com.tideisle.core.audio.MixLayer>> =
        kotlinx.coroutines.flow.MutableStateFlow(emptyList())

    /** 当前使用的音景。 */
    val currentSoundscapeId: kotlinx.coroutines.flow.MutableStateFlow<String> =
        kotlinx.coroutines.flow.MutableStateFlow("S01")

    /** 白名单里的包名，「不要分心」的白名单页要用。 */
    val currentWhitelist: kotlinx.coroutines.flow.MutableStateFlow<Set<String>> =
        kotlinx.coroutines.flow.MutableStateFlow(emptySet())

    /** 专注时要不要放音景。 */
    val audioDuringFocus: kotlinx.coroutines.flow.MutableStateFlow<Boolean> =
        kotlinx.coroutines.flow.MutableStateFlow(true)

    /** 「不要分心」是不是开着。 */
    val distractionGuardEnabled: kotlinx.coroutines.flow.MutableStateFlow<Boolean> =
        kotlinx.coroutines.flow.MutableStateFlow(false)

    /**
     * 这一轮被提前终止的原因。
     *
     * 「不要分心」判定超限时会把原因写在这里，结算页把它显示出来，
     * 用户才知道这一轮为什么没按计划走完。
     */
    val terminationNotice: kotlinx.coroutines.flow.MutableStateFlow<String?> =
        kotlinx.coroutines.flow.MutableStateFlow(null)

    /** 最近一次结算的结果。 */
    val settlementState: kotlinx.coroutines.flow.MutableStateFlow<com.tideisle.feature.focus.SettlementUiState?> =
        kotlinx.coroutines.flow.MutableStateFlow(null)

    /**
     * 「不要分心」的运行时。
     *
     * 查前台应用、发提醒通知都要系统权限，放在 app 层做；
     * 判定本身在 feature 层，这里只把两边接起来。
     */
    val distractionMonitor: com.tideisle.focus.focus.DistractionMonitor =
        com.tideisle.focus.focus.DistractionMonitor(
            context = appContext,
            engine = focusEngine,
            scope = applicationScope,
            onTerminate = { reason -> terminationNotice.value = reason },
        )

    /**
     * 把某条音景铺到混音引擎上。
     *
     * 每条音景拆成四层，用户可独立调音量。切换音景时保留同一层上已调过的音量。
     *
     * 这一步只记下层，不合成素材：合成一次要好几秒，
     * 用户还没要求出声时不该先把整段算出来。
     */
    fun applyMix(soundscapeId: String) {
        val scene = com.tideisle.core.audio.SoundscapeCatalog.byId(soundscapeId) ?: return
        currentSoundscapeId.value = soundscapeId
        val previous = mixLayers.value
        val layers = scene.layers.map { spec ->
            val existing = previous.firstOrNull {
                it.soundscapeId == soundscapeId && it.layerId == spec.layerId
            }
            com.tideisle.core.audio.MixLayer(
                soundscapeId = soundscapeId,
                layerId = spec.layerId,
                volume = existing?.volume ?: spec.layerId.defaultVolume,
                enabled = existing?.enabled ?: spec.enabled,
            )
        }
        mixLayers.value = layers
        audioMixer.setMix(layers)
    }

    /**
     * 提前把当前音景的素材合成好。
     *
     * 合成在后台线程跑，界面上不会卡；用户按下开始时就能直接出声。
     */
    fun warmUpMix() {
        audioMixer.prepare(mixLayers.value)
    }

    /**
     * 开始播放当前音景。
     *
     * 播放与否由用户自己决定：应用自己不会在没人要求的时候响起来。
     */
    fun playMix() {
        audioMixer.apply(
            com.tideisle.core.audio.MixState(
                layers = mixLayers.value,
                playing = true,
            ),
        )
    }

    /** 停掉播放，混音留着。 */
    fun pauseMix() {
        audioMixer.pause()
    }

    /** 调整某一层的音量。 */
    fun updateLayerVolume(layerId: String, volume: Float) {
        val updated = mixLayers.value.map {
            if (it.layerId.name == layerId) it.copy(volume = volume.coerceIn(0f, 1f)) else it
        }
        mixLayers.value = updated
        updated.forEach { layer ->
            if (layer.layerId.name == layerId) {
                audioMixer.setLayerVolume(layer.key, layer.volume)
            }
        }
    }

    /** 开关某一层。 */
    fun toggleLayer(layerId: String) {
        val updated = mixLayers.value.map {
            if (it.layerId.name == layerId) it.copy(enabled = !it.enabled) else it
        }
        mixLayers.value = updated
        // 只换层，不动播放状态：用户没在听的时候开关一层不该把声音放出来，
        // 也不该在没要求出声时就去合成那一层的素材。
        audioMixer.setMix(updated)
    }

    /** 设备标识，用于反作弊与多端合并。 */
    suspend fun ensureIdentity(): String {
        val id = settings.deviceId.first()
        if (id.isEmpty()) {
            val generated = "dev_${java.util.UUID.randomUUID().toString().take(8)}"
            settings.ensureDeviceId(generated)
            return generated
        }
        return id
    }

    /** 用户标识。未注册时用设备标识占位。 */
    suspend fun userId(): String {
        val id = settings.userId.first()
        return id.ifEmpty { ensureIdentity() }
    }

    init {
        // 焦点被抢走就是被打断：来电、闹钟、别的应用放声音都会走这条路。
        // 这段时间算被中断，不算用户离开。
        audioMixer.onFocusInterrupted = { focusRuntime.onInterrupted() }

        // 白名单跟着设置走，白名单页打开时看到的就是存下来的那份。
        applicationScope.launch {
            settings.distraction.collect { value ->
                currentWhitelist.value = value.whitelist
                distractionGuardEnabled.value = value.enabled
            }
        }

        // 专注时放不放音景，开一轮专注时立刻要知道。
        applicationScope.launch {
            settings.audioDuringFocus.collect { value -> audioDuringFocus.value = value }
        }

        // 「不要分心」一直盯着，专注有没有在计时由计时状态机说了算。
        distractionMonitor.start(settings.distraction)
    }
}
