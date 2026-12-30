package com.flashcard.app.model

import android.content.Context
import org.json.JSONObject

@androidx.compose.runtime.Immutable
data class TextSpan(
    val anchor: String,
    val start: Int,
    val end: Int
)

@androidx.compose.runtime.Immutable
data class Concept(
    val id: String,
    val name: String,
    val kind: String,
    val aliases: List<String>,
    val chapter: String,
    val section: String,
    val summary: String,
    val page: String,
    val anchors: List<String> = emptyList(),
    val bookId: String = "",
    val examScope: Boolean = false
)

@androidx.compose.runtime.Immutable
data class RelationEdge(
    val from: String,
    val to: String,
    val type: String,
    val evidence: String = "",
    val tier: String = "",
    val description: String = "",
    val spans: List<TextSpan> = emptyList()
)

sealed interface KnowledgeNode {
    data class CardNode(val cardId: String) : KnowledgeNode
    data class ConceptNode(val conceptId: String) : KnowledgeNode
}

@androidx.compose.runtime.Immutable
class KnowledgeGraph(
    val concepts: Map<String, Concept>,
    val edges: List<RelationEdge>,
    val conceptIdsByCard: Map<String, List<String>>,
    val cardIdsByConcept: Map<String, List<String>>
) {
    private val outgoing: Map<String, List<RelationEdge>> = edges.groupBy { it.from }
    private val incoming: Map<String, List<RelationEdge>> = edges.groupBy { it.to }

    fun concept(id: String): Concept? = concepts[id]

    fun primaryCardForConcept(conceptId: String): String? = cardIdsByConcept[conceptId]?.firstOrNull()

    fun nodeForConcept(conceptId: String): KnowledgeNode {
        val cardId = primaryCardForConcept(conceptId)
        return if (cardId != null) KnowledgeNode.CardNode(cardId) else KnowledgeNode.ConceptNode(conceptId)
    }

    fun conceptIdsForCard(cardId: String): List<String> = conceptIdsByCard[cardId].orEmpty()

    fun primaryConceptForCard(cardId: String): String? = conceptIdsForCard(cardId).firstOrNull()

    fun childConceptsForCard(cardId: String): List<Concept> {
        val result = LinkedHashMap<String, Concept>()
        for (conceptId in conceptIdsForCard(cardId)) {
            for (edge in outgoing[conceptId].orEmpty()) {
                if (edge.type == "contains" || edge.type == "step") {
                    concepts[edge.to]?.let { result.putIfAbsent(it.id, it) }
                }
            }
        }
        return result.values.toList()
    }

    private val childItemsCache =
        java.util.concurrent.ConcurrentHashMap<String, List<Pair<RelationEdge, Concept>>>()

    fun childItems(conceptId: String): List<Pair<RelationEdge, Concept>> =
        childItemsCache.getOrPut(conceptId) {
            outgoing[conceptId].orEmpty()
                .filter { it.type == "contains" || it.type == "step" }
                .mapNotNull { edge -> concepts[edge.to]?.let { edge to it } }
                .distinctBy { it.second.id }
        }

    fun parentItems(conceptId: String): List<Pair<RelationEdge, Concept>> =
        incoming[conceptId].orEmpty()
            .filter { it.type == "contains" || it.type == "step" }
            .mapNotNull { edge -> concepts[edge.from]?.let { edge to it } }
            .distinctBy { it.second.id }

    fun relatedItems(conceptId: String): List<Pair<RelationEdge, Concept>> {
        val result = LinkedHashMap<String, Pair<RelationEdge, Concept>>()
        for (edge in outgoing[conceptId].orEmpty()) {
            if (edge.type == "contains" || edge.type == "step") continue
            concepts[edge.to]?.let { result.putIfAbsent(it.id, edge to it) }
        }
        for (edge in incoming[conceptId].orEmpty()) {
            if (edge.type == "contains" || edge.type == "step") continue
            concepts[edge.from]?.let { result.putIfAbsent(it.id, edge to it) }
        }
        return result.values.toList()
    }

    fun relationLabel(type: String): String = when (type) {
        "contains" -> "包含"
        "step" -> "步骤"
        "based_on" -> "依据"
        "contrast" -> "对照"
        "causal" -> "因果"
        "progressive" -> "递进/转折"
        else -> "相关"
    }
}

