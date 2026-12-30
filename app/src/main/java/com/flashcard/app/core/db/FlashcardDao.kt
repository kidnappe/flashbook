package com.flashcard.app.core.db

import android.content.ContentValues
import android.database.sqlite.SQLiteDatabase
import com.flashcard.app.core.review.CardState
import com.flashcard.app.core.review.ReviewLog
import com.flashcard.app.core.review.ReviewState
import com.flashcard.app.model.Card

class FlashcardDao(private val db: AppDatabase) {

    /** 将 assets 中的卡片同步进数据库：内容覆盖，FSRS 状态保留 */
    fun syncCards(cards: List<Card>, now: Long) {
        db.inTransaction { database ->
            for (card in cards) {
                val values = ContentValues().apply {
                    put("id", card.id)
                    put("deck_id", card.deckId)
                    put("book_id", card.bookId)
                    put("title", card.title)
                    put("content", card.content)
                    put("prompt", card.prompt)
                    put("analysis", card.analysis)
                    put("kind", card.kind)
                    put("chapter", card.chapter)
                    put("page", card.page)
                    put("source", card.source)
                    put("links_json", card.linksJson)
                    put("cloze_json", card.clozeJson)
                    put("importance", card.importance)
                    put("tags_json", card.tagsJson)
                    put("updated_at", now)
                }
                database.insertWithOnConflict(
                    AppDatabase.TABLE_CARDS,
                    null,
                    values,
                    SQLiteDatabase.CONFLICT_REPLACE
                )
                val stateValues = ContentValues().apply {
                    put("card_id", card.id)
                    put("state", ReviewState.NEW.value)
                    put("stability", 0.0)
                    put("difficulty", 0.0)
                    put("due", 0L)
                    put("last_review", 0L)
                    put("reps", 0)
                    put("lapses", 0)
                    put("step", 0)
                    put("updated_at", now)
                }
                database.insertWithOnConflict(
                    AppDatabase.TABLE_CARD_STATES,
                    null,
                    stateValues,
                    SQLiteDatabase.CONFLICT_IGNORE
                )
            }
            // 清理 assets 中已不存在的旧卡片（例如已并入上位概念卡片的子项卡）
            if (cards.isNotEmpty()) {
                val placeholders = cards.joinToString(",") { "?" }
                database.delete(
                    AppDatabase.TABLE_CARDS,
                    "id NOT IN ($placeholders)",
                    cards.map { it.id }.toTypedArray()
                )
                database.delete(
                    AppDatabase.TABLE_CARD_STATES,
                    "card_id NOT IN (SELECT id FROM ${AppDatabase.TABLE_CARDS})",
                    null
                )
            } else {
                database.delete(AppDatabase.TABLE_CARDS, null, null)
                database.delete(AppDatabase.TABLE_CARD_STATES, null, null)
            }
        }
    }

    fun loadCards(): List<Card> {
        val result = ArrayList<Card>()
        db.readableDatabase.query(
            AppDatabase.TABLE_CARDS,
            arrayOf(
                "id", "title", "content", "prompt", "analysis", "kind",
                "chapter", "page", "source", "book_id", "deck_id", "links_json",
                "cloze_json", "importance", "tags_json"
            ),
            null,
            null,
            null,
            null,
            "rowid ASC"
        ).use { cursor ->
            while (cursor.moveToNext()) {
                result += Card(
                    id = cursor.getString(0),
                    title = cursor.getString(1),
                    content = cursor.getString(2),
                    prompt = cursor.getString(3),
                    analysis = cursor.getString(4),
                    kind = cursor.getString(5),
                    chapter = cursor.getString(6),
                    page = cursor.getString(7),
                    source = cursor.getString(8),
                    bookId = cursor.getString(9),
                    deckId = cursor.getString(10),
                    linksJson = cursor.getString(11),
                    clozeJson = cursor.getString(12),
                    importance = cursor.getString(13),
                    tagsJson = cursor.getString(14)
                )
            }
        }
        return result
    }

    fun countCards(bookId: String? = null): Int {
        val sql = if (bookId == null) {
            "SELECT COUNT(*) FROM ${AppDatabase.TABLE_CARDS}"
        } else {
            "SELECT COUNT(*) FROM ${AppDatabase.TABLE_CARDS} WHERE book_id = ?"
        }
        val args = if (bookId == null) null else arrayOf(bookId)
        db.readableDatabase.rawQuery(sql, args).use { cursor ->
            return if (cursor.moveToFirst()) cursor.getInt(0) else 0
        }
    }

