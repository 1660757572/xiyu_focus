package com.tideisle.core.sync

import com.tideisle.core.data.db.SyncOpDao
import com.tideisle.core.data.db.SyncOpEntity
import com.tideisle.core.data.model.FocusSession
import com.tideisle.core.data.model.GrowthEvent
import com.tideisle.core.data.model.IslandState
import com.tideisle.core.data.model.SyncOp
import com.tideisle.core.data.util.TideisleClock
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex

/** 同步的状态。界面据此说明「数据在本机」还是「已经连上」。 */
enum class SyncState {
    /** 没有待同步的操作，或上一轮同步成功。 */
    Idle,

    /** 正在上传。 */
    Syncing,

    /** 上一轮上传失败，正在退避等待重连。 */
    Failed,

    /** 同步被关闭，操作只留在本机。 */
    Disabled,
}

/**
 * 同步状态。
 *
 * @property state 当前状态。
 * @property pendingCount 队列里待上传的操作数。
 * @property lastError 最近一次失败的原因；成功时为 null。
 * @property lastSyncAt 最近一次成功同步的时间，UTC 毫秒。
 */
data class SyncStatus(
    val state: SyncState = SyncState.Idle,
    val pendingCount: Int = 0,
    val lastError: String? = null,
    val lastSyncAt: Long = 0,
)

/**
 * 一轮同步的结果。
 *
 * @property uploaded 服务端已接收的操作数。
 * @property failed 本轮没送出去的操作数。
 * @property skipped 本轮没有执行（同步关闭，或已有同步在跑）。
 */
data class SyncFlushResult(
    val uploaded: Int = 0,
    val failed: Int = 0,
    val skipped: Boolean = false,
)

/**
 * 同步引擎：本地操作日志的队列与上传。
 *
 * 设计上有三条硬规则：
 * 1. 入队永远是本地行为，断网不丢操作；
 * 2. 失败只影响同步本身，绝不阻塞专注、记录这些业务操作；
 * 3. 岛屿状态以服务端为准，客户端只展示快照。
 */
