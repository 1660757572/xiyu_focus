package com.tideisle.core.data.settings

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "tideisle_settings")

/**
 * 应用设置。
 *
 * 设置类数据用轻量键值存储；同步时以本地为准。
 */
class TideisleSettings(private val context: Context) {

    private object Keys {
        val DEFAULT_MODE = stringPreferencesKey("default_mode")
        val DEFAULT_DURATION = intPreferencesKey("default_duration_min")
        val DEFAULT_SOUNDSCAPE = stringPreferencesKey("default_soundscape")
        val DEFAULT_INTENSITY = stringPreferencesKey("default_intensity")
        val ONBOARDING_DONE = booleanPreferencesKey("onboarding_done")
        val NOTIFY_START = booleanPreferencesKey("notify_start")
        val NOTIFY_BREAK = booleanPreferencesKey("notify_break")
        val NOTIFY_REPORT = booleanPreferencesKey("notify_report")
        val NOTIFY_STREAK = booleanPreferencesKey("notify_streak")
        val FONT_SCALE = intPreferencesKey("font_scale")
        val DEVICE_ID = stringPreferencesKey("device_id")
        val USER_ID = stringPreferencesKey("user_id")

        /** 实时活动：有专注进行时显示计时。默认开。 */
        val LIVE_ACTIVITY_FOCUS = booleanPreferencesKey("live_activity_focus")

        /** 实时活动：没有专注时显示氛围控制。默认开。 */
        val LIVE_ACTIVITY_AMBIENT = booleanPreferencesKey("live_activity_ambient")

        /** 当前组合里的氛围标识，逗号分隔，最多 5 条。 */
        val ACTIVE_AMBIENCES = stringPreferencesKey("active_ambiences")

        /** 各氛围的总音量，形如 `S01=0.8;S08=0.5`。 */
        val AMBIENCE_VOLUMES = stringPreferencesKey("ambience_volumes")

        /**
         * 整套外观设置。
         *
         * 这里存的是一行编码后的字符串，格式由 core:design 定义，
         * core:data 不认识里面的字段，只负责原样存取。
         */
        val APPEARANCE = stringPreferencesKey("appearance")

        /** 进入应用就播放氛围。默认关闭，氛围不该在用户没要求时自己响。 */
        val AUDIO_ON_LAUNCH = booleanPreferencesKey("audio_on_launch")

        /** 专注过程中播放氛围。默认开启，这是专注的主要体验。 */
        val AUDIO_DURING_FOCUS = booleanPreferencesKey("audio_during_focus")

        /** 「不要分心」总开关。默认关闭，需要系统授予用量访问权限才有效。 */
        val DISTRACTION_GUARD = booleanPreferencesKey("distraction_guard")

        /** 宽限期（秒）：离开不超过这么久还算在宽限内。 */
        val DISTRACTION_GRACE_SEC = intPreferencesKey("distraction_grace_sec")

        /** 允许的离开次数，超过就终止这一轮。 */
        val DISTRACTION_MAX_LEAVES = intPreferencesKey("distraction_max_leaves")

        /** 白名单包名，用逗号分隔。 */
        val DISTRACTION_WHITELIST = stringPreferencesKey("distraction_whitelist")
    }

    /** 默认计时模式。 */
    val defaultMode: Flow<String> = context.dataStore.data.map { it[Keys.DEFAULT_MODE] ?: "Pomodoro" }

    suspend fun setDefaultMode(name: String) {
        context.dataStore.edit { it[Keys.DEFAULT_MODE] = name }
    }

    /** 默认时长（分钟）。 */
    val defaultDuration: Flow<Int> = context.dataStore.data.map { it[Keys.DEFAULT_DURATION] ?: 25 }

    suspend fun setDefaultDuration(minutes: Int) {
        context.dataStore.edit { it[Keys.DEFAULT_DURATION] = minutes }
    }

    /** 默认氛围。 */
    val defaultSoundscape: Flow<String> = context.dataStore.data.map { it[Keys.DEFAULT_SOUNDSCAPE] ?: "S01" }

    suspend fun setDefaultSoundscape(id: String) {
        context.dataStore.edit { it[Keys.DEFAULT_SOUNDSCAPE] = id }
    }

    /** 默认强度档位。 */
    val defaultIntensity: Flow<String> = context.dataStore.data.map { it[Keys.DEFAULT_INTENSITY] ?: "Standard" }

    suspend fun setDefaultIntensity(name: String) {
        context.dataStore.edit { it[Keys.DEFAULT_INTENSITY] = name }
    }

