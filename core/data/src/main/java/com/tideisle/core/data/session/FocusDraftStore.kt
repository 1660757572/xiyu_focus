package com.tideisle.core.data.session

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.Serializable

private val Context.draftStore: DataStore<Preferences> by preferencesDataStore(name = "tideisle_draft")

/**
 * 进行中的专注会话快照。
 *
 * 进程被系统杀掉后，下次启动按时间戳恢复并补结算。
 * 快照里同时记下单调时钟与系统时间，恢复时两者偏差超过 3 秒取更保守的值。
 */
@Serializable
data class FocusSessionDraft(
    val id: String,
    val mode: String,
    val planSec: Int,
    val startedAtWallClock: Long,
    val startedAtElapsedRealtime: Long,
    val bootCount: Int,
    val pausedAccumulatedMs: Long,
    val lastResumeElapsedRealtime: Long,
    val leaveCount: Int,
    val leaveSec: Int,
    val leaveStartedElapsedRealtime: Long,
    val soundscapeId: String,
    val intensity: String,
    val taskId: String?,
    val zoneOffsetMillis: Int,
)

/**
 * 专注会话草稿的持久化。
 *
 * 只存一份进行中的会话；结算后清空。
 */
class FocusDraftStore(private val context: Context) {

    private object Keys {
        val DRAFT = stringPreferencesKey("focus_draft")
    }

    /** 当前草稿。 */
    val draft: Flow<FocusSessionDraft?> = context.draftStore.data.map { prefs ->
        prefs[Keys.DRAFT]?.let { raw ->
            runCatching {
                kotlinx.serialization.json.Json.decodeFromString<FocusSessionDraft>(raw)
            }.getOrNull()
        }
    }

    /** 读取当前草稿。 */
    suspend fun current(): FocusSessionDraft? = draft.first()

    /** 写入草稿。 */
    suspend fun save(draft: FocusSessionDraft) {
        val raw = kotlinx.serialization.json.Json.encodeToString(draft)
        context.draftStore.edit { it[Keys.DRAFT] = raw }
    }

    /** 清空草稿。 */
    suspend fun clear() {
        context.draftStore.edit { it.remove(Keys.DRAFT) }
    }
}
