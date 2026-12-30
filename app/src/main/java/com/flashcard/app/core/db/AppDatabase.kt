package com.flashcard.app.core.db

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import android.util.Log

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
        ensureAnnotationsSchema(db)
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        if (oldVersion < 2) {
            db.execSQL("ALTER TABLE cards ADD COLUMN cloze_json TEXT NOT NULL DEFAULT '[]'")
        }
        if (oldVersion < 3) {
            db.execSQL(CREATE_ANNOTATIONS)
        }
        if (oldVersion < 4) {
            ensureAnnotationsSchema(db)
        }
        if (oldVersion < 5) {
            ensureAnnotationsSchema(db)
        }
        if (oldVersion < 6) {
            db.execSQL("ALTER TABLE cards ADD COLUMN importance TEXT NOT NULL DEFAULT ''")
            db.execSQL("ALTER TABLE cards ADD COLUMN tags_json TEXT NOT NULL DEFAULT '[]'")
        }
    }

    override fun onOpen(db: SQLiteDatabase) {
        super.onOpen(db)
        // 每次打开都校验标注表结构，自动补齐历史版本缺失的列，避免读写异常
        try {
            ensureAnnotationsSchema(db)
        } catch (e: Throwable) {
            Log.e(TAG, "校验标注表结构失败", e)
        }
    }

    /**
     * 确保 annotations 表存在且结构正确：
     * - 表不存在：创建完整表结构；
     * - 缺列：补齐缺失列（历史版本建表缺列）；
     * - 存在未知的遗留列（例如旧版 NOT NULL 且无默认值的列会导致所有写入失败）：重建表并迁移同名数据。
     */
    private fun ensureAnnotationsSchema(db: SQLiteDatabase) {
        val existing = LinkedHashMap<String, Int>()
        db.rawQuery("PRAGMA table_info($TABLE_ANNOTATIONS)", null).use { cursor ->
            while (cursor.moveToNext()) {
                val name = cursor.getString(1)
                if (!name.isNullOrEmpty()) existing[name.lowercase()] = cursor.getInt(3)
            }
        }
        if (existing.isEmpty()) {
            db.execSQL(CREATE_ANNOTATIONS)
            return
        }
        val expected = listOf("id") + ANNOTATION_COLUMNS.map { it.first }
        val unexpected = existing.keys - expected.toSet()
        if (unexpected.isNotEmpty() || "id" !in existing) {
            Log.w(TAG, "标注表存在遗留列 $unexpected，重建表结构")
            rebuildAnnotations(db, existing.keys)
            return
        }
        val missing = expected - existing.keys
        if (missing.isEmpty()) return
        try {
            for ((column, definition) in ANNOTATION_COLUMNS) {
                if (column in missing) {
                    db.execSQL("ALTER TABLE $TABLE_ANNOTATIONS ADD COLUMN $column $definition")
                }
            }
        } catch (e: Throwable) {
            Log.e(TAG, "补齐标注表列失败，改为重建表", e)
            rebuildAnnotations(db, existing.keys)
        }
    }

    /** 重建 annotations 表并迁移同名旧列数据，去掉会阻断写入的遗留列 */
    private fun rebuildAnnotations(db: SQLiteDatabase, existing: Set<String>) {
        val backup = "${TABLE_ANNOTATIONS}_legacy"
        db.beginTransaction()
        try {
            db.execSQL("DROP TABLE IF EXISTS $backup")
            db.execSQL("ALTER TABLE $TABLE_ANNOTATIONS RENAME TO $backup")
            db.execSQL(CREATE_ANNOTATIONS)
            val cols = (listOf("id") + ANNOTATION_COLUMNS.map { it.first }).filter { it in existing }
            if ("id" in cols) {
                val select = cols.joinToString(",") { col ->
                    when (col) {
                        "id" -> "id"
                        "scope" -> "COALESCE(scope,'card')"
                        "target_id", "anchor", "payload" -> "COALESCE($col,'')"
                        "kind" -> "COALESCE(kind,'ink')"
                        "brush_kind" -> "COALESCE(brush_kind,'pen')"
                        "color_argb" -> "COALESCE(color_argb,-14671839)"
                        "brush_epsilon" -> "COALESCE(brush_epsilon,0.01)"
                        else -> "COALESCE($col,0)"
                    }
                }
                db.execSQL(
                    "INSERT OR REPLACE INTO $TABLE_ANNOTATIONS (${cols.joinToString(",")}) " +
                        "SELECT $select FROM $backup WHERE id IS NOT NULL"
                )
            }
            db.execSQL("DROP TABLE $backup")
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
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
        private const val TAG = "AppDatabase"
        const val DB_NAME = "flashcard.db"
        const val DB_VERSION = 6

        const val TABLE_CARDS = "cards"
        const val TABLE_CARD_STATES = "card_states"
        const val TABLE_REVIEW_LOGS = "review_logs"
        const val TABLE_READING_PROGRESS = "reading_progress"
        const val TABLE_APP_META = "app_meta"
        const val TABLE_ANNOTATIONS = "annotations"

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
                importance TEXT NOT NULL DEFAULT '',
                tags_json TEXT NOT NULL DEFAULT '[]',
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

        private const val CREATE_ANNOTATIONS = """
            CREATE TABLE IF NOT EXISTS annotations (
                id TEXT PRIMARY KEY,
                scope TEXT NOT NULL DEFAULT 'book',
                target_id TEXT NOT NULL DEFAULT '',
                anchor TEXT NOT NULL DEFAULT '',
                block_index INTEGER NOT NULL DEFAULT -1,
                block_offset INTEGER NOT NULL DEFAULT 0,
                start_offset INTEGER NOT NULL DEFAULT 0,
                end_offset INTEGER NOT NULL DEFAULT 0,
                kind TEXT NOT NULL DEFAULT 'ink',
                payload TEXT NOT NULL DEFAULT '',
                color_argb INTEGER NOT NULL DEFAULT -14671839,
                brush_kind TEXT NOT NULL DEFAULT 'pen',
                brush_size REAL NOT NULL DEFAULT 0,
                brush_epsilon REAL NOT NULL DEFAULT 0.01,
                layer_w REAL NOT NULL DEFAULT 0,
                layer_h REAL NOT NULL DEFAULT 0,
                created_at INTEGER NOT NULL DEFAULT 0,
                updated_at INTEGER NOT NULL DEFAULT 0,
                deleted INTEGER NOT NULL DEFAULT 0
            )
        """

        private val ANNOTATION_COLUMNS = listOf(
            "scope" to "TEXT NOT NULL DEFAULT 'book'",
            "target_id" to "TEXT NOT NULL DEFAULT ''",
            "anchor" to "TEXT NOT NULL DEFAULT ''",
            "block_index" to "INTEGER NOT NULL DEFAULT -1",
            "block_offset" to "INTEGER NOT NULL DEFAULT 0",
            "start_offset" to "INTEGER NOT NULL DEFAULT 0",
            "end_offset" to "INTEGER NOT NULL DEFAULT 0",
            "kind" to "TEXT NOT NULL DEFAULT 'ink'",
            "payload" to "TEXT NOT NULL DEFAULT ''",
            "color_argb" to "INTEGER NOT NULL DEFAULT -14671839",
            "brush_kind" to "TEXT NOT NULL DEFAULT 'pen'",
            "brush_size" to "REAL NOT NULL DEFAULT 0",
            "brush_epsilon" to "REAL NOT NULL DEFAULT 0.01",
            "layer_w" to "REAL NOT NULL DEFAULT 0",
            "layer_h" to "REAL NOT NULL DEFAULT 0",
            "created_at" to "INTEGER NOT NULL DEFAULT 0",
            "updated_at" to "INTEGER NOT NULL DEFAULT 0",
            "deleted" to "INTEGER NOT NULL DEFAULT 0"
        )
    }
}
