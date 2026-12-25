package com.flashcard.app.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import com.flashcard.app.model.Book
import com.flashcard.app.model.MdLine
import com.flashcard.app.model.MdParser
import com.flashcard.app.model.ParsedBook
import kotlin.math.max

data class PageSegment(
    val blockIndex: Int,
    val anchor: String?,
    val printedPage: Int,
    val text: String,
    val kind: SegmentKind,
    val marker: String? = null,
    val isContinuation: Boolean = false,
    val blockOffset: Int = 0
)

data class BookPage(
    val segments: List<PageSegment>,
    val firstBlockIndex: Int,
    val firstAnchor: String?,
    val printedPage: Int
)

data class TocEntry(
    val title: String,
    val level: Int,
    val blockIndex: Int,
    val anchor: String?
)

data class PaginatedBook(
    val pages: List<BookPage>,
    val toc: List<TocEntry>,
    val anchorToPage: Map<String, Int>,
    val blockIndexToPage: Map<Int, Int>,
    val chapterPages: List<Int>
)

data class RawLine(
    val blockIndex: Int,
    val anchor: String?,
    val printedPage: Int,
    val text: String,
    val kind: SegmentKind,
    val marker: String?,
    val blockOffset: Int
)

data class PreparedBook(
    val lines: List<RawLine>,
    val toc: List<TocEntry>,
    val lastLineByBlock: Map<Int, Int>
)

fun prepareBook(parsed: ParsedBook, book: Book): PreparedBook {
    val raw = ArrayList<RawLine>()
    val toc = ArrayList<TocEntry>()
    val lastLineByBlock = HashMap<Int, Int>()

    parsed.blocks.forEachIndexed { blockIndex, block ->
        val lines = MdParser.parseLines(block.text)
        var lineBase = 0
        for (line in lines) {
            val kind: SegmentKind
            val marker: String?
            val text: String
            when (line) {
                is MdLine.Heading -> {
                    kind = when (line.level) {
                        1 -> SegmentKind.HEADING1
                        2 -> SegmentKind.HEADING2
                        3 -> SegmentKind.HEADING3
                        else -> SegmentKind.HEADING4
                    }
                    marker = null
                    text = line.text
                    toc += TocEntry(
                        title = stripInlineMarkdown(line.text).trim(),
                        level = line.level.coerceIn(1, 4),
                        blockIndex = blockIndex,
                        anchor = block.anchor
                    )
                }

                is MdLine.Quote -> {
                    kind = SegmentKind.QUOTE
                    marker = null
                    text = line.text
                }

                is MdLine.Bullet -> {
                    kind = SegmentKind.BULLET
                    marker = "•"
                    text = line.text
                }

                is MdLine.Ordered -> {
                    kind = SegmentKind.ORDERED
                    marker = line.marker
                    text = line.text
                }

                is MdLine.Paragraph -> {
                    kind = SegmentKind.PARAGRAPH
                    marker = null
                    text = line.text
                }
            }
            val clean = stripInlineMarkdown(text).trim()
            if (clean.isEmpty()) continue
            raw += RawLine(
                blockIndex = blockIndex,
                anchor = block.anchor,
                printedPage = book.printedPage(block.page),
                text = clean,
                kind = kind,
                marker = marker,
                blockOffset = lineBase
            )
            lastLineByBlock[blockIndex] = raw.size - 1
            lineBase += clean.length + 1
        }
    }
    return PreparedBook(raw, toc, lastLineByBlock)
}

/**
 * 增量分页器：可以按行分批排版，先排到目标块所在页立即展示，再继续后台补齐整本书。
 */
