package com.flashcard.app.model

import android.content.Context
import com.flashcard.app.core.content.ContentStore
import com.flashcard.app.core.db.AppDatabase
import com.flashcard.app.core.db.FlashcardDao
import org.json.JSONArray
import org.json.JSONObject

data class CardLink(
    val to: String,
    val label: String
)

fun parseCardLinks(json: String): List<CardLink> {
    return try {
        val array = JSONArray(json)
        List(array.length()) { index ->
            val obj = array.optJSONObject(index) ?: JSONObject()
            CardLink(
                to = obj.optString("to"),
                label = obj.optString("label").ifEmpty { obj.optString("to") }
            )
        }.filter { it.to.isNotEmpty() }
    } catch (_: Exception) {
        emptyList()
    }
}

data class ClozeSpan(
    val start: Int,
    val end: Int,
    val answer: String,
    val hint: String = "",
    val type: String = ""
)

@androidx.compose.runtime.Immutable
data class ClozeBlock(
    val id: String,
    val label: String,
    val text: String,
    val clozes: List<ClozeSpan>
)

private val clozeBlockCache = HashMap<String, List<ClozeBlock>>()

/** 卡片进出轮转窗口时复用已解析的挖空数据，避免反复解析 JSON */
fun cachedClozeBlocks(json: String): List<ClozeBlock> {
    if (json.isEmpty() || json == "[]") return emptyList()
    return clozeBlockCache.getOrPut(json) { parseClozeBlocks(json) }
}

fun parseClozeBlocks(json: String): List<ClozeBlock> {
    return try {
        val array = JSONArray(json)
        List(array.length()) { index ->
            val obj = array.optJSONObject(index) ?: return@List null
            val text = obj.optString("text")
            val clozesArray = obj.optJSONArray("clozes")
            val clozes = if (clozesArray != null) {
                List(clozesArray.length()) { i ->
                    val c = clozesArray.optJSONObject(i) ?: return@List null
                    val start = c.optInt("start", -1)
                    val end = c.optInt("end", -1)
                    if (start < 0 || end > text.length || start >= end) return@List null
                    ClozeSpan(
                        start = start,
                        end = end,
                        answer = c.optString("answer", text.substring(start, end)),
                        hint = c.optString("hint"),
                        type = c.optString("type")
                    )
                }.filterNotNull().sortedBy { it.start }
            } else {
                emptyList()
            }
            ClozeBlock(
                id = obj.optString("id"),
                label = obj.optString("label"),
                text = text,
                clozes = clozes
            )
        }.filterNotNull().filter { it.text.isNotEmpty() }
    } catch (_: Exception) {
        emptyList()
    }
}

@androidx.compose.runtime.Immutable
data class Card(
    val id: String,
    val title: String,
    val content: String,
    val prompt: String,
    val analysis: String,
    val kind: String,
    val chapter: String,
    val page: String,
    val source: String,
    val bookId: String = "",
    val deckId: String = "",
    val linksJson: String = "[]",
    val clozeJson: String = "[]",
    val importance: String = "",
    val tagsJson: String = "[]"
) {
    fun clozeBlocks(): List<ClozeBlock> = parseClozeBlocks(clozeJson)
    fun tags(): List<String> = parseCardTags(tagsJson)
}

fun parseCardTags(json: String): List<String> {
    return try {
        val array = JSONArray(json)
        List(array.length()) { index -> array.optString(index, "").trim() }
            .filter { it.isNotEmpty() }
    } catch (_: Exception) {
        emptyList()
    }
}

object CardsRepository {
    /** 通过内容层（本地内容或 APK 内置资产）写入卡片表，返回数据库中的卡片 */
    fun load(context: Context): List<Card> {
        ContentStore.get(context).ensureSeeded()
        return FlashcardDao(AppDatabase.get(context)).loadCards()
    }
}