object KnowledgeRepository {
    fun load(context: Context): KnowledgeGraph {
        val store = com.flashcard.app.core.content.ContentStore.get(context)
        val concepts = LinkedHashMap<String, Concept>()
        val edges = mutableListOf<RelationEdge>()
        val conceptIdsByCard = LinkedHashMap<String, List<String>>()
        val cardIdsByConcept = LinkedHashMap<String, MutableList<String>>()

        for (book in BooksRepository.load(context)) {
            val base = "books/${book.id}"

            val conceptsRaw = store.readTextOrNull("$base/concepts.json")
            val conceptsArray = conceptsRaw?.let { runCatching { JSONObject(it).optJSONArray("concepts") }.getOrNull() }
            if (conceptsArray != null) {
                for (i in 0 until conceptsArray.length()) {
                    val obj = conceptsArray.optJSONObject(i) ?: continue
                    val id = obj.optString("id")
                    if (id.isEmpty()) continue
                    val aliasesArray = obj.optJSONArray("aliases")
                    val aliases = if (aliasesArray != null) {
                        List(aliasesArray.length()) { idx -> aliasesArray.optString(idx) }
                            .filter { it.isNotBlank() }
                    } else {
                        emptyList()
                    }
                    val anchorsArray = obj.optJSONArray("anchors")
                    val anchors = if (anchorsArray != null) {
                        List(anchorsArray.length()) { idx -> anchorsArray.optString(idx) }
                            .filter { it.isNotBlank() }
                    } else {
                        emptyList()
                    }
                    concepts[id] = Concept(
                        id = id,
                        name = obj.optString("name"),
                        kind = obj.optString("kind", "概念"),
                        aliases = aliases,
                        chapter = obj.optString("chapter"),
                        section = obj.optString("section"),
                        summary = obj.optString("summary"),
                        page = obj.optString("page"),
                        anchors = anchors,
                        bookId = obj.optString("bookId"),
                        examScope = obj.optBoolean("examScope", false)
                    )
                }
            }

            val relationsRaw = store.readTextOrNull("$base/relations.json")
            val edgesArray = relationsRaw?.let { runCatching { JSONObject(it).optJSONArray("edges") }.getOrNull() }
            if (edgesArray != null) {
                for (i in 0 until edgesArray.length()) {
                    val obj = edgesArray.optJSONObject(i) ?: continue
                    val spansArray = obj.optJSONArray("spans")
                    val spans = if (spansArray != null) {
                        List(spansArray.length()) { idx ->
                            val s = spansArray.optJSONObject(idx) ?: JSONObject()
                            TextSpan(
                                anchor = s.optString("anchor"),
                                start = s.optInt("start"),
                                end = s.optInt("end")
                            )
                        }.filter { it.anchor.isNotEmpty() && it.end > it.start }
                    } else {
                        emptyList()
                    }
                    val edge = RelationEdge(
                        from = obj.optString("from"),
                        to = obj.optString("to"),
                        type = obj.optString("type"),
                        evidence = obj.optString("evidence"),
                        tier = obj.optString("tier"),
                        description = obj.optString("description"),
                        spans = spans
                    )
                    if (edge.from.isNotEmpty() && edge.to.isNotEmpty()) edges.add(edge)
                }
            }

            val cardsRaw = store.readTextOrNull("$base/cards.json")
            val cardsArray = cardsRaw?.let { runCatching { JSONObject(it).optJSONArray("cards") }.getOrNull() }
            if (cardsArray != null) {
                for (i in 0 until cardsArray.length()) {
                    val obj = cardsArray.optJSONObject(i) ?: continue
                    val cardId = obj.optString("id")
                    val idsArray = obj.optJSONArray("conceptIds") ?: continue
                    val ids = List(idsArray.length()) { idx -> idsArray.optString(idx) }
                        .filter { it.isNotBlank() }
                    if (cardId.isEmpty() || ids.isEmpty()) continue
                    conceptIdsByCard[cardId] = ids
                    for (conceptId in ids) {
                        cardIdsByConcept.getOrPut(conceptId) { mutableListOf() }.add(cardId)
                    }
                }
            }
        }

        return KnowledgeGraph(
            concepts = concepts,
            edges = edges,
            conceptIdsByCard = conceptIdsByCard,
            cardIdsByConcept = cardIdsByConcept
        )
    }
}
