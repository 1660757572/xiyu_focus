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
import kotlinx.coroutines.flow.combine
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

    /** 计时状态机。启动计数要真的取到：重启之后单调时钟归零，靠它认出「设备重启过」。 */
    val focusEngine: FocusEngine = FocusEngine(
        draftStore = draftStore,
        scope = applicationScope,
        bootCount = { com.tideisle.feature.focus.bootCountOf(appContext) },
    )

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
     * 上次使用的模式、时长与氛围作为默认值保留，熟练用户一次点击即可开始。
     */
    val focusPlan: kotlinx.coroutines.flow.MutableStateFlow<com.tideisle.feature.focus.FocusPlan> =
        kotlinx.coroutines.flow.MutableStateFlow(com.tideisle.feature.focus.FocusPlan())

    /** 当前混音的层音量，供专注页做分层控制。 */
    val layerVolumes: kotlinx.coroutines.flow.MutableStateFlow<Map<String, Float>> =
        kotlinx.coroutines.flow.MutableStateFlow(emptyMap())

    /** 当前混音的各层状态。 */
    val mixLayers: kotlinx.coroutines.flow.MutableStateFlow<List<com.tideisle.core.audio.MixLayer>> =
        kotlinx.coroutines.flow.MutableStateFlow(emptyList())

    /**
     * 当前启用的氛围。
     *
     * 最多 [com.tideisle.core.data.settings.TideisleSettings.MAX_ACTIVE_AMBIENCES] 条，
     * 超出时新加的那条会被挡下来。每条氛围有自己的一组层与自己的总音量。
     */
    val activeAmbiences: kotlinx.coroutines.flow.MutableStateFlow<List<String>> =
        kotlinx.coroutines.flow.MutableStateFlow(listOf("S01"))

    /** 各条氛围自己的总音量。 */
    val ambienceVolumes: kotlinx.coroutines.flow.MutableStateFlow<Map<String, Float>> =
        kotlinx.coroutines.flow.MutableStateFlow(mapOf("S01" to 1f))

    /** 当前使用的氛围。多条同时启用时，取组合里的第一条。 */
    val currentSoundscapeId: kotlinx.coroutines.flow.MutableStateFlow<String> =
        kotlinx.coroutines.flow.MutableStateFlow("S01")

    /** 白名单里的包名，「不要分心」的白名单页要用。 */
    val currentWhitelist: kotlinx.coroutines.flow.MutableStateFlow<Set<String>> =
        kotlinx.coroutines.flow.MutableStateFlow(emptySet())

    /** 专注时要不要放氛围。 */
    val audioDuringFocus: kotlinx.coroutines.flow.MutableStateFlow<Boolean> =
        kotlinx.coroutines.flow.MutableStateFlow(true)

    /** 「不要分心」是不是开着。 */
    val distractionGuardEnabled: kotlinx.coroutines.flow.MutableStateFlow<Boolean> =
        kotlinx.coroutines.flow.MutableStateFlow(false)

    /** 实时活动：有专注进行时显示计时。 */
    val liveActivityFocus: kotlinx.coroutines.flow.MutableStateFlow<Boolean> =
        kotlinx.coroutines.flow.MutableStateFlow(true)

    /** 实时活动：没有专注时显示氛围控制。 */
    val liveActivityAmbient: kotlinx.coroutines.flow.MutableStateFlow<Boolean> =
        kotlinx.coroutines.flow.MutableStateFlow(true)

    /**
     * 当前在响的氛围名称。
     *
     * 通知与系统媒体界面都用这一行：组合里有一条就写一条，
     * 有几条就用「、」连起来。
     */
    fun ambienceTitle(): String = activeAmbiences.value.mapNotNull { id ->
        com.tideisle.core.audio.SoundscapeCatalog.byId(id)?.title
    }.joinToString("、")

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
     * 把某条氛围铺到混音引擎上。
     *
     * 这条氛围会成为当前的主氛围：专注页挑的就是它，岛屿的天气也跟着它。
     * 不在组合里就加进去；已经在里面就保留原来的位置，不打乱用户排好的次序。
     *
     * 这一步只记下层，不合成素材：合成一次要好几秒，
     * 用户还没要求出声时不该先把整段算出来。
     */
    fun applyMix(soundscapeId: String) {
        val scene = com.tideisle.core.audio.SoundscapeCatalog.byId(soundscapeId) ?: return
        if (!activeAmbiences.value.contains(soundscapeId)) {
            setActiveAmbiences(activeAmbiences.value + soundscapeId)
        } else if (mixLayers.value.isEmpty()) {
            // 组合里已经有这条，但层还没铺出来：补一次，别让这一轮安安静静。
            rebuildMix(activeAmbiences.value)
        }
        currentSoundscapeId.value = soundscapeId
    }

    /**
     * 设定当前启用的氛围组合。
     *
     * 最多 [com.tideisle.core.data.settings.TideisleSettings.MAX_ACTIVE_AMBIENCES] 条，超出的会被截掉。
     */
    fun setActiveAmbiences(ids: List<String>) {
        val limited = ids.distinct().take(com.tideisle.core.data.settings.TideisleSettings.MAX_ACTIVE_AMBIENCES)
        activeAmbiences.value = limited
        // 主氛围还留在组合里就继续用它，否则退到第一条。
        if (currentSoundscapeId.value !in limited) {
            currentSoundscapeId.value = limited.firstOrNull() ?: "S01"
        }
        rebuildMix(limited)
        applicationScope.launch { settings.setActiveAmbiences(limited) }
    }

    /**
     * 加入或移出一条氛围。
     *
     * 已经在组合里就移出去，不在就加进来；加满 5 条时新加不进来。
     *
     * @return 这次操作之后是否真的改了组合。
     */
    fun toggleAmbience(soundscapeId: String): Boolean {
        val current = activeAmbiences.value
        return if (current.contains(soundscapeId)) {
            // 至少留一条：组合空了就没有声音可听。
            if (current.size == 1) return false
            setActiveAmbiences(current - soundscapeId)
            true
        } else {
            if (current.size >= com.tideisle.core.data.settings.TideisleSettings.MAX_ACTIVE_AMBIENCES) return false
            setActiveAmbiences(current + soundscapeId)
            true
        }
    }

    /** 调整某条氛围自己的总音量。 */
    fun setAmbienceVolume(soundscapeId: String, volume: Float) {
        val clamped = volume.coerceIn(0f, 1f)
        ambienceVolumes.value = ambienceVolumes.value + (soundscapeId to clamped)
        audioMixer.setAmbienceVolume(soundscapeId, clamped)
        applicationScope.launch { settings.setAmbienceVolumes(ambienceVolumes.value) }
    }

    /**
     * 按当前组合重建混音的层。
     *
     * 已经调过的音量与开关都留着：新加进来的层才用默认值。
     */
    private fun rebuildMix(ids: List<String>) {
        val previous = mixLayers.value
        val layers = ids.flatMap { id ->
            val scene = com.tideisle.core.audio.SoundscapeCatalog.byId(id) ?: return@flatMap emptyList()
            scene.layers.map { spec ->
                val existing = previous.firstOrNull {
                    it.soundscapeId == id && it.layerId == spec.layerId
                }
                com.tideisle.core.audio.MixLayer(
                    soundscapeId = id,
                    layerId = spec.layerId,
                    volume = existing?.volume ?: spec.layerId.defaultVolume,
                    enabled = existing?.enabled ?: spec.enabled,
                )
            }
        }
        mixLayers.value = layers
        audioMixer.setMix(layers, ambienceVolumes.value)
    }

    /**
     * 提前把当前氛围的素材合成好。
     *
     * 合成在后台线程跑，界面上不会卡；用户按下开始时就能直接出声。
     */
    fun warmUpMix() {
        audioMixer.prepare(mixLayers.value)
    }

    /**
     * 开始播放当前氛围。
     *
     * 播放与否由用户自己决定：应用自己不会在没人要求的时候响起来。
     */
    fun playMix() {
        audioMixer.apply(
            com.tideisle.core.audio.MixState(
                layers = mixLayers.value,
                playing = true,
                ambienceVolumes = ambienceVolumes.value,
            ),
        )
    }

    /** 停掉播放，混音留着。 */
    fun pauseMix() {
        audioMixer.pause()
    }

    /**
     * 试听一条氛围。
     *
     * 试听时临时只放这一条，停下后回到原来的组合：
     * 用户点的是「听听这条」，不该把已经调好的组合换掉。
     */
    fun togglePreview(soundscapeId: String) {
        if (previewingAmbienceId.value == soundscapeId) {
            stopPreview()
        } else {
            previewAmbience(soundscapeId)
        }
    }

    /** 正在试听的氛围；没有在试听时是空的。 */
    val previewingAmbienceId: kotlinx.coroutines.flow.MutableStateFlow<String?> =
        kotlinx.coroutines.flow.MutableStateFlow(null)

    private var previewBackup: List<com.tideisle.core.audio.MixLayer>? = null
    private var previewBackupVolumes: Map<String, Float>? = null

    private fun previewAmbience(soundscapeId: String) {
        val scene = com.tideisle.core.audio.SoundscapeCatalog.byId(soundscapeId) ?: return
        if (previewBackup == null) {
            previewBackup = mixLayers.value
            previewBackupVolumes = ambienceVolumes.value
        }
        previewingAmbienceId.value = soundscapeId
        val layers = scene.layers.map { spec ->
            com.tideisle.core.audio.MixLayer(
                soundscapeId = soundscapeId,
                layerId = spec.layerId,
                volume = spec.layerId.defaultVolume,
                enabled = spec.enabled,
            )
        }
        mixLayers.value = layers
        audioMixer.apply(
            com.tideisle.core.audio.MixState(
                layers = layers,
                playing = true,
                ambienceVolumes = mapOf(soundscapeId to 1f),
            ),
        )
    }

    private fun stopPreview() {
        val backup = previewBackup ?: return
        val volumes = previewBackupVolumes ?: ambienceVolumes.value
        previewBackup = null
        previewBackupVolumes = null
        previewingAmbienceId.value = null
        mixLayers.value = backup
        audioMixer.apply(
            com.tideisle.core.audio.MixState(
                layers = backup,
                playing = true,
                ambienceVolumes = volumes,
            ),
        )
    }

    /** 调整某一层的音量。 */
    fun updateLayerVolume(soundscapeId: String, layerId: String, volume: Float) {
        val updated = mixLayers.value.map {
            if (it.soundscapeId == soundscapeId && it.layerId.name == layerId) {
                it.copy(volume = volume.coerceIn(0f, 1f))
            } else {
                it
            }
        }
        mixLayers.value = updated
        updated.forEach { layer ->
            if (layer.soundscapeId == soundscapeId && layer.layerId.name == layerId) {
                audioMixer.setLayerVolume(layer.key, layer.volume)
            }
        }
    }

    /** 开关某一层。 */
    fun toggleLayer(soundscapeId: String, layerId: String) {
        val updated = mixLayers.value.map {
            if (it.soundscapeId == soundscapeId && it.layerId.name == layerId) {
                it.copy(enabled = !it.enabled)
            } else {
                it
            }
        }
        mixLayers.value = updated
        // 只换层，不动播放状态：用户没在听的时候开关一层不该把声音放出来，
        // 也不该在没要求出声时就去合成那一层的素材。
        audioMixer.setMix(updated, ambienceVolumes.value)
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

        // 专注时放不放氛围，开一轮专注时立刻要知道。
        applicationScope.launch {
            settings.audioDuringFocus.collect { value -> audioDuringFocus.value = value }
        }

        // 启动时把上次存下来的氛围组合与各自音量取回来。
        applicationScope.launch {
            settings.activeAmbiences.collect { ids ->
                val changed = ids != activeAmbiences.value
                activeAmbiences.value = ids
                if (currentSoundscapeId.value !in ids) {
                    currentSoundscapeId.value = ids.firstOrNull() ?: "S01"
                }
                // 组合变了要重建；层还是空的时候也要重建一次：
                // 首次启动时设置里的组合和内存里的初始值一样，
                // 只比值不会触发重建，结果一条层都没有，氛围根本不会响。
                if (changed || mixLayers.value.isEmpty()) {
                    rebuildMix(ids)
                }
            }
        }
        applicationScope.launch {
            settings.ambienceVolumes.collect { volumes ->
                ambienceVolumes.value = volumes
                audioMixer.setMix(mixLayers.value, volumes)
            }
        }

        // 实时活动的两档开关跟着设置走。
        applicationScope.launch {
            settings.liveActivityFocus.collect { value -> liveActivityFocus.value = value }
        }
        applicationScope.launch {
            settings.liveActivityAmbient.collect { value -> liveActivityAmbient.value = value }
        }

        // 实时活动：专注在跑或者氛围在响时拉起常驻通知，
        // 两样都没有可展示的东西时才放下。
        applicationScope.launch {
            combine(
                focusEngine.uiState,
                audioMixer.state,
                liveActivityFocus,
                liveActivityAmbient,
            ) { focus, mixer, showFocus, showAmbient ->
                val focusActive = focus.phase == com.tideisle.feature.focus.FocusPhase.Running ||
                    focus.phase == com.tideisle.feature.focus.FocusPhase.Paused
                (focusActive && showFocus) || (mixer.playing && showAmbient)
            }.collect { active ->
                if (active) startLiveActivity() else stopLiveActivity()
            }
        }

        // 「不要分心」一直盯着，专注有没有在计时由计时状态机说了算。
        distractionMonitor.start(settings.distraction)
    }

    /** 实时活动服务是否已经拉起。 */
    private var liveActivityRunning = false

    /** 拉起实时活动服务。 */
    private fun startLiveActivity() {
        if (liveActivityRunning) return
        liveActivityRunning = true
        val intent = android.content.Intent(appContext, com.tideisle.focus.focus.LiveActivityService::class.java)
        runCatching {
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
                // Android 8 之后前台服务要用专用接口，普通 startService 会被拦。
                appContext.startForegroundService(intent)
            } else {
                appContext.startService(intent)
            }
        }
    }

    /** 放下实时活动服务。 */
    private fun stopLiveActivity() {
        if (!liveActivityRunning) return
        liveActivityRunning = false
        runCatching {
            appContext.stopService(android.content.Intent(appContext, com.tideisle.focus.focus.LiveActivityService::class.java))
        }
    }
}