class SyncEngine(
    private val syncOpDao: SyncOpDao,
    private val remote: SyncRemote,
    private val userId: String,
) {

    // 引擎自带作用域：同步的生命周期不能绑在任何一个界面上，退避重连要能在界面离开后继续。
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    // 同一时刻只跑一轮上传，避免同一批操作被重复提交。
    private val flushLock = Mutex()

    private val _status = MutableStateFlow(SyncStatus())

    /** 当前同步状态，供界面与上层订阅。 */
    val status: StateFlow<SyncStatus> = _status.asStateFlow()

    // 上传可能在后台线程跑，设置开关可能在界面线程改，这几个字段都要跨线程看得到。
    @Volatile
    private var enabled = true

    // 已经失败了几次，用来挑退避时长。
    @Volatile
    private var retryAttempt = 0

    // 退避任务的代号：安排新任务时旧的作废，不用取消协程就不会误伤正在跑的那一轮。
    @Volatile
    private var retryGeneration = 0

    /**
     * 把一条操作放进队列。
     *
     * 入队立即返回，写库在后台做：调用方（专注结束、点赞这些）不该被同步拖住。
     */
    fun enqueue(opType: String, payload: String) {
        val op = SyncOpEntity(
            id = UUID.randomUUID().toString(),
            userId = userId,
            opType = opType,
            payload = payload,
            createdAt = System.currentTimeMillis(),
            synced = false,
        )
        scope.launch {
            syncOpDao.enqueue(op)
            refreshPendingCount()
        }
    }

    /** 一次专注会话结束后入队。 */
    fun enqueueSession(session: FocusSession) {
        enqueue(SyncOpTypes.SESSION, SyncPayloads.encodeSession(session))
    }

    /** 一条生长事件入队。 */
    fun enqueueGrowth(event: GrowthEvent) {
        enqueue(SyncOpTypes.GROWTH, SyncPayloads.encodeGrowth(event, TideisleClock.zoneOffsetMillis()))
    }

    /**
     * 按顺序上传队列里的操作。
     *
     * 成功就把这批标记为已同步；失败就原样留在队列里，按 5 秒、15 秒、30 秒退避重连。
     * 无论成功失败，调用方的业务都不会被卡住。
     */
    suspend fun flush(): SyncFlushResult {
        if (!enabled) {
            _status.update { it.copy(state = SyncState.Disabled) }
            return SyncFlushResult(skipped = true)
        }
        if (!flushLock.tryLock()) {
            // 已经有一轮在跑，调用方直接跳过，不排队等待。
            return SyncFlushResult(skipped = true)
        }
        var batchSize = 0
        try {
            val pending = syncOpDao.pending(BATCH_SIZE)
            batchSize = pending.size
            if (pending.isEmpty()) {
                resetRetry()
                _status.update {
                    it.copy(
                        state = SyncState.Idle,
                        pendingCount = 0,
                        lastError = null,
                        lastSyncAt = System.currentTimeMillis(),
                    )
                }
                return SyncFlushResult()
            }

            _status.update { it.copy(state = SyncState.Syncing, pendingCount = pending.size) }
            val result = remote.upload(pending.map { it.toSyncOp() })
            if (result.error != null) {
                // 送不出去：队列原样保留，退避重连。界面显示未连接，数据仍在本机。
                scheduleRetry()
                _status.update {
                    it.copy(state = SyncState.Failed, pendingCount = pending.size, lastError = result.error)
                }
                return SyncFlushResult(failed = pending.size)
            }

            // 服务端收下的和明确拒绝的都出队：拒绝是幂等结果（重复、非法），留在队列里只会一直卡住后面的操作。
            result.accepted.forEach { syncOpDao.markSynced(it) }
            result.rejected.forEach { syncOpDao.markSynced(it) }
            val remaining = syncOpDao.pending(PENDING_SCAN_LIMIT).size
            resetRetry()
            _status.update {
                it.copy(
                    state = SyncState.Idle,
                    pendingCount = remaining,
                    lastError = null,
                    lastSyncAt = System.currentTimeMillis(),
                )
            }
            return SyncFlushResult(uploaded = result.accepted.size)
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            // 远端抛异常也按失败处理：同步失败不阻塞任何操作。
            scheduleRetry()
            _status.update {
                it.copy(state = SyncState.Failed, pendingCount = batchSize, lastError = t.message ?: "同步失败")
            }
            return SyncFlushResult(failed = batchSize)
        } finally {
            flushLock.unlock()
        }
    }

    /**
     * 打开或关闭同步。
     *
     * 关闭后操作仍然入队，只是不再上传；重新打开时立刻补传队列里的内容。
     */
    fun setEnabled(enabled: Boolean) {
        this.enabled = enabled
        if (enabled) {
            _status.update { it.copy(state = SyncState.Idle, lastError = null) }
            scope.launch { flush() }
        } else {
            // 关闭后不再重连，已排好的退避任务自然作废。
            retryGeneration++
            _status.update { it.copy(state = SyncState.Disabled) }
        }
    }

    /**
     * 拉取服务端算出的岛屿快照。
     *
     * 拉不到就返回 null，界面继续用本地那份，不自己判定阶段。
     */
    suspend fun pullIsland(): IslandState? = try {
        remote.pullIsland(userId)
    } catch (ce: CancellationException) {
        throw ce
    } catch (t: Throwable) {
        null
    }

    /** 重新数一遍队列里待上传的操作数。 */
    private suspend fun refreshPendingCount() {
        val pending = syncOpDao.pending(PENDING_SCAN_LIMIT)
        _status.update { it.copy(pendingCount = pending.size) }
    }

    /** 一轮成功后清掉退避计数，并作废还没触发的退避任务。 */
    private fun resetRetry() {
        retryAttempt = 0
        retryGeneration++
    }

    /**
     * 安排退避重连。
     *
     * 方案文档 6.7 的退避时长：5 秒、15 秒、30 秒，之后一直按 30 秒重试。
     */
    private fun scheduleRetry() {
        // 第 1 次失败等 5 秒，第 2 次 15 秒，第 3 次 30 秒，之后一直按 30 秒重试。
        val index = retryAttempt.coerceIn(0, BACKOFF_MILLIS.lastIndex)
        retryAttempt += 1
        val delayMillis = BACKOFF_MILLIS[index]
        val generation = ++retryGeneration
        scope.launch {
            delay(delayMillis)
            // 期间已经安排过新一轮，这一轮作废。
            if (generation != retryGeneration) return@launch
            val result = flush()
            if (result.skipped) {
                // 队列正忙，等下一档退避再试。
                scheduleRetry()
            }
        }
    }

    private companion object {
        /** 一轮最多上传多少条，避免一次请求太大。 */
        const val BATCH_SIZE = 50

        /** 统计待上传数量时最多扫多少条，界面上的计数够用就行。 */
        const val PENDING_SCAN_LIMIT = 512

        /** 退避时长（毫秒）。 */
        val BACKOFF_MILLIS = longArrayOf(5_000L, 15_000L, 30_000L)
    }
}

/** 队列里的行转成协议里的操作。 */
private fun SyncOpEntity.toSyncOp(): SyncOp = SyncOp(
    id = id,
    userId = userId,
    opType = opType,
    payload = payload,
    createdAt = createdAt,
    synced = synced,
)
