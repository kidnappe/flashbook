package com.flashcard.app.ui

import android.graphics.BitmapFactory
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.flashcard.app.R
import com.flashcard.app.core.content.ContentStore
import com.flashcard.app.core.content.DeletedBookSnapshot
import com.flashcard.app.core.sync.SyncIndicator
import com.flashcard.app.model.Book
import com.flashcard.app.model.Card
import com.flashcard.app.model.ExamScheduleStore
import com.flashcard.app.model.ExerciseItem
import com.flashcard.app.model.ReadingStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt

enum class ShelfOpenMode(val id: String) {
    READ("read"),
    CARDS("cards");

    companion object {
        fun fromId(id: String?): ShelfOpenMode =
            entries.firstOrNull { it.id == id } ?: READ
    }
}

private fun hexColor(value: String): Color =
    Color(("FF" + value.removePrefix("#")).toLong(16))

private data class PendingDelete(
    val snapshot: DeletedBookSnapshot,
    val title: String
)

private data class ShelfBookAction(
    val bookId: String,
    val fromCarousel: Boolean
)

/**
 * 上半部分书架排列：最近打开的书放在中间，其余已打开的书按打开先后
 * 交替排到左右两侧；未打开的书排在已打开的书之后。
 */
private fun arrangeShelfBooks(books: List<Book>, openHistory: List<String>): List<Book> {
    if (books.size <= 2) return books
    val byId = books.associateBy { it.id }
    val ordered = buildList {
        for (id in openHistory) byId[id]?.let { add(it) }
        for (book in books) if (book.id !in openHistory) add(book)
    }
    val n = ordered.size
    val center = (n - 1) / 2
    val slots = arrayOfNulls<Book>(n)
    slots[center] = ordered[0]
    var right = center + 1
    var left = center - 1
    var toRight = true
    for (i in 1 until n) {
        if (toRight && right < n) {
            slots[right++] = ordered[i]
        } else if (left >= 0) {
            slots[left--] = ordered[i]
        } else if (right < n) {
            slots[right++] = ordered[i]
        }
        toRight = !toRight
    }
    return slots.filterNotNull()
}

/** 内置真实封面图；未收录的书籍继续使用渐变封面 */
fun bookCoverRes(bookId: String): Int? = when (bookId) {
    "methodology" -> R.drawable.book_cover_methodology
    "marx_philosophy" -> R.drawable.book_cover_marx_philosophy
    "marx_political_economy" -> R.drawable.book_cover_marx_political_economy
    "socialism" -> R.drawable.book_cover_socialism
    "sociology" -> R.drawable.book_cover_sociology
    else -> null
}

/** 内容包自带的封面图（books/<id>/cover.jpg 等），导入内容包后立即可用 */
@Composable
fun contentCoverBitmap(bookId: String): ImageBitmap? {
    val context = LocalContext.current
    val store = remember(context) { ContentStore.get(context) }
    val revision by store.revision.collectAsState()
    return remember(bookId, revision) {
        runCatching {
            store.coverImageBytes(bookId)?.let { bytes ->
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
            }
        }.getOrNull()
    }
}

