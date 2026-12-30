package com.flashcard.app.ui

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.input.pointer.positionChangeIgnoreConsumed
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import com.flashcard.app.R
import com.flashcard.app.model.Book
import com.flashcard.app.model.BooksRepository
import com.flashcard.app.model.MdParser
import com.flashcard.app.model.ParsedBook
import com.flashcard.app.model.ReaderPrefs
import com.flashcard.app.model.ReaderPrefsStore
import com.flashcard.app.model.ReadingProgress
import com.flashcard.app.model.ReadingStore
import com.flashcard.app.model.TextSpan
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.yield
import com.flashcard.app.core.annotate.AnnotationKind
import com.flashcard.app.core.annotate.AnnotationRecord
import com.flashcard.app.core.annotate.AnnotationScope
import com.flashcard.app.core.annotate.AnnotationStore
import com.flashcard.app.core.annotate.InkPageAnchor
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sin

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

private enum class ReaderPanel { TOC, FONT, MORE }

private val PanelBackground = Color(0xF2191612)
private val ChromeDark = Color(0xFF14110D)
private const val PanelAccent = 0xFFD3924A

private fun blendColors(a: Color, b: Color, t: Float): Color = Color(
    red = a.red + (b.red - a.red) * t,
    green = a.green + (b.green - a.green) * t,
    blue = a.blue + (b.blue - a.blue) * t,
    alpha = a.alpha + (b.alpha - a.alpha) * t
)

/** 本书标注上下文：文本标注 + 按页解析后的墨迹 */
private class BookAnnotationContext(
    val bookId: String,
    val marks: List<AnnotationRecord>,
    val pageKeyToIndex: Map<String, Int>,
    val inkByPage: Map<Int, List<AnnotationRecord>>
)

private fun pageKeyOf(page: BookPage): String =
    InkPageAnchor.fromPage(page.firstAnchor, page.firstBlockIndex)

private fun resolveInkPageIndex(
    record: AnnotationRecord,
    paginated: PaginatedBook,
    pageKeyToIndex: Map<String, Int>
): Int? {
    pageKeyToIndex[record.anchor]?.let { return it }
    InkPageAnchor.anchorOf(record.anchor)?.let { anchor ->
        paginated.anchorToPage[anchor]?.let { return it }
    }
    InkPageAnchor.blockIndexOf(record.anchor)?.let { blockIndex ->
        paginated.blockIndexToPage[blockIndex]?.let { return it }
    }
    return record.startOffset.takeIf { it in paginated.pages.indices }
}

private fun buildBookAnnotation(
    store: AnnotationStore?,
    bookId: String,
    paginated: PaginatedBook?
): BookAnnotationContext? {
    if (store == null) return null
    val all = store.all()
    val ink = all.filter {
        !it.deleted && it.kind == AnnotationKind.INK &&
            it.scope == AnnotationScope.BOOK && it.targetId == bookId
    }
    val marks = all.filter {
        !it.deleted && it.kind in AnnotationKind.TEXT_KINDS &&
            it.scope == AnnotationScope.BOOK && it.targetId == bookId
    }
    // 滚动阅读模式没有分页信息，仅提供文本标注
    if (paginated == null) {
        return BookAnnotationContext(bookId, marks, emptyMap(), emptyMap())
    }
    val keyToIndex = HashMap<String, Int>()
    paginated.pages.forEachIndexed { index, page -> keyToIndex[pageKeyOf(page)] = index }
    val inkByPage = HashMap<Int, MutableList<AnnotationRecord>>()
    for (record in ink) {
        val index = resolveInkPageIndex(record, paginated, keyToIndex) ?: continue
        inkByPage.getOrPut(index) { ArrayList() }.add(record)
    }
    return BookAnnotationContext(bookId, marks, keyToIndex, inkByPage)
}

