package com.flashcard.app.core.sync

import com.flashcard.app.core.fsrs.FsrsEngine
import com.flashcard.app.core.fsrs.FsrsParams
import com.flashcard.app.core.fsrs.Rating
import com.flashcard.app.core.review.CardState
import com.flashcard.app.core.review.ReviewLog
import com.flashcard.app.core.review.ReviewScheduler
import com.flashcard.app.core.review.ReviewState

/**
 * 同步合并的纯逻辑（无 Android 依赖，可直接 JVM 单测）。
 * 合并结果与合并次数、合并方向无关（幂等且两端收敛）。
 */
object SyncMerge {
    const val SNAPSHOT_SCHEMA = 1
    const val FSRS_VERSION = 6

    /** 复习日志按 id 取并集，并按 (reviewAt, deviceId, id) 固定顺序排列 */
    fun mergeLogs(local: List<ReviewLog>, remote: List<ReviewLog>): List<ReviewLog> {
        val byId = LinkedHashMap<String, ReviewLog>()
        for (log in local) byId[log.id] = log
        for (log in remote) if (log.id !in byId) byId[log.id] = log
        return byId.values.sortedWith(compareBy({ it.reviewAt }, { it.deviceId }, { it.id }))
    }

    /** 阅读进度按 bookId 合并，同一本书取“更新”的一份（时间相同时按字段字典序兜底） */
    fun mergeProgress(local: List<ProgressEntry>, remote: List<ProgressEntry>): List<ProgressEntry> {
        val byBook = LinkedHashMap<String, ProgressEntry>()
        for (entry in local) byBook[entry.bookId] = entry
        for (entry in remote) {
            val current = byBook[entry.bookId]
            if (current == null || isNewerProgress(entry.progress, current.progress)) {
                byBook[entry.bookId] = entry
            }
        }
        return byBook.values.sortedBy { it.bookId }
    }

    private fun isNewerProgress(a: com.flashcard.app.model.ReadingProgress, b: com.flashcard.app.model.ReadingProgress): Boolean {
        if (a.updatedAt != b.updatedAt) return a.updatedAt > b.updatedAt
        if (a.percent != b.percent) return a.percent > b.percent
        if (a.seconds != b.seconds) return a.seconds > b.seconds
        if (a.blockIndex != b.blockIndex) return a.blockIndex > b.blockIndex
        return a.anchor.orEmpty() > b.anchor.orEmpty()
    }

    /**
     * 考试时间安排整份取新：按最后修改时间比较，时间相同按内容字典序兜底，
     * 保证两端合并结果一致。返回 (选中的 JSON, 对应修改时间)。
     */
    fun pickExamSchedule(
        localRaw: String,
        localUpdatedAt: Long,
        remoteRaw: String,
        remoteUpdatedAt: Long
    ): Pair<String, Long> {
        if (remoteRaw.isEmpty()) return localRaw to localUpdatedAt
        if (localRaw.isEmpty()) return remoteRaw to remoteUpdatedAt
        if (remoteUpdatedAt != localUpdatedAt) {
            return if (remoteUpdatedAt > localUpdatedAt) remoteRaw to remoteUpdatedAt
            else localRaw to localUpdatedAt
        }
        return if (remoteRaw > localRaw) remoteRaw to remoteUpdatedAt else localRaw to localUpdatedAt
    }

    /**
     * 收藏/销毁状态按卡片最后修改时间取新；时间相同则优先保留激活态。
     * 旧数据没有时间戳时按 0 处理，仍能并集保留。
     */
    fun mergeFlags(
        localIds: Set<String>,
        localAt: Map<String, Long>,
        remoteIds: Set<String>,
        remoteAt: Map<String, Long>
    ): Pair<Set<String>, Map<String, Long>> {
        val all = LinkedHashSet<String>()
        all += localIds
        all += localAt.keys
        all += remoteIds
        all += remoteAt.keys
        val activeIds = LinkedHashSet<String>()
        val mergedAt = LinkedHashMap<String, Long>()
        for (id in all) {
            val localTime = localAt[id] ?: if (id in localIds) 0L else null
            val remoteTime = remoteAt[id] ?: if (id in remoteIds) 0L else null
            val active: Boolean
            val time: Long
            when {
                localTime == null && remoteTime == null -> continue
                localTime == null -> {
                    active = id in remoteIds
                    time = remoteTime ?: 0L
                }
                remoteTime == null -> {
                    active = id in localIds
                    time = localTime
                }
                remoteTime > localTime -> {
                    active = id in remoteIds
                    time = remoteTime
                }
                localTime > remoteTime -> {
                    active = id in localIds
                    time = localTime
                }
                else -> {
                    active = id in localIds || id in remoteIds
                    time = localTime
                }
            }
            if (active) activeIds += id
            if (active || time > 0L) mergedAt[id] = time
        }
        return activeIds to mergedAt
    }

