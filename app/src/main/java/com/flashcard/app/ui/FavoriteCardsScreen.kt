package com.flashcard.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.animate
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.flashcard.app.R
import com.flashcard.app.model.Book
import com.flashcard.app.model.Card
import com.flashcard.app.model.KnowledgeGraph
import com.flashcard.app.model.KnowledgeNode
import com.flashcard.app.model.TextSpan
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

private val FavoriteBg = Color(0xFFFBF2EF)
private val FavoriteRed = Color(0xFFD64545)
private val FavoriteSoft = Color(0xFFFBE3DE)
private val FavoriteMuted = Color(0xFF9A5B55)

@Composable
private fun FavoriteBackdrop(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val topRibbon = Path().apply {
            moveTo(w * 0.58f, -h * 0.03f)
            cubicTo(w * 0.78f, h * 0.04f, w * 0.68f, h * 0.15f, w * 1.04f, h * 0.20f)
        }
        drawPath(
            topRibbon,
            color = FavoriteSoft.copy(alpha = 0.75f),
            style = Stroke(width = 44.dp.toPx(), cap = StrokeCap.Round)
        )
        drawPath(
            topRibbon,
            color = FavoriteRed.copy(alpha = 0.055f),
            style = Stroke(width = 44.dp.toPx(), cap = StrokeCap.Round)
        )
        val topHighlight = Path().apply {
            moveTo(w * 0.66f, -h * 0.01f)
            cubicTo(w * 0.84f, h * 0.07f, w * 0.74f, h * 0.15f, w * 1.04f, h * 0.18f)
        }
        drawPath(
            topHighlight,
            color = Color.White.copy(alpha = 0.55f),
            style = Stroke(width = 5.dp.toPx(), cap = StrokeCap.Round)
        )
        val bottomRibbon = Path().apply {
            moveTo(-w * 0.08f, h * 0.72f)
            cubicTo(w * 0.18f, h * 0.66f, w * 0.10f, h * 0.86f, w * 0.36f, h * 1.04f)
        }
        drawPath(
            bottomRibbon,
            color = FavoriteSoft.copy(alpha = 0.6f),
            style = Stroke(width = 56.dp.toPx(), cap = StrokeCap.Round)
        )
        drawPath(
            bottomRibbon,
            color = FavoriteRed.copy(alpha = 0.045f),
            style = Stroke(width = 56.dp.toPx(), cap = StrokeCap.Round)
        )
        val bw = 74.dp.toPx()
        val bh = 168.dp.toPx()
        val bx = w - bw - 28.dp.toPx()
        val by = -18.dp.toPx()
        val ribbon = Path().apply {
            moveTo(bx, by)
            lineTo(bx + bw, by)
            lineTo(bx + bw, by + bh)
            lineTo(bx + bw / 2f, by + bh - 26.dp.toPx())
            lineTo(bx, by + bh)
            close()
        }
        drawPath(ribbon, color = FavoriteRed.copy(alpha = 0.04f))
        val smallRibbon = Path().apply {
            moveTo(-w * 0.04f, h * 0.28f)
            cubicTo(w * 0.12f, h * 0.34f, w * 0.05f, h * 0.46f, w * 0.20f, h * 0.52f)
        }
        drawPath(
            smallRibbon,
            color = FavoriteRed.copy(alpha = 0.035f),
            style = Stroke(width = 26.dp.toPx(), cap = StrokeCap.Round)
        )
    }
}

private class FavoriteSwipeState {
    var snapJob: Job? = null
    var snapTarget: Int = 0
    var dragOrigin: Int = 0
    var dragBase: Float = 0f
    var interruptedSnap: Boolean = false
}