    /** 首次启动引导是否已完成。 */
    val onboardingDone: Flow<Boolean> = context.dataStore.data.map { it[Keys.ONBOARDING_DONE] ?: false }

    suspend fun setOnboardingDone() {
        context.dataStore.edit { it[Keys.ONBOARDING_DONE] = true }
    }

    /** 通知开关。默认只开开始提醒、休息结束、周报三类。 */
    val notifications: Flow<NotificationSettings> = context.dataStore.data.map {
        NotificationSettings(
            start = it[Keys.NOTIFY_START] ?: true,
            breakEnd = it[Keys.NOTIFY_BREAK] ?: true,
            report = it[Keys.NOTIFY_REPORT] ?: true,
            streak = it[Keys.NOTIFY_STREAK] ?: false,
        )
    }

    suspend fun setNotifications(settings: NotificationSettings) {
        context.dataStore.edit {
            it[Keys.NOTIFY_START] = settings.start
            it[Keys.NOTIFY_BREAK] = settings.breakEnd
            it[Keys.NOTIFY_REPORT] = settings.report
            it[Keys.NOTIFY_STREAK] = settings.streak
        }
    }

    /** 字号档位，0 小、1 中、2 大。 */
    val fontScale: Flow<Int> = context.dataStore.data.map { it[Keys.FONT_SCALE] ?: 1 }

    suspend fun setFontScale(value: Int) {
        context.dataStore.edit { it[Keys.FONT_SCALE] = value.coerceIn(0, 2) }
    }

    /** 实时活动：有专注进行时显示计时。默认开。 */
    val liveActivityFocus: Flow<Boolean> = context.dataStore.data.map {
        it[Keys.LIVE_ACTIVITY_FOCUS] ?: true
    }

    suspend fun setLiveActivityFocus(value: Boolean) {
        context.dataStore.edit { it[Keys.LIVE_ACTIVITY_FOCUS] = value }
    }

    /** 实时活动：没有专注时显示氛围控制。默认开。 */
    val liveActivityAmbient: Flow<Boolean> = context.dataStore.data.map {
        it[Keys.LIVE_ACTIVITY_AMBIENT] ?: true
    }

    suspend fun setLiveActivityAmbient(value: Boolean) {
        context.dataStore.edit { it[Keys.LIVE_ACTIVITY_AMBIENT] = value }
    }

    /**
     * 当前组合里的氛围。
     *
     * 最多 [MAX_ACTIVE_AMBIENCES] 条，超出的读不出来。
     */
    val activeAmbiences: Flow<List<String>> = context.dataStore.data.map { prefs ->
        (prefs[Keys.ACTIVE_AMBIENCES] ?: DEFAULT_ACTIVE_AMBIENCES)
            .split(',')
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .distinct()
            .take(MAX_ACTIVE_AMBIENCES)
    }

    suspend fun setActiveAmbiences(ids: List<String>) {
        context.dataStore.edit {
            it[Keys.ACTIVE_AMBIENCES] = ids.distinct().take(MAX_ACTIVE_AMBIENCES).joinToString(",")
        }
    }

    /** 各氛围的总音量。读不出来的按 1f 算。 */
    val ambienceVolumes: Flow<Map<String, Float>> = context.dataStore.data.map { prefs ->
        val raw = prefs[Keys.AMBIENCE_VOLUMES].orEmpty()
        raw.split(';')
            .mapNotNull { part ->
                val at = part.indexOf('=')
                if (at <= 0) return@mapNotNull null
                val id = part.substring(0, at).trim()
                val volume = part.substring(at + 1).trim().toFloatOrNull() ?: return@mapNotNull null
                id to volume.coerceIn(0f, 1f)
            }
            .toMap()
    }

    suspend fun setAmbienceVolumes(volumes: Map<String, Float>) {
        context.dataStore.edit {
            it[Keys.AMBIENCE_VOLUMES] = volumes.entries
                .joinToString(";") { (id, volume) -> "$id=$volume" }
        }
    }

    /**
     * 整套外观设置。
     *
     * 存的是编码后的字符串，格式由 core:design 的外观对象定义。
     * core:data 不解析内容，只保证原样存取。
     */
    val appearance: Flow<String> = context.dataStore.data.map { it[Keys.APPEARANCE] ?: "" }

    suspend fun setAppearance(encoded: String) {
        context.dataStore.edit { it[Keys.APPEARANCE] = encoded }
    }

    /** 进入应用就播放氛围。默认关闭。 */
    val audioOnLaunch: Flow<Boolean> = context.dataStore.data.map { it[Keys.AUDIO_ON_LAUNCH] ?: false }

