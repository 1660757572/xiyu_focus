package com.tideisle.core.sync

import android.content.Context
import com.tideisle.core.data.db.TideisleDatabase
import com.tideisle.core.data.model.FocusSession
import com.tideisle.core.data.model.GrowthEvent
import com.tideisle.core.data.model.IslandState
import kotlinx.coroutines.flow.StateFlow

/**
 * 同步能力的对外入口。
 *
 * 界面和其他模块只跟这个类打交道，不直接碰 [SyncEngine]：
 * 队列、退避与状态判断都在引擎里，这里只做转发和默认装配。
 */
class SyncRepository(private val engine: SyncEngine) {

    /** 当前同步状态，界面订阅它显示「未连接」这类说明。 */
    val status: StateFlow<SyncStatus> = engine.status

    /** 把一条操作放进队列。 */
    fun enqueue(opType: String, payload: String) = engine.enqueue(opType, payload)

    /** 一次专注会话结束后入队。 */
    fun enqueueSession(session: FocusSession) = engine.enqueueSession(session)

    /** 一条生长事件入队。 */
    fun enqueueGrowth(event: GrowthEvent) = engine.enqueueGrowth(event)

    /** 按顺序上传队列里的操作。 */
    suspend fun flush(): SyncFlushResult = engine.flush()

    /** 打开或关闭同步。关闭后操作仍入队，只是不再上传。 */
    fun setEnabled(enabled: Boolean) = engine.setEnabled(enabled)

    /** 拉取服务端算出的岛屿快照；拉不到返回 null。 */
    suspend fun pullIsland(): IslandState? = engine.pullIsland()

    companion object {

        /**
         * 本阶段的默认装配：离线远端。
         *
         * 没有后端时用它把整条同步流程跑起来，界面据此显示未连接，而不是假装同步成功。
         */
        fun offline(context: Context, userId: String): SyncRepository = SyncRepository(
            SyncEngine(
                syncOpDao = TideisleDatabase.get(context).syncOpDao(),
                remote = OfflineSyncRemote(),
                userId = userId,
            ),
        )
    }
}
