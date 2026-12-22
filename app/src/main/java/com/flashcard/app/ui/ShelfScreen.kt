package com.flashcard.app.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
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
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.flashcard.app.R
import com.flashcard.app.model.Book
import com.flashcard.app.model.ReadingStore
import kotlinx.coroutines.launch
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

@Composable
fun BookCover(
    book: Book,
    modifier: Modifier = Modifier,
    compact: Boolean = false
) {
    val shape = RoundedCornerShape(if (compact) 8.dp else 11.dp)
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
                    fontSize = if (compact) 7.5.sp else 8.5.sp,
                    letterSpacing = 1.2.sp,
                    fontWeight = FontWeight.Medium,
                    color = ink.copy(alpha = 0.72f)
                )
            )
            Spacer(Modifier.height(if (compact) 6.dp else 9.dp))
            BasicText(
                text = book.title,
                style = TextStyle(
                    fontSize = if (compact) 11.5.sp else 13.5.sp,
                    lineHeight = if (compact) 16.sp else 19.sp,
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
                        fontSize = if (compact) 8.sp else 9.sp,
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
fun BookshelfCarousel(
    books: List<Book>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    onOpen: (Book) -> Unit,
    modifier: Modifier = Modifier
) {
    if (books.isEmpty()) return
    val count = books.size
    val densityScope = LocalDensity.current
    val density = densityScope.density
    val scope = rememberCoroutineScope()
    val position = remember { Animatable(selectedIndex.coerceIn(0, count - 1).toFloat()) }
    var dragSlides by remember { mutableFloatStateOf(0f) }
    val entrance = remember { Animatable(0f) }
    val latestSelect by rememberUpdatedState(onSelect)
    val latestOpen by rememberUpdatedState(onOpen)
    val latestPosition = position

    LaunchedEffect(books.map { it.id }) {
        val target = selectedIndex.coerceIn(0, count - 1).toFloat()
        dragSlides = 0f
        position.snapTo(target)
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
        val ent = entrance.value
        val displayPos = (position.value + dragSlides).coerceIn(0f, (count - 1).toFloat())

        Canvas(Modifier.fillMaxSize()) {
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
            val d = i - displayPos
            val a = abs(d)
            if (a > 2.45f) continue
            val weight = if (a >= 1.48f) 0f else {
                val c = cos(a / 1.48f * (PI / 2)).toFloat()
                c * c * ent
            }
            val rail = (d * 2.4f + d * d * 0.5f) * density
            val lift = 15f * density * weight
            val x = d * pitchPx
            val rotationY = (-d * 22f).coerceIn(-48f, 48f)
            val scale = (0.84f + 0.16f * weight) * (0.92f + 0.08f * ent)
            val alpha = ((if (a > 1.75f) (1f - (a - 1.75f) / 0.7f) else 1f) * (0.74f + 0.26f * ent))
                .coerceIn(0f, 1f)
            val z = 50f - a * 9f + weight * 7f
            val baseCenterY = shelfYpx - bookHpx / 2f - lift + rail
            key(book.id) {
                Box(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .zIndex(z)
                        .size(coverW, bookH)
                        .graphicsLayer {
                            translationX = x
                            translationY = baseCenterY - heightPx / 2f + (1f - ent) * 16f * density
                            this.rotationY = rotationY
                            scaleX = scale
                            scaleY = scale
                            this.alpha = alpha
                            cameraDistance = 14f * density
                            transformOrigin = TransformOrigin(0.5f, 0.82f)
                        }
                ) {
                    BookCover(book = book, modifier = Modifier.fillMaxSize(), compact = false)
                }
            }
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(books.map { it.id }, count, pitchPx) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        val tracker = VelocityTracker()
                        tracker.addPosition(down.uptimeMillis, down.position)
                        var totalX = 0f
                        var dragging = false
                        var last = down
                        val slop = viewConfiguration.touchSlop
                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            last = change
                            if (!change.pressed) break
                            val delta = change.positionChange()
                            totalX += delta.x
                            tracker.addPosition(change.uptimeMillis, change.position)
                            if (!dragging && abs(totalX) > slop) dragging = true
                            if (dragging) {
                                dragSlides = (-totalX / pitchPx)
                                change.consume()
                            }
                        }

                        if (dragging) {
                            val velocity = tracker.calculateVelocity().x
                            val base = latestPosition.value
                            val candidate = base - totalX / pitchPx
                            val fling = if (abs(velocity) > 520f) -(velocity / pitchPx) * 0.32f else 0f
                            val target = (candidate + fling).roundToInt().coerceIn(0, count - 1)
                            val start = (base + dragSlides).coerceIn(0f, (count - 1).toFloat())
                            dragSlides = 0f
                            latestSelect(target)
                            scope.launch {
                                latestPosition.snapTo(start)
                                latestPosition.animateTo(
                                    target.toFloat(),
                                    spring(dampingRatio = 0.82f, stiffness = 320f)
                                )
                            }
                        } else {
                            val centerX = widthPx / 2f
                            val current = latestPosition.value.roundToInt().coerceIn(0, count - 1)
                            val hit = (latestPosition.value + (last.position.x - centerX) / pitchPx)
                                .roundToInt()
                                .coerceIn(0, count - 1)
                            if (hit == current) {
                                latestOpen(books[hit])
                            } else {
                                latestSelect(hit)
                                scope.launch {
                                    latestPosition.animateTo(
                                        hit.toFloat(),
                                        spring(dampingRatio = 0.82f, stiffness = 320f)
                                    )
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
    cardCount: Int,
    openMode: ShelfOpenMode,
    onToggleOpenMode: () -> Unit,
    onOpenBook: (Book) -> Unit
) {
    var query by remember { mutableStateOf("") }
    var searchOpen by remember { mutableStateOf(false) }
    var selected by remember { mutableStateOf(minOf(1, books.size - 1).coerceAtLeast(0)) }
    val filtered = remember(books, query) {
        val q = query.trim()
        if (q.isEmpty()) books else books.filter {
            it.title.contains(q, ignoreCase = true) ||
                it.author.contains(q, ignoreCase = true) ||
                it.subtitle.contains(q, ignoreCase = true)
        }
    }
    LaunchedEffect(filtered.map { it.id }) {
        selected = selected.coerceIn(0, (filtered.size - 1).coerceAtLeast(0))
    }
    val refreshAngle = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    val scrollState = rememberScrollState()
    val context = LocalContext.current
    val progressMap = remember { ReadingStore.loadAll(context) }
    val readingCount = books.count { progressMap[it.id] != null }
    val readingSeconds = progressMap.values.sumOf { it.seconds }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(
                        Color(0xFFECEEFC),
                        Color(0xFFF2F4FD),
                        AppBg,
                        AppBg
                    )
                )
            )
            .verticalScroll(scrollState)
            .statusBarsPadding()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.9f))
                    .border(1.dp, Line, CircleShape)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = onToggleOpenMode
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
                    .clip(CircleShape)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {
                            scope.launch {
                                refreshAngle.animateTo(
                                    refreshAngle.value + 360f,
                                    tween(620, easing = FastOutSlowInEasing)
                                )
                            }
                            query = ""
                            searchOpen = false
                            selected = minOf(1, books.size - 1).coerceAtLeast(0)
                        }
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_ip_refresh),
                    contentDescription = "刷新书架",
                    tint = Ink,
                    modifier = Modifier.size(20.dp).rotate(refreshAngle.value)
                )
            }
            Spacer(Modifier.weight(1f))
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {
                            searchOpen = !searchOpen
                            if (!searchOpen) query = ""
                        }
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_ip_search),
                    contentDescription = "搜索书籍",
                    tint = Ink,
                    modifier = Modifier.size(20.dp)
                )
            }
        }

        AnimatedVisibility(visible = searchOpen) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 18.dp, end = 18.dp, bottom = 10.dp)
                    .height(42.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color.White)
                    .border(1.dp, Line, RoundedCornerShape(14.dp))
                    .padding(horizontal = 12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxSize(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_ip_search),
                        contentDescription = null,
                        tint = Muted,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    BasicTextField(
                        value = query,
                        onValueChange = {
                            query = it
                            selected = 0
                        },
                        singleLine = true,
                        textStyle = TextStyle(fontSize = 14.sp, color = Ink),
                        cursorBrush = SolidColor(Blue),
                        modifier = Modifier.weight(1f),
                        decorationBox = { inner ->
                            Box(contentAlignment = Alignment.CenterStart) {
                                if (query.isEmpty()) {
                                    BasicText(
                                        text = "搜索书名 / 作者",
                                        style = TextStyle(fontSize = 14.sp, color = Muted)
                                    )
                                }
                                inner()
                            }
                        }
                    )
                }
            }
        }

        ProfileCard(
            bookCount = books.size,
            readingCount = readingCount,
            cardCount = cardCount,
            readingSeconds = readingSeconds
        )

        Spacer(Modifier.height(10.dp))

        if (filtered.isEmpty()) {
            Box(
                modifier = Modifier.fillMaxWidth().height(210.dp),
                contentAlignment = Alignment.Center
            ) {
                BasicText(
                    text = "没有找到匹配的书籍",
                    style = TextStyle(fontSize = 13.sp, color = Muted)
                )
            }
        } else {
            BookshelfCarousel(
                books = filtered,
                selectedIndex = selected,
                onSelect = { selected = it },
                onOpen = onOpenBook,
                modifier = Modifier.fillMaxWidth()
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 24.dp, end = 26.dp, top = 2.dp, bottom = 6.dp),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                repeat(filtered.size) { index ->
                    val active = index == selected.coerceIn(0, filtered.size - 1)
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
            filtered.chunked(3).forEach { rowBooks ->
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
                            onClick = { onOpenBook(book) }
                        )
                    }
                    repeat(3 - rowBooks.size) {
                        Spacer(Modifier.weight(1f))
                    }
                }
            }
        }
        Spacer(Modifier.height(8.dp).navigationBarsPadding())
    }
}