    suspend fun setAudioOnLaunch(value: Boolean) {
        context.dataStore.edit { it[Keys.AUDIO_ON_LAUNCH] = value }
    }

    /** 专注过程中播放氛围。默认开启。 */
    val audioDuringFocus: Flow<Boolean> = context.dataStore.data.map { it[Keys.AUDIO_DURING_FOCUS] ?: true }

    suspend fun setAudioDuringFocus(value: Boolean) {
        context.dataStore.edit { it[Keys.AUDIO_DURING_FOCUS] = value }
    }

    /** 「不要分心」总开关。默认关闭。 */
    val distractionGuard: Flow<Boolean> = context.dataStore.data.map { it[Keys.DISTRACTION_GUARD] ?: false }

    suspend fun setDistractionGuard(value: Boolean) {
        context.dataStore.edit { it[Keys.DISTRACTION_GUARD] = value }
    }

    /** 宽限期（秒）。 */
    val distractionGraceSec: Flow<Int> = context.dataStore.data.map { it[Keys.DISTRACTION_GRACE_SEC] ?: 45 }

    suspend fun setDistractionGraceSec(value: Int) {
        context.dataStore.edit { it[Keys.DISTRACTION_GRACE_SEC] = value.coerceIn(5, 600) }
    }

    /** 允许的离开次数。 */
    val distractionMaxLeaves: Flow<Int> = context.dataStore.data.map { it[Keys.DISTRACTION_MAX_LEAVES] ?: 4 }

    suspend fun setDistractionMaxLeaves(value: Int) {
        context.dataStore.edit { it[Keys.DISTRACTION_MAX_LEAVES] = value.coerceIn(1, 20) }
    }

    /** 白名单包名，逗号分隔。 */
    val distractionWhitelist: Flow<String> = context.dataStore.data.map { it[Keys.DISTRACTION_WHITELIST] ?: "" }

    suspend fun setDistractionWhitelist(value: String) {
        context.dataStore.edit { it[Keys.DISTRACTION_WHITELIST] = value }
    }

    /**
     * 「不要分心」的整套设置。
     *
     * 白名单在这里就拆成包名集合，调用方不用自己再切一次字符串。
     */
    val distraction: Flow<DistractionSettings> = context.dataStore.data.map { prefs ->
        DistractionSettings(
            enabled = prefs[Keys.DISTRACTION_GUARD] ?: false,
            graceSec = prefs[Keys.DISTRACTION_GRACE_SEC] ?: 45,
            maxLeaves = prefs[Keys.DISTRACTION_MAX_LEAVES] ?: 4,
            whitelist = (prefs[Keys.DISTRACTION_WHITELIST] ?: "")
                .split(',')
                .map { it.trim() }
                .filter { it.isNotEmpty() }
                .toSet(),
        )
    }

    /** 设备标识，用于反作弊与多端合并。 */
    val deviceId: Flow<String> = context.dataStore.data.map { prefs ->
        prefs[Keys.DEVICE_ID] ?: ""
    }

    /** 写入设备标识，首次生成后不再变化。 */
    suspend fun ensureDeviceId(id: String) {
        context.dataStore.edit { prefs ->
            if (prefs[Keys.DEVICE_ID] == null) prefs[Keys.DEVICE_ID] = id
        }
    }

    /** 用户标识。未注册时使用设备标识占位。 */
    val userId: Flow<String> = context.dataStore.data.map { prefs ->
        prefs[Keys.USER_ID] ?: prefs[Keys.DEVICE_ID] ?: "local"
    }

    companion object {
        /** 同时最多启用几个氛围。 */
        const val MAX_ACTIVE_AMBIENCES: Int = 5

        /** 首次启动时的默认组合：细雨。 */
        const val DEFAULT_ACTIVE_AMBIENCES: String = "S01"
    }
}

/**
 * 通知开关。
 *
 * 专注期间零推送是硬规则，由计时状态机统一拦截，任何模块都不能绕过。
 */
data class NotificationSettings(
    val start: Boolean,
    val breakEnd: Boolean,
    val report: Boolean,
    val streak: Boolean,
)

/**
 * 「不要分心」的设置。
 *
 * @property enabled 总开关。开启后还要系统授予用量访问权限才有效。
 * @property graceSec 宽限期（秒）。离开不超过这么久还算在宽限内。
 * @property maxLeaves 允许的离开次数，超过就终止这一轮。
 * @property whitelist 白名单包名，这些应用里的离开不算分心。
 */
data class DistractionSettings(
    val enabled: Boolean = false,
    val graceSec: Int = 45,
    val maxLeaves: Int = 4,
    val whitelist: Set<String> = emptySet(),
)