/** 收藏专属回廊：保留卡片轮转与翻面，移除评分按钮和三种长按手势 */
@Composable
fun FavoriteCardsScreen(
    visible: Boolean,
    books: List<Book>,
    initialBookId: String,
    cards: List<Card>,
    mode: CarouselMode,
    cardSizeLevel: CardSizeLevel,
    clozeDefaultVisible: Boolean,
    layersDefaultCollapsed: Boolean,
    knowledge: KnowledgeGraph,
    masteredIds: Set<String>,
    onOpenNode: (KnowledgeNode) -> Unit,
    onOpenMindMap: () -> Unit,
    onOpenSource: (Card) -> Unit,
    onOpenConceptSource: (String, String?, String?, List<TextSpan>) -> Unit,
    backEnabled: Boolean = true,
    onClose: () -> Unit
) {
    val haptics = rememberHaptics()
    val scope = rememberCoroutineScope()
    var selectedBookId by remember { mutableStateOf(initialBookId) }
    val selectedBook = books.firstOrNull { it.id == selectedBookId } ?: books.firstOrNull()
    val bookCards = remember(cards, selectedBookId) { cards.filter { it.bookId == selectedBookId } }
    val n = bookCards.size
    val bookmarkedIds = remember(bookCards) { bookCards.map { it.id }.toSet() }
    val masteredIndices = remember(bookCards, masteredIds) {
        bookCards.mapIndexedNotNull { index, card ->
            if (card.id in masteredIds) index else null
        }.toSet()
    }

    var committedIndex by remember { mutableIntStateOf(0) }
    var dragSlides by remember { mutableFloatStateOf(0f) }
    val position = remember { Animatable(0f, Float.VectorConverter) }
    val swipe = remember { FavoriteSwipeState() }
    var flippedIndex by remember { mutableStateOf<Int?>(null) }
    var tocOpen by remember { mutableStateOf(false) }
    var bookMenuOpen by remember { mutableStateOf(false) }
    val centerIndex = if (n > 0) mod(committedIndex, n) else 0

    fun cancelSnap() {
        swipe.snapJob?.cancel()
        swipe.snapJob = null
    }

    fun snapTo(target: Int) {
        val spec = springFor(mode)
        val dragStart = dragSlides
        cancelSnap()
        committedIndex = target
        swipe.snapTarget = target
        swipe.snapJob = scope.launch {
            if (dragStart == 0f) {
                position.animateTo(target.toFloat(), spec)
            } else {
                coroutineScope {
                    launch { position.animateTo(target.toFloat(), spec) }
                    launch {
                        animate(
                            initialValue = dragStart,
                            targetValue = 0f,
                            animationSpec = spec
                        ) { value, _ -> dragSlides = value }
                    }
                }
            }
            dragSlides = 0f
        }
    }

    fun jumpPosition(target: Int) {
        cancelSnap()
        committedIndex = target
        swipe.snapTarget = target
        dragSlides = 0f
        swipe.snapJob = scope.launch { position.snapTo(target.toFloat()) }
    }

    fun beginSwipe() {
        val running = swipe.snapJob?.isActive == true
        swipe.interruptedSnap = running
        swipe.dragOrigin = if (running) swipe.snapTarget else position.value.roundToInt()
        swipe.dragBase = dragSlides
        cancelSnap()
    }

    fun endSwipe(direction: Int, visual: Float) {
        val target = when (direction) {
            1 -> swipe.dragOrigin + 1
            -1 -> swipe.dragOrigin - 1
            else -> if (swipe.interruptedSnap) swipe.dragOrigin else visual.roundToInt()
        }
        snapTo(target)
    }

    fun goToCard(targetIndex: Int) {
        if (n <= 0) return
        flippedIndex = null
        val base = if (swipe.snapJob?.isActive == true) {
            swipe.snapTarget
        } else {
            position.value.roundToInt()
        }
        val current = mod(base, n)
        var diff = mod(targetIndex, n) - current
        if (diff > n / 2) diff -= n
        if (diff < -n / 2) diff += n
        snapTo(base + diff)
    }

    LaunchedEffect(centerIndex) {
        if (flippedIndex != null && flippedIndex != centerIndex) {
            flippedIndex = null
        }
    }
    fun resetForBook() {
        cancelSnap()
        committedIndex = 0
        swipe.snapTarget = 0
        dragSlides = 0f
        flippedIndex = null
        tocOpen = false
        scope.launch { position.snapTo(0f) }
    }
    LaunchedEffect(visible) {
        if (visible) {
            selectedBookId = initialBookId
            resetForBook()
        } else {
            tocOpen = false
            bookMenuOpen = false
            flippedIndex = null
        }
    }
    BackHandler(enabled = visible && backEnabled) {
        if (tocOpen) {
            tocOpen = false
        } else {
            onClose()
        }
    }

    AnimatedVisibility(
        visible = visible,
        enter = pageEnterFromRight(),
        exit = pageExitToRight(),
        modifier = Modifier.fillMaxSize()
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(FavoriteBg)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {}
                )
        ) {
            FavoriteBackdrop(Modifier.fillMaxSize())
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(56.dp)
                        .padding(horizontal = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                                onClick = {
                                    haptics.tap()
                                    onClose()
                                }
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_ip_arrow_left),
                            contentDescription = "返回",
                            tint = Ink,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Spacer(Modifier.width(2.dp))
                    Column(Modifier.weight(1f)) {
                        Box {
                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable(
                                        interactionSource = remember { MutableInteractionSource() },
                                        indication = null,
                                        onClick = {
                                            haptics.tap()
                                            bookMenuOpen = true
                                        }
                                    ),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                BasicText(
                                    text = selectedBook?.title ?: "收藏",
                                    modifier = Modifier.weight(1f, fill = false),
                                    style = TextPageTitle,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Spacer(Modifier.width(5.dp))
                                Icon(
                                    painter = painterResource(R.drawable.ic_ip_down),
                                    contentDescription = "切换书籍",
                                    tint = FavoriteRed,
                                    modifier = Modifier.size(13.dp)
                                )
                            }
                            DropdownMenu(
                                expanded = bookMenuOpen,
                                onDismissRequest = { bookMenuOpen = false },
                                modifier = Modifier.background(Color.White)
                            ) {
                                books.forEach { book ->
                                    DropdownMenuItem(
                                        onClick = {
                                            haptics.tap()
                                            bookMenuOpen = false
                                            if (book.id != selectedBookId) {
                                                selectedBookId = book.id
                                                resetForBook()
                                            }
                                        },
                                        text = {
                                            Row(
                                                modifier = Modifier.width(220.dp),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Column(Modifier.weight(1f)) {
                                                    BasicText(
                                                        text = book.title,
                                                        style = TextStyle(
                                                            fontFamily = AppFont,
                                                            fontSize = 14.5.sp,
                                                            lineHeight = 19.sp,
                                                            fontWeight = FontWeight.SemiBold,
                                                            color = Ink
                                                        ),
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                    if (book.subtitle.isNotBlank()) {
                                                        Spacer(Modifier.height(2.dp))
                                                        BasicText(
                                                            text = book.subtitle,
                                                            style = TextCaption,
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis
                                                        )
                                                    }
                                                }
                                                if (book.id == selectedBookId) {
                                                    Spacer(Modifier.width(6.dp))
                                                    Icon(
                                                        painter = painterResource(R.drawable.ic_ip_check),
                                                        contentDescription = "当前书籍",
                                                        tint = FavoriteRed,
                                                        modifier = Modifier.size(15.dp)
                                                    )
                                                }
                                            }
                                        }
                                    )
                                }
                            }
                        }
                        Spacer(Modifier.height(3.dp))
                        val centerCard = bookCards.getOrNull(centerIndex)
                        val subtitle = if (bookCards.isEmpty()) {
                            "目录"
                        } else {
                            centerCard?.chapter?.ifBlank { "目录" } ?: "目录"
                        }
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .clickable {
                                    haptics.tap()
                                    tocOpen = true
                                }
                                .padding(vertical = 1.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            BasicText(
                                text = subtitle,
                                modifier = Modifier.weight(1f, fill = false),
                                style = TextCaption.copy(color = FavoriteMuted),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(Modifier.width(3.dp))
                            Icon(
                                painter = painterResource(R.drawable.ic_ip_down),
                                contentDescription = "展开目录",
                                tint = FavoriteRed,
                                modifier = Modifier.size(11.dp)
                            )
                        }
                    }
                    if (n > 0) {
                        BasicText(
                            text = "${centerIndex + 1}/$n",
                            style = TextCaption.copy(
                                fontWeight = FontWeight.Medium,
                                color = FavoriteRed,
                                fontFeatureSettings = "tnum"
                            )
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                ) {
                    // 金色隶书“收藏”大字虚影，衬在标题与卡片之间的空白处
                    val ghostStyle = TextStyle(
                        fontFamily = LibianFont,
                        fontSize = 92.sp,
                        lineHeight = 96.sp,
                        brush = Brush.verticalGradient(
                            listOf(
                                Color(0xFFE2B45C).copy(alpha = 0.34f),
                                Color(0xFFC08A2E).copy(alpha = 0.10f)
                            )
                        )
                    )
                    Row(
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .offset(y = (-22).dp)
                    ) {
                        BasicText(text = "收", style = ghostStyle)
                        Spacer(Modifier.width(30.dp))
                        BasicText(text = "藏", style = ghostStyle)
                    }
                    if (bookCards.isEmpty()) {
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center
                        ) {
                            BasicText(
                                text = "本书暂无收藏",
                                style = TextStyle(
                                    fontFamily = AppFont,
                                    fontSize = 13.sp,
                                    color = FavoriteMuted
                                )
                            )
                        }
                    } else {
                        CarouselStage(
                            cards = bookCards,
                            position = position,
                            dragSlides = { dragSlides },
                            mode = mode,
                            flippedIndex = flippedIndex,
                            mastered = masteredIndices,
                            onDragStart = { beginSwipe() },
                            onDragSlides = { slides ->
                                dragSlides = (swipe.dragBase + slides).coerceIn(-1.5f, 1.5f)
                            },
                            onSwipeEnd = { direction, visual -> endSwipe(direction, visual) },
                            onTapCard = { idx ->
                                if (idx == centerIndex) {
                                    haptics.tap()
                                    flippedIndex = if (flippedIndex == idx) null else idx
                                } else {
                                    goToCard(idx)
                                }
                            },
                            onSourceTap = { idx ->
                                bookCards.getOrNull(idx)?.let(onOpenSource)
                            },
                            onConceptSourceTap = onOpenConceptSource,
                            knowledge = knowledge,
                            onOpenNode = onOpenNode,
                            onOpenMindMap = onOpenMindMap,
                            paperTint = Color(0xFFFFF6F3),
                            gesturesEnabled = !tocOpen,
                            previewMode = false,
                            longPressActionsEnabled = false,
                            bookmarkedIds = bookmarkedIds,
                            cardSize = cardSizeLevel,
                            clozeDefaultVisible = clozeDefaultVisible,
                            layersDefaultCollapsed = layersDefaultCollapsed,
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(bottom = cardSizeLevel.bottomPaddingDp.dp)
                        )
                    }
                }
            }

            CardTocDrawer(
                visible = tocOpen,
                mode = TocMode.PREVIEW,
                onModeChange = {},
                reviewItems = emptyList(),
                previewItems = emptyList(),
                currentCardId = bookCards.getOrNull(centerIndex)?.id,
                bookmarkedItems = bookCards,
                onSelectReview = {},
                onSelectPreview = {},
                onSelectBookmark = { card ->
                    val idx = bookCards.indexOfFirst { it.id == card.id }
                    if (idx >= 0) goToCard(idx)
                    tocOpen = false
                },
                bookmarksOnly = true,
                onDismiss = { tocOpen = false }
            )
        }
    }
}
