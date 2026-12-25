package com.flashcard.app.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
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
    modifier: Modifier = Modifier
) {
    var menuOpen by remember { mutableStateOf(false) }
    val haptics = rememberHaptics()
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
                            tint = Ink2,
                            modifier = Modifier.size(13.dp)
                        )
                    }

                    DropdownMenu(
                        expanded = menuOpen,
                        onDismissRequest = { menuOpen = false },
                        modifier = Modifier.background(Color.White)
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
                                        Box(
                                            modifier = Modifier
                                                .size(32.dp)
                                                .clip(RoundedCornerShape(8.dp))
                                                .background(
                                                    Brush.verticalGradient(
                                                        listOf(
                                                            parseCoverColor(book.coverStart),
                                                            parseCoverColor(book.coverEnd)
                                                        )
                                                    )
                                                )
                                        )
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
    Box(
        modifier = Modifier
            .size(32.dp)
            .clip(RoundedCornerShape(9.dp))
            .background(if (active) Blue else Color.White)
            .border(1.dp, if (active) Blue else Line, RoundedCornerShape(9.dp))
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
                fontWeight = FontWeight.SemiBold,
                color = if (active) Color.White else Ink2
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
    Box(
        modifier = modifier
            .size(size)
            .clip(RoundedCornerShape(9.dp))
            .background(Color.White)
            .border(1.dp, Line, RoundedCornerShape(9.dp))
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
            tint = tint,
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
    Box(
        modifier = modifier
            .fillMaxWidth()
            .background(Color(0xB8F7F8FB))
            .drawBehind {
                drawLine(
                    color = Color(0xD9FFFFFF),
                    start = Offset(0f, 0f),
                    end = Offset(size.width, 0f),
                    strokeWidth = 1.dp.toPx()
                )
            }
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
                    .background(Color(0xFFE3E9F2))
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
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 0.6.sp,
                color = Ink
            )
        )
        Spacer(Modifier.height(7.dp))
        Box(
            Modifier
                .width(18.dp)
                .height(4.dp)
                .clip(RoundedCornerShape(99.dp))
                .background(accent)
        )
    }
}
