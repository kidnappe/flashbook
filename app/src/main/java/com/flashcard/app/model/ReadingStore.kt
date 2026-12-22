package com.flashcard.app.model

import android.content.Context
import com.flashcard.app.core.db.AppDatabase
import com.flashcard.app.core.db.MetaDao
import com.flashcard.app.core.db.ReadingDao

data class ReadingProgress(
    val anchor: String?,
    val blockIndex: Int,
    val percent: Float,
    val seconds: Long,
    val updatedAt: Long
)

object ReadingStore {
    fun loadAll(context: Context): Map<String, ReadingProgress> =
        ReadingDao(AppDatabase.get(context)).loadAll()

    fun load(context: Context, bookId: String): ReadingProgress? =
        ReadingDao(AppDatabase.get(context)).load(bookId)

    fun save(context: Context, bookId: String, progress: ReadingProgress) {
        ReadingDao(AppDatabase.get(context)).save(bookId, progress)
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
    private const val PREFIX = "reader."

    fun load(context: Context): ReaderPrefs {
        val meta = MetaDao(AppDatabase.get(context))
        return ReaderPrefs(
            themeId = meta.get("${PREFIX}themeId") ?: "parchment",
            dayThemeId = meta.get("${PREFIX}dayThemeId") ?: "parchment",
            fontSize = meta.get("${PREFIX}fontSize")?.toFloatOrNull()?.coerceIn(14f, 24f) ?: 18f,
            lineSpacing = meta.get("${PREFIX}lineSpacing")?.toFloatOrNull()?.coerceIn(1.4f, 2.05f) ?: 1.75f,
            fontFamilyId = meta.get("${PREFIX}fontFamilyId") ?: "serif",
            pageTurnId = meta.get("${PREFIX}pageTurnId") ?: "simulation"
        )
    }

    fun save(context: Context, prefs: ReaderPrefs) {
        MetaDao(AppDatabase.get(context)).putAll(
            mapOf(
                "${PREFIX}themeId" to prefs.themeId,
                "${PREFIX}dayThemeId" to prefs.dayThemeId,
                "${PREFIX}fontSize" to prefs.fontSize.toString(),
                "${PREFIX}lineSpacing" to prefs.lineSpacing.toString(),
                "${PREFIX}fontFamilyId" to prefs.fontFamilyId,
                "${PREFIX}pageTurnId" to prefs.pageTurnId
            )
        )
    }
}
