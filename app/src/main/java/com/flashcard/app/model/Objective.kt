package com.flashcard.app.model

import android.content.Context
import org.json.JSONArray

data class ObjectiveOption(
    val label: String,
    val text: String
)

data class ObjectiveQuestion(
    val id: String,
    val no: Int,
    val chapter: String,
    val type: String,
    val typeLabel: String,
    val stem: String,
    val options: List<ObjectiveOption>,
    val answer: String,
    val explanation: String,
    val cardIds: List<String> = emptyList(),
    val bookId: String = ""
)

/** 学习通作业名与教材章节对齐；社会总资本的再生产属于第六章第三节。 */
internal fun normalizeObjectiveChapter(chapter: String): String = when (chapter) {
    "第六章 资本循环与周转", "社会总资本的再生产" -> "第六章 资本主义流通"
    else -> chapter
}

object ObjectiveRepository {
    private var cached: List<ObjectiveQuestion>? = null
    private var cachedRevision: Int = -1

    fun load(context: Context): List<ObjectiveQuestion> {
        val store = com.flashcard.app.core.content.ContentStore.get(context)
        store.ensureSeeded()
        if (cached != null && cachedRevision == store.revision.value) return cached!!
        val books = BooksRepository.load(context)
        val list = buildList {
            for (book in books) {
                val raw = store.readTextOrNull("books/${book.id}/objective/questions.json") ?: continue
                val cardLinks = runCatching {
                    val mapRaw = store.readTextOrNull("books/${book.id}/objective/cards.json") ?: return@runCatching emptyMap()
                    val obj = org.json.JSONObject(mapRaw)
                    buildMap {
                        val keys = obj.keys()
                        while (keys.hasNext()) {
                            val key = keys.next()
                            val arr = obj.optJSONArray(key) ?: continue
                            put(key, buildList {
                                for (k in 0 until arr.length()) {
                                    val id = arr.optString(k).trim()
                                    if (id.isNotEmpty()) add(id)
                                }
                            })
                        }
                    }
                }.getOrDefault(emptyMap())
                val array = runCatching { JSONArray(raw) }.getOrNull() ?: continue
                for (i in 0 until array.length()) {
                    val obj = array.optJSONObject(i) ?: continue
                    val id = obj.optString("id").trim()
                    val stem = obj.optString("stem").trim()
                    val optionsArray = obj.optJSONArray("options")
                    val options = buildList {
                        if (optionsArray != null) {
                            for (j in 0 until optionsArray.length()) {
                                val o = optionsArray.optJSONObject(j) ?: continue
                                val label = o.optString("L").trim()
                                val text = o.optString("text").trim()
                                if (label.isNotEmpty() && text.isNotEmpty()) add(ObjectiveOption(label, text))
                            }
                        }
                    }
                    val answer = obj.optString("ans").trim()
                    if (id.isEmpty() || stem.isEmpty() || options.isEmpty() || answer.isEmpty()) continue
                    add(
                        ObjectiveQuestion(
                            id = id,
                            no = obj.optInt("no", i + 1),
                            chapter = normalizeObjectiveChapter(obj.optString("ch").trim()),
                            type = obj.optString("type").trim(),
                            typeLabel = obj.optString("typeLabel").trim(),
                            stem = stem,
                            options = options,
                            answer = answer,
                            explanation = obj.optString("exp").trim(),
                            cardIds = cardLinks[id].orEmpty(),
                            bookId = book.id
                        )
                    )
                }
            }
        }
        cached = list
        cachedRevision = store.revision.value
        return list
    }
}
