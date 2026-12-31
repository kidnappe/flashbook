package com.flashcard.app.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.flashcard.app.R
import com.flashcard.app.model.Book
import kotlin.math.roundToInt

data class StatsUi(
    val masteredCount: Int,
    val total: Int,
    val todayReviews: Int
) {
    val percent: Int get() = if (total == 0) 0 else ((masteredCount * 100f) / total).roundToInt()
}

@Composable
fun TopBar(
    bookTitle: String,
    bookSubtitle: String,
    books: List<Book>,
    currentBookId: String,
    onSelectBook: (Book) -> Unit,
    onOpenSettings: () -> Unit,
    onOpenSearch: (() -> Unit)? = null,
    cardCounter: String? = null,
    onSubtitleClick: () -> Unit = {},
    showExamToggle: Boolean = false,
    examOnly: Boolean = false,
    onToggleExamOnly: (() -> Unit)? = null,
    penButton: (@Composable () -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    var menuOpen by remember { mutableStateOf(false) }
    val haptics = rememberHaptics()
    val skin = LocalCardSkin.current
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 20.dp, top = 13.dp),
        verticalAlignment = Alignment.Top
    ) {
        Row(
            modifier = Modifier.weight(1f),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(9.dp)
        ) {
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
                                    menuOpen = true
                                }
                            ),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (skin.holo) {
                            Box(
                                modifier = Modifier
                                    .size(24.dp)
                                    .clip(RoundedCornerShape(7.dp))
                                    .background(skin.ink)
                                    .border(2.dp, skin.borderColor, RoundedCornerShape(7.dp)),
                                contentAlignment = Alignment.Center
                            ) {
                                BasicText(
                                    text = "H",
                                    style = TextStyle(
                                        fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace,
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.Black,
                                        color = skin.badgeInk
                                    )
                                )
                            }
                            Spacer(Modifier.width(6.dp))
                        }
                        BasicText(
                            text = bookTitle,
                            modifier = Modifier.weight(1f, fill = false),
                            style = TextPageTitle,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(Modifier.width(5.dp))
                        Icon(
                            painter = painterResource(R.drawable.ic_ip_down),
                            contentDescription = "切换书籍",
                            tint = if (skin.holo) skin.ink else Ink2,
                            modifier = Modifier.size(13.dp)
                        )
                    }

                    DropdownMenu(
                        expanded = menuOpen,
                        onDismissRequest = { menuOpen = false },
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (skin.holo) ShellPanel else Color.White)
                    ) {
                        books.forEach { book ->
                            DropdownMenuItem(
                                onClick = {
                                    haptics.tap()
                                    menuOpen = false
                                    onSelectBook(book)
                                },
                                text = {
                                    Row(
                                        modifier = Modifier.width(252.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        val coverRes = bookCoverRes(book.id)
                                        val packCover = contentCoverBitmap(book.id)
                                        Box(
                                            modifier = Modifier
                                                .size(32.dp)
                                                .clip(RoundedCornerShape(8.dp))
                                        ) {
                                            if (packCover != null) {
                                                Image(
                                                    bitmap = packCover,
                                                    contentDescription = null,
                                                    contentScale = ContentScale.Crop,
                                                    modifier = Modifier.fillMaxSize()
                                                )
                                            } else if (coverRes != null) {
                                                Image(
                                                    painter = painterResource(coverRes),
                                                    contentDescription = null,
                                                    contentScale = ContentScale.Crop,
                                                    modifier = Modifier.fillMaxSize()
                                                )
                                            } else {
                                                Box(
                                                    modifier = Modifier
                                                        .fillMaxSize()
                                                        .background(
                                                            Brush.verticalGradient(
                                                                listOf(
                                                                    parseCoverColor(book.coverStart),
                                                                    parseCoverColor(book.coverEnd)
                                                                )
                                                            )
                                                        )
                                                )
                                            }
                                        }
                                        Spacer(Modifier.width(10.dp))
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
                                            Spacer(Modifier.height(2.dp))
                                            BasicText(
                                                text = book.subtitle,
                                                style = TextCaption,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        if (book.id == currentBookId) {
                                            Spacer(Modifier.width(6.dp))
                                            Icon(
                                                painter = painterResource(R.drawable.ic_ip_check),
                                                contentDescription = "当前书籍",
                                                tint = Blue,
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
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .clickable {
                            haptics.tap()
                            onSubtitleClick()
                        }
                        .padding(vertical = 1.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    BasicText(
                        text = bookSubtitle,
                        modifier = Modifier.weight(1f, fill = false),
                        style = TextCaption,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(Modifier.width(3.dp))
                    Icon(
                        painter = painterResource(R.drawable.ic_ip_down),
                        contentDescription = "展开目录",
                        tint = Ink2,
                        modifier = Modifier.size(11.dp)
                    )
                }
            }
        }

        Spacer(Modifier.width(8.dp))

        Column(horizontalAlignment = Alignment.End) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                penButton?.invoke()

                if (showExamToggle && onToggleExamOnly != null) {
                    ExamToggleButton(active = examOnly, onClick = onToggleExamOnly)
                }

                if (onOpenSearch != null) {
                    IpIconButton(
                        iconRes = R.drawable.ic_ip_search,
                        contentDescription = "搜索书籍与卡片",
                        onClick = onOpenSearch
                    )
                }

                IpIconButton(
                    iconRes = R.drawable.ic_ip_setting,
                    contentDescription = "打开设置",
                    onClick = onOpenSettings
                )
            }
            if (!cardCounter.isNullOrEmpty()) {
                Spacer(Modifier.height(1.dp))
                BasicText(
                    text = cardCounter,
                    style = TextCaption.copy(
                        fontWeight = FontWeight.Medium,
                        color = Ink2,
                        fontFeatureSettings = "tnum"
                    )
                )
            }
        }
    }
}

private fun parseCoverColor(value: String): Color =
    Color(("FF" + value.removePrefix("#")).toLong(16))

@Composable
private fun ExamToggleButton(active: Boolean, onClick: () -> Unit) {
    val haptics = rememberHaptics()
    val skin = LocalCardSkin.current
    val shape = RoundedCornerShape(9.dp)
    val surface = when {
        !skin.holo -> Modifier
            .clip(shape)
            .background(if (active) Blue else Color.White)
            .border(1.dp, if (active) Blue else Line, shape)
        active -> Modifier
            .clip(shape)
            .background(Blue)
            .border(2.5.dp, skin.borderColor, shape)
        else -> Modifier.shellPanelSurface(skin, shape, shadowDp = 3f)
    }
    Box(
        modifier = Modifier
            .size(32.dp)
            .then(surface)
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
            text = "考",
            style = TextStyle(
                fontFamily = AppFont,
                fontSize = 14.sp,
                fontWeight = if (skin.holo) FontWeight.Black else FontWeight.SemiBold,
                color = if (active) Color.White else if (skin.holo) skin.ink else Ink2
            )
        )
    }
}

@Composable
fun IpIconButton(
    iconRes: Int,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    tint: Color = Ink2,
    size: androidx.compose.ui.unit.Dp = 32.dp,
    iconSize: androidx.compose.ui.unit.Dp = 16.dp
) {
    val haptics = rememberHaptics()
    val skin = LocalCardSkin.current
    val shape = RoundedCornerShape(9.dp)
    val surface = if (skin.holo) {
        Modifier
            .drawBehind {
                val off = 3.dp.toPx()
                val radius = shape.topStart.toPx(this.size, this)
                drawRoundRect(
                    color = skin.shadowColor,
                    topLeft = Offset(off, off),
                    size = this.size,
                    cornerRadius = CornerRadius(radius, radius)
                )
            }
            .clip(shape)
            .background(skin.ink)
            .border(2.5.dp, skin.borderColor, shape)
    } else {
        Modifier
            .clip(shape)
            .background(Color.White)
            .border(1.dp, Line, shape)
    }
    Box(
        modifier = modifier
            .size(size)
            .then(surface)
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
            contentDescription = contentDescription,
            tint = if (skin.holo) skin.badgeInk else tint,
            modifier = Modifier.size(iconSize)
        )
    }
}

@Composable
fun MindMapChip(onClick: () -> Unit, modifier: Modifier = Modifier) {
    val haptics = rememberHaptics()
    val accent = LocalCardAccent.current
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(7.dp))
            .background(accent.soft)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = {
                    haptics.tap()
                    onClick()
                }
            )
            .padding(horizontal = 7.dp, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            painter = painterResource(R.drawable.ic_ip_mindmap),
            contentDescription = "打开知识脑图",
            tint = accent.deep,
            modifier = Modifier.size(11.dp)
        )
        Spacer(Modifier.width(3.dp))
        BasicText(
            text = "脑图",
            style = TextStyle(
                fontFamily = AppFont,
                fontSize = 10.5.sp,
                fontWeight = FontWeight.SemiBold,
                color = accent.deep
            )
        )
    }
}

