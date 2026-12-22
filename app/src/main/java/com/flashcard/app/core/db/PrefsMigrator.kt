package com.flashcard.app.core.db

import android.content.Context
import com.flashcard.app.model.ReadingProgress
import org.json.JSONObject

/**
 * 首次启动把旧 SharedPreferences 数据迁移进 SQLite。
 * 旧文件保留不删除，迁移只执行一次（app_meta.prefs_migrated）。
 */
object PrefsMigrator {
    private const val KEY_MIGRATED = "prefs_migrated"
    private const val KEY_CAROUSEL_MODE = "ui.carousel_mode"
    private const val KEY_SHELF_OPEN_MODE = "ui.shelf_open_mode"
    private const val READER_PREFIX = "reader."
    private val readerKeys = listOf(
        "themeId", "dayThemeId", "fontSize", "lineSpacing", "fontFamilyId", "pageTurnId"
    )

    fun migrateIfNeeded(context: Context, db: AppDatabase) {
        val meta = MetaDao(db)
        if (meta.get(KEY_MIGRATED) == "1") return

        val app = context.applicationContext
        val readingPrefs = app.getSharedPreferences("reading_progress_v1", Context.MODE_PRIVATE)
        val readingDao = ReadingDao(db)
        for ((bookId, value) in readingPrefs.all) {
            val json = value as? String ?: continue
            parseProgress(json)?.let { readingDao.save(bookId, it) }
        }

        val flashPrefs = app.getSharedPreferences("flashcard_prefs", Context.MODE_PRIVATE)
        flashPrefs.getString("carousel_mode", null)?.let { meta.put(KEY_CAROUSEL_MODE, it) }
        flashPrefs.getString("shelf_open_mode", null)?.let { meta.put(KEY_SHELF_OPEN_MODE, it) }

        val readerPrefs = app.getSharedPreferences("reader_prefs_v1", Context.MODE_PRIVATE)
        val readerValues = LinkedHashMap<String, String>()
        for (key in readerKeys) {
            val value = readerPrefs.all[key] ?: continue
            readerValues["$READER_PREFIX$key"] = value.toString()
        }
        if (readerValues.isNotEmpty()) meta.putAll(readerValues)

        meta.put(KEY_MIGRATED, "1")
    }

    private fun parseProgress(json: String): ReadingProgress? = try {
        val obj = JSONObject(json)
        ReadingProgress(
            anchor = if (obj.isNull("anchor")) null else obj.optString("anchor"),
            blockIndex = obj.optInt("blockIndex", -1),
            percent = obj.optDouble("percent", 0.0).toFloat().coerceIn(0f, 1f),
            seconds = obj.optLong("seconds", 0L),
            updatedAt = obj.optLong("updatedAt", 0L)
        )
    } catch (e: Exception) {
        null
    }
}
