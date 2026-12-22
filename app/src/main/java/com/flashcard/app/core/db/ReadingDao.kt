package com.flashcard.app.core.db

import android.content.ContentValues
import android.database.sqlite.SQLiteDatabase
import com.flashcard.app.model.ReadingProgress

class ReadingDao(private val db: AppDatabase) {
    fun loadAll(): Map<String, ReadingProgress> {
        val result = LinkedHashMap<String, ReadingProgress>()
        db.readableDatabase.query(
            AppDatabase.TABLE_READING_PROGRESS,
            arrayOf("book_id", "anchor", "block_index", "percent", "seconds", "updated_at"),
            null,
            null,
            null,
            null,
            null
        ).use { cursor ->
            while (cursor.moveToNext()) {
                val bookId = cursor.getString(0)
                result[bookId] = ReadingProgress(
                    anchor = if (cursor.isNull(1)) null else cursor.getString(1),
                    blockIndex = cursor.getInt(2),
                    percent = cursor.getDouble(3).toFloat().coerceIn(0f, 1f),
                    seconds = cursor.getLong(4),
                    updatedAt = cursor.getLong(5)
                )
            }
        }
        return result
    }

    fun load(bookId: String): ReadingProgress? {
        db.readableDatabase.query(
            AppDatabase.TABLE_READING_PROGRESS,
            arrayOf("anchor", "block_index", "percent", "seconds", "updated_at"),
            "book_id = ?",
            arrayOf(bookId),
            null,
            null,
            null
        ).use { cursor ->
            if (!cursor.moveToFirst()) return null
            return ReadingProgress(
                anchor = if (cursor.isNull(0)) null else cursor.getString(0),
                blockIndex = cursor.getInt(1),
                percent = cursor.getDouble(2).toFloat().coerceIn(0f, 1f),
                seconds = cursor.getLong(3),
                updatedAt = cursor.getLong(4)
            )
        }
    }

    fun save(bookId: String, progress: ReadingProgress) {
        val values = ContentValues().apply {
            put("book_id", bookId)
            put("anchor", progress.anchor)
            put("block_index", progress.blockIndex)
            put("percent", progress.percent.toDouble())
            put("seconds", progress.seconds)
            put("updated_at", progress.updatedAt)
        }
        db.writableDatabase.insertWithOnConflict(
            AppDatabase.TABLE_READING_PROGRESS,
            null,
            values,
            SQLiteDatabase.CONFLICT_REPLACE
        )
    }
}