@Composable
fun CardReviewStatus(
    mastered: Boolean,
    modifier: Modifier = Modifier,
    fontSize: TextUnit = 11.5.sp
) {
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Box(
            modifier = Modifier
                .size(5.dp)
                .clip(CircleShape)
                .background(if (mastered) Green else Color(0xFFB9C2D2))
        )
        BasicText(
            text = if (mastered) "已掌握" else "待复习",
            style = TextStyle(
                fontFamily = AppFont,
                fontSize = fontSize,
                fontWeight = FontWeight.Medium,
                color = if (mastered) Green else Muted
            ),
            maxLines = 1
        )
    }
}

@Composable
fun SeenCountBadge(
    count: Int,
    modifier: Modifier = Modifier,
    fontSize: TextUnit = 11.5.sp
) {
    val active = count > 0
    val accent = LocalCardAccent.current
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Icon(
            painter = painterResource(R.drawable.ic_ip_preview_open),
            contentDescription = "看过次数",
            tint = if (active) accent.deep else Muted,
            modifier = Modifier.size(13.dp)
        )
        BasicText(
            text = count.toString(),
            style = TextStyle(
                fontFamily = AppFont,
                fontSize = fontSize,
                fontWeight = FontWeight.Medium,
                color = if (active) accent.deep else Muted,
                fontFeatureSettings = "tnum"
            ),
            maxLines = 1
        )
    }
}

