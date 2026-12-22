package com.flashcard.app.model

import android.content.Context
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
    val source: String
)

object CardsRepository {
    fun load(context: Context): List<Card> {
        val text = context.assets
            .open("cards.json")
            .bufferedReader(Charsets.UTF_8)
            .use { it.readText() }
        val array = JSONObject(text).getJSONArray("cards")
        return List(array.length()) { index ->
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
                source = obj.optString("source")
            )
        }
    }
}
