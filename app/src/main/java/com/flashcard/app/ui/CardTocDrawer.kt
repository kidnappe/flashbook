package com.flashcard.app.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.flashcard.app.R
import com.flashcard.app.model.Card
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

enum class TocMode(val label: String) {
    REVIEW("复习模式"),
    PREVIEW("预习模式")
}

private fun chapterOf(card: Card): String {
    val parts = card.chapter.trim().split(Regex("\\s+"))
    val first = parts.firstOrNull().orEmpty()
    return if (first.startsWith("第") || first == "导论" || first == "总论") first else card.chapter.ifBlank { "未分章" }
}

private fun sectionOf(card: Card): String {
    val parts = card.chapter.trim().split(Regex("\\s+"))
    return if (parts.size > 1) parts.drop(1).joinToString(" ") else ""
}

/** 卡片 id 的章-节-序号排序键，用于目录按教材顺序稳定排序。 */
private fun cardIdOrder(id: String): String {
    val m = Regex("-(\\d+)-(\\d+)-(\\d+)$").find(id) ?: return "999-999-999"
    return listOf(
        m.groupValues[1].toIntOrNull() ?: 999,
        m.groupValues[2].toIntOrNull() ?: 999,
        m.groupValues[3].toIntOrNull() ?: 999
    ).joinToString("-") { it.toString().padStart(3, '0') }
}

private fun minCardOrder(items: List<Pair<Int, Card>>): String =
    items.minOfOrNull { cardIdOrder(it.second.id) } ?: "999-999-999"

