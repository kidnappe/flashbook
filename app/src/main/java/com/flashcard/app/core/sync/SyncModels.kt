package com.flashcard.app.core.sync

import com.flashcard.app.core.annotate.AnnotationRecord
import com.flashcard.app.core.content.ContentRef
import com.flashcard.app.core.review.ReviewLog
import com.flashcard.app.model.ReadingProgress
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class SyncLogLevel { INFO, SUCCESS, ERROR, DISCOVERY, DATA }

enum class SyncIndicator { NONE, SAME_NETWORK_FAILED, DIFFERENT_NETWORK }

data class SyncLogEntry(val text: String, val level: SyncLogLevel)

/** 同步页底部可展开的详细日志（内存保留最近 200 条） */
object SyncLog {
    private const val MAX_LINES = 200
    private val _lines = MutableStateFlow<List<SyncLogEntry>>(emptyList())
    val lines: StateFlow<List<SyncLogEntry>> = _lines
    private val format = SimpleDateFormat("HH:mm:ss", Locale.getDefault())

    @Synchronized
    fun add(message: String, level: SyncLogLevel = SyncLogLevel.INFO) {
        val line = SyncLogEntry("${format.format(Date())} $message", level)
        _lines.value = (_lines.value + line).takeLast(MAX_LINES)
    }

    @Synchronized
    fun clear() {
        _lines.value = emptyList()
    }
}

data class ProgressEntry(
    val bookId: String,
    val progress: ReadingProgress
)

/**
 * 同步快照：学习数据（只增日志 + 阅读进度）与内容包指针。
 * 内容本体不在此结构中，通过传输层按 contentRef 另行获取。
 */
data class SyncSnapshot(
    val schemaVersion: Int = SyncMerge.SNAPSHOT_SCHEMA,
    val fsrsVersion: Int = SyncMerge.FSRS_VERSION,
    val deviceId: String,
    val rev: Long,
    val generatedAt: Long,
    val reviewLogs: List<ReviewLog>,
    val readingProgress: List<ProgressEntry>,
    val contentRef: ContentRef?,
    /** 小组件考试时间安排的原始 JSON 与最后修改时间（用于取新） */
    val examSchedule: String = "",
    val examScheduleUpdatedAt: Long = 0L,
    /** 收藏、销毁/回收站与上抛眼睛计数 */
    val bookmarkedIds: List<String> = emptyList(),
    val bookmarkedAt: Map<String, Long> = emptyMap(),
    val destroyedIds: List<String> = emptyList(),
    val destroyedAt: Map<String, Long> = emptyMap(),
    val seenCounts: Map<String, Int> = emptyMap(),
    /** 卡片/书籍文本标注（按 id + updatedAt 合并；笔模式墨迹不参与同步） */
    val annotations: List<AnnotationRecord> = emptyList()
)

data class MergeOutcome(
    val addedLogs: Int,
    val progressUpdated: Int,
    val statesUpdated: Int,
    val remoteContentRef: ContentRef?,
    val contentNewer: Boolean,
    val schemaMismatch: Boolean,
    val bookmarksUpdated: Int = 0,
    val destroyedUpdated: Int = 0,
    val seenUpdated: Int = 0,
    val annotationsUpdated: Int = 0
)