@Composable
private fun ProfileCard(
    bookCount: Int,
    readingCount: Int,
    cardCount: Int,
    readingSeconds: Long
) {
    val shape = RoundedCornerShape(24.dp)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 18.dp)
            .shadow(
                elevation = 10.dp,
                shape = shape,
                ambientColor = Color(0x240F172A),
                spotColor = Color(0x240F172A)
            )
            .clip(shape)
            .background(Color.White)
            .padding(horizontal = 18.dp, vertical = 16.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(54.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .background(
                        Brush.linearGradient(
                            listOf(Color(0xFFDCE8FF), Color(0xFFC5D8FF))
                        )
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_ip_user),
                    contentDescription = null,
                    tint = BlueDeep,
                    modifier = Modifier.size(28.dp)
                )
            }
            Spacer(Modifier.width(14.dp))
            BasicText(
                text = "周旋zx",
                style = TextStyle(
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                    color = Ink,
                    letterSpacing = 0.2.sp
                )
            )
        }
        Spacer(Modifier.height(14.dp))
        Box(Modifier.fillMaxWidth().height(1.dp).background(LineSoft))
        Spacer(Modifier.height(14.dp))
        Row(Modifier.fillMaxWidth()) {
            ProfileStat(Modifier.weight(1f), value = bookCount.toString(), label = "已购")
            ProfileStat(Modifier.weight(1f), value = readingCount.toString(), label = "在读")
            ProfileStat(Modifier.weight(1f), value = cardCount.toString(), label = "笔记")
            ProfileStat(
                Modifier.weight(1f),
                value = ReadingStore.formatDuration(readingSeconds),
                label = "阅读",
                small = true
            )
        }
    }
}