@Composable
fun CardTocDrawer(
    visible: Boolean,
    mode: TocMode,
    onModeChange: (TocMode) -> Unit,
    reviewItems: List<Pair<Int, Card>>,
    previewItems: List<Pair<Int, Card>>,
    currentCardId: String?,
    bookmarkedItems: List<Card>,
    onSelectReview: (Int) -> Unit,
    onSelectPreview: (Int) -> Unit,
    onSelectBookmark: (Card) -> Unit,
    onOpenBookmarks: () -> Unit = {},
    bookmarksOnly: Boolean = false,
    onDismiss: () -> Unit
) {
    val density = LocalDensity.current
    val haptics = rememberHaptics()
    val screenWidthDp = LocalConfiguration.current.screenWidthDp
    val drawerWidth = if (screenWidthDp >= 600) {
        minOf(400f, screenWidthDp * 0.42f).dp
    } else {
        minOf(308f, screenWidthDp * 0.86f).dp
    }
    val drawerWidthPx = with(density) { drawerWidth.toPx() }
    val dismissThreshold = with(density) { 44.dp.toPx() }
    val flingVelocity = with(density) { 260.dp.toPx() }
    var dragX by remember { mutableFloatStateOf(0f) }
    var animJob by remember { mutableStateOf<Job?>(null) }
    val scope = rememberCoroutineScope()
    val velocityTracker = remember { VelocityTracker() }
    LaunchedEffect(visible) {
        if (visible) {
            animJob?.cancel()
            dragX = 0f
        }
    }
    val scrimProgress = (-dragX / drawerWidthPx).coerceIn(0f, 1f)

    fun animateDrag(target: Float, durationMs: Int, onDone: () -> Unit = {}) {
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

    Box(Modifier.fillMaxSize()) {
        AnimatedVisibility(
            visible = visible,
            enter = fadeIn(tween(180)),
            exit = fadeOut(tween(160))
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer { alpha = 1f - scrimProgress }
                    .background(Color(0x660F172A))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {
                            haptics.tap()
                            onDismiss()
                        }
                    )
            )
        }
        AnimatedVisibility(
            visible = visible,
            enter = pageEnterFromLeft(),
            exit = pageExitToLeft(),
            modifier = Modifier.align(Alignment.CenterStart)
        ) {
            val items = when {
                bookmarksOnly -> bookmarkedItems.mapIndexed { idx, card -> idx to card }
                mode == TocMode.REVIEW -> reviewItems
                else -> previewItems
            }
            val grouped = remember(items) {
                items.groupBy { chapterOf(it.second) }
                    .toList()
                    .sortedBy { (_, list) -> minCardOrder(list) }
            }
            fun selectCard(index: Int, card: Card) {
                haptics.snap()
                when {
                    bookmarksOnly -> onSelectBookmark(card)
                    mode == TocMode.REVIEW -> onSelectReview(index)
                    else -> onSelectPreview(index)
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
                                dragX = (dragX + dragAmount).coerceIn(-size.width.toFloat(), 0f)
                            },
                            onDragEnd = {
                                val vx = velocityTracker.calculateVelocity().x
                                if (dragX < -dismissThreshold || vx < -flingVelocity) {
                                    animateDrag(-size.width.toFloat(), 140) { onDismiss() }
                                } else {
                                    animateDrag(0f, 180)
                                }
                            },
                            onDragCancel = { animateDrag(0f, 180) }
                        )
                    }
                    .fillMaxHeight()
                    .width(drawerWidth)
                    .background(Color.White)
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .padding(top = 12.dp, bottom = 10.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    BasicText(
                        text = "目录",
                        modifier = Modifier.weight(1f),
                        style = TextStyle(
                            fontFamily = AppFont,
                            fontSize = 17.sp,
                            fontWeight = FontWeight.Bold,
                            color = Ink
                        )
                    )
                    if (!bookmarksOnly) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(BlueSoft)
                                .clickable {
                                    haptics.tap()
                                    onOpenBookmarks()
                                }
                                .padding(horizontal = 10.dp, vertical = 5.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            BasicText(
                                text = "收藏 ${bookmarkedItems.size}",
                                style = TextStyle(
                                    fontFamily = AppFont,
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = BlueDeep
                                )
                            )
                        }
                    }
                }

                Spacer(Modifier.height(10.dp))
                if (bookmarksOnly) {
                    BasicText(
                        text = "已收藏 ${bookmarkedItems.size} 张",
                        modifier = Modifier.padding(horizontal = 16.dp),
                        style = TextStyle(
                            fontFamily = AppFont,
                            fontSize = 10.5.sp,
                            color = Muted
                        )
                    )
                } else {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(Color(0xFFF2F5FA))
                            .padding(3.dp)
                    ) {
                        TocMode.entries.forEach { item ->
                            val selected = item == mode
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(if (selected) Color.White else Color.Transparent)
                                    .clickable {
                                        haptics.tap()
                                        onModeChange(item)
                                    }
                                    .padding(vertical = 7.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                BasicText(
                                    text = item.label,
                                    style = TextStyle(
                                        fontFamily = AppFont,
                                        fontSize = 12.sp,
                                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                        color = if (selected) BlueDeep else Muted
                                    )
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(7.dp))
                    BasicText(
                        text = if (mode == TocMode.REVIEW) {
                            "当前复习队列 ${reviewItems.size} 张"
                        } else {
                            "全书 ${previewItems.size} 张 · 可提前评分"
                        },
                        modifier = Modifier.padding(horizontal = 16.dp),
                        style = TextStyle(
                            fontFamily = AppFont,
                            fontSize = 10.5.sp,
                            color = Muted
                        )
                    )
                }
                Spacer(Modifier.height(6.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                        .height(1.dp)
                        .background(Color(0xFFEDF0F6))
                )

                if (items.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        contentAlignment = Alignment.Center
                    ) {
                        BasicText(
                            text = when {
                                bookmarksOnly -> "暂无收藏"
                                mode == TocMode.REVIEW -> "今日复习队列为空"
                                else -> "本书暂无卡片"
                            },
                            style = TextStyle(
                                fontFamily = AppFont,
                                fontSize = 12.sp,
                                color = Muted
                            )
                        )
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .padding(top = 6.dp)
                    ) {
                        grouped.forEach { (chapter, chapterCards) ->
                            item(key = "ch-$chapter") {
                                BasicText(
                                    text = chapter,
                                    modifier = Modifier.padding(
                                        start = 16.dp,
                                        end = 16.dp,
                                        top = 9.dp,
                                        bottom = 4.dp
                                    ),
                                    style = TextStyle(
                                        fontFamily = AppFont,
                                        fontSize = 12.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = Ink
                                    )
                                )
                            }
                            chapterCards.groupBy { sectionOf(it.second) }
                                .toList()
                                .sortedBy { (_, list) -> minCardOrder(list) }
                                .forEach { (section, sectionCards) ->
                                if (section.isNotBlank()) {
                                    item(key = "sec-$chapter-$section") {
                                        BasicText(
                                            text = section,
                                            modifier = Modifier.padding(
                                                start = 16.dp,
                                                end = 16.dp,
                                                top = 3.dp,
                                                bottom = 2.dp
                                            ),
                                            style = TextStyle(
                                                fontFamily = AppFont,
                                                fontSize = 11.5.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                color = Ink2
                                            )
                                        )
                                    }
                                }
                                items(
                                    items = sectionCards.sortedBy { cardIdOrder(it.second.id) },
                                    key = {
                                        val prefix = when {
                                            bookmarksOnly -> "b"
                                            mode == TocMode.REVIEW -> "r"
                                            else -> "p"
                                        }
                                        "$prefix-${it.second.id}"
                                    }
                                ) { (index, card) ->
                                    val active = card.id == currentCardId
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 10.dp, vertical = 1.dp)
                                            .clip(RoundedCornerShape(9.dp))
                                            .background(if (active) Color(0xFFEAF1FF) else Color.Transparent)
                                            .clickable {
                                                selectCard(index, card)
                                            }
                                            .padding(horizontal = 8.dp, vertical = 7.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        BasicText(
                                            text = card.title,
                                            modifier = Modifier.weight(1f),
                                            style = TextStyle(
                                                fontFamily = AppFont,
                                                fontSize = 12.sp,
                                                lineHeight = 16.sp,
                                                fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                                                color = if (active) BlueDeep else Ink2
                                            ),
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        if (card.page.isNotBlank()) {
                                            Spacer(Modifier.width(6.dp))
                                            BasicText(
                                                text = card.page,
                                                style = TextStyle(
                                                    fontFamily = AppFont,
                                                    fontSize = 10.sp,
                                                    color = Muted
                                                )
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
    }
}