class BookPaginator(
    private val prepared: PreparedBook,
    private val book: Book,
    private val typography: ReaderTypography,
    private val textMeasurer: TextMeasurer,
    widthPx: Int,
    heightPx: Int,
    private val density: Density
) {
    private val safeWidth = max(80, widthPx)
    private val safeHeight = max(120, heightPx)
    private val pages = ArrayList<BookPage>()
    private var segments = ArrayList<PageSegment>()
    private var usedHeight = 0
    private var rawIndex = 0
    private var finished = false
    private val anchorToPage = HashMap<String, Int>()
    private val blockToPage = HashMap<Int, Int>()

    val isFinished: Boolean get() = finished

    private fun flushPage() {
        if (segments.isNotEmpty()) {
            val pageIndex = pages.size
            pages += BookPage(
                segments = segments,
                firstBlockIndex = segments.first().blockIndex,
                firstAnchor = segments.firstNotNullOfOrNull { it.anchor },
                printedPage = segments.first().printedPage
            )
            for (segment in segments) {
                blockToPage.putIfAbsent(segment.blockIndex, pageIndex)
                if (!segment.anchor.isNullOrEmpty()) {
                    anchorToPage.putIfAbsent(segment.anchor, pageIndex)
                }
            }
            segments = ArrayList()
            usedHeight = 0
        }
    }

    /** 处理最多 maxLines 行；返回是否已经完成整本书。 */
    fun step(maxLines: Int): Boolean {
        if (finished) return true
        var processed = 0
        while (rawIndex < prepared.lines.size && processed < maxLines) {
            val line = prepared.lines[rawIndex]
            rawIndex++
            processed++
            var remaining = line.text
            var consumed = 0
            var continuation = false
            var guard = 0
            while (remaining.isNotBlank() && guard++ < 300) {
                val gapPx = with(density) { segmentTopGap(line.kind, continuation).roundToPx() }
                val indentPx = with(density) { segmentIndent(line.kind).roundToPx() }
                val style = readerSegmentStyle(line.kind, typography, Color.Black)
                val availableWidth = max(60, safeWidth - indentPx)
                val layout = textMeasurer.measure(
                    text = AnnotatedString(remaining),
                    style = style,
                    constraints = Constraints(maxWidth = availableWidth)
                )
                val textHeight = layout.size.height

                if (usedHeight + gapPx + textHeight <= safeHeight) {
                    segments += PageSegment(
                        blockIndex = line.blockIndex,
                        anchor = line.anchor,
                        printedPage = line.printedPage,
                        text = remaining,
                        kind = line.kind,
                        marker = line.marker,
                        isContinuation = continuation,
                        blockOffset = line.blockOffset + consumed
                    )
                    usedHeight += gapPx + textHeight
                    remaining = ""
                    continue
                }

                val availableForText = safeHeight - usedHeight - gapPx
                var fitLine = -1
                if (availableForText > 0) {
                    for (i in 0 until layout.lineCount) {
                        if (layout.getLineBottom(i) <= availableForText) fitLine = i else break
                    }
                }

                if (usedHeight == 0 && (layout.lineCount <= 1 || fitLine < 0)) {
                    segments += PageSegment(
                        blockIndex = line.blockIndex,
                        anchor = line.anchor,
                        printedPage = line.printedPage,
                        text = remaining,
                        kind = line.kind,
                        marker = line.marker,
                        isContinuation = continuation,
                        blockOffset = line.blockOffset + consumed
                    )
                    remaining = ""
                    flushPage()
                    continue
                }

                if (fitLine < 0 || line.kind.isHeading() || layout.lineCount <= 1) {
                    if (segments.isNotEmpty()) {
                        flushPage()
                        continue
                    }
                    segments += PageSegment(
                        blockIndex = line.blockIndex,
                        anchor = line.anchor,
                        printedPage = line.printedPage,
                        text = remaining,
                        kind = line.kind,
                        marker = line.marker,
                        isContinuation = continuation,
                        blockOffset = line.blockOffset + consumed
                    )
                    remaining = ""
                    flushPage()
                    continue
                }

                val rawEnd = layout.getLineEnd(fitLine)
                val splitEnd = rawEnd.coerceIn(1, remaining.length)
                val part = remaining.substring(0, splitEnd).trimEnd()
                if (part.isEmpty()) {
                    if (segments.isNotEmpty()) {
                        flushPage()
                        continue
                    }
                    segments += PageSegment(
                        blockIndex = line.blockIndex,
                        anchor = line.anchor,
                        printedPage = line.printedPage,
                        text = remaining,
                        kind = line.kind,
                        marker = line.marker,
                        isContinuation = continuation,
                        blockOffset = line.blockOffset + consumed
                    )
                    remaining = ""
                    flushPage()
                    continue
                }

                segments += PageSegment(
                    blockIndex = line.blockIndex,
                    anchor = line.anchor,
                    printedPage = line.printedPage,
                    text = part,
                    kind = line.kind,
                    marker = line.marker,
                    isContinuation = continuation,
                    blockOffset = line.blockOffset + consumed
                )
                usedHeight = safeHeight
                flushPage()
                val rest = remaining.substring(splitEnd)
                val leading = rest.length - rest.trimStart().length
                consumed += splitEnd + leading
                remaining = rest.trimStart()
                continuation = true
            }
        }
        if (rawIndex >= prepared.lines.size) {
            finish()
        }
        return finished
    }

    fun runAll() {
        while (!finished) step(200)
    }

    fun finish() {
        if (finished) return
        flushPage()
        if (pages.isEmpty()) {
            pages += BookPage(
                segments = emptyList(),
                firstBlockIndex = 0,
                firstAnchor = null,
                printedPage = book.printedPage(1)
            )
        }
        finished = true
    }

    fun flushCurrentPage() {
        flushPage()
    }

    fun hasFlushedBlock(blockIndex: Int): Boolean = blockToPage.containsKey(blockIndex)

    fun passedBlock(blockIndex: Int): Boolean {
        val last = prepared.lastLineByBlock[blockIndex] ?: return rawIndex > 0
        return rawIndex > last
    }

    fun snapshot(): PaginatedBook {
        val toc = prepared.toc
        val chapterLevel = if (toc.any { it.level <= 2 }) 2 else 3
        val chapterPages = toc
            .filter { it.level <= chapterLevel }
            .mapNotNull { blockToPage[it.blockIndex] }
            .distinct()
            .sorted()
        return PaginatedBook(
            pages = ArrayList(pages),
            toc = toc,
            anchorToPage = HashMap(anchorToPage),
            blockIndexToPage = HashMap(blockToPage),
            chapterPages = chapterPages
        )
    }
}

