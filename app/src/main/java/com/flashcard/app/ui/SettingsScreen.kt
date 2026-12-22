package com.flashcard.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.flashcard.app.R

@Composable
fun SettingsScreen(
    visible: Boolean,
    stats: StatsUi,
    currentMode: CarouselMode,
    onSelectMode: (CarouselMode) -> Unit,
    onClose: () -> Unit
) {
    var subPage by remember { mutableStateOf(false) }
    LaunchedEffect(visible) {
        if (!visible) subPage = false
    }
    BackHandler(enabled = visible && subPage) { subPage = false }

    AnimatedVisibility(
        visible = visible,
        enter = slideInHorizontally(
            animationSpec = tween(300, easing = FastOutSlowInEasing)
        ) { it } + fadeIn(tween(180)),
        exit = slideOutHorizontally(tween(240)) { it } + fadeOut(tween(160))
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(AppBg)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {}
                )
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
            ) {
                SettingsHeader(title = "设置", onBack = onClose)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .verticalScroll(rememberScrollState())
                        .padding(start = 16.dp, end = 16.dp, bottom = 28.dp)
                        .windowInsetsPadding(WindowInsets.navigationBars)
                ) {
                    SectionLabel("学习")
                    GroupCard {
                        StatsContent(stats)
                    }

                    SectionLabel("复习")
                    GroupCard {
                        SettingsRow(
                            title = "轮转样式",
                            value = "${currentMode.no} ${currentMode.title}",
                            onClick = { subPage = true }
                        )
                        RowDivider()
                        SettingsRow(title = "每日新卡上限", value = "20 张")
                        RowDivider()
                        SettingsRow(title = "目标保留率", value = "90%")
                    }

                    SectionLabel("关于")
                    GroupCard {
                        SettingsRow(title = "版本", value = "0.1.0")
                        RowDivider()
                        SettingsRow(title = "数据存储", value = "本地 SQLite")
                    }

                    Spacer(Modifier.height(24.dp))
                    BasicText(
                        text = "闪卡复习 · 本地离线学习",
                        modifier = Modifier.align(Alignment.CenterHorizontally),
                        style = TextStyle(fontSize = 11.sp, color = Muted)
                    )
                }
            }

            AnimatedVisibility(
                visible = subPage,
                enter = slideInHorizontally(
                    animationSpec = tween(260, easing = FastOutSlowInEasing)
                ) { it },
                exit = slideOutHorizontally(tween(220)) { it }
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(AppBg)
                        .statusBarsPadding()
                ) {
                    SettingsHeader(title = "轮转样式", onBack = { subPage = false })
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .verticalScroll(rememberScrollState())
                            .padding(start = 16.dp, end = 16.dp, bottom = 28.dp)
                            .windowInsetsPadding(WindowInsets.navigationBars)
                    ) {
                        GroupCard {
                            CarouselMode.entries.forEachIndexed { index, mode ->
                                if (index > 0) RowDivider()
                                ModeRow(
                                    mode = mode,
                                    selected = mode == currentMode,
                                    onClick = {
                                        onSelectMode(mode)
                                        subPage = false
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsHeader(title: String, onBack: () -> Unit) {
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
                    onClick = onBack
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
        BasicText(
            text = title,
            style = TextStyle(
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold,
                color = Ink
            )
        )
    }
}

@Composable
private fun SectionLabel(title: String) {
    BasicText(
        text = title,
        modifier = Modifier.padding(start = 8.dp, top = 20.dp, bottom = 8.dp),
        style = TextStyle(
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = 0.3.sp,
            color = Muted
        )
    )
}

@Composable
private fun GroupCard(content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(Color.White)
            .border(1.dp, Line, RoundedCornerShape(16.dp)),
        content = content
    )
}

@Composable
private fun RowDivider() {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 16.dp)
            .height(1.dp)
            .background(LineSoft)
    )
}

@Composable
private fun SettingsRow(
    title: String,
    value: String,
    onClick: (() -> Unit)? = null
) {
    val interaction = remember { MutableInteractionSource() }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(52.dp)
            .then(
                if (onClick != null) {
                    Modifier.clickable(
                        interactionSource = interaction,
                        indication = null,
                        onClick = onClick
                    )
                } else {
                    Modifier
                }
            )
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        BasicText(
            text = title,
            modifier = Modifier.weight(1f),
            style = TextStyle(fontSize = 14.5.sp, color = Ink)
        )
        BasicText(
            text = value,
            style = TextStyle(fontSize = 13.sp, color = Muted),
            maxLines = 1
        )
        if (onClick != null) {
            Spacer(Modifier.width(5.dp))
            Icon(
                painter = painterResource(R.drawable.ic_ip_arrow_right),
                contentDescription = null,
                tint = Muted,
                modifier = Modifier.size(13.dp)
            )
        }
    }
}

@Composable
private fun ModeRow(
    mode: CarouselMode,
    selected: Boolean,
    onClick: () -> Unit
) {
    val interaction = remember { MutableInteractionSource() }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(
                interactionSource = interaction,
                indication = null,
                onClick = onClick
            )
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        BasicText(
            text = mode.no,
            modifier = Modifier.width(28.dp),
            style = TextStyle(
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                color = if (selected) BlueDeep else Muted
            )
        )
        Column(Modifier.weight(1f)) {
            BasicText(
                text = "${mode.short} · ${mode.title}",
                style = TextStyle(
                    fontSize = 14.5.sp,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                    color = Ink
                )
            )
            Spacer(Modifier.height(2.dp))
            BasicText(
                text = mode.desc,
                style = TextStyle(fontSize = 11.5.sp, color = Muted)
            )
        }
        if (selected) {
            Icon(
                painter = painterResource(R.drawable.ic_ip_check),
                contentDescription = "已选中",
                tint = Blue,
                modifier = Modifier.size(16.dp)
            )
        }
    }
}

@Composable
private fun StatsContent(stats: StatsUi) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 17.dp, vertical = 16.dp),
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
            horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(16.dp)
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