@Composable
fun ReaderScreen(
    book: Book,
    anchor: String?,
    pageLabel: String?,
    spans: List<TextSpan> = emptyList(),
    onBack: () -> Unit,
    onReady: () -> Unit = {},
    visible: Boolean = true,
    penModeAvailable: Boolean = false,
    onTogglePenMode: () -> Unit = {},
    pdfMode: Boolean = false,
    onTogglePdfMode: () -> Unit = {}
) {
    val context = LocalContext.current
    val view = LocalView.current
    val haptics = rememberHaptics()
    val densityScope = LocalDensity.current
    val density = densityScope.density
    val statusTop = with(densityScope) { WindowInsets.statusBars.getTop(this).toDp() }
    val navBottom = with(densityScope) { WindowInsets.navigationBars.getBottom(this).toDp() }
    val searchFocusRequester = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current

    DisposableEffect(visible) {
        if (!visible) return@DisposableEffect onDispose { }
        val window = view.context.findActivity()?.window
        val controller = window?.let { WindowCompat.getInsetsController(it, view) }
        controller?.isAppearanceLightStatusBars = false
        controller?.isAppearanceLightNavigationBars = false
        onDispose {
            controller?.isAppearanceLightStatusBars = true
            controller?.isAppearanceLightNavigationBars = true
        }
    }

    var parsed by remember(book.id) {
        mutableStateOf(BooksRepository.peekParsed(book.id))
    }
    var error by remember(book.id) { mutableStateOf<String?>(null) }

    LaunchedEffect(book.id) {
        if (parsed == null) {
            try {
                parsed = withContext(Dispatchers.IO) { BooksRepository.readParsed(context, book) }
            } catch (e: Exception) {
                error = e.message ?: "读取本地 Markdown 失败"
            }
        }
    }

    var prefs by remember { mutableStateOf(ReaderPrefsStore.load(context)) }
    fun updatePrefs(new: ReaderPrefs) {
        prefs = new
        ReaderPrefsStore.save(context, new)
    }

    val theme = PaperTheme.fromId(prefs.themeId)
    val font = ReaderFont.fromId(prefs.fontFamilyId)
    val typography = ReaderTypography(prefs.fontSize, prefs.lineSpacing, font.family)
    val pageTurnStyle = PageTurnStyle.fromId(prefs.pageTurnId)
    val textMeasurer = rememberTextMeasurer(cacheSize = 24)
    val scope = rememberCoroutineScope()
    val savedProgress = remember(book.id) { ReadingStore.load(context, book.id) }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val horizontalPad = ((maxWidth - 720.dp) / 2).coerceAtLeast(24.dp)
        val contentTop = statusTop + 62.dp
        val contentBottom = navBottom + 142.dp
        val contentWidthPx = with(densityScope) { (maxWidth - horizontalPad * 2).roundToPx() }
        val contentHeightPx = with(densityScope) { (maxHeight - contentTop - contentBottom).roundToPx() }
            .coerceAtLeast(160)
        val screenWidthPx = with(densityScope) { maxWidth.roundToPx() }

        val paginationCacheKey = "${book.id}|${prefs.fontSize}|${prefs.lineSpacing}|${prefs.fontFamilyId}|" +
            "${contentWidthPx}|${contentHeightPx}|${densityScope.density}"
        var paginated by remember(book.id) {
            mutableStateOf(ReaderPaginationCache.get(paginationCacheKey))
        }
        var paginating by remember { mutableStateOf(false) }
        val scrollBook = remember(parsed, book.id, pageTurnStyle) {
            val p = parsed
            if (p != null && pageTurnStyle == PageTurnStyle.SCROLL) {
                ReaderScrollCache.get(book.id) { buildScrollBook(p, book) }
            } else {
                null
            }
        }

        fun resolveScrollStart(data: ScrollBook): Pair<Int, String?> {
            if (data.blocks.isEmpty()) return 0 to null
            var targetIndex = -1
            var targetAnchor: String? = null

            if (!anchor.isNullOrEmpty()) {
                data.anchorToIndex[anchor]?.let {
                    targetIndex = it
                    targetAnchor = anchor
                }
                if (targetIndex < 0 && !pageLabel.isNullOrEmpty()) {
                    val printed = Regex("p\\.(\\d+)")
                        .find(pageLabel)?.groupValues?.get(1)?.toIntOrNull()
                    if (printed != null) {
                        var idx = data.blocks.indexOfFirst { it.printedPage == printed }
                        if (idx < 0) idx = data.blocks.indexOfFirst { it.printedPage >= printed }
                        if (idx >= 0) {
                            targetIndex = idx
                            targetAnchor = data.blocks[idx].segments.firstOrNull { it.anchor != null }?.anchor
                        }
                    }
                }
            }
            if (targetIndex < 0 && savedProgress != null) {
                val savedAnchor = savedProgress.anchor
                if (!savedAnchor.isNullOrEmpty()) {
                    data.anchorToIndex[savedAnchor]?.let {
                        targetIndex = it
                        targetAnchor = savedAnchor
                    }
                }
                if (targetIndex < 0 && savedProgress.blockIndex >= 0) {
                    targetIndex = data.blockIndexToItem[savedProgress.blockIndex]
                        ?: data.blocks.indexOfFirst { it.blockIndex >= savedProgress.blockIndex }
                }
                if (targetIndex < 0 && savedProgress.percent > 0f) {
                    targetIndex = (savedProgress.percent * data.blocks.size)
                        .roundToInt()
                        .coerceIn(0, data.blocks.lastIndex)
                }
            }
            if (targetIndex < 0) targetIndex = 0
            return targetIndex.coerceIn(0, data.blocks.lastIndex) to targetAnchor
        }

        val initialScrollStart = remember(scrollBook) {
            scrollBook?.let { resolveScrollStart(it) }
        }
        val scrollListState = key(scrollBook) {
            rememberLazyListState(initialFirstVisibleItemIndex = initialScrollStart?.first ?: 0)
        }

        fun paginationTargetBlock(p: ParsedBook): Int {
            if (!anchor.isNullOrEmpty()) {
                val idx = p.blocks.indexOfFirst { it.anchor == anchor }
                if (idx >= 0) return idx
                if (!pageLabel.isNullOrEmpty()) return (p.blocks.size - 1).coerceAtLeast(0)
            }
            if (savedProgress != null) {
                val savedAnchor = savedProgress.anchor
                if (!savedAnchor.isNullOrEmpty()) {
                    val idx = p.blocks.indexOfFirst { it.anchor == savedAnchor }
                    if (idx >= 0) return idx
                }
                if (savedProgress.blockIndex >= 0 && savedProgress.blockIndex < p.blocks.size) {
                    return savedProgress.blockIndex
                }
            }
            if (!pageLabel.isNullOrEmpty()) return (p.blocks.size - 1).coerceAtLeast(0)
            return 0
        }

        LaunchedEffect(
            parsed,
            prefs.fontSize,
            prefs.lineSpacing,
            prefs.fontFamilyId,
            contentWidthPx,
            contentHeightPx,
            pageTurnStyle
        ) {
            if (pageTurnStyle == PageTurnStyle.SCROLL) return@LaunchedEffect
            val p = parsed ?: return@LaunchedEffect
            val cacheKey = paginationCacheKey
            ReaderPaginationCache.get(cacheKey)?.let {
                paginated = it
                paginating = false
                return@LaunchedEffect
            }
            paginating = true
            val prepared = withContext(Dispatchers.Default) { prepareBook(p, book) }
            val paginator = BookPaginator(
                prepared = prepared,
                book = book,
                typography = typography,
                textMeasurer = textMeasurer,
                widthPx = contentWidthPx,
                heightPx = contentHeightPx,
                density = densityScope
            )
            // 先排到目标出处所在页，立即显示；剩余页面在后台继续补齐
            val targetBlock = paginationTargetBlock(p)
            while (!paginator.isFinished && !paginator.passedBlock(targetBlock)) {
                paginator.step(30)
                yield()
            }
            if (!paginator.isFinished && !paginator.hasFlushedBlock(targetBlock)) {
                paginator.flushCurrentPage()
            }
            paginated = paginator.snapshot()
            paginating = false
            var steps = 0
            while (!paginator.isFinished) {
                paginator.step(30)
                steps++
                yield()
                if (!paginator.isFinished && steps % 6 == 0) {
                    paginated = paginator.snapshot()
                }
            }
            val finalBook = paginator.snapshot()
            paginated = finalBook
            ReaderPaginationCache.put(cacheKey, finalBook)
        }

        var currentPage by remember(book.id) { mutableIntStateOf(0) }
        var currentBlockIndex by remember(book.id) { mutableIntStateOf(-1) }
        var initialized by remember(book.id) { mutableStateOf(false) }
        var scrollInitialized by remember(book.id) { mutableStateOf(false) }
        var flashAnchor by remember(book.id) { mutableStateOf<String?>(null) }
        var flashSpans by remember(book.id) { mutableStateOf<List<TextSpan>>(emptyList()) }
        var flashNonce by remember(book.id) { mutableIntStateOf(0) }
        var turnDirection by remember(book.id) { mutableIntStateOf(0) }
        val turnProgress = remember { Animatable(0f) }
        var turning by remember { mutableStateOf(false) }
        var draggingTurn by remember { mutableStateOf(false) }
        var turnProgressOverride by remember { mutableFloatStateOf(0f) }
        var chromeVisible by remember { mutableStateOf(true) }
        var panel by remember { mutableStateOf<ReaderPanel?>(null) }
        var searchOpen by remember { mutableStateOf(false) }
        var searchQuery by remember { mutableStateOf("") }
        var sessionSeconds by remember(book.id) { mutableLongStateOf(savedProgress?.seconds ?: 0L) }
        val pdfIndex = remember(book.id) { PdfBookRepository.loadIndex(context, book.id) }
        val showPdf = pdfMode && pdfIndex != null
        var pdfPage by remember(book.id) { mutableIntStateOf(PdfBookRepository.loadPage(context, book.id)) }
        var pdfFlashNorm by remember(book.id) { mutableStateOf<List<Float>?>(null) }
        var pdfFlashNonce by remember(book.id) { mutableIntStateOf(0) }

        LaunchedEffect(showPdf, anchor, pageLabel, pdfIndex) {
            if (!showPdf || pdfIndex == null) return@LaunchedEffect
            val maxPage = (pdfIndex.pageCount - 1).coerceAtLeast(0)
            val target = pdfIndex.resolve(anchor, pageLabel)
            if (target != null) {
                pdfPage = (target.first - 1).coerceIn(0, maxPage)
                pdfFlashNorm = target.second
                if (target.second != null) pdfFlashNonce++
            } else {
                pdfPage = pdfPage.coerceIn(0, maxPage)
            }
        }
        LaunchedEffect(showPdf, pdfPage, book.id) {
            if (showPdf) PdfBookRepository.savePage(context, book.id, pdfPage)
        }

        LaunchedEffect(error, parsed, paginated, initialized, pageTurnStyle, scrollBook, showPdf) {
            val ready = showPdf || error != null || (
                parsed != null && (
                    if (pageTurnStyle == PageTurnStyle.SCROLL) {
                        scrollBook != null
                    } else {
                        paginated != null && initialized
                    }
                )
            )
            if (ready) onReady()
        }

        BackHandler(enabled = panel != null || searchOpen) {
            when {
                searchOpen -> {
                    searchOpen = false
                    searchQuery = ""
                }

                panel != null -> panel = null
            }
        }

        LaunchedEffect(searchOpen) {
            if (searchOpen) {
                delay(120)
                searchFocusRequester.requestFocus()
                keyboard?.show()
            }
        }

        fun findPageForBlock(p: PaginatedBook, blockIndex: Int): Int {
            p.blockIndexToPage[blockIndex]?.let { return it }
            val idx = p.pages.indexOfFirst { it.firstBlockIndex >= blockIndex }
            return if (idx >= 0) idx else p.pages.lastIndex.coerceAtLeast(0)
        }

        fun resolvePagedStart(p: PaginatedBook): Pair<Int, String?> {
            var targetPage = -1
            var targetAnchor: String? = null

            if (!anchor.isNullOrEmpty()) {
                p.anchorToPage[anchor]?.let {
                    targetPage = it
                    targetAnchor = anchor
                }
                if (targetPage < 0 && !pageLabel.isNullOrEmpty()) {
                    val printed = Regex("p\\.(\\d+)")
                        .find(pageLabel)?.groupValues?.get(1)?.toIntOrNull()
                    if (printed != null) {
                        var idx = p.pages.indexOfFirst { page ->
                            page.segments.any { it.printedPage == printed }
                        }
                        if (idx < 0) idx = p.pages.indexOfFirst { it.printedPage >= printed }
                        if (idx >= 0) {
                            targetPage = idx
                            targetAnchor = p.pages[idx].segments.firstOrNull { it.anchor != null }?.anchor
                        }
                    }
                }
            }

            if (targetPage < 0 && savedProgress != null) {
                val savedAnchor = savedProgress.anchor
                if (!savedAnchor.isNullOrEmpty()) {
                    p.anchorToPage[savedAnchor]?.let {
                        targetPage = it
                        targetAnchor = savedAnchor
                    }
                }
                if (targetPage < 0 && savedProgress.blockIndex >= 0) {
                    targetPage = findPageForBlock(p, savedProgress.blockIndex)
                }
                if (targetPage < 0 && savedProgress.percent > 0f) {
                    targetPage = (savedProgress.percent * p.pages.size)
                        .roundToInt()
                        .coerceIn(0, p.pages.lastIndex)
                }
            }
            if (targetPage < 0) targetPage = 0
            return targetPage.coerceIn(0, p.pages.lastIndex) to targetAnchor
        }

        // Paged mode: initial location resolution and position restoration on repagination.
        LaunchedEffect(paginated, pageTurnStyle) {
            if (pageTurnStyle == PageTurnStyle.SCROLL) return@LaunchedEffect
            val p = paginated ?: return@LaunchedEffect
            if (p.pages.isEmpty()) return@LaunchedEffect
            if (!initialized) {
                val (targetPage, targetAnchor) = resolvePagedStart(p)
                currentPage = targetPage
                currentBlockIndex = p.pages[currentPage].firstBlockIndex
                initialized = true

                if (!anchor.isNullOrEmpty() || !pageLabel.isNullOrEmpty()) {
                    val spanAnchor = spans.firstOrNull()?.anchor
                    val flash = targetAnchor
                        ?: spanAnchor
                        ?: p.pages[currentPage].segments.firstOrNull { it.anchor != null }?.anchor
                    flashSpans = spans
                    if (!flash.isNullOrEmpty()) {
                        flashAnchor = flash
                        flashNonce++
                    }
                }
            } else if (currentBlockIndex >= 0) {
                val restored = findPageForBlock(p, currentBlockIndex)
                currentPage = restored.coerceIn(0, p.pages.lastIndex)
                currentBlockIndex = p.pages[currentPage].firstBlockIndex
            }
        }

        // Scroll mode: initial location resolution and mode-switch positioning.
        LaunchedEffect(pageTurnStyle, scrollBook) {
            if (pageTurnStyle != PageTurnStyle.SCROLL) return@LaunchedEffect
            val data = scrollBook ?: return@LaunchedEffect
            if (data.blocks.isEmpty()) return@LaunchedEffect
            if (!initialized) {
                val (targetIndex, targetAnchor) = resolveScrollStart(data)
                if (scrollListState.firstVisibleItemIndex != targetIndex) {
                    withFrameNanos { }
                    scrollListState.scrollToItem(targetIndex)
                }
                currentBlockIndex = data.blocks[targetIndex].blockIndex
                initialized = true
                scrollInitialized = true
                if (!anchor.isNullOrEmpty() || !pageLabel.isNullOrEmpty()) {
                    val spanAnchor = spans.firstOrNull()?.anchor
                    val flash = targetAnchor
                        ?: spanAnchor
                        ?: data.blocks[targetIndex].segments.firstOrNull { it.anchor != null }?.anchor
                    flashSpans = spans
                    if (!flash.isNullOrEmpty()) {
                        flashAnchor = flash
                        flashNonce++
                    }
                }
            } else {
                val idx = (data.blockIndexToItem[currentBlockIndex] ?: 0)
                    .coerceIn(0, data.blocks.lastIndex)
                withFrameNanos { }
                scrollListState.scrollToItem(idx)
                currentBlockIndex = data.blocks[idx].blockIndex
                scrollInitialized = true
            }
        }

        // Keep currentBlockIndex in sync while scrolling.
        LaunchedEffect(pageTurnStyle, scrollBook) {
            if (pageTurnStyle != PageTurnStyle.SCROLL) return@LaunchedEffect
            val data = scrollBook ?: return@LaunchedEffect
            snapshotFlow { scrollListState.firstVisibleItemIndex }.collect { index ->
                if (scrollInitialized && data.blocks.isNotEmpty()) {
                    val safeIndex = index.coerceIn(0, data.blocks.lastIndex)
                    currentBlockIndex = data.blocks[safeIndex].blockIndex
                }
            }
        }

        LaunchedEffect(flashAnchor, flashNonce) {
            val a = flashAnchor ?: return@LaunchedEffect
            delay(2300)
            if (flashAnchor == a) {
                flashAnchor = null
                flashSpans = emptyList()
            }
        }

        fun persistProgress() {
            if (!initialized) return
            if (pageTurnStyle == PageTurnStyle.SCROLL) {
                val data = scrollBook ?: return
                if (data.blocks.isEmpty()) return
                val itemIndex = data.blockIndexToItem[currentBlockIndex]
                    ?: scrollListState.firstVisibleItemIndex.coerceIn(0, data.blocks.lastIndex)
                val block = data.blocks[itemIndex.coerceIn(0, data.blocks.lastIndex)]
                val firstAnchor = block.segments.firstOrNull { !it.anchor.isNullOrEmpty() }?.anchor
                val percent = if (data.blocks.size <= 1) {
                    1f
                } else {
                    (itemIndex + 1).toFloat() / data.blocks.size
                }
                ReadingStore.save(
                    context = context,
                    bookId = book.id,
                    progress = ReadingProgress(
                        anchor = firstAnchor,
                        blockIndex = block.blockIndex,
                        percent = percent,
                        seconds = sessionSeconds,
                        updatedAt = System.currentTimeMillis()
                    )
                )
                return
            }
            val p = paginated ?: return
            if (p.pages.isEmpty()) return
            val idx = currentPage.coerceIn(0, p.pages.lastIndex)
            val page = p.pages[idx]
            val firstAnchor = page.segments.firstOrNull { !it.anchor.isNullOrEmpty() }?.anchor
            val percent = if (p.pages.size <= 1) 1f else (idx + 1).toFloat() / p.pages.size
            ReadingStore.save(
                context = context,
                bookId = book.id,
                progress = ReadingProgress(
                    anchor = firstAnchor,
                    blockIndex = page.firstBlockIndex,
                    percent = percent,
                    seconds = sessionSeconds,
                    updatedAt = System.currentTimeMillis()
                )
            )
        }

        LaunchedEffect(Unit) {
            while (true) {
                delay(1000)
                sessionSeconds += 1
                if (sessionSeconds % 5L == 0L) persistProgress()
            }
        }
        LaunchedEffect(currentPage, currentBlockIndex, paginated, scrollBook, pageTurnStyle, initialized) {
            if (initialized) persistProgress()
        }
        DisposableEffect(book.id) {
            onDispose { persistProgress() }
        }

        fun jumpToPagedPage(target: Int) {
            val p = paginated ?: return
            if (turning || p.pages.isEmpty()) return
            val t = target.coerceIn(0, p.pages.lastIndex)
            currentPage = t
            currentBlockIndex = p.pages[t].firstBlockIndex
        }

        fun jumpToScrollItem(target: Int) {
            val data = scrollBook ?: return
            if (data.blocks.isEmpty()) return
            val t = target.coerceIn(0, data.blocks.lastIndex)
            scope.launch { scrollListState.scrollToItem(t) }
            currentBlockIndex = data.blocks[t].blockIndex
        }

        fun jumpToBlock(blockIndex: Int) {
            if (pageTurnStyle == PageTurnStyle.SCROLL) {
                val data = scrollBook ?: return
                val idx = data.blockIndexToItem[blockIndex]
                    ?: data.blocks.indexOfFirst { it.blockIndex >= blockIndex }
                if (idx >= 0) jumpToScrollItem(idx)
            } else {
                val p = paginated ?: return
                jumpToPagedPage(p.blockIndexToPage[blockIndex] ?: 0)
            }
        }

        fun startTurn(dir: Int) {
            if (pageTurnStyle == PageTurnStyle.SCROLL) return
            val p = paginated ?: return
            if (turning || dir == 0) return
            val target = currentPage + dir
            if (target < 0 || target > p.pages.lastIndex) return
            turning = true
            draggingTurn = false
            turnDirection = dir
            scope.launch {
                turnProgress.snapTo(0f)
                turnProgress.animateTo(
                    targetValue = 1f,
                    animationSpec = tween(
                        durationMillis = if (pageTurnStyle == PageTurnStyle.SIMULATION) 520 else 340,
                        easing = FastOutSlowInEasing
                    )
                )
                currentPage = target
                currentBlockIndex = p.pages[target].firstBlockIndex
                turnDirection = 0
                turnProgress.snapTo(0f)
                turning = false
            }
        }

        val pages = paginated?.pages ?: emptyList()
        val pageCount = pages.size
        val penMode = LocalPenMode.current
        val annotationStore = LocalAnnotationStore.current
        val textMarkController = LocalTextMarkController.current
        val emptyAnnotationRevision = remember { MutableStateFlow(0) }
        val annotationRevision by (annotationStore?.revision ?: emptyAnnotationRevision).collectAsState()
        val bookAnnotation = remember(annotationRevision, annotationStore, book.id, paginated) {
            buildBookAnnotation(annotationStore, book.id, paginated)
        }
        val initialResolvedPage = remember(paginated, initialized, pageTurnStyle) {
            if (pageTurnStyle != PageTurnStyle.SCROLL && !initialized &&
                paginated != null && paginated!!.pages.isNotEmpty()
            ) {
                resolvePagedStart(paginated!!).first
            } else {
                null
            }
        }
        val safePage = if (initialResolvedPage != null) {
            initialResolvedPage
        } else {
            currentPage.coerceIn(0, (pageCount - 1).coerceAtLeast(0))
        }
        val scrollBlocks = scrollBook?.blocks ?: emptyList()
        val scrollOrdinal = scrollBook?.blockIndexToItem?.get(currentBlockIndex)
            ?: scrollListState.firstVisibleItemIndex.coerceIn(0, (scrollBlocks.size - 1).coerceAtLeast(0))

        val totalUnits = if (pageTurnStyle == PageTurnStyle.SCROLL) scrollBlocks.size else pageCount
        val currentOrdinal = if (pageTurnStyle == PageTurnStyle.SCROLL) scrollOrdinal else safePage
        val chapterTargets = if (pageTurnStyle == PageTurnStyle.SCROLL) {
            scrollBook?.chapterItemIndices ?: emptyList()
        } else {
            paginated?.chapterPages ?: emptyList()
        }
        val currentChapterIndex = chapterTargets.indexOfLast { it <= currentOrdinal }
        val prevChapterTarget = if (currentChapterIndex > 0) chapterTargets[currentChapterIndex - 1] else null
        val nextChapterTarget = when {
            currentChapterIndex in 0 until chapterTargets.lastIndex -> chapterTargets[currentChapterIndex + 1]
            currentChapterIndex < 0 && chapterTargets.isNotEmpty() -> chapterTargets.first()
            else -> null
        }
        val currentToc = (if (pageTurnStyle == PageTurnStyle.SCROLL) scrollBook?.toc else paginated?.toc)
            ?.lastOrNull { it.blockIndex <= currentBlockIndex }
        val percentInt = if (totalUnits == 0) {
            0
        } else {
            ((currentOrdinal + 1) * 100f / totalUnits).roundToInt().coerceIn(1, 100)
        }
        val chapterSubtitle = if (showPdf && pdfIndex != null) {
            val pages = pdfIndex.pageCount.coerceAtLeast(1)
            val pct = ((pdfPage.coerceIn(0, pages - 1) + 1) * 100f / pages).roundToInt().coerceIn(1, 100)
            "PDF · 第 ${pdfPage.coerceIn(0, pages - 1) + 1} / $pages 页 · $pct%"
        } else if (currentToc != null) {
            "${currentToc.title} · $percentInt%"
        } else {
            "第 ${currentOrdinal + 1} / $totalUnits 处 · $percentInt%"
        }
        val searchMatches = remember(searchQuery, parsed) {
            val q = searchQuery.trim()
            if (q.isEmpty() || parsed == null) {
                emptyList()
            } else {
                parsed!!.blocks.mapIndexedNotNull { idx, block ->
                    if (block.text.contains(q, ignoreCase = true)) {
                        Triple(idx, block.text.replace('\n', ' ').take(86), block.anchor)
                    } else {
                        null
                    }
                }.take(40)
            }
        }

        fun jumpToChapterTarget(target: Int) {
            panel = null
            if (pageTurnStyle == PageTurnStyle.SCROLL) {
                jumpToScrollItem(target)
            } else {
                jumpToPagedPage(target)
            }
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(if (theme.isDark) Color(0xFF121315) else Color(0xFFE9D8B8))
        ) {
            PaperBackground(theme, Modifier.matchParentSize())

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clipToBounds()
                    .pointerInput(paginated, panel == null, searchOpen, pageTurnStyle, penMode, showPdf) {
                        if (showPdf || pageTurnStyle == PageTurnStyle.SCROLL) return@pointerInput
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false)
                            val p = paginated ?: return@awaitEachGesture
                            // 笔模式下触控笔与笔活动期间的手掌触摸不参与翻页
                            if (shouldIgnoreGestureDown(down, penMode)) {
                                return@awaitEachGesture
                            }
                            // 正在拖动文本选区手柄：不处理翻页也不清选区
                            if (textMarkController?.isAdjusting == true) {
                                return@awaitEachGesture
                            }
                            // 存在待确认的文本选区时，先清除选区并忽略本次手势
                            if (textMarkController?.selection != null) {
                                textMarkController.clear()
                                return@awaitEachGesture
                            }
                            if (panel != null || searchOpen || turning || p.pages.isEmpty()) {
                                return@awaitEachGesture
                            }
                            val tracker = VelocityTracker()
                            tracker.addPosition(down.uptimeMillis, down.position)
                            var totalX = 0f
                            var dragging = false
                            var dragDir = 0
                            var last = down
                            var cancelled = false
                            val slop = viewConfiguration.touchSlop

                            while (true) {
                                val event = awaitPointerEvent()
                                val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                last = change
                                if (!change.pressed) {
                                    // 长按选字后抬手：本次手势已转为文本选择，不再触发点击/翻页
                                    if (textMarkController?.isSelecting == true) cancelled = true
                                    break
                                }
                                // 笔模式下墨迹层会消费手指事件，这里仍按位置差计算翻页位移
                                val delta = if (penMode) {
                                    change.positionChangeIgnoreConsumed()
                                } else {
                                    change.positionChange()
                                }
                                totalX += delta.x
                                tracker.addPosition(change.uptimeMillis, change.position)
                                // 书写中或正在选字时，取消翻页手势，避免手掌误触或与选字冲突
                                if ((penMode && StylusGate.isStylusActive()) || textMarkController?.isSelecting == true) {
                                    if (dragging) {
                                        dragging = false
                                        draggingTurn = false
                                        turning = false
                                        turnDirection = 0
                                        turnProgressOverride = 0f
                                    }
                                    cancelled = true
                                    break
                                }
                                if (!dragging && abs(totalX) > slop) {
                                    val dir = if (totalX < 0f) 1 else -1
                                    val target = currentPage + dir
                                    if (target in 0..p.pages.lastIndex) {
                                        dragging = true
                                        dragDir = dir
                                        turning = true
                                        turnDirection = dir
                                        draggingTurn = true
                                        turnProgressOverride = 0f
                                    }
                                }
                                if (dragging) {
                                    turnProgressOverride =
                                        (abs(totalX) / screenWidthPx.toFloat()).coerceIn(0f, 1f)
                                    change.consume()
                                }
                            }

                            if (dragging) {
                                val velocity = tracker.calculateVelocity().x
                                val prog = turnProgressOverride
                                val commit = prog > 0.22f ||
                                    (dragDir == 1 && velocity < -420f) ||
                                    (dragDir == -1 && velocity > 420f)
                                val target = (currentPage + dragDir).coerceIn(0, p.pages.lastIndex)
                                draggingTurn = false
                                scope.launch {
                                    turnProgress.snapTo(prog)
                                    if (commit) {
                                        turnProgress.animateTo(
                                            1f,
                                            tween(240, easing = FastOutSlowInEasing)
                                        )
                                        currentPage = target
                                        currentBlockIndex = p.pages[target].firstBlockIndex
                                    } else {
                                        turnProgress.animateTo(
                                            0f,
                                            tween(220, easing = FastOutSlowInEasing)
                                        )
                                    }
                                    turnDirection = 0
                                    turnProgress.snapTo(0f)
                                    turning = false
                                }
                            } else if (!cancelled) {
                                val tapX = last.position.x
                                val w = screenWidthPx.toFloat()
                                when {
                                    tapX < w * 0.30f -> startTurn(-1)
                                    tapX > w * 0.70f -> startTurn(1)
                                    else -> {
                                        if (panel != null) panel = null else chromeVisible = !chromeVisible
                                    }
                                }
                            }
                        }
                    }
            ) {
                when {
                    showPdf && pdfIndex != null -> {
                        val idx = pdfIndex
                        PdfReaderContent(
                            bookId = book.id,
                            index = idx,
                            pageNumber = pdfPage.coerceIn(0, (idx.pageCount - 1).coerceAtLeast(0)),
                            highlightNorm = pdfFlashNorm,
                            highlightNonce = pdfFlashNonce,
                            onPageChange = {
                                pdfPage = it
                                pdfFlashNorm = null
                            },
                            onToggleChrome = { chromeVisible = !chromeVisible },
                            modifier = Modifier.padding(top = contentTop, bottom = contentBottom)
                        )
                    }

                    error != null -> {
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            BasicText(
                                text = "读取失败：$error",
                                style = TextStyle(fontSize = 14.sp, color = theme.secondaryText)
                            )
                        }
                    }

                    parsed == null || (pageTurnStyle != PageTurnStyle.SCROLL && paginated == null) -> {
                        Column(
                            modifier = Modifier.fillMaxSize(),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(26.dp),
                                color = theme.accent,
                                strokeWidth = 3.dp
                            )
                            Spacer(Modifier.height(12.dp))
                            BasicText(
                                text = if (parsed == null) "正在载入本地 Markdown…" else "正在排版…",
                                style = TextStyle(fontSize = 12.5.sp, color = theme.secondaryText)
                            )
                        }
                    }

                    pageTurnStyle == PageTurnStyle.SCROLL -> {
                        val data = scrollBook
                        if (data == null || data.blocks.isEmpty()) {
                            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                BasicText(
                                    text = "本书暂无内容",
                                    style = TextStyle(fontSize = 13.sp, color = theme.secondaryText)
                                )
                            }
                        } else {
                            LazyColumn(
                                state = scrollListState,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(top = contentTop, bottom = contentBottom),
                                contentPadding = PaddingValues(
                                    start = horizontalPad,
                                    end = horizontalPad,
                                    top = 2.dp,
                                    bottom = 8.dp
                                )
                            ) {
                                itemsIndexed(
                                    items = data.blocks,
                                    key = { _, block -> "s-${block.blockIndex}" }
                                ) { _, block ->
                                    Column(Modifier.fillMaxWidth()) {
                                        block.segments.forEach { segment ->
                                            SegmentView(
                                                segment = segment,
                                                typography = typography,
                                                theme = theme,
                                                flashAnchor = flashAnchor,
                                                flashSpans = flashSpans,
                                                flashNonce = flashNonce,
                                                bookAnnotation = bookAnnotation
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    else -> {
                        val p = paginated!!
                        val dir = turnDirection
                        val prog = if (draggingTurn) turnProgressOverride else turnProgress.value

                        if (dir == 0 || pageCount <= 1) {
                            BookPageView(
                                page = pages[safePage],
                                typography = typography,
                                theme = theme,
                                flashAnchor = flashAnchor,
                                flashSpans = flashSpans,
                                flashNonce = flashNonce,
                                topPad = contentTop,
                                bottomPad = contentBottom,
                                horizontalPad = horizontalPad,
                                bookAnnotation = bookAnnotation,
                                modifier = Modifier.fillMaxSize()
                            )
                        } else {
                            when (pageTurnStyle) {
                                PageTurnStyle.SIMULATION -> {
                                    val nextPage = pages[(safePage + 1).coerceAtMost(pages.lastIndex)]
                                    val prevPage = pages[(safePage - 1).coerceAtLeast(0)]
                                    if (dir == 1) {
                                        CurlTurnView(
                                            progress = prog,
                                            underPage = nextPage,
                                            curledPage = pages[safePage],
                                            direction = 1,
                                            typography = typography,
                                            theme = theme,
                                            topPad = contentTop,
                                            bottomPad = contentBottom,
                                            horizontalPad = horizontalPad,
                                            bookAnnotation = bookAnnotation,
                                            modifier = Modifier.fillMaxSize()
                                        )
                                    } else {
                                        CurlTurnView(
                                            progress = prog,
                                            underPage = pages[safePage],
                                            curledPage = prevPage,
                                            direction = -1,
                                            typography = typography,
                                            theme = theme,
                                            topPad = contentTop,
                                            bottomPad = contentBottom,
                                            horizontalPad = horizontalPad,
                                            bookAnnotation = bookAnnotation,
                                            modifier = Modifier.fillMaxSize()
                                        )
                                    }
                                }

                                PageTurnStyle.COVER -> {
                                    val movingPage = if (dir == 1) pages[safePage] else pages[(safePage - 1).coerceAtLeast(0)]
                                    val staticPage = if (dir == 1) pages[(safePage + 1).coerceAtMost(pages.lastIndex)] else pages[safePage]
                                    Box(Modifier.fillMaxSize()) {
                                        BookPageView(
                                            page = staticPage,
                                            typography = typography,
                                            theme = theme,
                                            flashAnchor = null,
                                            flashNonce = 0,
                                            topPad = contentTop,
                                            bottomPad = contentBottom,
                                            horizontalPad = horizontalPad,
                                            bookAnnotation = bookAnnotation,
                                            modifier = Modifier.fillMaxSize()
                                        )
                                        Box(
                                            Modifier
                                                .fillMaxSize()
                                                .graphicsLayer {
                                                    translationX = if (dir == 1) -prog * screenWidthPx else -(1f - prog) * screenWidthPx
                                                }
                                        ) {
                                            BookPageView(
                                                page = movingPage,
                                                typography = typography,
                                                theme = theme,
                                                flashAnchor = null,
                                                flashNonce = 0,
                                                topPad = contentTop,
                                                bottomPad = contentBottom,
                                                horizontalPad = horizontalPad,
                                                bookAnnotation = bookAnnotation,
                                                modifier = Modifier.fillMaxSize()
                                            )
                                            Box(
                                                Modifier
                                                    .fillMaxSize()
                                                    .drawBehind {
                                                        if (dir == 1) {
                                                            drawRect(
                                                                brush = Brush.horizontalGradient(
                                                                    listOf(Color.Transparent, Color.Black.copy(alpha = 0.30f)),
                                                                    startX = size.width * 0.72f,
                                                                    endX = size.width
                                                                )
                                                            )
                                                        } else {
                                                            drawRect(
                                                                brush = Brush.horizontalGradient(
                                                                    listOf(Color.Black.copy(alpha = 0.26f), Color.Transparent),
                                                                    startX = 0f,
                                                                    endX = size.width * 0.22f
                                                                )
                                                            )
                                                        }
                                                    }
                                            )
                                        }
                                    }
                                }

                                PageTurnStyle.SCROLL -> Unit
                            }
                        }

                        if (paginating) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.TopCenter)
                                    .padding(top = contentTop)
                                    .clip(RoundedCornerShape(99.dp))
                                    .background(Color.Black.copy(alpha = 0.45f))
                                    .padding(horizontal = 12.dp, vertical = 5.dp)
                            ) {
                                BasicText(
                                    text = "重新排版中…",
                                    style = TextStyle(fontSize = 11.sp, color = Color.White)
                                )
                            }
                        }
                    }
                }
            }

            // Drawer / bottom sheet scrim
            if (panel != null && !searchOpen) {
                val dim = if (panel == ReaderPanel.TOC) 0.28f else 0f
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = dim))
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = {
                                haptics.tap()
                                panel = null
                            }
                        )
                )
            }

            // TOC left drawer（支持左滑跟手收起）
            AnimatedVisibility(
                visible = panel == ReaderPanel.TOC && !searchOpen,
                enter = pageEnterFromLeft(),
                exit = pageExitToLeft(),
                modifier = Modifier.align(Alignment.TopStart)
            ) {
                TocDrawer(
                    toc = if (pageTurnStyle == PageTurnStyle.SCROLL) scrollBook?.toc else paginated?.toc,
                    currentBlockIndex = currentBlockIndex,
                    pageForBlock = { blockIndex -> paginated?.blockIndexToPage?.get(blockIndex)?.plus(1) },
                    theme = theme,
                    onSelectBlock = { blockIndex ->
                        jumpToBlock(blockIndex)
                        panel = null
                    },
                    onDismiss = { panel = null }
                )
            }

            AnimatedVisibility(
                visible = chromeVisible && !searchOpen && panel == null,
                enter = fadeIn() + slideInVertically { -it },
                exit = fadeOut() + slideOutVertically { -it },
                modifier = Modifier.align(Alignment.TopCenter)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            Brush.verticalGradient(
                                listOf(
                                    Color(0xE614110D),
                                    Color(0xB314110D),
                                    Color.Transparent
                                )
                            )
                        )
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = {}
                        )
                        .padding(top = statusTop)
                        .padding(horizontal = 6.dp, vertical = 4.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        ReaderIconButton(
                            iconRes = R.drawable.ic_ip_arrow_left,
                            description = "返回",
                            onClick = onBack
                        )
                        Column(Modifier.weight(1f).padding(horizontal = 2.dp)) {
                            BasicText(
                                text = book.title,
                                style = TextStyle(
                                    fontFamily = AppFont,
                                    fontSize = 14.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = Color.White.copy(alpha = 0.96f)
                                ),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(Modifier.height(2.dp))
                            BasicText(
                                text = chapterSubtitle,
                                style = TextStyle(
                                    fontFamily = AppFont,
                                    fontSize = 11.5.sp,
                                    color = Color.White.copy(alpha = 0.66f)
                                ),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        if (penModeAvailable) {
                            ReaderPenToggleButton(
                                active = penMode,
                                onClick = onTogglePenMode
                            )
                        }
                        if (pdfIndex != null) {
                            ReaderPdfToggleButton(
                                active = pdfMode,
                                onClick = onTogglePdfMode
                            )
                        }
                        ReaderIconButton(
                            iconRes = R.drawable.ic_ip_search,
                            description = "搜索",
                            onClick = {
                                panel = null
                                chromeVisible = true
                                searchOpen = true
                            }
                        )
                    }
                }
            }

            // Bottom control bar (approved semi-transparent style) - hidden when a sheet is open.
            AnimatedVisibility(
                visible = chromeVisible && !searchOpen && panel == null,
                enter = slideInVertically { it } + fadeIn(),
                exit = slideOutVertically { it } + fadeOut(),
                modifier = Modifier.align(Alignment.BottomCenter)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            Brush.verticalGradient(
                                listOf(
                                    Color(0x0014110D),
                                    Color(0xD914110D),
                                    Color(0xE614110D)
                                )
                            )
                        )
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = {}
                        )
                        .padding(top = 22.dp)
                ) {
                    if (showPdf && pdfIndex != null) {
                        val pages = pdfIndex.pageCount.coerceAtLeast(1)
                        Row(
                            modifier = Modifier
                                .widthIn(max = 640.dp)
                                .fillMaxWidth()
                                .align(Alignment.CenterHorizontally)
                                .padding(horizontal = 14.dp)
                                .height(38.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            ChapterButton(
                                label = "上一页",
                                enabled = pdfPage > 0,
                                onClick = { if (pdfPage > 0) pdfPage -= 1 }
                            )
                            ReaderSlider(
                                progress = if (pages > 1) pdfPage.coerceIn(0, pages - 1).toFloat() / (pages - 1) else 0f,
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(horizontal = 10.dp),
                                onSeek = { fraction ->
                                    if (pages > 1) {
                                        pdfPage = (fraction * (pages - 1)).roundToInt().coerceIn(0, pages - 1)
                                        pdfFlashNorm = null
                                    }
                                }
                            )
                            ChapterButton(
                                label = "下一页",
                                enabled = pdfPage < pages - 1,
                                onClick = { if (pdfPage < pages - 1) pdfPage += 1 }
                            )
                        }
                        Spacer(Modifier.height(54.dp))
                    } else {
                    Row(
                        modifier = Modifier
                            .widthIn(max = 640.dp)
                            .fillMaxWidth()
                            .align(Alignment.CenterHorizontally)
                            .padding(horizontal = 14.dp)
                            .height(38.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        ChapterButton(
                            label = "上一章",
                            enabled = prevChapterTarget != null,
                            onClick = { prevChapterTarget?.let { jumpToChapterTarget(it) } }
                        )
                        ReaderSlider(
                            progress = if (totalUnits > 1) currentOrdinal.toFloat() / (totalUnits - 1) else 0f,
                            modifier = Modifier
                                .weight(1f)
                                .padding(horizontal = 10.dp),
                            onSeek = { fraction ->
                                if (totalUnits > 1) {
                                    val target = (fraction * (totalUnits - 1)).roundToInt()
                                    panel = null
                                    if (pageTurnStyle == PageTurnStyle.SCROLL) {
                                        jumpToScrollItem(target)
                                    } else {
                                        jumpToPagedPage(target)
                                    }
                                }
                            }
                        )
                        ChapterButton(
                            label = "下一章",
                            enabled = nextChapterTarget != null,
                            onClick = { nextChapterTarget?.let { jumpToChapterTarget(it) } }
                        )
                    }

                    Row(
                        modifier = Modifier
                            .widthIn(max = 640.dp)
                            .fillMaxWidth()
                            .align(Alignment.CenterHorizontally)
                            .padding(horizontal = 10.dp)
                            .height(54.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        ReaderToolItem(
                            iconRes = R.drawable.ic_ip_list,
                            label = "目录",
                            active = panel == ReaderPanel.TOC,
                            onClick = {
                                panel = if (panel == ReaderPanel.TOC) null else ReaderPanel.TOC
                            }
                        )
                        ReaderToolTextItem(
                            text = "Aa",
                            label = "字体",
                            active = panel == ReaderPanel.FONT,
                            onClick = {
                                panel = if (panel == ReaderPanel.FONT) null else ReaderPanel.FONT
                            }
                        )
                        ReaderToolItem(
                            iconRes = if (theme.isDark) R.drawable.ic_ip_moon else R.drawable.ic_ip_sun,
                            label = "日夜",
                            active = false,
                            onClick = {
                                val next = if (theme.isDark) {
                                    val day = prefs.dayThemeId.takeIf { it != "night" && it.isNotEmpty() }
                                        ?: "parchment"
                                    prefs.copy(themeId = day)
                                } else {
                                    prefs.copy(dayThemeId = prefs.themeId, themeId = "night")
                                }
                                updatePrefs(next)
                            }
                        )
                        ReaderToolItem(
                            iconRes = R.drawable.ic_ip_more,
                            label = "更多",
                            active = panel == ReaderPanel.MORE,
                            onClick = {
                                panel = if (panel == ReaderPanel.MORE) null else ReaderPanel.MORE
                            }
                        )
                    }
                    }

                    Spacer(Modifier.navigationBarsPadding().height(4.dp))
                }
            }

            // Secondary bottom sheets (flush to bottom, translucent, like reference video)
            AnimatedVisibility(
                visible = (panel == ReaderPanel.FONT || panel == ReaderPanel.MORE) && !searchOpen,
                enter = slideInVertically { it } + fadeIn(),
                exit = slideOutVertically { it } + fadeOut(),
                modifier = Modifier.align(Alignment.BottomCenter)
            ) {
                when (panel) {
                    ReaderPanel.FONT -> FontSheet(
                        prefs = prefs,
                        onUpdate = { new ->
                            val normalized = if (new.themeId != "night" && new.themeId != prefs.themeId) {
                                new.copy(dayThemeId = new.themeId)
                            } else {
                                new
                            }
                            updatePrefs(normalized)
                        },
                        onOpenMore = { panel = ReaderPanel.MORE }
                    )

                    ReaderPanel.MORE -> MoreSheet(
                        book = book,
                        prefs = prefs,
                        unitNumber = currentOrdinal + 1,
                        totalUnits = totalUnits,
                        unitLabel = if (pageTurnStyle == PageTurnStyle.SCROLL) "位置" else "页",
                        percent = percentInt,
                        onUpdate = { new ->
                            val normalized = if (new.themeId != "night" && new.themeId != prefs.themeId) {
                                new.copy(dayThemeId = new.themeId)
                            } else {
                                new
                            }
                            updatePrefs(normalized)
                        },
                        onOpenFont = { panel = ReaderPanel.FONT }
                    )

                    else -> Unit
                }
            }

            if (searchOpen) {
                Column(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .fillMaxWidth()
                        .background(Color(0xF514110D))
                        .padding(top = statusTop)
                        .padding(horizontal = 12.dp, vertical = 8.dp)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = {}
                        )
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(40.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(Color.White.copy(alpha = 0.12f))
                                .padding(horizontal = 12.dp),
                            contentAlignment = Alignment.CenterStart
                        ) {
                            BasicTextField(
                                value = searchQuery,
                                onValueChange = { searchQuery = it },
                                singleLine = true,
                                textStyle = TextStyle(fontSize = 14.sp, color = Color.White),
                                cursorBrush = SolidColor(Color.White),
                                modifier = Modifier.fillMaxWidth().focusRequester(searchFocusRequester),
                                decorationBox = { inner ->
                                    Box(contentAlignment = Alignment.CenterStart) {
                                        if (searchQuery.isEmpty()) {
                                            BasicText(
                                                text = "搜索本书内容",
                                                style = TextStyle(
                                                    fontSize = 14.sp,
                                                    color = Color.White.copy(alpha = 0.5f)
                                                )
                                            )
                                        }
                                        inner()
                                    }
                                }
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        BasicText(
                            text = "取消",
                            modifier = Modifier
                                .clickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = null,
                                    onClick = {
                                        haptics.tap()
                                        searchOpen = false
                                        searchQuery = ""
                                    }
                                )
                                .padding(horizontal = 6.dp, vertical = 10.dp),
                            style = TextStyle(fontSize = 14.sp, color = Color.White)
                        )
                    }
                    if (searchQuery.isNotBlank()) {
                        Spacer(Modifier.height(8.dp))
                        if (searchMatches.isEmpty()) {
                            BasicText(
                                text = "没有找到匹配内容",
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 10.dp),
                                style = TextStyle(
                                    fontSize = 12.5.sp,
                                    color = Color.White.copy(alpha = 0.6f)
                                )
                            )
                        } else {
                            LazyColumn(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(max = 330.dp)
                            ) {
                                itemsIndexed(searchMatches) { _, item ->
                                    val blockIndex = item.first
                                    val snippet = item.second
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable(
                                                interactionSource = remember { MutableInteractionSource() },
                                                indication = null,
                                                onClick = {
                                                    haptics.snap()
                                                    if (showPdf && pdfIndex != null) {
                                                        val targetAnchor = parsed?.blocks?.getOrNull(blockIndex)?.anchor
                                                        val target = pdfIndex.resolve(targetAnchor, null)
                                                        if (target != null) {
                                                            val maxPage = (pdfIndex.pageCount - 1).coerceAtLeast(0)
                                                            pdfPage = (target.first - 1).coerceIn(0, maxPage)
                                                            pdfFlashNorm = target.second
                                                            if (target.second != null) pdfFlashNonce++
                                                        }
                                                    } else {
                                                        jumpToBlock(blockIndex)
                                                    }
                                                    searchOpen = false
                                                    searchQuery = ""
                                                    chromeVisible = true
                                                }
                                            )
                                            .padding(horizontal = 6.dp, vertical = 10.dp)
                                    ) {
                                        BasicText(
                                            text = snippet,
                                            style = TextStyle(
                                                fontSize = 13.sp,
                                                lineHeight = 19.sp,
                                                color = Color.White.copy(alpha = 0.86f)
                                            ),
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    Box(
                                        Modifier
                                            .fillMaxWidth()
                                            .height(1.dp)
                                            .background(Color.White.copy(alpha = 0.08f))
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CurlTurnView(
    progress: Float,
    underPage: BookPage,
    curledPage: BookPage,
    direction: Int,
    typography: ReaderTypography,
    theme: PaperTheme,
    topPad: Dp,
    bottomPad: Dp,
    horizontalPad: Dp = 24.dp,
    bookAnnotation: BookAnnotationContext? = null,
    modifier: Modifier = Modifier
) {
    val densityScope = LocalDensity.current
    BoxWithConstraints(modifier = modifier.fillMaxSize().clipToBounds()) {
        val w = with(densityScope) { maxWidth.toPx() }.coerceAtLeast(1f)
        val h = with(densityScope) { maxHeight.toPx() }.coerceAtLeast(1f)
        val rollW = with(densityScope) { 64.dp.toPx() }
        val center = if (direction == 1) {
            w + rollW / 2f - progress * (w + rollW)
        } else {
            -rollW / 2f + progress * (w + rollW)
        }
        val clipW = center.coerceIn(0f, w)

        // Underlying page (next page when going forward, current page when going backward)
        BookPageView(
            page = underPage,
            typography = typography,
            theme = theme,
            flashAnchor = null,
            flashNonce = 0,
            topPad = topPad,
            bottomPad = bottomPad,
            horizontalPad = horizontalPad,
            bookAnnotation = bookAnnotation,
            modifier = Modifier.fillMaxSize()
        )

        // Shadow cast by the curling page onto the underlying page
        Box(
            Modifier
                .fillMaxSize()
                .drawBehind {
                    val start = center + rollW / 2f
                    if (start < size.width) {
                        val shadowW = 76.dp.toPx()
                        val end = (start + shadowW).coerceAtMost(size.width)
                        drawRect(
                            brush = Brush.horizontalGradient(
                                colors = listOf(
                                    Color.Black.copy(alpha = 0.32f),
                                    Color.Black.copy(alpha = 0.12f),
                                    Color.Transparent
                                ),
                                startX = start,
                                endX = end
                            ),
                            topLeft = Offset(start.coerceAtLeast(0f), 0f),
                            size = Size((end - start).coerceAtLeast(0f), size.height)
                        )
                    }
                }
        )

        // Curled page clipped to the left of the roll cylinder
        if (clipW > 0f) {
            Box(
                Modifier
                    .fillMaxSize()
                    .drawWithContent {
                        val path = Path().apply {
                            addRect(Rect(0f, 0f, clipW, size.height))
                        }
                        clipPath(path) {
                            this@drawWithContent.drawContent()
                        }
                        if (clipW < size.width) {
                            val shadeW = 58.dp.toPx()
                            val left = (clipW - shadeW).coerceAtLeast(0f)
                            drawRect(
                                brush = Brush.horizontalGradient(
                                    colors = listOf(
                                        Color.Transparent,
                                        Color.Black.copy(alpha = 0.26f)
                                    ),
                                    startX = left,
                                    endX = clipW
                                ),
                                topLeft = Offset(left, 0f),
                                size = Size((clipW - left).coerceAtLeast(0f), size.height)
                            )
                        }
                    }
            ) {
                BookPageView(
                    page = curledPage,
                    typography = typography,
                    theme = theme,
                    flashAnchor = null,
                    flashNonce = 0,
                    topPad = topPad,
                    bottomPad = bottomPad,
                    horizontalPad = horizontalPad,
                    bookAnnotation = bookAnnotation,
                    modifier = Modifier.fillMaxSize()
                )
            }
        }

        // Page-roll cylinder with curved light/shadow shading
        Canvas(Modifier.fillMaxSize()) {
            val x0 = center - rollW / 2f
            val x1 = center + rollW / 2f
            if (x1 > 0f && x0 < size.width) {
                val left = x0.coerceAtLeast(0f)
                val right = x1.coerceAtMost(size.width)
                if (right > left) {
                    val darkEdge = Color.Black.copy(alpha = 0.42f)
                    val darkPaper = blendColors(theme.bgEnd, Color.Black, 0.22f)
                    val lightPaper = blendColors(theme.bgStart, Color.White, 0.32f)
                    drawRect(
                        brush = Brush.horizontalGradient(
                            colors = listOf(
                                darkEdge,
                                darkPaper,
                                lightPaper,
                                theme.bgEnd,
                                darkEdge
                            ),
                            startX = x0,
                            endX = x1
                        ),
                        topLeft = Offset(left, 0f),
                        size = Size(right - left, size.height)
                    )
                    val topShade = 30.dp.toPx()
                    drawRect(
                        brush = Brush.verticalGradient(
                            colors = listOf(Color.Black.copy(alpha = 0.32f), Color.Transparent),
                            startY = 0f,
                            endY = topShade
                        ),
                        topLeft = Offset(left, 0f),
                        size = Size(right - left, topShade)
                    )
                    drawRect(
                        brush = Brush.verticalGradient(
                            colors = listOf(Color.Transparent, Color.Black.copy(alpha = 0.32f)),
                            startY = size.height - topShade,
                            endY = size.height
                        ),
                        topLeft = Offset(left, size.height - topShade),
                        size = Size(right - left, topShade)
                    )
                    val highlightX = center.coerceIn(0f, size.width)
                    drawLine(
                        color = Color.White.copy(alpha = 0.26f),
                        start = Offset(highlightX, 0f),
                        end = Offset(highlightX, size.height),
                        strokeWidth = 1.5.dp.toPx()
                    )
                }
            }
        }
    }
}

@Composable
private fun BookPageView(
    page: BookPage,
    typography: ReaderTypography,
    theme: PaperTheme,
    flashAnchor: String?,
    flashSpans: List<TextSpan> = emptyList(),
    flashNonce: Int,
    topPad: Dp,
    bottomPad: Dp,
    horizontalPad: Dp = 24.dp,
    bookAnnotation: BookAnnotationContext? = null,
    modifier: Modifier = Modifier
) {
    val penMode = LocalPenMode.current
    val inkVisible = LocalInkVisible.current
    val pageKey = pageKeyOf(page)
    val pageIndex = bookAnnotation?.pageKeyToIndex?.get(pageKey)
    val pageBody: @Composable BoxScope.() -> Unit = {
        PaperBackground(theme, Modifier.matchParentSize())
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = horizontalPad)
                .padding(top = topPad, bottom = bottomPad)
        ) {
            page.segments.forEach { segment ->
                SegmentView(
                    segment = segment,
                    typography = typography,
                    theme = theme,
                    flashAnchor = flashAnchor,
                    flashSpans = flashSpans,
                    flashNonce = flashNonce,
                    bookAnnotation = bookAnnotation
                )
            }
        }
    }
    Box(modifier = modifier.fillMaxSize().clipToBounds()) {
        if (inkVisible && bookAnnotation != null && pageIndex != null) {
            // 墨迹层作为页面内容的父容器：输入挂在父节点上，页面内容/翻页手势仍能收到事件
            InkCanvasLayer(
                scope = AnnotationScope.BOOK,
                targetId = bookAnnotation.bookId,
                anchor = pageKey,
                blockIndex = page.firstBlockIndex,
                fallbackPage = pageIndex,
                interactive = penMode,
                content = pageBody
            )
        } else {
            Box(modifier = Modifier.matchParentSize(), content = pageBody)
        }
    }
}

@Composable
private fun SegmentView(
    segment: PageSegment,
    typography: ReaderTypography,
    theme: PaperTheme,
    flashAnchor: String?,
    flashSpans: List<TextSpan> = emptyList(),
    flashNonce: Int,
    bookAnnotation: BookAnnotationContext? = null
) {
    val spanHit = flashSpans.firstOrNull { span ->
        span.anchor == segment.anchor &&
            span.end > segment.blockOffset &&
            span.start < segment.blockOffset + segment.text.length
    }
    val localStart = spanHit?.let {
        (it.start - segment.blockOffset).coerceIn(0, segment.text.length)
    } ?: 0
    val localEnd = spanHit?.let {
        (it.end - segment.blockOffset).coerceIn(0, segment.text.length)
    } ?: 0
    val hasRange = spanHit != null && localEnd > localStart
    val flashing = hasRange || (flashSpans.isEmpty() && flashAnchor != null && segment.anchor == flashAnchor)
    val glow = remember { Animatable(0f) }
    LaunchedEffect(flashing, flashNonce) {
        if (flashing) {
            glow.snapTo(0f)
            repeat(4) {
                glow.animateTo(1f, tween(170, easing = FastOutSlowInEasing))
                glow.animateTo(0f, tween(250, easing = FastOutSlowInEasing))
            }
        } else if (glow.value > 0f) {
            glow.animateTo(0f, tween(200))
        }
    }
    val gap = segmentTopGap(segment.kind, segment.isContinuation)
    val style = readerSegmentStyle(
        kind = segment.kind,
        typography = typography,
        color = if (segment.kind == SegmentKind.QUOTE) theme.secondaryText else theme.textColor
    )
    val markerStyle = readerSegmentStyle(
        kind = SegmentKind.PARAGRAPH,
        typography = typography,
        color = theme.accent
    ).copy(fontWeight = FontWeight.Bold)

    val highlight = if (theme.isDark) {
        theme.accent.copy(alpha = 0.22f * glow.value)
    } else {
        Color(0xFFE39A2D).copy(alpha = 0.30f * glow.value)
    }
    val border = if (theme.isDark) {
        theme.accent.copy(alpha = 0.85f * glow.value)
    } else {
        Color(0xFFD58B22).copy(alpha = 0.85f * glow.value)
    }
    val baseText = inlineMarkdown(segment.text)
    val contentText = if (hasRange && glow.value > 0.01f) {
        buildAnnotatedString {
            append(baseText)
            addStyle(SpanStyle(background = highlight), localStart, localEnd)
        }
    } else {
        baseText
    }
    val highlightModifier = Modifier.drawBehind {
        if (glow.value > 0.01f) {
            val expandX = 5.dp.toPx()
            val expandY = 3.dp.toPx()
            drawRoundRect(
                color = highlight,
                topLeft = Offset(-expandX, -expandY),
                size = Size(size.width + expandX * 2, size.height + expandY * 2),
                cornerRadius = CornerRadius(7.dp.toPx())
            )
            drawRoundRect(
                color = border,
                topLeft = Offset(-expandX, -expandY),
                size = Size(size.width + expandX * 2, size.height + expandY * 2),
                cornerRadius = CornerRadius(7.dp.toPx()),
                style = Stroke(width = 1.2.dp.toPx())
            )
        }
    }
    val blockHighlightModifier = if (hasRange) Modifier else highlightModifier

    val penMode = LocalPenMode.current
    val textMarkController = LocalTextMarkController.current
    val segmentMarks = remember(bookAnnotation, segment) {
        mapBlockMarks(
            marks = bookAnnotation?.marks.orEmpty(),
            blockIndex = segment.blockIndex,
            blockOffset = segment.blockOffset,
            length = segment.text.length
        )
    }
    val selectable = !penMode && textMarkController != null && bookAnnotation != null
    val selectionAnchor = segment.anchor ?: ""
    val markModifier = Modifier.fillMaxWidth().then(blockHighlightModifier)
    val textMarkParams = TextMarkParams(
        marks = segmentMarks,
        selectable = selectable,
        selectionScope = AnnotationScope.BOOK,
        selectionTargetId = bookAnnotation?.bookId,
        selectionAnchor = selectionAnchor,
        selectionBlockIndex = segment.blockIndex,
        blockOffset = segment.blockOffset
    )

    Box(Modifier.fillMaxWidth().padding(top = gap)) {
        when (segment.kind) {
            SegmentKind.BULLET, SegmentKind.ORDERED -> {
                Row(
                    modifier = Modifier.fillMaxWidth().then(blockHighlightModifier),
                    verticalAlignment = Alignment.Top
                ) {
                    BasicText(
                        text = segment.marker ?: "•",
                        modifier = Modifier.width(22.dp),
                        style = markerStyle
                    )
                    SegmentText(
                        text = contentText,
                        style = style,
                        modifier = Modifier.weight(1f),
                        params = textMarkParams
                    )
                }
            }

            SegmentKind.QUOTE -> {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(IntrinsicSize.Min)
                        .then(blockHighlightModifier)
                ) {
                    Box(
                        modifier = Modifier
                            .width(3.dp)
                            .fillMaxHeight()
                            .clip(RoundedCornerShape(2.dp))
                            .background(theme.accent.copy(alpha = 0.55f))
                    )
                    Spacer(Modifier.width(11.dp))
                    SegmentText(
                        text = contentText,
                        style = style,
                        modifier = Modifier.weight(1f),
                        params = textMarkParams
                    )
                }
            }

            else -> {
                SegmentText(
                    text = contentText,
                    style = style,
                    modifier = markModifier,
                    params = textMarkParams
                )
            }
        }
    }
}

/** 段落文本标注参数 */
private data class TextMarkParams(
    val marks: List<TextMarkUi>,
    val selectable: Boolean,
    val selectionScope: String,
    val selectionTargetId: String?,
    val selectionAnchor: String,
    val selectionBlockIndex: Int,
    val blockOffset: Int
)

@Composable
private fun SegmentText(
    text: AnnotatedString,
    style: TextStyle,
    modifier: Modifier,
    params: TextMarkParams
) {
    MarkedText(
        text = text,
        style = style,
        modifier = modifier,
        marks = params.marks,
        selectable = params.selectable,
        selectionScope = params.selectionScope,
        selectionTargetId = params.selectionTargetId,
        selectionAnchor = params.selectionAnchor,
        selectionBlockIndex = params.selectionBlockIndex,
        blockOffset = params.blockOffset
    )
}

@Composable
private fun ReaderPenToggleButton(
    active: Boolean,
    onClick: () -> Unit
) {
    val haptics = rememberHaptics()
    Box(
        modifier = Modifier
            .size(42.dp)
            .clip(CircleShape)
            .background(if (active) Color(0xFFD3924A) else Color.Transparent)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = {
                    haptics.tap()
                    onClick()
                }
            ),
        contentAlignment = Alignment.Center
    ) {
        BasicText(
            text = "笔",
            style = TextStyle(
                fontFamily = AppFont,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                color = if (active) ChromeDark else Color.White
            )
        )
    }
}

@Composable
private fun ReaderPdfToggleButton(
    active: Boolean,
    onClick: () -> Unit
) {
    val haptics = rememberHaptics()
    val shape = RoundedCornerShape(9.dp)
    Box(
        modifier = Modifier
            .size(38.dp)
            .clip(shape)
            .background(if (active) Blue else Color.Transparent)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = {
                    haptics.tap()
                    onClick()
                }
            ),
        contentAlignment = Alignment.Center
    ) {
        BasicText(
            text = "PDF",
            style = TextStyle(
                fontFamily = AppFont,
                fontSize = 11.sp,
                fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                color = if (active) Color.White else Color.White.copy(alpha = 0.62f)
            )
        )
    }
}

@Composable
private fun ReaderIconButton(
    iconRes: Int,
    description: String,
    onClick: () -> Unit
) {
    val haptics = rememberHaptics()
    Box(
        modifier = Modifier
            .size(42.dp)
            .clip(CircleShape)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = {
                    haptics.tap()
                    onClick()
                }
            ),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            painter = painterResource(iconRes),
            contentDescription = description,
            tint = Color.White,
            modifier = Modifier.size(19.dp)
        )
    }
}

@Composable
private fun ChapterButton(
    label: String,
    enabled: Boolean,
    onClick: () -> Unit
) {
    val haptics = rememberHaptics()
    BasicText(
        text = label,
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .clickable(
                enabled = enabled,
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = {
                    haptics.snap()
                    onClick()
                }
            )
            .padding(horizontal = 6.dp, vertical = 8.dp),
        style = TextStyle(
            fontSize = 12.5.sp,
            color = Color.White.copy(alpha = if (enabled) 0.88f else 0.30f),
            fontWeight = FontWeight.Medium
        )
    )
}

@Composable
private fun ReaderSlider(
    progress: Float,
    onSeek: (Float) -> Unit,
    modifier: Modifier = Modifier,
    trackColor: Color = Color.White.copy(alpha = 0.28f),
    activeColor: Color = Color.White
) {
    var dragValue by remember { mutableStateOf<Float?>(null) }
    val haptics = rememberHaptics()
    val shown = (dragValue ?: progress).coerceIn(0f, 1f)
    Box(
        modifier = modifier
            .height(30.dp)
            .pointerInput(Unit) {
                detectTapGestures { offset ->
                    val w = size.width.toFloat().coerceAtLeast(1f)
                    haptics.tick()
                    onSeek((offset.x / w).coerceIn(0f, 1f))
                }
            }
            .pointerInput(Unit) {
                detectHorizontalDragGestures(
                    onDragStart = { offset ->
                        val w = size.width.toFloat().coerceAtLeast(1f)
                        dragValue = (offset.x / w).coerceIn(0f, 1f)
                    },
                    onHorizontalDrag = { change, _ ->
                        val w = size.width.toFloat().coerceAtLeast(1f)
                        dragValue = (change.position.x / w).coerceIn(0f, 1f)
                        change.consume()
                    },
                    onDragEnd = {
                        dragValue?.let {
                            haptics.tick()
                            onSeek(it)
                        }
                        dragValue = null
                    },
                    onDragCancel = { dragValue = null }
                )
            }
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val cy = size.height / 2f
            val startX = 8.dp.toPx()
            val endX = size.width - 8.dp.toPx()
            val usable = (endX - startX).coerceAtLeast(1f)
            drawLine(
                color = trackColor,
                start = Offset(startX, cy),
                end = Offset(endX, cy),
                strokeWidth = 2.dp.toPx(),
                cap = androidx.compose.ui.graphics.StrokeCap.Round
            )
            val thumbX = startX + usable * shown
            drawLine(
                color = activeColor,
                start = Offset(startX, cy),
                end = Offset(thumbX, cy),
                strokeWidth = 2.dp.toPx(),
                cap = androidx.compose.ui.graphics.StrokeCap.Round
            )
            drawCircle(
                color = activeColor,
                radius = 6.5.dp.toPx(),
                center = Offset(thumbX, cy)
            )
        }
    }
}