@Composable
fun RatingBar(
    onKnow: () -> Unit,
    onFuzzy: () -> Unit,
    onForgot: () -> Unit,
    modifier: Modifier = Modifier
) {
    val skin = LocalCardSkin.current
    val barSurface = if (skin.holo) {
        Modifier
            .background(Brush.verticalGradient(listOf(skin.panelTop, skin.panelBottom)))
            .drawWithCache {
                val band = 7.dp.toPx()
                val divider = 2.5.dp.toPx()
                val glow = Brush.radialGradient(
                    colors = listOf(skin.glowColor, Color.Transparent),
                    center = Offset(size.width * 0.88f, 0f),
                    radius = size.width * 0.72f
                )
                val step = 15.dp.toPx()
                val dotRadius = 1.15.dp.toPx()
                val dots = ArrayList<Offset>()
                var y = band + divider + step * 0.55f
                while (y < size.height) {
                    var x = step * 0.5f
                    while (x < size.width) {
                        dots.add(Offset(x, y))
                        x += step
                    }
                    y += step
                }
                val burstRight = buildBurstPath(
                    center = Offset(size.width * 0.93f, size.height * 0.58f),
                    radius = 38.dp.toPx(),
                    points = 12,
                    innerRatio = 0.48f
                )
                val burstLeft = buildBurstPath(
                    center = Offset(size.width * 0.07f, size.height * 0.52f),
                    radius = 30.dp.toPx(),
                    points = 10,
                    innerRatio = 0.46f
                )
                onDrawBehind {
                    drawRect(brush = glow)
                    drawPath(burstLeft, skin.accent.copy(alpha = 0.10f))
                    drawPath(burstRight, Color.White.copy(alpha = 0.55f))
                    for (dot in dots) drawCircle(skin.dotColor, radius = dotRadius, center = dot)
                    drawRect(
                        brush = Brush.horizontalGradient(listOf(skin.headerTop, skin.headerBottom)),
                        topLeft = Offset.Zero,
                        size = Size(size.width, band)
                    )
                    val barH = band - 3.dp.toPx()
                    var bx = size.width - 72.dp.toPx()
                    var i = 0
                    while (bx < size.width - 14.dp.toPx()) {
                        val w = (1.2f + (i * 7 % 5) * 0.45f).dp.toPx()
                        val gap = (1.4f + (i * 3 % 4) * 0.35f).dp.toPx()
                        drawRect(
                            color = skin.ink.copy(alpha = 0.75f),
                            topLeft = Offset(bx, 1.5.dp.toPx()),
                            size = Size(w, barH)
                        )
                        bx += w + gap
                        i++
                    }
                    drawRect(
                        color = skin.borderColor,
                        topLeft = Offset(0f, band),
                        size = Size(size.width, divider)
                    )
                }
            }
    } else {
        Modifier
            .background(Color(0xB8F7F8FB))
            .drawBehind {
                drawLine(
                    color = Color(0xD9FFFFFF),
                    start = Offset(0f, 0f),
                    end = Offset(size.width, 0f),
                    strokeWidth = 1.dp.toPx()
                )
            }
    }
    Box(
        modifier = modifier
            .fillMaxWidth()
            .then(barSurface)
            .windowInsetsPadding(WindowInsets.navigationBars),
        contentAlignment = Alignment.Center
    ) {
        Row(
            modifier = Modifier
                .widthIn(max = 560.dp)
                .fillMaxWidth()
                .height(64.dp)
                .padding(horizontal = 22.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            RateButton("认识", Teal, onKnow, Modifier.weight(1f))
            RateButton("模糊", Amber, onFuzzy, Modifier.weight(1f))
            RateButton("忘记了", Red, onForgot, Modifier.weight(1f))
        }
    }
}

@Composable
fun StudyProgressContent(
    stats: StatsUi,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.Bottom
    ) {
        Column(Modifier.weight(1f)) {
            BasicText(
                text = "本轮掌握度",
                style = TextOverline
            )
            Spacer(Modifier.height(2.dp))
            Row(verticalAlignment = Alignment.Bottom) {
                BasicText(
                    text = stats.percent.toString(),
                    style = TextDisplay
                )
                Spacer(Modifier.width(2.dp))
                BasicText(
                    text = "%",
                    modifier = Modifier.padding(bottom = 4.dp),
                    style = TextStyle(
                        fontFamily = AppFont,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Ink2
                    )
                )
            }
            Spacer(Modifier.height(8.dp))
            val fraction by animateFloatAsState(
                targetValue = (stats.percent / 100f).coerceIn(0f, 1f),
                animationSpec = tween(450),
                label = "meter"
            )
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(3.dp)
                    .clip(RoundedCornerShape(99.dp))
                    .background(LineSoft)
            ) {
                Box(
                    Modifier
                        .fillMaxWidth(fraction)
                        .height(3.dp)
                        .clip(RoundedCornerShape(99.dp))
                        .background(Blue)
                )
            }
        }

        Spacer(Modifier.width(14.dp))

        Row(
            modifier = Modifier.padding(bottom = 3.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            StudyStatItem(label = "已掌握") {
                BasicText(
                    text = stats.masteredCount.toString(),
                    style = TextStyle(
                        fontFamily = AppFont,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        color = Ink,
                        fontFeatureSettings = "tnum"
                    )
                )
                BasicText(
                    text = " / ${stats.total} 张",
                    style = TextStyle(
                        fontFamily = AppFont,
                        fontSize = 11.5.sp,
                        color = Muted
                    )
                )
            }
            StudyStatItem(label = "今日复习") {
                BasicText(
                    text = stats.todayReviews.toString(),
                    style = TextStyle(
                        fontFamily = AppFont,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        color = Ink,
                        fontFeatureSettings = "tnum"
                    )
                )
                BasicText(
                    text = " 张",
                    style = TextStyle(
                        fontFamily = AppFont,
                        fontSize = 11.5.sp,
                        color = Muted
                    )
                )
            }
        }
    }
}

