package com.flashcard.app.model

import android.content.Context
import org.json.JSONObject

data class ReadingProgress(
    val anchor: String?,
    val blockIndex: Int,
    val percent: Float,
    val seconds: Long,
    val updatedAt: Long
)

object ReadingStore {
    private const val PREFS = "reading_progress_v1"

    fun loadAll(context: Context): Map<String, ReadingProgress> {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        return prefs.all.mapNotNull { (bookId, value) ->
            val json = value as? String ?: return@mapNotNull null
            parse(json)?.let { bookId to it }
        }.toMap()
    }

    fun load(context: Context, bookId: String): ReadingProgress? {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        return prefs.getString(bookId, null)?.let(::parse)
    }

    fun save(context: Context, bookId: String, progress: ReadingProgress) {
        val json = JSONObject().apply {
            put("anchor", progress.anchor ?: JSONObject.NULL)
            put("blockIndex", progress.blockIndex)
            put("percent", progress.percent.toDouble())
            put("seconds", progress.seconds)
            put("updatedAt", progress.updatedAt)
        }.toString()
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putString(bookId, json)
            .apply()
    }

    private fun parse(json: String): ReadingProgress? = try {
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

    fun formatDuration(seconds: Long): String {
        val totalMinutes = (seconds / 60L).coerceAtLeast(0L)
        val hours = totalMinutes / 60L
        val minutes = totalMinutes % 60L
        return "${hours}时${minutes}分"
    }
}

data class ReaderPrefs(
    val themeId: String = "parchment",
    val dayThemeId: String = "parchment",
    val fontSize: Float = 18f,
    val lineSpacing: Float = 1.75f,
    val fontFamilyId: String = "serif",
    val pageTurnId: String = "simulation"
)

object ReaderPrefsStore {
    private const val PREFS = "reader_prefs_v1"

    fun load(context: Context): ReaderPrefs {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        return ReaderPrefs(
            themeId = prefs.getString("themeId", "parchment") ?: "parchment",
            dayThemeId = prefs.getString("dayThemeId", "parchment") ?: "parchment",
            fontSize = prefs.getFloat("fontSize", 18f).coerceIn(14f, 24f),
            lineSpacing = prefs.getFloat("lineSpacing", 1.75f).coerceIn(1.4f, 2.05f),
            fontFamilyId = prefs.getString("fontFamilyId", "serif") ?: "serif",
            pageTurnId = prefs.getString("pageTurnId", "simulation") ?: "simulation"
        )
    }

    fun save(context: Context, prefs: ReaderPrefs) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putString("themeId", prefs.themeId)
            .putString("dayThemeId", prefs.dayThemeId)
            .putFloat("fontSize", prefs.fontSize)
            .putFloat("lineSpacing", prefs.lineSpacing)
            .putString("fontFamilyId", prefs.fontFamilyId)
            .putString("pageTurnId", prefs.pageTurnId)
            .apply()
    }
}