    /** 按 cards 表的原始顺序返回卡片状态；bookId 为空则返回全部 */
    fun loadStates(bookId: String? = null): List<CardState> {
        val result = ArrayList<CardState>()
        val sql = if (bookId == null) {
            """
            SELECT s.card_id, s.state, s.stability, s.difficulty, s.due,
                   s.last_review, s.reps, s.lapses, s.step
            FROM ${AppDatabase.TABLE_CARD_STATES} s
            JOIN ${AppDatabase.TABLE_CARDS} c ON c.id = s.card_id
            ORDER BY c.rowid ASC
            """.trimIndent()
        } else {
            """
            SELECT s.card_id, s.state, s.stability, s.difficulty, s.due,
                   s.last_review, s.reps, s.lapses, s.step
            FROM ${AppDatabase.TABLE_CARD_STATES} s
            JOIN ${AppDatabase.TABLE_CARDS} c ON c.id = s.card_id
            WHERE c.book_id = ?
            ORDER BY c.rowid ASC
            """.trimIndent()
        }
        val args = if (bookId == null) null else arrayOf(bookId)
        db.readableDatabase.rawQuery(sql, args).use { cursor ->
            while (cursor.moveToNext()) {
                result += CardState(
                    cardId = cursor.getString(0),
                    state = ReviewState.fromValue(cursor.getInt(1)),
                    stability = cursor.getDouble(2),
                    difficulty = cursor.getDouble(3),
                    due = cursor.getLong(4),
                    lastReview = cursor.getLong(5),
                    reps = cursor.getInt(6),
                    lapses = cursor.getInt(7),
                    step = cursor.getInt(8)
                )
            }
        }
        return result
    }

    fun loadState(cardId: String): CardState? {
        db.readableDatabase.query(
            AppDatabase.TABLE_CARD_STATES,
            arrayOf("card_id", "state", "stability", "difficulty", "due", "last_review", "reps", "lapses", "step"),
            "card_id = ?",
            arrayOf(cardId),
            null,
            null,
            null
        ).use { cursor ->
            if (!cursor.moveToFirst()) return null
            return CardState(
                cardId = cursor.getString(0),
                state = ReviewState.fromValue(cursor.getInt(1)),
                stability = cursor.getDouble(2),
                difficulty = cursor.getDouble(3),
                due = cursor.getLong(4),
                lastReview = cursor.getLong(5),
                reps = cursor.getInt(6),
                lapses = cursor.getInt(7),
                step = cursor.getInt(8)
            )
        }
    }

    fun saveState(state: CardState, now: Long) {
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
        db.writableDatabase.insertWithOnConflict(
            AppDatabase.TABLE_CARD_STATES,
            null,
            values,
            SQLiteDatabase.CONFLICT_REPLACE
        )
    }

    fun insertLog(log: ReviewLog) {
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
        db.writableDatabase.insertWithOnConflict(
            AppDatabase.TABLE_REVIEW_LOGS,
            null,
            values,
            SQLiteDatabase.CONFLICT_REPLACE
        )
    }

    /** 今天复习过的卡片数（同一张卡多次评分只计一次），可按书籍过滤 */
    fun countReviewsBetween(start: Long, end: Long, bookId: String? = null): Int {
        val sql = if (bookId == null) {
            "SELECT COUNT(DISTINCT card_id) FROM ${AppDatabase.TABLE_REVIEW_LOGS} WHERE review_at >= ? AND review_at < ?"
        } else {
            """
            SELECT COUNT(DISTINCT l.card_id) FROM ${AppDatabase.TABLE_REVIEW_LOGS} l
            JOIN ${AppDatabase.TABLE_CARDS} c ON c.id = l.card_id
            WHERE l.review_at >= ? AND l.review_at < ? AND c.book_id = ?
            """.trimIndent()
        }
        val args = if (bookId == null) {
            arrayOf(start.toString(), end.toString())
        } else {
            arrayOf(start.toString(), end.toString(), bookId)
        }
        db.readableDatabase.rawQuery(sql, args).use { cursor ->
            return if (cursor.moveToFirst()) cursor.getInt(0) else 0
        }
    }

    /** 统计今天首次学习的新卡数量（state_before = 0），可按书籍过滤 */
    fun countNewIntroducedBetween(start: Long, end: Long, bookId: String? = null): Int {
        val sql = if (bookId == null) {
            """
            SELECT COUNT(DISTINCT card_id) FROM ${AppDatabase.TABLE_REVIEW_LOGS}
            WHERE state_before = 0 AND review_at >= ? AND review_at < ?
            """.trimIndent()
        } else {
            """
            SELECT COUNT(DISTINCT l.card_id) FROM ${AppDatabase.TABLE_REVIEW_LOGS} l
            JOIN ${AppDatabase.TABLE_CARDS} c ON c.id = l.card_id
            WHERE l.state_before = 0 AND l.review_at >= ? AND l.review_at < ? AND c.book_id = ?
            """.trimIndent()
        }
        val args = if (bookId == null) {
            arrayOf(start.toString(), end.toString())
        } else {
            arrayOf(start.toString(), end.toString(), bookId)
        }
        db.readableDatabase.rawQuery(sql, args).use { cursor ->
            return if (cursor.moveToFirst()) cursor.getInt(0) else 0
        }
    }
}
