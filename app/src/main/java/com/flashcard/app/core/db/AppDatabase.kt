package com.flashcard.app.core.db

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

/**
 * 应用数据库：框架自带 SQLite，零第三方依赖。
 */
class AppDatabase private constructor(context: Context) :
    SQLiteOpenHelper(context.applicationContext, DB_NAME, null, DB_VERSION) {

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(CREATE_CARDS)
        db.execSQL(CREATE_CARD_STATES)
        db.execSQL(CREATE_REVIEW_LOGS)
        db.execSQL(CREATE_INDEX_LOGS_CARD)
        db.execSQL(CREATE_INDEX_LOGS_AT)
        db.execSQL(CREATE_READING_PROGRESS)
        db.execSQL(CREATE_APP_META)
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        if (oldVersion < 2) {
            db.execSQL("ALTER TABLE cards ADD COLUMN cloze_json TEXT NOT NULL DEFAULT '[]'")
        }
    }

    fun <T> inTransaction(block: (SQLiteDatabase) -> T): T {
        val db = writableDatabase
        db.beginTransaction()
        try {
            val result = block(db)
            db.setTransactionSuccessful()
            return result
        } finally {
            db.endTransaction()
        }
    }

    companion object {
        const val DB_NAME = "flashcard.db"
        const val DB_VERSION = 2

        const val TABLE_CARDS = "cards"
        const val TABLE_CARD_STATES = "card_states"
        const val TABLE_REVIEW_LOGS = "review_logs"
        const val TABLE_READING_PROGRESS = "reading_progress"
        const val TABLE_APP_META = "app_meta"

        @Volatile
        private var instance: AppDatabase? = null

        fun get(context: Context): AppDatabase =
            instance ?: synchronized(this) {
                instance ?: AppDatabase(context).also { instance = it }
            }

        private const val CREATE_CARDS = """
            CREATE TABLE IF NOT EXISTS cards (
                id TEXT PRIMARY KEY,
                deck_id TEXT NOT NULL DEFAULT '',
                book_id TEXT NOT NULL DEFAULT '',
                title TEXT NOT NULL DEFAULT '',
                content TEXT NOT NULL DEFAULT '',
                prompt TEXT NOT NULL DEFAULT '',
                analysis TEXT NOT NULL DEFAULT '',
                kind TEXT NOT NULL DEFAULT '',
                chapter TEXT NOT NULL DEFAULT '',
                page TEXT NOT NULL DEFAULT '',
                source TEXT NOT NULL DEFAULT '',
                links_json TEXT NOT NULL DEFAULT '[]',
                cloze_json TEXT NOT NULL DEFAULT '[]',
                updated_at INTEGER NOT NULL DEFAULT 0
            )
        """

        private const val CREATE_CARD_STATES = """
            CREATE TABLE IF NOT EXISTS card_states (
                card_id TEXT PRIMARY KEY,
                state INTEGER NOT NULL DEFAULT 0,
                stability REAL NOT NULL DEFAULT 0,
                difficulty REAL NOT NULL DEFAULT 0,
                due INTEGER NOT NULL DEFAULT 0,
                last_review INTEGER NOT NULL DEFAULT 0,
                reps INTEGER NOT NULL DEFAULT 0,
                lapses INTEGER NOT NULL DEFAULT 0,
                step INTEGER NOT NULL DEFAULT 0,
                updated_at INTEGER NOT NULL DEFAULT 0
            )
        """

        private const val CREATE_REVIEW_LOGS = """
            CREATE TABLE IF NOT EXISTS review_logs (
                id TEXT PRIMARY KEY,
                card_id TEXT NOT NULL,
                rating INTEGER NOT NULL,
                state_before INTEGER NOT NULL,
                stability_before REAL NOT NULL,
                difficulty_before REAL NOT NULL,
                state_after INTEGER NOT NULL,
                stability_after REAL NOT NULL,
                difficulty_after REAL NOT NULL,
                review_at INTEGER NOT NULL,
                elapsed_ms INTEGER NOT NULL DEFAULT 0,
                device_id TEXT NOT NULL DEFAULT ''
            )
        """

        private const val CREATE_INDEX_LOGS_CARD =
            "CREATE INDEX IF NOT EXISTS idx_review_logs_card ON review_logs(card_id)"

        private const val CREATE_INDEX_LOGS_AT =
            "CREATE INDEX IF NOT EXISTS idx_review_logs_at ON review_logs(review_at)"

        private const val CREATE_READING_PROGRESS = """
            CREATE TABLE IF NOT EXISTS reading_progress (
                book_id TEXT PRIMARY KEY,
                anchor TEXT,
                block_index INTEGER NOT NULL DEFAULT -1,
                percent REAL NOT NULL DEFAULT 0,
                seconds INTEGER NOT NULL DEFAULT 0,
                updated_at INTEGER NOT NULL DEFAULT 0
            )
        """

        private const val CREATE_APP_META = """
            CREATE TABLE IF NOT EXISTS app_meta (
                key TEXT PRIMARY KEY,
                value TEXT NOT NULL
            )
        """
    }
}