@Composable
fun BookCover(
    book: Book,
    modifier: Modifier = Modifier,
    compact: Boolean = false
) {
    val shape = RoundedCornerShape(if (compact) 8.dp else 11.dp)
    val coverRes = bookCoverRes(book.id)
    val packCover = contentCoverBitmap(book.id)
    if (packCover != null || coverRes != null) {
        Box(modifier = modifier.clip(shape)) {
            if (packCover != null) {
                Image(
                    bitmap = packCover,
                    contentDescription = book.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            } else if (coverRes != null) {
                Image(
                    painter = painterResource(coverRes),
                    contentDescription = book.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            }
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .drawBehind {
                        drawRect(
                            brush = Brush.horizontalGradient(
                                colors = listOf(Color.Black.copy(alpha = 0.14f), Color.Transparent),
                                startX = 0f,
                                endX = size.width * 0.1f
                            )
                        )
                        drawRect(
                            brush = Brush.verticalGradient(
                                colors = listOf(Color.White.copy(alpha = 0.09f), Color.Transparent),
                                startY = 0f,
                                endY = size.height * 0.09f
                            )
                        )
                    }
                    .border(0.6.dp, Color.Black.copy(alpha = 0.07f), shape)
            )
        }
        return
    }
    val start = hexColor(book.coverStart)
    val end = hexColor(book.coverEnd)
    val ink = hexColor(book.coverText)
    val spineWidth = if (compact) 7.dp else 10.dp
    val padStart = spineWidth + if (compact) 8.dp else 11.dp
    val padEnd = if (compact) 8.dp else 12.dp

    Box(
        modifier = modifier
            .clip(shape)
            .background(Brush.linearGradient(listOf(start, end)))
            .drawBehind {
                drawRect(
                    brush = Brush.linearGradient(
                        colors = listOf(Color.White.copy(alpha = 0.18f), Color.Transparent),
                        start = Offset(size.width, 0f),
                        end = Offset(0f, size.height * 0.75f)
                    )
                )
                drawCircle(
                    color = Color.White.copy(alpha = 0.055f),
                    radius = size.width * 0.62f,
                    center = Offset(size.width * 0.92f, size.height * 0.86f)
                )
            }
    ) {
        Box(
            modifier = Modifier
                .align(Alignment.CenterStart)
                .width(spineWidth)
                .fillMaxHeight()
                .background(Color.Black.copy(alpha = 0.16f))
        )
        Box(
            modifier = Modifier
                .align(Alignment.CenterStart)
                .padding(start = spineWidth)
                .width(1.dp)
                .fillMaxHeight()
                .background(Color.White.copy(alpha = 0.18f))
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(start = padStart, end = padEnd, top = if (compact) 10.dp else 13.dp, bottom = if (compact) 9.dp else 11.dp)
        ) {
            BasicText(
                text = "教材",
                style = TextStyle(
                    fontFamily = AppFont,
                    fontSize = if (compact) 8.sp else 9.sp,
                    letterSpacing = 1.2.sp,
                    fontWeight = FontWeight.Medium,
                    color = ink.copy(alpha = 0.78f)
                )
            )
            Spacer(Modifier.height(if (compact) 6.dp else 9.dp))
            BasicText(
                text = book.title,
                style = TextStyle(
                    fontFamily = AppFont,
                    fontSize = if (compact) 12.sp else 14.sp,
                    lineHeight = if (compact) 16.5.sp else 19.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = ink
                ),
                maxLines = if (compact) 4 else 4,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.weight(1f))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier
                        .weight(1f)
                        .height(1.dp)
                        .background(ink.copy(alpha = 0.32f))
                )
                Spacer(Modifier.width(6.dp))
                BasicText(
                    text = book.format,
                    style = TextStyle(
                        fontFamily = AppFont,
                        fontSize = if (compact) 8.5.sp else 9.5.sp,
                        letterSpacing = 1.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = ink.copy(alpha = 0.9f)
                    )
                )
            }
        }
    }
}

@Composable
private fun BookCoverActionOverlay(
    shape: RoundedCornerShape,
    onDelete: () -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .clip(shape)
            .background(Color.Black.copy(alpha = 0.52f)),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            BookActionButton(text = "删除", danger = true, onClick = onDelete)
            BookActionButton(text = "取消", danger = false, onClick = onCancel)
        }
    }
}

@Composable
private fun BookActionButton(
    text: String,
    danger: Boolean,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(999.dp))
            .background(if (danger) Color(0xFFE53935) else Color.White.copy(alpha = 0.94f))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick
            )
            .padding(horizontal = 14.dp, vertical = 7.dp),
        contentAlignment = Alignment.Center
    ) {
        BasicText(
            text = text,
            style = TextStyle(
                fontFamily = AppFont,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                color = if (danger) Color.White else Color(0xFF1F2937)
            )
        )
    }
}

