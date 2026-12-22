package com.flashcard.app.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.flashcard.app.R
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
    autoOn: Boolean,
    onToggleAuto: () -> Unit,
    onOpenShelf: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(start = 20.dp, end = 20.dp, top = 13.dp),
        verticalAlignment = Alignment.Top
    ) {
        Row(
            modifier = Modifier.weight(1f),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(9.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(30.dp)
                    .clip(RoundedCornerShape(9.dp))
                    .background(Color.White)
                    .border(1.dp, Line, RoundedCornerShape(9.dp)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_ip_book_open),
                    contentDescription = null,
                    tint = Blue,
                    modifier = Modifier.size(17.dp)
                )
            }
            Column {
                BasicText(
                    text = "闪卡复习",
                    style = TextStyle(
                        fontSize = 21.sp,
                        lineHeight = 25.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.2.sp,
                        color = Ink
                    )
                )
                Spacer(Modifier.height(3.dp))
                BasicText(
                    text = "思想政治教育方法论 · 试点 30 张",
                    style = TextStyle(fontSize = 11.5.sp, color = Muted),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        Spacer(Modifier.width(8.dp))

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            val pillShape = RoundedCornerShape(9.dp)
            Row(
                modifier = Modifier
                    .height(32.dp)
                    .then(
                        if (autoOn) {
                            Modifier
                                .shadow(
                                    elevation = 8.dp,
                                    shape = pillShape,
                                    ambientColor = Color(0x802F6BFF),
                                    spotColor = Color(0x802F6BFF)
                                )
                                .clip(pillShape)
                                .background(Blue)
                        } else {
                            Modifier
                                .clip(pillShape)
                                .background(Color.White)
                                .border(1.dp, Line, pillShape)
                        }
                    )
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = onToggleAuto
                    )
                    .padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    painter = painterResource(if (autoOn) R.drawable.ic_ip_pause else R.drawable.ic_ip_play),
                    contentDescription = null,
                    tint = if (autoOn) Color.White else Ink2,
                    modifier = Modifier.size(if (autoOn) 12.dp else 13.dp)
                )
                BasicText(
                    text = if (autoOn) "暂停演示" else "自动演示",
                    style = TextStyle(
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = 0.2.sp,
                        color = if (autoOn) Color.White else Ink2
                    ),
                    maxLines = 1
                )
            }

            IpIconButton(
                iconRes = R.drawable.ic_ip_bookshelf,
                contentDescription = "打开书架",
                onClick = onOpenShelf
            )

            IpIconButton(
                iconRes = R.drawable.ic_ip_setting,
                contentDescription = "打开设置",
                onClick = onOpenSettings
            )
        }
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
    Box(
        modifier = modifier
            .size(size)
            .clip(RoundedCornerShape(9.dp))
            .background(Color.White)
            .border(1.dp, Line, RoundedCornerShape(9.dp))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick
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
            .windowInsetsPadding(WindowInsets.navigationBars)
    ) {
        Row(
            modifier = Modifier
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
private fun RateButton(
    label: String,
    accent: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val interaction = remember { MutableInteractionSource() }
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
                onClick = onClick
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
                fontSize = 16.5.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 1.sp,
                color = Color(0xFF182033)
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

@Composable
fun SettingsSheet(
    visible: Boolean,
    stats: StatsUi,
    currentMode: CarouselMode,
    onSelectMode: (CarouselMode) -> Unit,
    onClose: () -> Unit
) {
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(180)),
        exit = fadeOut(tween(150))
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0x570F1729))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onClose
                )
        ) {
            AnimatedVisibility(
                visible = visible,
                enter = slideInVertically(
                    animationSpec = tween(300, easing = FastOutSlowInEasing)
                ) { it / 5 } + fadeIn(tween(200)),
                exit = slideOutVertically(tween(200)) { it / 5 } + fadeOut(tween(160)),
                modifier = Modifier.align(Alignment.BottomCenter)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .fillMaxHeight(0.9f)
                        .clip(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp))
                        .background(AppBg)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = {}
                        )
                        .windowInsetsPadding(WindowInsets.navigationBars)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 20.dp, end = 20.dp, top = 18.dp, bottom = 10.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        Column(Modifier.weight(1f)) {
                            BasicText(
                                text = "设置",
                                style = TextStyle(
                                    fontSize = 19.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Ink
                                )
                            )
                            Spacer(Modifier.height(4.dp))
                            BasicText(
                                text = "学习统计与轮转样式",
                                style = TextStyle(fontSize = 11.5.sp, color = Muted)
                            )
                        }
                        Box(
                            modifier = Modifier
                                .size(32.dp)
                                .clip(RoundedCornerShape(9.dp))
                                .background(Color.White)
                                .border(1.dp, Line, RoundedCornerShape(9.dp))
                                .clickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = null,
                                    onClick = onClose
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.ic_ip_close),
                                contentDescription = "关闭设置",
                                tint = Ink2,
                                modifier = Modifier.size(15.dp)
                            )
                        }
                    }

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .verticalScroll(rememberScrollState())
                            .padding(start = 20.dp, end = 20.dp, top = 6.dp, bottom = 22.dp)
                    ) {
                        SectionLabel(title = "学习统计")
                        StatsCard(stats)
                        Spacer(Modifier.height(18.dp))
                        SectionLabel(
                            title = "轮转样式",
                            trailing = "${currentMode.no} ${currentMode.title}"
                        )
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            CarouselMode.entries.chunked(2).forEach { row ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    row.forEach { mode ->
                                        ModeOption(
                                            mode = mode,
                                            active = mode == currentMode,
                                            onClick = { onSelectMode(mode) },
                                            modifier = Modifier.weight(1f)
                                        )
                                    }
                                    if (row.size == 1) {
                                        Spacer(Modifier.weight(1f))
                                    }
                                }
                            }
                        }
                        Spacer(Modifier.height(10.dp))
                        BasicText(
                            text = "点击卡片 · 原地翻面查看考点解析（05 翻牌）",
                            style = TextStyle(
                                fontSize = 11.sp,
                                lineHeight = 17.sp,
                                color = Muted
                            )
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SectionLabel(title: String, trailing: String? = null) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 8.dp),
        verticalAlignment = Alignment.Bottom
    ) {
        BasicText(
            text = title,
            style = TextStyle(
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 0.2.sp,
                color = Ink
            )
        )
        if (trailing != null) {
            Spacer(Modifier.weight(1f))
            BasicText(
                text = trailing,
                style = TextStyle(fontSize = 11.sp, color = Muted)
            )
        }
    }
}