    /** 眼睛计数按卡片取最大值，保证重复同步幂等收敛 */
    fun mergeSeenCounts(local: Map<String, Int>, remote: Map<String, Int>): Map<String, Int> {
        val result = LinkedHashMap<String, Int>()
        val keys = (local.keys + remote.keys).toSortedSet()
        for (id in keys) {
            result[id] = maxOf(local[id] ?: 0, remote[id] ?: 0)
        }
        return result
    }

    /**
     * 标注按 id 合并：updatedAt 更新的一份生效（含删除墓碑）；
     * 时间相同时按内容字典序兜底，保证两端合并结果一致。
     */
    fun mergeAnnotations(
        local: List<com.flashcard.app.core.annotate.AnnotationRecord>,
        remote: List<com.flashcard.app.core.annotate.AnnotationRecord>
    ): List<com.flashcard.app.core.annotate.AnnotationRecord> {
        val byId = LinkedHashMap<String, com.flashcard.app.core.annotate.AnnotationRecord>()
        for (record in local) byId[record.id] = record
        for (record in remote) {
            val current = byId[record.id]
            if (current == null || isNewerAnnotation(record, current)) {
                byId[record.id] = record
            }
        }
        return byId.values.sortedWith(compareBy({ it.targetId }, { it.createdAt }, { it.id }))
    }

    private fun isNewerAnnotation(
        a: com.flashcard.app.core.annotate.AnnotationRecord,
        b: com.flashcard.app.core.annotate.AnnotationRecord
    ): Boolean {
        if (a.updatedAt != b.updatedAt) return a.updatedAt > b.updatedAt
        if (a.deleted != b.deleted) return a.deleted
        if (a.payload != b.payload) return a.payload > b.payload
        if (a.colorArgb != b.colorArgb) return a.colorArgb > b.colorArgb
        return a.kind > b.kind
    }

    /**
     * 由合并后的日志确定性重建卡片状态：
     * - 状态与记忆参数直接取日志记录的 state_after / stability_after / difficulty_after
     * - 到期时间按 stability 无扰动换算（重放不引入随机 fuzz），保证两端一致
     */
    fun replayStates(logs: List<ReviewLog>, params: FsrsParams = FsrsParams()): Map<String, CardState> {
        val sorted = logs.sortedWith(compareBy({ it.reviewAt }, { it.deviceId }, { it.id }))
        val engine = FsrsEngine(params)
        val states = LinkedHashMap<String, CardState>()
        for (log in sorted) {
            val prev = states[log.cardId] ?: CardState(log.cardId)
            val rating = Rating.fromValue(log.rating)
            val stateAfter = ReviewState.fromValue(log.stateAfter)
            val next = if (rating == Rating.AGAIN) {
                val lapsed = if (prev.state == ReviewState.REVIEW || prev.state == ReviewState.RELEARNING) 1 else 0
                prev.copy(
                    state = stateAfter,
                    stability = log.stabilityAfter,
                    difficulty = log.difficultyAfter,
                    due = log.reviewAt + ReviewScheduler.AGAIN_STEP_MS,
                    lastReview = log.reviewAt,
                    reps = prev.reps + 1,
                    lapses = prev.lapses + lapsed,
                    step = 0
                )
            } else {
                val interval = engine.nextIntervalDays(log.stabilityAfter)
                prev.copy(
                    state = stateAfter,
                    stability = log.stabilityAfter,
                    difficulty = log.difficultyAfter,
                    due = log.reviewAt + interval * ReviewScheduler.DAY_MS,
                    lastReview = log.reviewAt,
                    reps = prev.reps + 1,
                    step = 0
                )
            }
            states[log.cardId] = next
        }
        return states
    }
}
