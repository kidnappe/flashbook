package com.flashcard.app.core.sync

import android.content.ContentValues
import com.flashcard.app.core.db.AppDatabase
import com.flashcard.app.core.db.ReadingDao
import com.flashcard.app.core.review.CardState
import com.flashcard.app.core.review.ReviewLog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** 同步数据的数据库读写（复习日志、阅读进度、卡片状态） */
class SyncStore(private val db: AppDatabase) {
    private val readingDao = ReadingDao(db)

    fun loadLogs(): List<ReviewLog> {
        val result = ArrayList<ReviewLog>()
        db.readableDatabase.query(
            AppDatabase.TABLE_REVIEW_LOGS,
            arrayOf(
                "id", "card_id", "rating", "state_before", "stability_before",
                "difficulty_before", "state_after", "stability_after", "difficulty_after",
                "review_at", "elapsed_ms", "device_id"
            ),
            null, null, null, null, null
        ).use { cursor ->
            while (cursor.moveToNext()) {
                result += ReviewLog(
                    id = cursor.getString(0),
                    cardId = cursor.getString(1),
                    rating = cursor.getInt(2),
                    stateBefore = cursor.getInt(3),
                    stabilityBefore = cursor.getDouble(4),
                    difficultyBefore = cursor.getDouble(5),
                    stateAfter = cursor.getInt(6),
                    stabilityAfter = cursor.getDouble(7),
                    difficultyAfter = cursor.getDouble(8),
                    reviewAt = cursor.getLong(9),
                    elapsedMs = cursor.getLong(10),
                    deviceId = cursor.getString(11)
                )
            }
        }
        return result
    }

    fun loadProgress(): List<ProgressEntry> =
        readingDao.loadAll().map { (bookId, progress) -> ProgressEntry(bookId, progress) }

    fun loadCardIds(): Set<String> {
        val ids = HashSet<String>()
        db.readableDatabase.rawQuery("SELECT id FROM ${AppDatabase.TABLE_CARDS}", null).use { cursor ->
            while (cursor.moveToNext()) ids += cursor.getString(0)
        }
        return ids
    }

    /** 在一个事务里写入合并后的日志、阅读进度，并用重放结果覆盖卡片状态 */
    fun apply(logs: List<ReviewLog>, progress: List<ProgressEntry>, states: Map<String, CardState>) {
        val cardIds = loadCardIds()
        db.inTransaction { database ->
            for (log in logs) {
                val values = ContentValues().apply {
                    put("id", log.id)
                    put("card_id", log.cardId)
                    put("rating", log.rating)
                    put("state_before", log.stateBefore)
                    put("stability_before", log.stabilityBefore)
                    put("difficulty_before", log.difficultyBefore)
                    put("state_after", log.stateAfter)
                    put("stability_after", log.stabilityAfter)
                    put("difficulty_after", log.difficultyAfter)
                    put("review_at", log.reviewAt)
                    put("elapsed_ms", log.elapsedMs)
                    put("device_id", log.deviceId)
                }
                database.insertWithOnConflict(
                    AppDatabase.TABLE_REVIEW_LOGS, null, values, android.database.sqlite.SQLiteDatabase.CONFLICT_REPLACE
                )
            }
            for (entry in progress) {
                val p = entry.progress
                val values = ContentValues().apply {
                    put("book_id", entry.bookId)
                    put("anchor", p.anchor)
                    put("block_index", p.blockIndex)
                    put("percent", p.percent.toDouble())
                    put("seconds", p.seconds)
                    put("updated_at", p.updatedAt)
                }
                database.insertWithOnConflict(
                    AppDatabase.TABLE_READING_PROGRESS, null, values, android.database.sqlite.SQLiteDatabase.CONFLICT_REPLACE
                )
            }
            val now = System.currentTimeMillis()
            for ((cardId, state) in states) {
                if (cardId !in cardIds) continue
                val values = ContentValues().apply {
                    put("card_id", state.cardId)
                    put("state", state.state.value)
                    put("stability", state.stability)
                    put("difficulty", state.difficulty)
                    put("due", state.due)
                    put("last_review", state.lastReview)
                    put("reps", state.reps)
                    put("lapses", state.lapses)
                    put("step", state.step)
                    put("updated_at", now)
                }
                database.insertWithOnConflict(
                    AppDatabase.TABLE_CARD_STATES, null, values, android.database.sqlite.SQLiteDatabase.CONFLICT_REPLACE
                )
            }
        }
    }

    /**
     * 为“有状态但没有任何复习日志”的存量卡片补一条基线日志，
     * 避免重放把已有学习进度重置为新卡。基线日志 id 固定，可跨端去重。
     */
    fun ensureBaseline(deviceId: String) {
        val missing = ArrayList<Triple<String, CardState, Long>>()
        val sql = """
            SELECT s.card_id, s.state, s.stability, s.difficulty, s.due,
                   s.last_review, s.reps, s.lapses, s.step, s.updated_at
            FROM ${AppDatabase.TABLE_CARD_STATES} s
            LEFT JOIN ${AppDatabase.TABLE_REVIEW_LOGS} l ON l.card_id = s.card_id
            WHERE l.card_id IS NULL AND s.reps > 0
        """.trimIndent()
        db.readableDatabase.rawQuery(sql, null).use { cursor ->
            while (cursor.moveToNext()) {
                missing += Triple(cursor.getString(0), CardState(
                    cardId = cursor.getString(0),
                    state = com.flashcard.app.core.review.ReviewState.fromValue(cursor.getInt(1)),
                    stability = cursor.getDouble(2),
                    difficulty = cursor.getDouble(3),
                    due = cursor.getLong(4),
                    lastReview = cursor.getLong(5),
                    reps = cursor.getInt(6),
                    lapses = cursor.getInt(7),
                    step = cursor.getInt(8)
                ), cursor.getLong(9))
            }
        }
        if (missing.isEmpty()) return
        db.inTransaction { database ->
            for ((cardId, state, updatedAt) in missing) {
                val reviewAt = if (state.lastReview > 0) state.lastReview else updatedAt
                val learningState = state.state == com.flashcard.app.core.review.ReviewState.LEARNING ||
                    state.state == com.flashcard.app.core.review.ReviewState.RELEARNING
                val values = ContentValues().apply {
                    put("id", "baseline-$cardId")
                    put("card_id", cardId)
                    put("rating", if (learningState) 1 else 3)
                    put("state_before", 0)
                    put("stability_before", 0.0)
                    put("difficulty_before", 0.0)
                    put("state_after", state.state.value)
                    put("stability_after", state.stability)
                    put("difficulty_after", state.difficulty)
                    put("review_at", reviewAt)
                    put("elapsed_ms", 0L)
                    put("device_id", deviceId)
                }
                database.insertWithOnConflict(
                    AppDatabase.TABLE_REVIEW_LOGS, null, values, android.database.sqlite.SQLiteDatabase.CONFLICT_IGNORE
                )
            }
        }
    }
}
