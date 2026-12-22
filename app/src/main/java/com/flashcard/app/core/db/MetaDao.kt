package com.flashcard.app.core.db

import android.content.ContentValues
import android.database.sqlite.SQLiteDatabase

class MetaDao(private val db: AppDatabase) {
    fun get(key: String): String? {
        db.readableDatabase.query(
            AppDatabase.TABLE_APP_META,
            arrayOf("value"),
            "key = ?",
            arrayOf(key),
            null,
            null,
            null
        ).use { cursor ->
            return if (cursor.moveToFirst()) cursor.getString(0) else null
        }
    }

    fun put(key: String, value: String) {
        val values = ContentValues().apply {
            put("key", key)
            put("value", value)
        }
        db.writableDatabase.insertWithOnConflict(
            AppDatabase.TABLE_APP_META,
            null,
            values,
            SQLiteDatabase.CONFLICT_REPLACE
        )
    }

    fun putAll(values: Map<String, String>) {
        db.inTransaction { database ->
            for ((key, value) in values) {
                val content = ContentValues().apply {
                    put("key", key)
                    put("value", value)
                }
                database.insertWithOnConflict(
                    AppDatabase.TABLE_APP_META,
                    null,
                    content,
                    SQLiteDatabase.CONFLICT_REPLACE
                )
            }
        }
    }
}
