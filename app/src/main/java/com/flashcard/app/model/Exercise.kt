package com.flashcard.app.model

import android.content.Context
import org.json.JSONArray

/** 教材课后习题：答案分点，并关联相关概念卡片 */
data class ExerciseItem(
    val bookId: String,
    val chapter: String,
    val question: String,
    val points: List<String>,
    val cardIds: List<String>,
    val category: String = ""
)

private fun normalizeExerciseChapter(bookId: String, category: String, chapter: String): String {
    if (bookId != "marx_political_economy" || category != "chaoxing") return chapter
    return when (chapter) {
        "第六章 资本循环与周转", "社会总资本的再生产" -> "第六章 资本主义流通"
        else -> chapter
    }
}

object ExerciseRepository {
    private var cached: List<ExerciseItem>? = null

    private var cachedRevision: Int = -1

    fun load(context: Context): List<ExerciseItem> {
        val store = com.flashcard.app.core.content.ContentStore.get(context)
        store.ensureSeeded()
        if (cached != null && cachedRevision == store.revision.value) return cached!!
        val books = BooksRepository.load(context)
        val parsed = buildList {
            for (book in books) {
                val raw = store.readTextOrNull("books/${book.id}/exercises.json") ?: continue
                val array = runCatching { JSONArray(raw) }.getOrNull() ?: continue
                for (i in 0 until array.length()) {
                    val obj = array.optJSONObject(i) ?: continue
                    val bookId = obj.optString("bookId").trim()
                    val question = obj.optString("question").trim()
                    val pointsArray = obj.optJSONArray("points")
                    val points = buildList {
                        if (pointsArray != null) {
                            for (j in 0 until pointsArray.length()) {
                                val p = pointsArray.optString(j).trim()
                                if (p.isNotEmpty()) add(p)
                            }
                        }
                    }
                    val cardIdsArray = obj.optJSONArray("cardIds")
                    val cardIds = buildList {
                        if (cardIdsArray != null) {
                            for (j in 0 until cardIdsArray.length()) {
                                val id = cardIdsArray.optString(j).trim()
                                if (id.isNotEmpty()) add(id)
                            }
                        }
                    }
                    if (bookId.isEmpty() || question.isEmpty() || points.isEmpty()) continue
                    add(
                        ExerciseItem(
                            bookId = bookId,
                            chapter = normalizeExerciseChapter(
                                bookId = bookId,
                                category = obj.optString("category").trim(),
                                chapter = obj.optString("chapter").trim()
                            ),
                            question = question,
                            points = points,
                            cardIds = cardIds,
                            category = obj.optString("category").trim()
                        )
                    )
                }
            }
        }
        cached = parsed
        cachedRevision = store.revision.value
        return parsed
    }
}