@Composable
fun BookshelfCarousel(
    books: List<Book>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    onOpen: (Book) -> Unit,
    modifier: Modifier = Modifier,
    actionBookId: String? = null,
    onLongPressBook: (Book) -> Unit = {},
    onCancelAction: () -> Unit = {},
    onDeleteBook: (Book) -> Unit = {}
) {
    if (books.isEmpty()) return
    val count = books.size
    val booksKey = books.map { it.id }
    val densityScope = LocalDensity.current
    val density = densityScope.density
    val isTablet = LocalIsTablet.current
    val haptics = rememberHaptics()
    val scope = rememberCoroutineScope()
    // 书本重排（如最近打开的书移至居中）时，轮转位置与新排列在同一帧对齐，避免跳变
    val position = remember(booksKey) {
        Animatable(selectedIndex.coerceIn(0, count - 1).toFloat())
    }
    var dragSlides by remember(booksKey) { mutableFloatStateOf(0f) }
    val entrance = remember { Animatable(0f) }
    val latestSelect by rememberUpdatedState(onSelect)
    val latestOpen by rememberUpdatedState(onOpen)
    val latestLongPressBook by rememberUpdatedState(onLongPressBook)
    val latestCancelAction by rememberUpdatedState(onCancelAction)
    val latestActionBookId by rememberUpdatedState(actionBookId)
    val latestPosition = position
    var snapJob by remember { mutableStateOf<Job?>(null) }
    var snapTarget by remember { mutableStateOf<Int?>(null) }
    val snapSpec = remember { spring<Float>(dampingRatio = 0.82f, stiffness = 320f) }
    val longPressTimeout = LocalViewConfiguration.current.longPressTimeoutMillis
    var pressCandidate by remember { mutableStateOf<Book?>(null) }
    val longPressToken = remember { mutableIntStateOf(0) }
    LaunchedEffect(pressCandidate) {
        val book = pressCandidate ?: return@LaunchedEffect
        delay(longPressTimeout)
        if (pressCandidate?.id == book.id) {
            pressCandidate = null
            longPressToken.intValue += 1
            latestLongPressBook(book)
        }
    }

    LaunchedEffect(booksKey, selectedIndex) {
        val target = selectedIndex.coerceIn(0, count - 1)
        // 手势松手/点击侧边书后的吸附已在进行中，无需重复启动
        if (snapTarget == target) return@LaunchedEffect
        if (position.targetValue.roundToInt() == target && dragSlides == 0f) return@LaunchedEffect
        snapJob?.cancel()
        dragSlides = 0f
        snapJob = scope.launch {
            position.animateTo(target.toFloat(), snapSpec)
            snapTarget = null
        }
    }
    LaunchedEffect(Unit) {
        entrance.animateTo(1f, tween(720, easing = FastOutSlowInEasing))
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .height(238.dp)
    ) {
        val widthPx = with(densityScope) { maxWidth.toPx() }
        val heightPx = with(densityScope) { maxHeight.toPx() }
        val coverW = minOf(maxWidth * 0.29f, 116.dp).coerceAtLeast(92.dp)
        val bookH = coverW * 1.58f
        val coverWpx = with(densityScope) { coverW.toPx() }
        val bookHpx = with(densityScope) { bookH.toPx() }
        val pitchPx = with(densityScope) { (coverW * 0.66f + 8.dp).toPx() }
        val shelfYpx = heightPx * 0.87f
        // 轮转中间值只在绘制/图层阶段读取，避免拖动/吸附时每帧重组整块书架
        val zCenter by remember(count) {
            derivedStateOf {
                (position.value + dragSlides).roundToInt().coerceIn(0, (count - 1).coerceAtLeast(0))
            }
        }

        Canvas(Modifier.fillMaxSize()) {
            val displayPos = (position.value + dragSlides).coerceIn(0f, (count - 1).toFloat())
            val ent = entrance.value
            val cx = size.width / 2f
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(Color(0x242F6BFF), Color(0x0F2F6BFF), Color.Transparent),
                    center = Offset(cx, size.height * 0.42f),
                    radius = size.width * 0.50f
                ),
                radius = size.width * 0.50f,
                center = Offset(cx, size.height * 0.42f)
            )
            val bandH = 18f * density
            drawRoundRect(
                brush = Brush.horizontalGradient(
                    colors = listOf(
                        Color.White.copy(alpha = 0f),
                        Color.White.copy(alpha = 0.82f),
                        Color.White.copy(alpha = 0.82f),
                        Color.White.copy(alpha = 0f)
                    )
                ),
                topLeft = Offset(size.width * 0.06f, shelfYpx - 6f * density),
                size = Size(size.width * 0.88f, bandH),
                cornerRadius = CornerRadius(bandH / 2f, bandH / 2f)
            )
            drawRect(
                brush = Brush.verticalGradient(
                    colors = listOf(Color(0xFF0F172A).copy(alpha = 0.10f), Color.Transparent),
                    startY = shelfYpx + bandH - 4f * density,
                    endY = shelfYpx + bandH + 30f * density
                ),
                topLeft = Offset(size.width * 0.12f, shelfYpx + bandH - 4f * density),
                size = Size(size.width * 0.76f, 34f * density)
            )
            for (i in 0 until count) {
                val d = i - displayPos
                val a = abs(d)
                if (a > 2.4f) continue
                val weight = if (a >= 1.48f) 0f else {
                    val c = cos(a / 1.48f * (PI / 2)).toFloat()
                    c * c * ent
                }
                val shadowW = coverWpx * (0.78f + 0.22f * weight)
                drawOval(
                    color = Color(0xFF0F172A).copy(alpha = 0.09f + 0.09f * weight),
                    topLeft = Offset(cx + d * pitchPx - shadowW / 2f, shelfYpx - 7f * density),
                    size = Size(shadowW, 15f * density)
                )
            }
        }

        for (i in 0 until count) {
            val book = books[i]
            val z = 50f - abs(i - zCenter) * 9f
            key(book.id) {
                Box(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .zIndex(z)
                        .size(coverW, bookH)
                        .graphicsLayer {
                            val displayPos = (position.value + dragSlides).coerceIn(0f, (count - 1).toFloat())
                            val ent = entrance.value
                            val d = i - displayPos
                            val a = abs(d)
                            val weight = if (a >= 1.48f) 0f else {
                                val c = cos(a / 1.48f * (PI / 2)).toFloat()
                                c * c * ent
                            }
                            val rail = (d * 2.4f + d * d * 0.5f) * density
                            val lift = 15f * density * weight
                            translationX = d * pitchPx
                            translationY = (shelfYpx - bookHpx / 2f - lift + rail) - heightPx / 2f + (1f - ent) * 16f * density
                            rotationY = (-d * 22f).coerceIn(-48f, 48f)
                            val scale = (0.84f + 0.16f * weight) * (0.92f + 0.08f * ent)
                            scaleX = scale
                            scaleY = scale
                            alpha = if (a > 2.45f) 0f else {
                                ((if (a > 1.75f) (1f - (a - 1.75f) / 0.7f) else 1f) * (0.74f + 0.26f * ent))
                                    .coerceIn(0f, 1f)
                            }
                            cameraDistance = 14f * density
                            transformOrigin = TransformOrigin(0.5f, 0.82f)
                            // 平板：书籍栅格进离屏层再变换，降低旋转期间的 GPU 重绘压力
                            compositingStrategy = if (isTablet) CompositingStrategy.Offscreen else CompositingStrategy.Auto
                        }
                ) {
                    BookCover(book = book, modifier = Modifier.fillMaxSize(), compact = false)
                    if (actionBookId == book.id) {
                        BookCoverActionOverlay(
                            shape = RoundedCornerShape(11.dp),
                            modifier = Modifier.matchParentSize(),
                            onDelete = { onDeleteBook(book) },
                            onCancel = onCancelAction
                        )
                    }
                }
            }
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(booksKey, count, pitchPx) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        val startToken = longPressToken.intValue
                        val downHit = (latestPosition.value + dragSlides + (down.position.x - widthPx / 2f) / pitchPx)
                            .roundToInt()
                            .coerceIn(0, count - 1)
                        pressCandidate = books[downHit]
                        val tracker = VelocityTracker()
                        tracker.addPosition(down.uptimeMillis, down.position)
                        var totalX = 0f
                        var totalY = 0f
                        var dragging = false
                        var verticalLock = false
                        var dragOrigin = 0f
                        var boundaryHit = false
                        var lastCenter = latestPosition.value.roundToInt().coerceIn(0, count - 1)
                        var last = down
                        val slop = viewConfiguration.touchSlop
                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            last = change
                            if (!change.pressed) break
                            val delta = change.positionChange()
                            totalX += delta.x
                            totalY += delta.y
                            tracker.addPosition(change.uptimeMillis, change.position)
                            if (!dragging && !verticalLock && (abs(totalX) > slop || abs(totalY) > slop)) {
                                pressCandidate = null
                                if (abs(totalX) > abs(totalY) * 1.15f) {
                                    dragging = true
                                    // 接管正在进行的吸附动画：冻结当前视觉位置作为拖拽起点
                                    snapJob?.cancel()
                                    snapTarget = null
                                    dragOrigin = latestPosition.value + dragSlides
                                } else {
                                    // 纵向滑动交给页面滚动，不参与书籍轮换
                                    verticalLock = true
                                }
                            }
                            if (verticalLock) break
                            if (longPressToken.intValue != startToken) {
                                change.consume()
                                continue
                            }
                            if (dragging) {
                                dragSlides = dragOrigin - latestPosition.value - totalX / pitchPx
                                val rawPos = latestPosition.value + dragSlides
                                if ((rawPos < -0.18f || rawPos > count - 1 + 0.18f) && !boundaryHit) {
                                    boundaryHit = true
                                    haptics.reject()
                                } else if (rawPos >= 0f && rawPos <= count - 1) {
                                    boundaryHit = false
                                }
                                val center = rawPos
                                    .roundToInt()
                                    .coerceIn(0, count - 1)
                                if (center != lastCenter) {
                                    haptics.tick()
                                    lastCenter = center
                                }
                                change.consume()
                            }
                        }
                        pressCandidate = null

                        if (dragging) {
                            val velocity = tracker.calculateVelocity().x
                            val base = latestPosition.value
                            val candidate = base + dragSlides
                            val fling = if (abs(velocity) > 520f) -(velocity / pitchPx) * 0.32f else 0f
                            val target = (candidate + fling).roundToInt().coerceIn(0, count - 1)
                            if (target != base.roundToInt().coerceIn(0, count - 1)) {
                                haptics.snap()
                            }
                            snapTarget = target
                            latestSelect(target)
                            snapJob?.cancel()
                            // position 与 dragSlides 用同一弹簧同步收敛，避免松手瞬间跳变
                            snapJob = scope.launch {
                                coroutineScope {
                                    launch {
                                        latestPosition.animateTo(target.toFloat(), snapSpec)
                                    }
                                    launch {
                                        animate(
                                            initialValue = dragSlides,
                                            targetValue = 0f,
                                            animationSpec = snapSpec
                                        ) { value, _ -> dragSlides = value }
                                    }
                                }
                                dragSlides = 0f
                                snapTarget = null
                            }
                        } else if (!verticalLock && longPressToken.intValue == startToken) {
                            if (latestActionBookId != null) {
                                latestCancelAction()
                            } else {
                                val centerX = widthPx / 2f
                                val current = latestPosition.value.roundToInt().coerceIn(0, count - 1)
                                val hit = (latestPosition.value + (last.position.x - centerX) / pitchPx)
                                    .roundToInt()
                                    .coerceIn(0, count - 1)
                                // 点击任意书籍先进入卡片页/阅读页，再执行轮换动画
                                haptics.confirm()
                                latestOpen(books[hit])
                                if (hit != current) {
                                    snapTarget = hit
                                    latestSelect(hit)
                                    snapJob?.cancel()
                                    snapJob = scope.launch {
                                        coroutineScope {
                                            launch {
                                                latestPosition.animateTo(hit.toFloat(), snapSpec)
                                            }
                                            launch {
                                                animate(
                                                    initialValue = dragSlides,
                                                    targetValue = 0f,
                                                    animationSpec = snapSpec
                                                ) { value, _ -> dragSlides = value }
                                            }
                                        }
                                        dragSlides = 0f
                                        snapTarget = null
                                    }
                                }
                            }
                        }
                    }
                }
        )
    }
}

