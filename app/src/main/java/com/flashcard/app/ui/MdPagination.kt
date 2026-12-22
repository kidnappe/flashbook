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
    val isContinuation: Boolean = false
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

private data class RawLine(
    val blockIndex: Int,
    val anchor: String?,
    val printedPage: Int,
    val text: String,
    val kind: SegmentKind,
    val marker: String?
)

fun paginateBook(
    parsed: ParsedBook,
    book: Book,
    typography: ReaderTypography,
    textMeasurer: TextMeasurer,
    widthPx: Int,
    heightPx: Int,
    density: Density
): PaginatedBook {
    val raw = ArrayList<RawLine>()
    val toc = ArrayList<TocEntry>()

    parsed.blocks.forEachIndexed { blockIndex, block ->
        val lines = MdParser.parseLines(block.text)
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
                marker = marker
            )
        }
    }

    val pages = ArrayList<BookPage>()
    var segments = ArrayList<PageSegment>()
    var usedHeight = 0

    fun flushPage() {
        if (segments.isNotEmpty()) {
            pages += BookPage(
                segments = segments,
                firstBlockIndex = segments.first().blockIndex,
                firstAnchor = segments.firstNotNullOfOrNull { it.anchor },
                printedPage = segments.first().printedPage
            )
            segments = ArrayList()
            usedHeight = 0
        }
    }

    val safeWidth = max(80, widthPx)
    val safeHeight = max(120, heightPx)

    for (line in raw) {
        var remaining = line.text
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
                    isContinuation = continuation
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
                    isContinuation = continuation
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
                    isContinuation = continuation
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
                    isContinuation = continuation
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
                isContinuation = continuation
            )
            usedHeight = safeHeight
            flushPage()
            remaining = remaining.substring(splitEnd).trimStart()
            continuation = true
        }
    }
    flushPage()

    if (pages.isEmpty()) {
        pages += BookPage(
            segments = emptyList(),
            firstBlockIndex = 0,
            firstAnchor = null,
            printedPage = book.printedPage(1)
        )
    }

    val anchorToPage = HashMap<String, Int>()
    val blockToPage = HashMap<Int, Int>()
    pages.forEachIndexed { pageIndex, page ->
        for (segment in page.segments) {
            blockToPage.putIfAbsent(segment.blockIndex, pageIndex)
            if (!segment.anchor.isNullOrEmpty()) {
                anchorToPage.putIfAbsent(segment.anchor, pageIndex)
            }
        }
    }

    val chapterLevel = if (toc.any { it.level <= 2 }) 2 else 3
    val chapterPages = toc
        .filter { it.level <= chapterLevel }
        .mapNotNull { blockToPage[it.blockIndex] }
        .distinct()
        .sorted()

    return PaginatedBook(
        pages = pages,
        toc = toc,
        anchorToPage = anchorToPage,
        blockIndexToPage = blockToPage,
        chapterPages = chapterPages
    )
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
                isContinuation = false
            )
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