@Composable
private fun ProfileStat(
    modifier: Modifier = Modifier,
    value: String,
    label: String,
    small: Boolean = false
) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        BasicText(
            text = value,
            style = TextStyle(
                fontSize = if (small) 16.sp else 18.sp,
                fontWeight = FontWeight.Bold,
                color = Ink
            ),
            maxLines = 1
        )
        Spacer(Modifier.height(4.dp))
        BasicText(
            text = label,
            style = TextStyle(fontSize = 11.sp, color = Muted),
            maxLines = 1
        )
    }
}

@Composable
private fun BookGridItem(
    book: Book,
    percent: Int,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Column(
        modifier = modifier.clickable(
            interactionSource = remember { MutableInteractionSource() },
            indication = null,
            onClick = onClick
        )
    ) {
        BookCover(
            book = book,
            modifier = Modifier.fillMaxWidth().aspectRatio(0.68f),
            compact = true
        )
        Spacer(Modifier.height(9.dp))
        BasicText(
            text = book.title,
            style = TextStyle(
                fontSize = 12.5.sp,
                lineHeight = 17.sp,
                fontWeight = FontWeight.SemiBold,
                color = Ink
            ),
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(Modifier.height(3.dp))
        BasicText(
            text = "已读 $percent%",
            style = TextStyle(fontSize = 10.5.sp, color = Muted)
        )
    }
}