fun paginateBook(
    parsed: ParsedBook,
    book: Book,
    typography: ReaderTypography,
    textMeasurer: TextMeasurer,
    widthPx: Int,
    heightPx: Int,
    density: Density
): PaginatedBook {
    val paginator = BookPaginator(
        prepared = prepareBook(parsed, book),
        book = book,
        typography = typography,
        textMeasurer = textMeasurer,
        widthPx = widthPx,
        heightPx = heightPx,
        density = density
    )
    paginator.runAll()
    return paginator.snapshot()
}

/** 已排版书籍的内存缓存：同一本书/字号/屏幕尺寸再次打开时直接命中。 */
object ReaderPaginationCache {
    private const val MAX_ENTRIES = 6
    private val cache = object : LinkedHashMap<String, PaginatedBook>(8, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, PaginatedBook>?): Boolean =
            size > MAX_ENTRIES
    }

    @Synchronized
    fun get(key: String): PaginatedBook? = cache[key]

    @Synchronized
    fun put(key: String, value: PaginatedBook) {
        cache[key] = value
    }
}

object ReaderScrollCache {
    private val cache = HashMap<String, ScrollBook>()

    @Synchronized
    fun get(bookId: String, build: () -> ScrollBook): ScrollBook =
        cache.getOrPut(bookId, build)
}

data class ScrollBlock(
    val blockIndex: Int,
    val anchor: String?,
    val printedPage: Int,
    val segments: List<PageSegment>
)

data class ScrollBook(
    val blocks: List<ScrollBlock>,
    val toc: List<TocEntry>,
    val anchorToIndex: Map<String, Int>,
    val blockIndexToItem: Map<Int, Int>,
    val chapterItemIndices: List<Int>
)

fun buildScrollBook(parsed: ParsedBook, book: Book): ScrollBook {
    val blocks = ArrayList<ScrollBlock>()
    val toc = ArrayList<TocEntry>()
    val blockToItem = HashMap<Int, Int>()
    val anchorToIndex = HashMap<String, Int>()

    parsed.blocks.forEachIndexed { blockIndex, block ->
        val lines = MdParser.parseLines(block.text)
        val segments = ArrayList<PageSegment>()
        var lineBase = 0
        for (line in lines) {
            val kind: SegmentKind
            val marker: String?
            val text: String
            when (line) {
                is MdLine.Heading -> {
                    kind = when (line.level) {
                        1 -> SegmentKind.HEADING1
                        2 -> SegmentKind.HEADING2
                        3 -> SegmentKind.HEADING3
                        else -> SegmentKind.HEADING4
                    }
                    marker = null
                    text = line.text
                    toc += TocEntry(
                        title = stripInlineMarkdown(line.text).trim(),
                        level = line.level.coerceIn(1, 4),
                        blockIndex = blockIndex,
                        anchor = block.anchor
                    )
                }

                is MdLine.Quote -> {
                    kind = SegmentKind.QUOTE
                    marker = null
                    text = line.text
                }

                is MdLine.Bullet -> {
                    kind = SegmentKind.BULLET
                    marker = "•"
                    text = line.text
                }

                is MdLine.Ordered -> {
                    kind = SegmentKind.ORDERED
                    marker = line.marker
                    text = line.text
                }

                is MdLine.Paragraph -> {
                    kind = SegmentKind.PARAGRAPH
                    marker = null
                    text = line.text
                }
            }
            val clean = stripInlineMarkdown(text).trim()
            if (clean.isEmpty()) continue
            segments += PageSegment(
                blockIndex = blockIndex,
                anchor = block.anchor,
                printedPage = book.printedPage(block.page),
                text = clean,
                kind = kind,
                marker = marker,
                isContinuation = false,
                blockOffset = lineBase
            )
            lineBase += clean.length + 1
        }
        if (segments.isNotEmpty()) {
            val itemIndex = blocks.size
            blocks += ScrollBlock(
                blockIndex = blockIndex,
                anchor = block.anchor,
                printedPage = book.printedPage(block.page),
                segments = segments
            )
            blockToItem.putIfAbsent(blockIndex, itemIndex)
            if (!block.anchor.isNullOrEmpty()) {
                anchorToIndex.putIfAbsent(block.anchor, itemIndex)
            }
        }
    }

    val chapterLevel = if (toc.any { it.level <= 2 }) 2 else 3
    val chapterItems = toc
        .filter { it.level <= chapterLevel }
        .mapNotNull { blockToItem[it.blockIndex] }
        .distinct()
        .sorted()

    return ScrollBook(
        blocks = blocks,
        toc = toc,
        anchorToIndex = anchorToIndex,
        blockIndexToItem = blockToItem,
        chapterItemIndices = chapterItems
    )
}
