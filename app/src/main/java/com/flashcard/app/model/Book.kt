package com.flashcard.app.model

import android.content.Context
import org.json.JSONObject

@androidx.compose.runtime.Immutable
data class Book(
    val id: String,
    val title: String,
    val subtitle: String,
    val author: String,
    val asset: String,
    val pages: Int,
    val pageOffset: Int,
    val coverStart: String,
    val coverEnd: String,
    val coverText: String,
    val format: String
) {
    fun printedPage(mdPage: Int): Int =
        if (pageOffset > 0) (mdPage - pageOffset).coerceAtLeast(1) else mdPage

    fun mdPage(printed: Int): Int =
        if (pageOffset > 0) printed + pageOffset else printed
}

object BooksRepository {
    fun load(context: Context): List<Book> {
        // shelf.json 属于 App，仅决定书架排序偏好；实际有哪些书由内容包 manifest 决定。
        // 新增教材自动追加到书架，删除教材自动从书架消失。
        val shelfOrder = runCatching {
            val shelfText = context.assets.open("shelf.json").bufferedReader(Charsets.UTF_8).use { it.readText() }
            val shelfArray = JSONObject(shelfText).getJSONArray("books")
            buildList {
                for (i in 0 until shelfArray.length()) {
                    val id = shelfArray.optString(i).trim()
                    if (id.isNotEmpty()) add(id)
                }
            }
        }.getOrDefault(emptyList())
        val store = com.flashcard.app.core.content.ContentStore.get(context)
        store.ensureSeeded()
        val available = store.localManifest()?.books?.keys ?: emptySet()
        val orderedIds = mutableListOf<String>()
        for (id in shelfOrder) {
            if (id in available && id !in orderedIds) orderedIds.add(id)
        }
        for (id in available.filter { it !in shelfOrder }.sorted()) {
            orderedIds.add(id)
        }
        val books = mutableListOf<Book>()
        for (id in orderedIds) {
            val metaRaw = store.readTextOrNull("books/$id/meta.json") ?: continue
            val meta = JSONObject(metaRaw)
            val cover = store.readTextOrNull("books/$id/cover.json")
                ?.let { runCatching { JSONObject(it) }.getOrNull() }
            books.add(
                Book(
                    id = meta.optString("id", id),
                    title = meta.optString("title"),
                    subtitle = meta.optString("subtitle"),
                    author = meta.optString("author"),
                    asset = "books/$id/book.md",
                    pages = meta.optInt("pages"),
                    pageOffset = meta.optInt("pageOffset"),
                    coverStart = cover?.optString("start", "#B5523F") ?: "#B5523F",
                    coverEnd = cover?.optString("end", "#7C2D22") ?: "#7C2D22",
                    coverText = cover?.optString("text", "#FFF0D8") ?: "#FFF0D8",
                    format = meta.optString("format", "MD")
                )
            )
        }
        return books
    }

    private val parsedCache = java.util.concurrent.ConcurrentHashMap<String, ParsedBook>()

    fun readMarkdown(context: Context, book: Book): String =
        com.flashcard.app.core.content.ContentStore.get(context).readText(book.asset)

    fun peekParsed(bookId: String): ParsedBook? = parsedCache[bookId]

    fun readParsed(context: Context, book: Book): ParsedBook =
        parsedCache[book.id] ?: MdParser.parse(readMarkdown(context, book))
            .also { parsedCache.putIfAbsent(book.id, it) }
}

data class MdBlock(
    val anchor: String?,
    val page: Int,
    val text: String
)

data class ParsedBook(
    val blocks: List<MdBlock>,
    val pageCount: Int
)

sealed interface MdLine {
    data class Heading(val level: Int, val text: String) : MdLine
    data class Quote(val text: String) : MdLine
    data class Bullet(val text: String) : MdLine
    data class Ordered(val marker: String, val text: String) : MdLine
    data class Paragraph(val text: String) : MdLine
}

object MdParser {
    private val pageRegex = Regex("^<!--\\s*p\\.(\\d+)\\s*-->$")
    private val blockRegex = Regex("^<!--\\s*(b\\d+)\\s*-->$")
    private val headingRegex = Regex("^(#{1,6})\\s+(.*)$")
    private val bulletRegex = Regex("^[-*+]\\s+(.*)$")
    private val orderedRegex = Regex("^(\\d+)[.、)]\\s+(.*)$")

    fun parse(raw: String): ParsedBook {
        val blocks = mutableListOf<MdBlock>()
        var page = 1
        var maxPage = 1
        var anchor: String? = null
        val buffer = StringBuilder()

        fun flush() {
            val text = buffer.toString().trim()
            if (text.isNotEmpty()) {
                blocks += MdBlock(anchor = anchor, page = page, text = text)
            }
            anchor = null
            buffer.setLength(0)
        }

        for (line in raw.lines()) {
            val trimmed = line.trim()
            val pageMatch = pageRegex.matchEntire(trimmed)
            if (pageMatch != null) {
                flush()
                page = pageMatch.groupValues[1].toIntOrNull() ?: page
                if (page > maxPage) maxPage = page
                continue
            }
            val blockMatch = blockRegex.matchEntire(trimmed)
            if (blockMatch != null) {
                flush()
                anchor = blockMatch.groupValues[1]
                continue
            }
            if (anchor == null && buffer.isEmpty() && trimmed.isEmpty()) continue
            buffer.appendLine(line)
        }
        flush()
        return ParsedBook(blocks = blocks, pageCount = maxPage)
    }

    fun parseLines(text: String): List<MdLine> {
        val result = mutableListOf<MdLine>()
        for (rawLine in text.lines()) {
            val line = rawLine.trim()
            if (line.isEmpty() || line == "---" || line == "***") continue

            val headingMatch = headingRegex.matchEntire(line)
            if (headingMatch != null) {
                result += MdLine.Heading(
                    level = headingMatch.groupValues[1].length,
                    text = headingMatch.groupValues[2].trim()
                )
                continue
            }
            if (line.startsWith(">")) {
                result += MdLine.Quote(line.removePrefix(">").trimStart())
                continue
            }
            val bulletMatch = bulletRegex.matchEntire(line)
            if (bulletMatch != null) {
                result += MdLine.Bullet(bulletMatch.groupValues[1].trim())
                continue
            }
            val orderedMatch = orderedRegex.matchEntire(line)
            if (orderedMatch != null) {
                result += MdLine.Ordered(
                    marker = orderedMatch.groupValues[1] + ".",
                    text = orderedMatch.groupValues[2].trim()
                )
                continue
            }
            result += MdLine.Paragraph(line)
        }
        return result
    }
}