@Composable
private fun RowScope.ReaderToolItem(
    iconRes: Int,
    label: String,
    active: Boolean,
    onClick: () -> Unit
) {
    val haptics = rememberHaptics()
    Column(
        modifier = Modifier
            .weight(1f)
            .fillMaxHeight()
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = {
                    haptics.tap()
                    onClick()
                }
            ),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(
            painter = painterResource(iconRes),
            contentDescription = label,
            tint = Color.White.copy(alpha = if (active) 1f else 0.82f),
            modifier = Modifier.size(20.dp)
        )
        Spacer(Modifier.height(4.dp))
        BasicText(
            text = label,
            style = TextStyle(
                fontFamily = AppFont,
                fontSize = 10.5.sp,
                fontWeight = FontWeight.Medium,
                color = Color.White.copy(alpha = if (active) 1f else 0.72f)
            )
        )
    }
}

@Composable
private fun RowScope.ReaderToolTextItem(
    text: String,
    label: String,
    active: Boolean,
    onClick: () -> Unit
) {
    val haptics = rememberHaptics()
    Column(
        modifier = Modifier
            .weight(1f)
            .fillMaxHeight()
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = {
                    haptics.tap()
                    onClick()
                }
            ),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        BasicText(
            text = text,
            style = TextStyle(
                fontSize = 19.sp,
                fontWeight = FontWeight.Medium,
                color = Color.White.copy(alpha = if (active) 1f else 0.82f)
            )
        )
        Spacer(Modifier.height(3.dp))
        BasicText(
            text = label,
            style = TextStyle(
                fontFamily = AppFont,
                fontSize = 10.5.sp,
                fontWeight = FontWeight.Medium,
                color = Color.White.copy(alpha = if (active) 1f else 0.72f)
            )
        )
    }
}