@Composable
fun ShelfScreen(
    books: List<Book>,
    stats: StatsUi,
    openHistory: List<String>,
    openMode: ShelfOpenMode,
    readerOpen: Boolean,
    onToggleOpenMode: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenSearch: () -> Unit,
    onOpenBook: (Book) -> Unit,
    bookmarkedCards: List<Card> = emptyList(),
    onOpenFavorites: (String) -> Unit = {},
    exercises: List<ExerciseItem> = emptyList(),
    onOpenExercises: (String) -> Unit = {},
    onOpenExamDocs: (String) -> Unit = {},
    onManualSync: () -> Unit,
    syncIndicator: SyncIndicator = SyncIndicator.NONE,
    showSyncIndicator: Boolean = true,
    syncing: Boolean = false
) {
    val context = LocalContext.current
    val skin = LocalCardSkin.current
    val store = remember(context) { ContentStore.get(context) }
    val examDocs = remember(books) { ExamDocsRepository.load(context) }
    var bookAction by remember { mutableStateOf<ShelfBookAction?>(null) }
    var pendingDelete by remember { mutableStateOf<PendingDelete?>(null) }
    LaunchedEffect(pendingDelete) {
        if (pendingDelete != null) {
            delay(3500L)
            pendingDelete = null
        }
    }
    // 阅读器加载/返回过程中保持原排列，返回后再把最近打开的书重排到居中位置，
    // 避免打开瞬间书架在遮罩下重排跳动，也避免返回后居中错位。
    var frozenHistory by remember { mutableStateOf(openHistory) }
    LaunchedEffect(readerOpen, openHistory) {
        if (!readerOpen) frozenHistory = openHistory
    }
    val effectiveHistory = if (readerOpen) frozenHistory else openHistory
    val filtered = books
    val carouselBooks = remember(filtered, effectiveHistory) {
        arrangeShelfBooks(filtered, effectiveHistory)
    }
    val carouselIds = carouselBooks.map { it.id }
    val recentIndexInAll = remember(books, effectiveHistory) {
        val arranged = arrangeShelfBooks(books, effectiveHistory)
        val recentId = effectiveHistory.firstOrNull()
        arranged.indexOfFirst { it.id == recentId }.takeIf { it >= 0 }
            ?: ((arranged.size - 1) / 2).coerceAtLeast(0)
    }
    val recentIndex = remember(carouselBooks, effectiveHistory) {
        val recentId = effectiveHistory.firstOrNull()
        carouselBooks.indexOfFirst { it.id == recentId }.takeIf { it >= 0 }
            ?: ((carouselBooks.size - 1) / 2).coerceAtLeast(0)
    }
    // 排列变化（最近打开的书变化、筛选变化）时同步选中最近打开的书，保证其居中
    var selected by remember(carouselIds) { mutableStateOf(recentIndex) }
    val refreshAngle = remember { Animatable(0f) }
    LaunchedEffect(syncing) {
        if (syncing) {
            refreshAngle.snapTo(0f)
            while (true) {
                refreshAngle.animateTo(360f, tween(700, easing = LinearEasing))
                refreshAngle.snapTo(0f)
            }
        }
    }
    val scope = rememberCoroutineScope()
    fun deleteBook(book: Book) {
        bookAction = null
        if (books.size <= 1) {
            Toast.makeText(context, "至少保留一本书", Toast.LENGTH_SHORT).show()
            return
        }
        scope.launch {
            val snapshot = withContext(Dispatchers.IO) { store.deleteBook(book.id) } ?: return@launch
            pendingDelete = PendingDelete(snapshot, book.title)
        }
    }
    fun undoDelete() {
        val pending = pendingDelete ?: return
        pendingDelete = null
        scope.launch {
            withContext(Dispatchers.IO) { store.restoreDeletedBook(pending.snapshot) }
        }
    }
    val scrollState = rememberScrollState()
    val haptics = rememberHaptics()
    val examRevision by ExamScheduleStore.revision.collectAsState()
    var exams by remember(examRevision) { mutableStateOf(ExamScheduleStore.load(context)) }
    var examEditorOpen by remember { mutableStateOf(false) }
    val progressMap = remember { ReadingStore.loadAll(context) }
    val screenWidthDp = LocalConfiguration.current.screenWidthDp
    val gridColumns = when {
        screenWidthDp >= 1000 -> 5
        screenWidthDp >= 700 -> 4
        else -> 3
    }

    val shelfBackdrop = if (skin.holo) {
        Modifier.skinBackdrop(skin)
    } else {
        Modifier.background(
            Brush.verticalGradient(
                listOf(
                    Color(0xFFECEEFC),
                    Color(0xFFF2F4FD),
                    BaseAppBg,
                    BaseAppBg
                )
            )
        )
    }
    Box(Modifier.fillMaxSize()) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .then(shelfBackdrop)
            .verticalScroll(scrollState)
            .statusBarsPadding()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            val modeButtonSurface = if (skin.holo) {
                Modifier.shellPanelSurface(skin, CircleShape, shadowDp = 3f)
            } else {
                Modifier
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.9f))
                    .border(1.dp, Line, CircleShape)
            }
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .then(modeButtonSurface)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {
                            haptics.tap()
                            onToggleOpenMode()
                        }
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    painter = painterResource(
                        if (openMode == ShelfOpenMode.CARDS) {
                            R.drawable.ic_mode_cards
                        } else {
                            R.drawable.ic_ip_book_open
                        }
                    ),
                    contentDescription = if (openMode == ShelfOpenMode.CARDS) {
                        "当前为卡片模式，点击切换为阅读模式"
                    } else {
                        "当前为阅读模式，点击切换为卡片模式"
                    },
                    tint = if (openMode == ShelfOpenMode.CARDS) Blue else Ink,
                    modifier = Modifier.size(if (openMode == ShelfOpenMode.CARDS) 24.dp else 20.dp)
                )
            }
            Spacer(Modifier.width(4.dp))
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .then(if (skin.holo) Modifier.shellPanelSurface(skin, CircleShape, shadowDp = 3f) else Modifier.clip(CircleShape))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {
                            haptics.tap()
                            if (!syncing) {
                                scope.launch {
                                    refreshAngle.animateTo(
                                        refreshAngle.value + 360f,
                                        tween(620, easing = FastOutSlowInEasing)
                                    )
                                }
                            }
                            selected = recentIndexInAll
                            onManualSync()
                        }
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_ip_refresh),
                    contentDescription = "手动同步",
                    tint = Ink,
                    modifier = Modifier.size(20.dp).rotate(refreshAngle.value)
                )
                if (showSyncIndicator && syncIndicator != SyncIndicator.NONE) {
                    val dotColor = when (syncIndicator) {
                        SyncIndicator.SAME_NETWORK_FAILED -> Color(0xFFE53935)
                        SyncIndicator.DIFFERENT_NETWORK -> Color(0xFFFF9800)
                        SyncIndicator.NONE -> Color.Transparent
                    }
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(end = 3.dp, bottom = 3.dp)
                            .size(9.dp)
                            .clip(CircleShape)
                            .background(dotColor)
                            .border(1.5.dp, AppBg, CircleShape)
                    )
                }
            }
            Spacer(Modifier.weight(1f))
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .then(if (skin.holo) Modifier.shellPanelSurface(skin, CircleShape, shadowDp = 3f) else Modifier.clip(CircleShape))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {
                            haptics.tap()
                            onOpenSettings()
                        }
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_ip_setting),
                    contentDescription = "打开设置",
                    tint = Ink,
                    modifier = Modifier.size(20.dp)
                )
            }
            Spacer(Modifier.width(2.dp))
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .then(if (skin.holo) Modifier.shellPanelSurface(skin, CircleShape, shadowDp = 3f) else Modifier.clip(CircleShape))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {
                            haptics.tap()
                            onOpenSearch()
                        }
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_ip_search),
                    contentDescription = "搜索书籍、卡片与字段",
                    tint = Ink,
                    modifier = Modifier.size(20.dp)
                )
            }
        }

        StudyWidgetStack(
            stats = stats,
            exams = exams,
            bookmarkedCards = bookmarkedCards,
            exercises = exercises,
            selectedBook = carouselBooks.getOrNull(selected),
            examDocs = examDocs,
            onEditExams = { examEditorOpen = true },
            onOpenFavorites = onOpenFavorites,
            onOpenExercises = onOpenExercises,
            onOpenExamDocs = onOpenExamDocs
        )

        Spacer(Modifier.height(8.dp))

        if (filtered.isEmpty()) {
            Box(
                modifier = Modifier.fillMaxWidth().height(210.dp),
                contentAlignment = Alignment.Center
            ) {
                BasicText(
                    text = "没有找到匹配的书籍",
                    style = TextBody
                )
            }
        } else {
            BookshelfCarousel(
                books = carouselBooks,
                selectedIndex = selected,
                onSelect = { selected = it },
                onOpen = { book ->
                    if (bookAction != null) {
                        bookAction = null
                    } else {
                        onOpenBook(book)
                    }
                },
                modifier = Modifier.fillMaxWidth(),
                actionBookId = bookAction?.takeIf { it.fromCarousel }?.bookId,
                onLongPressBook = { book ->
                    haptics.confirm()
                    bookAction = ShelfBookAction(book.id, fromCarousel = true)
                },
                onCancelAction = { bookAction = null },
                onDeleteBook = { book -> deleteBook(book) }
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 24.dp, end = 26.dp, top = 2.dp, bottom = 6.dp),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                repeat(carouselBooks.size) { index ->
                    val active = index == selected.coerceIn(0, carouselBooks.size - 1)
                    Box(
                        modifier = Modifier
                            .padding(horizontal = 3.dp)
                            .height(5.dp)
                            .width(if (active) 14.dp else 5.dp)
                            .clip(RoundedCornerShape(99.dp))
                            .background(if (active) Blue else Muted.copy(alpha = 0.35f))
                    )
                }
            }
        }

        Spacer(Modifier.height(8.dp))

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
        ) {
            filtered.chunked(gridColumns).forEach { rowBooks ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 20.dp),
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    rowBooks.forEach { book ->
                        val progress = progressMap[book.id]
                        val percent = if (progress == null) {
                            0
                        } else {
                            (progress.percent * 100f).roundToInt().coerceIn(1, 100)
                        }
                        BookGridItem(
                            book = book,
                            percent = percent,
                            modifier = Modifier.weight(1f),
                            actionsVisible = bookAction?.let { it.bookId == book.id && !it.fromCarousel } == true,
                            onClick = {
                                if (bookAction != null) {
                                    bookAction = null
                                } else {
                                    haptics.confirm()
                                    onOpenBook(book)
                                }
                            },
                            onLongClick = {
                                haptics.confirm()
                                bookAction = ShelfBookAction(book.id, fromCarousel = false)
                            },
                            onDelete = { deleteBook(book) },
                            onCancel = { bookAction = null }
                        )
                    }
                    repeat(gridColumns - rowBooks.size) {
                        Spacer(Modifier.weight(1f))
                    }
                }
            }
        }
        Spacer(Modifier.height(8.dp).navigationBarsPadding())
    }

    pendingDelete?.let { pending ->
        Row(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 16.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(Color(0xEE1F2937))
                .padding(start = 16.dp, end = 8.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            BasicText(
                text = "已删除《${pending.title}》",
                style = TextStyle(
                    fontFamily = AppFont,
                    fontSize = 13.5.sp,
                    color = Color.White
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.width(12.dp))
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {
                            haptics.tap()
                            undoDelete()
                        }
                    )
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                contentAlignment = Alignment.Center
            ) {
                BasicText(
                    text = "撤销",
                    style = TextStyle(
                        fontFamily = AppFont,
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Color(0xFF8AB4FF)
                    )
                )
            }
        }
    }
    }

    if (examEditorOpen) {
        ExamScheduleEditorDialog(
            entries = exams,
            onChange = { updated ->
                exams = updated
                ExamScheduleStore.save(context, updated)
            },
            onDismiss = { examEditorOpen = false }
        )
    }
}