@Composable
private fun StudyStatItem(label: String, value: @Composable () -> Unit) {
    Column {
        BasicText(
            text = label,
            style = TextOverline,
            maxLines = 1
        )
        Spacer(Modifier.height(3.dp))
        Row(verticalAlignment = Alignment.Bottom) {
            value()
        }
    }
}

@Composable
private fun RateButton(
    label: String,
    accent: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val interaction = remember { MutableInteractionSource() }
    val skin = LocalCardSkin.current
    val haptics = rememberHaptics()
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.94f else 1f,
        animationSpec = tween(120),
        label = "ratePress"
    )
    Column(
        modifier = modifier
            .height(64.dp)
            .clickable(
                interactionSource = interaction,
                indication = null,
                onClick = {
                    haptics.confirm()
                    onClick()
                }
            )
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        BasicText(
            text = label,
            style = TextStyle(
                fontFamily = AppFont,
                fontSize = 16.sp,
                fontWeight = if (skin.holo) FontWeight.Black else FontWeight.SemiBold,
                letterSpacing = if (skin.holo) 0.9.sp else 0.6.sp,
                color = Ink
            )
        )
        Spacer(Modifier.height(if (skin.holo) 8.dp else 7.dp))
        if (skin.holo) {
            Box(
                Modifier
                    .width(26.dp)
                    .height(7.dp)
                    .drawBehind {
                        val r = 2.dp.toPx()
                        val off = 1.5.dp.toPx()
                        val w = size.width - off
                        val h = size.height - off
                        drawRoundRect(
                            color = skin.shadowColor,
                            topLeft = Offset(off, off),
                            size = Size(w, h),
                            cornerRadius = CornerRadius(r, r)
                        )
                        drawRoundRect(
                            color = accent,
                            topLeft = Offset.Zero,
                            size = Size(w, h),
                            cornerRadius = CornerRadius(r, r)
                        )
                        drawRoundRect(
                            color = skin.borderColor,
                            topLeft = Offset.Zero,
                            size = Size(w, h),
                            cornerRadius = CornerRadius(r, r),
                            style = Stroke(width = 1.5.dp.toPx())
                        )
                    }
            )
        } else {
            Box(
                Modifier
                    .width(18.dp)
                    .height(4.dp)
                    .clip(RoundedCornerShape(99.dp))
                    .background(accent)
            )
        }
    }
}
