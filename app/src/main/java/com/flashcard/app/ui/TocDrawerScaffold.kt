package com.flashcard.app.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicText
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
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * 通用左侧目录抽屉：统一使用 pageEnterFromLeft/pageExitToLeft 动画，
 * 支持点击遮罩关闭与左滑跟手收起。
 */
@Composable
fun CommonTocDrawer(
    visible: Boolean,
    onDismiss: () -> Unit,
    title: String = "目录",
    meta: String? = null,
    surface: Color = Color.White,
    content: @Composable () -> Unit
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
                    .background(surface)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {}
                    )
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
                        text = title,
                        modifier = Modifier.weight(1f),
                        style = TextStyle(
                            fontFamily = AppFont,
                            fontSize = 17.sp,
                            fontWeight = FontWeight.Bold,
                            color = Ink
                        )
                    )
                    if (!meta.isNullOrBlank()) {
                        BasicText(
                            text = meta,
                            style = TextStyle(
                                fontFamily = AppFont,
                                fontSize = 11.5.sp,
                                color = Muted
                            )
                        )
                    }
                }
                Spacer(Modifier.height(10.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                        .height(1.dp)
                        .background(Color(0xFFEDF0F6))
                )
                Spacer(Modifier.height(6.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                ) {
                    content()
                }
            }
        }
    }
}
