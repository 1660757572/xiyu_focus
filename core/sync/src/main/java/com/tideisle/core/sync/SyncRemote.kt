package com.tideisle.core.sync

import com.tideisle.core.data.model.IslandState
import com.tideisle.core.data.model.SyncOp

/**
 * 同步远端的抽象。
 *
 * 同步采用操作日志：本地产生操作即入队，联网后按序上传，服务端返回岛屿快照与汇总值。
 * 客户端只做展示与预测，不自行判定岛屿阶段。
 */
interface SyncRemote {

    /** 按序上传一批操作。 */
    suspend fun upload(ops: List<SyncOp>): SyncUploadResult

    /** 拉取服务端算出的岛屿快照；服务端没有数据时返回 null。 */
    suspend fun pullIsland(userId: String): IslandState?
}

/**
 * 一次上传的结果。
 *
 * @property accepted 服务端已接收的操作 id。
 * @property rejected 服务端明确拒绝的操作 id。
 * @property error 失败原因；为 null 表示这一批已经送达。
 */
data class SyncUploadResult(
    val accepted: List<String>,
    val rejected: List<String>,
    val error: String? = null,
)

/**
 * 离线实现：永远连不上服务器。
 *
 * 本阶段没有后端，用它把同步流程跑通。入队、退避、失败状态都是真的，
 * 但永远不会出现「连接成功」，界面据此显示未连接。
 */
class OfflineSyncRemote : SyncRemote {

    override suspend fun upload(ops: List<SyncOp>): SyncUploadResult =
        SyncUploadResult(accepted = emptyList(), rejected = emptyList(), error = OFFLINE_MESSAGE)

    override suspend fun pullIsland(userId: String): IslandState? = null

    companion object {
        /** 离线时统一使用的提示文案。 */
        const val OFFLINE_MESSAGE = "未连接服务器"
    }
}