@Composable
private fun BookGridItem(
    book: Book,
    percent: Int,
    modifier: Modifier = Modifier,
    actionsVisible: Boolean = false,
    onClick: () -> Unit,
    onLongClick: () -> Unit = {},
    onDelete: () -> Unit = {},
    onCancel: () -> Unit = {}
) {
    val latestClick by rememberUpdatedState(onClick)
    val latestLongClick by rememberUpdatedState(onLongClick)
    Column(
        modifier = modifier.pointerInput(book.id) {
            detectTapGestures(
                onTap = { latestClick() },
                onLongPress = { latestLongClick() }
            )
        }
    ) {
        Box {
            BookCover(
                book = book,
                modifier = Modifier.fillMaxWidth().aspectRatio(0.68f),
                compact = true
            )
            if (actionsVisible) {
                BookCoverActionOverlay(
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.matchParentSize(),
                    onDelete = onDelete,
                    onCancel = onCancel
                )
            }
        }
        Spacer(Modifier.height(9.dp))
        BasicText(
            text = book.title,
            style = TextStyle(
                fontFamily = AppFont,
                fontSize = 13.5.sp,
                lineHeight = 18.5.sp,
                fontWeight = FontWeight.SemiBold,
                color = Ink
            ),
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(Modifier.height(3.dp))
        BasicText(
            text = "已读 $percent%",
            style = TextStyle(
                fontFamily = AppFont,
                fontSize = 11.5.sp,
                color = Muted
            )
        )
    }
}