@Composable
private fun TocDrawer(
    toc: List<TocEntry>?,
    currentBlockIndex: Int,
    pageForBlock: (Int) -> Int?,
    theme: PaperTheme,
    onSelectBlock: (Int) -> Unit,
    onDismiss: () -> Unit
) {
    val entries = toc ?: emptyList()
    val surface = if (theme.isDark) Color(0xFF1A1B1F) else Color(0xFFF7F2E7)
    val ink = if (theme.isDark) Color(0xFFDAD6CC) else Color(0xFF2E2418)
    val muted = if (theme.isDark) Color(0xFF8B877E) else Color(0xFF877966)
    val accent = if (theme.isDark) Color(0xFFE0A760) else Color(0xFFBE7630)
    val activeIndex = entries.indexOfLast { it.blockIndex <= currentBlockIndex }
    val haptics = rememberHaptics()
    val listState = rememberLazyListState(
        initialFirstVisibleItemIndex = (activeIndex - 2).coerceAtLeast(0)
    )

    val drawerWidth = minOf(LocalConfiguration.current.screenWidthDp.dp * 0.88f, 420.dp)
    val densityScope = LocalDensity.current
    val drawerWidthPx = with(densityScope) { drawerWidth.toPx() }
    val scope = rememberCoroutineScope()
    var dragX by remember { mutableFloatStateOf(0f) }
    var animJob by remember { mutableStateOf<Job?>(null) }
    val velocityTracker = remember { VelocityTracker() }
    val dismissThreshold = drawerWidthPx * 0.26f
    fun settleDrawer(target: Float, durationMs: Int, onDone: () -> Unit = {}) {
        animJob?.cancel()
        animJob = scope.launch {
            val start = dragX
            if (start != target) {
                animate(
                    initialValue = start,
                    targetValue = target,
                    animationSpec = tween(durationMs, easing = FastOutSlowInEasing)
                ) { value, _ -> dragX = value }
            }
            onDone()
        }
    }
    Column(
        modifier = Modifier
            .offset { IntOffset(dragX.roundToInt(), 0) }
            .pointerInput(Unit) {
                detectHorizontalDragGestures(
                    onDragStart = {
                        animJob?.cancel()
                        velocityTracker.resetTracking()
                    },
                    onHorizontalDrag = { change, dragAmount ->
                        change.consume()
                        velocityTracker.addPosition(change.uptimeMillis, change.position)
                        dragX = (dragX + dragAmount).coerceIn(-drawerWidthPx, 0f)
                    },
                    onDragEnd = {
                        val vx = velocityTracker.calculateVelocity().x
                        if (dragX < -dismissThreshold || vx < -700f) {
                            settleDrawer(-drawerWidthPx, 130) { onDismiss() }
                        } else {
                            settleDrawer(0f, 180)
                        }
                    },
                    onDragCancel = { settleDrawer(0f, 180) }
                )
            }
            .fillMaxHeight()
            .width(drawerWidth)
            .background(surface)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = {}
            )
            .padding(top = 12.dp)
    ) {
        Spacer(Modifier.statusBarsPadding())
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(
                    painter = painterResource(R.drawable.ic_ip_list),
                    contentDescription = "目录",
                    tint = accent,
                    modifier = Modifier.size(22.dp)
                )
                Spacer(Modifier.height(5.dp))
                Box(
                    Modifier
                        .size(width = 16.dp, height = 3.dp)
                        .clip(RoundedCornerShape(99.dp))
                        .background(accent)
                )
            }
            Spacer(Modifier.width(12.dp))
            BasicText(
                text = "目录",
                modifier = Modifier.weight(1f),
                style = TextStyle(
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    color = ink
                )
            )
            BasicText(
                text = "${entries.size} 章",
                style = TextStyle(fontFamily = AppFont, fontSize = 12.sp, color = muted)
            )
        }
        Box(
            Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(ink.copy(alpha = 0.08f))
        )
        if (entries.isEmpty()) {
            BasicText(
                text = "本书没有识别到目录标题",
                modifier = Modifier.padding(18.dp),
                style = TextStyle(fontFamily = AppFont, fontSize = 14.sp, color = muted)
            )
        } else {
            LazyColumn(state = listState, modifier = Modifier.fillMaxSize()) {
                itemsIndexed(entries) { index, entry ->
                    val active = index == activeIndex
                    val indent = ((entry.level - 1).coerceIn(0, 3) * 14) + 18
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                                onClick = {
                                    haptics.snap()
                                    onSelectBlock(entry.blockIndex)
                                }
                            )
                            .padding(
                                start = indent.dp,
                                end = 18.dp,
                                top = if (entry.level <= 2) 13.dp else 10.dp,
                                bottom = if (entry.level <= 2) 13.dp else 10.dp
                            ),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        BasicText(
                            text = entry.title,
                            modifier = Modifier.weight(1f),
                            style = TextStyle(
                                fontSize = when (entry.level) {
                                    1 -> 15.sp
                                    2 -> 14.sp
                                    else -> 12.5.sp
                                },
                                lineHeight = when (entry.level) {
                                    1 -> 21.sp
                                    2 -> 20.sp
                                    else -> 18.sp
                                },
                                fontWeight = when {
                                    entry.level == 1 -> FontWeight.Bold
                                    entry.level == 2 -> FontWeight.SemiBold
                                    else -> FontWeight.Normal
                                },
                                color = if (active) accent else ink.copy(
                                    alpha = when (entry.level) {
                                        1 -> 0.95f
                                        2 -> 0.85f
                                        else -> 0.68f
                                    }
                                )
                            ),
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        val page = pageForBlock(entry.blockIndex)
                        if (page != null) {
                            Spacer(Modifier.width(10.dp))
                            BasicText(
                                text = page.toString(),
                                style = TextStyle(
                                    fontFamily = AppFont,
                                    fontSize = 12.sp,
                                    color = if (active) accent else muted
                                )
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun FontSheet(
    prefs: ReaderPrefs,
    onUpdate: (ReaderPrefs) -> Unit,
    onOpenMore: () -> Unit
) {
    val compact = prefs.lineSpacing < 1.6f
    val standard = prefs.lineSpacing >= 1.6f && prefs.lineSpacing < 1.85f
    val loose = prefs.lineSpacing >= 1.85f
    val haptics = rememberHaptics()
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(PanelBackground)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = {}
            )
            .padding(horizontal = 16.dp)
            .padding(top = 18.dp)
            .navigationBarsPadding()
            .padding(bottom = 14.dp),
        verticalArrangement = Arrangement.spacedBy(13.dp)
    ) {
        SheetRow(label = "字号") {
            SheetPill(
                label = "小",
                selected = false,
                enabled = prefs.fontSize > 14.1f,
                modifier = Modifier.weight(1f),
                onClick = { onUpdate(prefs.copy(fontSize = (prefs.fontSize - 1f).coerceIn(14f, 24f))) }
            )
            SheetPill(
                label = "大",
                selected = false,
                enabled = prefs.fontSize < 23.9f,
                modifier = Modifier.weight(1f),
                onClick = { onUpdate(prefs.copy(fontSize = (prefs.fontSize + 1f).coerceIn(14f, 24f))) }
            )
        }
        SheetRow(label = "字体") {
            ReaderFont.entries.forEach { item ->
                SheetPill(
                    label = item.label,
                    selected = prefs.fontFamilyId == item.id,
                    modifier = Modifier.weight(1f),
                    onClick = { onUpdate(prefs.copy(fontFamilyId = item.id)) }
                )
            }
        }
        SheetRow(label = "排版") {
            SheetPill(
                label = "紧凑",
                selected = compact,
                modifier = Modifier.weight(1f),
                onClick = { onUpdate(prefs.copy(lineSpacing = 1.5f)) }
            )
            SheetPill(
                label = "标准",
                selected = standard,
                modifier = Modifier.weight(1f),
                onClick = { onUpdate(prefs.copy(lineSpacing = 1.75f)) }
            )
            SheetPill(
                label = "宽松",
                selected = loose,
                modifier = Modifier.weight(1f),
                onClick = { onUpdate(prefs.copy(lineSpacing = 1.95f)) }
            )
        }
        SheetRow(label = "背景") {
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically
            ) {
                PaperTheme.entries.forEach { item ->
                    val selected = prefs.themeId == item.id
                    Box(
                        modifier = Modifier
                            .padding(end = 9.dp)
                            .size(30.dp)
                            .clip(CircleShape)
                            .background(Brush.linearGradient(listOf(item.bgStart, item.bgEnd)))
                            .border(
                                width = if (selected) 2.dp else 1.dp,
                                color = if (selected) Color(PanelAccent.toLong()) else Color.White.copy(alpha = 0.25f),
                                shape = CircleShape
                            )
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                                onClick = {
                                    haptics.tap()
                                    val update = if (item.id == "night") {
                                        prefs.copy(themeId = "night")
                                    } else {
                                        prefs.copy(themeId = item.id, dayThemeId = item.id)
                                    }
                                    onUpdate(update)
                                }
                            )
                    )
                }
                SheetPill(
                    label = "更多",
                    selected = false,
                    modifier = Modifier.weight(1f),
                    onClick = onOpenMore
                )
            }
        }
    }
}

@Composable
private fun MoreSheet(
    book: Book,
    prefs: ReaderPrefs,
    unitNumber: Int,
    totalUnits: Int,
    unitLabel: String,
    percent: Int,
    onUpdate: (ReaderPrefs) -> Unit,
    onOpenFont: () -> Unit
) {
    val haptics = rememberHaptics()
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(PanelBackground)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = {}
            )
            .padding(horizontal = 16.dp)
            .padding(top = 16.dp)
            .navigationBarsPadding()
            .padding(bottom = 12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            BookCover(
                book = book,
                modifier = Modifier.width(46.dp).height(64.dp),
                compact = true
            )
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                BasicText(
                    text = book.title,
                    style = TextStyle(
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White
                    ),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(4.dp))
                BasicText(
                    text = book.subtitle.ifBlank { book.author },
                    style = TextStyle(
                        fontSize = 11.5.sp,
                        color = Color.White.copy(alpha = 0.55f)
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        Spacer(Modifier.height(14.dp))
        Box(Modifier.fillMaxWidth().height(1.dp).background(Color.White.copy(alpha = 0.09f)))
        Spacer(Modifier.height(8.dp))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(46.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_ip_refresh),
                contentDescription = null,
                tint = Color.White.copy(alpha = 0.86f),
                modifier = Modifier.size(18.dp)
            )
            Spacer(Modifier.width(12.dp))
            BasicText(
                text = "翻页方式",
                style = TextStyle(fontSize = 14.sp, color = Color.White.copy(alpha = 0.92f))
            )
            Spacer(Modifier.weight(1f))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                PageTurnStyle.entries.forEach { style ->
                    val selected = prefs.pageTurnId == style.id
                    val shortLabel = when (style) {
                        PageTurnStyle.SIMULATION -> "仿真"
                        PageTurnStyle.COVER -> "覆盖"
                        PageTurnStyle.SCROLL -> "滚动"
                    }
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(99.dp))
                            .background(
                                if (selected) Color.White.copy(alpha = 0.14f) else Color.White.copy(alpha = 0.04f)
                            )
                            .border(
                                width = 1.dp,
                                color = if (selected) Color(PanelAccent.toLong()) else Color.White.copy(alpha = 0.18f),
                                shape = RoundedCornerShape(99.dp)
                            )
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                                onClick = {
                                    haptics.tap()
                                    onUpdate(prefs.copy(pageTurnId = style.id))
                                }
                            )
                            .padding(horizontal = 11.dp, vertical = 6.dp)
                    ) {
                        BasicText(
                            text = shortLabel,
                            style = TextStyle(
                                fontSize = 11.5.sp,
                                color = if (selected) Color(PanelAccent.toLong()) else Color.White.copy(alpha = 0.72f)
                            )
                        )
                    }
                }
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(46.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_ip_book_open),
                contentDescription = null,
                tint = Color.White.copy(alpha = 0.86f),
                modifier = Modifier.size(18.dp)
            )
            Spacer(Modifier.width(12.dp))
            BasicText(
                text = "阅读进度",
                style = TextStyle(fontSize = 14.sp, color = Color.White.copy(alpha = 0.92f))
            )
            Spacer(Modifier.weight(1f))
            BasicText(
                text = "已读 $percent% · $unitLabel $unitNumber/$totalUnits",
                style = TextStyle(fontSize = 11.5.sp, color = Color.White.copy(alpha = 0.58f))
            )
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(46.dp)
                .clip(RoundedCornerShape(10.dp))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {
                        haptics.tap()
                        onOpenFont()
                    }
                ),
            verticalAlignment = Alignment.CenterVertically
        ) {
            BasicText(
                text = "Aa",
                style = TextStyle(
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Medium,
                    color = Color.White.copy(alpha = 0.86f)
                )
            )
            Spacer(Modifier.width(14.dp))
            BasicText(
                text = "字体与排版",
                modifier = Modifier.weight(1f),
                style = TextStyle(fontSize = 14.sp, color = Color.White.copy(alpha = 0.92f))
            )
            BasicText(
                text = "›",
                style = TextStyle(fontSize = 20.sp, color = Color.White.copy(alpha = 0.5f))
            )
        }
    }
}