@Composable
private fun StatsCard(stats: StatsUi) {
    val shape = RoundedCornerShape(18.dp)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(Color.White)
            .border(1.dp, Line, shape)
            .padding(horizontal = 17.dp, vertical = 15.dp),
        verticalAlignment = Alignment.Bottom
    ) {
        Column(Modifier.weight(1f)) {
            BasicText(
                text = "本轮掌握度",
                style = TextStyle(fontSize = 11.sp, color = Muted)
            )
            Spacer(Modifier.height(2.dp))
            Row(verticalAlignment = Alignment.Bottom) {
                BasicText(
                    text = stats.percent.toString(),
                    style = TextStyle(
                        fontSize = 40.sp,
                        lineHeight = 40.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = (-0.8).sp,
                        color = Ink
                    )
                )
                Spacer(Modifier.width(2.dp))
                BasicText(
                    text = "%",
                    modifier = Modifier.padding(bottom = 4.dp),
                    style = TextStyle(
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
                    .width(170.dp)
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
            StatItem(label = "已掌握") {
                BasicText(
                    text = stats.masteredCount.toString(),
                    style = TextStyle(
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        color = Ink
                    )
                )
                BasicText(
                    text = " / ${stats.total} 张",
                    style = TextStyle(fontSize = 11.sp, color = Muted)
                )
            }
            StatItem(label = "今日复习") {
                BasicText(
                    text = stats.todayReviews.toString(),
                    style = TextStyle(
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        color = Ink
                    )
                )
                BasicText(
                    text = " 张",
                    style = TextStyle(fontSize = 11.sp, color = Muted)
                )
            }
        }
    }
}

@Composable
private fun StatItem(label: String, value: @Composable () -> Unit) {
    Column {
        BasicText(
            text = label,
            style = TextStyle(fontSize = 11.sp, color = Muted),
            maxLines = 1
        )
        Spacer(Modifier.height(3.dp))
        Row(verticalAlignment = Alignment.Bottom) {
            value()
        }
    }
}

@Composable
private fun ModeOption(
    mode: CarouselMode,
    active: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val shape = RoundedCornerShape(12.dp)
    Box(
        modifier = modifier
            .clip(shape)
            .background(
                if (active) {
                    Brush.verticalGradient(listOf(Color(0xFFF8FBFF), Color(0xFFEEF4FF)))
                } else {
                    Brush.verticalGradient(listOf(Color.White, Color.White))
                }
            )
            .border(
                width = 1.dp,
                color = if (active) Blue else Line,
                shape = shape
            )
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick
            )
            .padding(horizontal = 12.dp, vertical = 10.dp)
    ) {
        Column {
            Row(
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                BasicText(
                    text = mode.no,
                    style = TextStyle(
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.3.sp,
                        color = if (active) BlueDeep else Muted
                    )
                )
                BasicText(
                    text = mode.short,
                    style = TextStyle(
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = 0.2.sp,
                        color = if (active) BlueDeep else Ink
                    )
                )
            }
            Spacer(Modifier.height(4.dp))
            BasicText(
                text = mode.desc,
                style = TextStyle(
                    fontSize = 10.5.sp,
                    lineHeight = 15.sp,
                    color = Muted
                )
            )
        }
        if (active) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 2.dp, end = 2.dp)
                    .size(6.dp)
                    .clip(CircleShape)
                    .background(Blue)
            )
        }
    }
}

