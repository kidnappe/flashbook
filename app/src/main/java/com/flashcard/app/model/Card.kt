package com.flashcard.app.model

import android.content.Context
import com.flashcard.app.core.db.AppDatabase
import com.flashcard.app.core.db.FlashcardDao
import org.json.JSONObject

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
    val linksJson: String = "[]"
)

object CardsRepository {
    /** 从 assets/cards.json 解析卡片，同步进 SQLite 后返回数据库中的卡片 */
    fun load(context: Context): List<Card> {
        val text = context.assets
            .open("cards.json")
            .bufferedReader(Charsets.UTF_8)
            .use { it.readText() }
        val root = JSONObject(text)
        val deckId = root.optString("deck")
        val bookId = root.optString("bookId", "methodology")
        val array = root.getJSONArray("cards")
        val parsed = List(array.length()) { index ->
            val obj = array.getJSONObject(index)
            Card(
                id = obj.optString("id"),
                title = obj.optString("title"),
                content = obj.optString("content"),
                prompt = obj.optString("prompt"),
                analysis = obj.optString("analysis").ifEmpty { obj.optString("content") },
                kind = obj.optString("kind", "概念"),
                chapter = obj.optString("chapter"),
                page = obj.optString("page"),
                source = obj.optString("source"),
                bookId = obj.optString("bookId", bookId),
                deckId = deckId,
                linksJson = obj.optJSONArray("links")?.toString() ?: "[]"
            )
        }
        val dao = FlashcardDao(AppDatabase.get(context))
        dao.syncCards(parsed, System.currentTimeMillis())
        return dao.loadCards()
    }
}