@Composable
private fun SheetRow(
    label: String,
    content: @Composable RowScope.() -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        BasicText(
            text = label,
            modifier = Modifier.width(46.dp),
            style = TextStyle(fontSize = 13.sp, color = Color.White.copy(alpha = 0.58f))
        )
        Row(
            modifier = Modifier.weight(1f),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
            content = content
        )
    }
}

@Composable
private fun RowScope.SheetPill(
    label: String,
    selected: Boolean,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    onClick: () -> Unit
) {
    val haptics = rememberHaptics()
    Box(
        modifier = modifier
            .height(36.dp)
            .clip(RoundedCornerShape(99.dp))
            .background(
                if (selected) Color.White.copy(alpha = 0.13f) else Color.White.copy(alpha = 0.045f)
            )
            .border(
                width = 1.dp,
                color = if (selected) Color(PanelAccent.toLong()) else Color.White.copy(alpha = if (enabled) 0.22f else 0.10f),
                shape = RoundedCornerShape(99.dp)
            )
            .clickable(
                enabled = enabled,
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = {
                    haptics.tap()
                    onClick()
                }
            ),
        contentAlignment = Alignment.Center
    ) {
        BasicText(
            text = label,
            style = TextStyle(
                fontSize = 13.sp,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                color = if (selected) {
                    Color(PanelAccent.toLong())
                } else {
                    Color.White.copy(alpha = if (enabled) 0.88f else 0.34f)
                }
            )
        )
    }
}
