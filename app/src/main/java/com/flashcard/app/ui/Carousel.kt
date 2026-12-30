package com.flashcard.app.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.derivedStateOf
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
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChangeIgnoreConsumed
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.flashcard.app.core.annotate.AnnotationScope
import com.flashcard.app.model.Card
import com.flashcard.app.model.KnowledgeGraph
import com.flashcard.app.model.KnowledgeNode
import com.flashcard.app.model.TextSpan
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

private data class SlotPose(
    val x: Float = 0f,
    val y: Float = 0f,
    val rotationX: Float = 0f,
    val rotationY: Float = 0f,
    val rotationZ: Float = 0f,
    val scale: Float = 1f,
    val alpha: Float = 1f,
    val blurDp: Float = 0f,
    val zIndex: Float = 0f,
    val visible: Boolean = true
)

private fun circularOffset(index: Int, position: Float, count: Int): Float {
    var d = (index - position) % count
    if (d > count / 2f) d -= count
    if (d < -count / 2f) d += count
    return d
}

private fun smoothstep(edge0: Float, edge1: Float, x: Float): Float {
    if (edge0 == edge1) return if (x < edge0) 0f else 1f
    val t = ((x - edge0) / (edge1 - edge0)).coerceIn(0f, 1f)
    return t * t * (3f - 2f * t)
}

private fun sinF(x: Float): Float = sin(x.toDouble()).toFloat()
private fun cosF(x: Float): Float = cos(x.toDouble()).toFloat()

/**
 * 记录轮转的行进方向（+1 前进 / -1 后退）。
 * 吸附动画期间以目标方向为准，保证回弹越界时仍按原方向区分滑出的旧卡与进场的新卡；
 * 拖拽期间 position 停在整数位，仅 dragSlides 变化，按 dragSlides 的位移方向更新。
 */
private class MotionTracker {
    private var lastDisplay = Float.NaN
    private var lastTarget = Float.NaN
    var dir = 0f
        private set

    fun update(display: Float, position: Float, target: Float): Float {
        if (lastDisplay.isNaN()) {
            lastDisplay = display
            lastTarget = target
            return dir
        }
        if (target != lastTarget) {
            val delta = target - display
            if (abs(delta) > 1e-4f) dir = if (delta > 0f) 1f else -1f
            lastTarget = target
        } else if (position == target) {
            val delta = display - lastDisplay
            if (abs(delta) > 1e-4f) dir = if (delta > 0f) 1f else -1f
        }
        lastDisplay = display
        return dir
    }
}

private fun poseFor(
    mode: CarouselMode,
    d: Float,
    cardW: Float,
    cardH: Float,
    density: Float,
    frac: Float,
    motionDir: Float = 0f
): SlotPose {
    val a = abs(d)
    val pi = PI.toFloat()
    return when (mode) {
        CarouselMode.STACK -> {
            if (a >= 1.5f) return SlotPose(visible = false)
            val fade = smoothstep(0.32f, 2.35f, a)
            val edge = 1f - smoothstep(1.15f, 1.5f, a)
            // 滑动中滑出的旧卡始终压在新卡后面，避免对称距离时 zIndex 相等造成层级跳变
            val outgoing = motionDir != 0f && d * motionDir < 0f && a < 0.999f
            SlotPose(
                x = d * cardW * 0.52f,
                y = a * 6f * density,
                rotationY = -d * 22f,
                rotationZ = -d * 3f,
                scale = 1f - min(a, 2f) * 0.055f,
                alpha = (1f - fade) * edge,
                blurDp = fade * 4.2f,
                zIndex = 200f - a * 10f - if (outgoing) 25f else 0f
            )
        }

        CarouselMode.FAN -> {
            if (a >= 1.45f) return SlotPose(visible = false)
            val lift = (1f - smoothstep(0f, 0.35f, a)) * 10f * density
            SlotPose(
                x = d * 68f * density,
                y = a * 14f * density - lift,
                rotationZ = d * 9f,
                scale = 1f - a * 0.04f,
                alpha = 1f - smoothstep(1.0f, 1.45f, a),
                zIndex = 200f - a * 10f
            )
        }

        CarouselMode.WHEEL -> {
            if (a >= 1.5f) return SlotPose(visible = false)
            val edge = 1f - smoothstep(1.15f, 1.5f, a)
            SlotPose(
                y = d * cardH * 0.68f,
                rotationX = d * 20f,
                scale = 1f - min(a, 2.3f) * 0.12f,
                alpha = (1f - smoothstep(1.3f, 2.3f, a)) * edge,
                zIndex = 200f - a * 10f
            )
        }

        CarouselMode.CUBE -> {
            if (a >= 1.5f) return SlotPose(visible = false)
            val edge = 1f - smoothstep(1.15f, 1.5f, a)
            SlotPose(
                x = d * cardW * 0.5f,
                rotationY = -d * 90f,
                alpha = (1f - smoothstep(0.95f, 1.6f, a)) * edge,
                zIndex = 200f - a * 10f
            )
        }

        CarouselMode.PEEK -> {
            if (a >= 1.5f) return SlotPose(visible = false)
            val edge = 1f - smoothstep(1.15f, 1.5f, a)
            SlotPose(
                x = d * (cardW + 12f * density),
                y = d * 3f * density,
                rotationZ = d * 6f,
                scale = 1f - min(a, 1.8f) * 0.06f,
                alpha = edge,
                zIndex = 250f - a * 50f
            )
        }

        CarouselMode.SCATTER -> {
            if (d <= -0.75f || d >= 4.6f) return SlotPose(visible = false)
            val k = d.coerceAtLeast(0f)
            val burst = sinF(pi * frac).coerceIn(0f, 1f).let { it * it }
            val baseX = sinF(k * pi) * 4f * density
            val baseY = k * 7f * density
            val baseRot = sinF(k * pi) * 3f
            val baseScale = 1f - k * 0.035f
            val scatterX = sinF(k * 2.0f + 0.6f) * (36f + k * 5f) * density
            val scatterY = cosF(k * 1.5f + 0.4f) * (26f + k * 4f) * density
            val scatterRot = sinF(k * 1.7f + 0.8f) * 14f
            val scatterScale = 0.90f - k * 0.01f
            val alphaIn = if (d < 0f) (1f + d / 0.75f).coerceIn(0f, 1f) else 1f
            val alphaOut = 1f - smoothstep(3.4f, 4.6f, k)
            SlotPose(
                x = baseX + burst * scatterX,
                y = baseY + burst * scatterY,
                rotationZ = baseRot + burst * scatterRot,
                scale = baseScale + burst * (scatterScale - baseScale),
                alpha = alphaIn * alphaOut,
                zIndex = 200f - k
            )
        }

        CarouselMode.PHOTO -> {
            if (a >= 1.5f) return SlotPose(visible = false)
            val dir = if (d >= 0f) 1f else -1f
            val peekX = cardW * 0.12f
            val peekRot = 3f
            val peekScale = 0.89f
            if (a > 1f) {
                // 堆叠更深处：继续向外退并淡出，被前一层遮住
                SlotPose(
                    x = dir * peekX * a,
                    rotationZ = dir * peekRot * a,
                    scale = 1f - (1f - peekScale) * a,
                    alpha = 1f - smoothstep(1.0f, 1.42f, a),
                    zIndex = 200f - a * 10f
                )
            } else {
                val bulge = sinF(pi * a)
                // 滑出的旧卡：朝行进方向滑开、侧倾、缩小并压到新卡后面，最后落回侧边探头位
                val outgoing = motionDir != 0f && dir != motionDir
                if (outgoing) {
                    SlotPose(
                        x = dir * (peekX * a + cardW * 0.40f * bulge),
                        y = 8f * density * bulge,
                        rotationZ = dir * (peekRot * a + 8.5f * bulge),
                        scale = 1f - (1f - peekScale) * a - 0.09f * bulge,
                        alpha = 1f,
                        zIndex = 200f - a * 10f
                    )
                } else {
                    // 进场的新卡：从另一侧的探头位滑正并放大到最前
                    val ease = a * a
                    SlotPose(
                        x = dir * peekX * a * (0.35f + 0.65f * ease),
                        rotationZ = dir * peekRot * a,
                        scale = 1f - (1f - peekScale) * a,
                        alpha = 1f,
                        zIndex = 200f - a * 10f
                    )
                }
            }
        }

    }
}

private fun hitTest(
    tap: Offset,
    stageW: Float,
    stageH: Float,
    cardW: Float,
    cardH: Float,
    mode: CarouselMode,
    position: Float,
    count: Int,
    density: Float,
    motionDir: Float = 0f
): Int? {
    val cx = stageW / 2f
    val cy = stageH / 2f
    val base = position.roundToInt()
    val frac = abs(position - base.toFloat())
    var best: Int? = null
    var bestZ = -Float.MAX_VALUE
    for (k in -2..5) {
        val idx = mod(base + k, count)
        val d = circularOffset(idx, position, count)
        val pose = poseFor(mode, d, cardW, cardH, density, frac, motionDir)
        if (!pose.visible || pose.alpha < 0.15f) continue
        val px = cx + pose.x
        val py = cy + pose.y
        val hw = cardW * pose.scale / 2f
        val hh = cardH * pose.scale / 2f
        if (abs(tap.x - px) <= hw && abs(tap.y - py) <= hh && pose.zIndex > bestZ) {
            bestZ = pose.zIndex
            best = idx
        }
    }
    return best
}

@Composable
fun CarouselStage(
    cards: List<Card>,
    position: Animatable<Float, AnimationVector1D>,
    dragSlides: () -> Float,
    mode: CarouselMode,
    flippedIndex: Int?,
    mastered: Set<Int>,
    onDragStart: () -> Unit,
    onDragSlides: (Float) -> Unit,
    onSwipeEnd: (Int, Float) -> Unit,
    onTapCard: (Int) -> Unit,
    onSourceTap: (Int) -> Unit,
    onConceptSourceTap: (String, String?, String?, List<TextSpan>) -> Unit,
    knowledge: KnowledgeGraph,
    onOpenNode: (KnowledgeNode) -> Unit,
    onOpenMindMap: (() -> Unit)? = null,
    gesturesEnabled: Boolean = true,
    previewMode: Boolean = false,
    longPressActionsEnabled: Boolean = true,
    bookmarkedIds: Set<String> = emptySet(),
    seenCounts: Map<String, Int> = emptyMap(),
    onFlingCard: (String) -> Unit = {},
    onDestroyCard: (String) -> Unit = {},
    onBookmarkCard: (String) -> Unit = {},
    cardSize: CardSizeLevel = CardSizeLevel.LARGE,
    examOnly: Boolean = false,
    clozeDefaultVisible: Boolean = false,
    layersDefaultCollapsed: Boolean = true,
    searchFlashCardId: String? = null,
    searchFlashField: String? = null,
    searchFlashToken: Long = 0L,
    paperTint: Color? = null,
    modifier: Modifier = Modifier
) {
    val densityScale = LocalDensity.current.density
    val haptics = rememberHaptics()
    val configuration = androidx.compose.ui.platform.LocalConfiguration.current
    val isTablet = configuration.smallestScreenWidthDp >= 600
    val isLandscape = configuration.orientation == android.content.res.Configuration.ORIENTATION_LANDSCAPE
    val flingScope = rememberCoroutineScope()
    val motionTracker = remember { MotionTracker() }
    var flingCardId by remember { mutableStateOf<String?>(null) }
    var flingDir by remember { mutableFloatStateOf(1f) }
    val flingProgress = remember { Animatable(0f) }
    var flingDragCardId by remember { mutableStateOf<String?>(null) }
    var flingDragX by remember { mutableFloatStateOf(0f) }
    var flingDragY by remember { mutableFloatStateOf(0f) }
    var flingStartX by remember { mutableFloatStateOf(0f) }
    var flingStartY by remember { mutableFloatStateOf(0f) }
    var actionCardId by remember { mutableStateOf<String?>(null) }
    var actionDragY by remember { mutableFloatStateOf(0f) }
    var actionDragging by remember { mutableStateOf(false) }
    var flingZoneDir by remember { mutableFloatStateOf(0f) }
    var stageTopPx by remember { mutableFloatStateOf(0f) }
    val latestDragStart by rememberUpdatedState(onDragStart)
    val latestDrag by rememberUpdatedState(onDragSlides)
    val latestDragSlides = rememberUpdatedState(dragSlides)
    val latestSwipeEnd by rememberUpdatedState(onSwipeEnd)
    val latestOpenMindMap = rememberUpdatedState(onOpenMindMap)
    val mindMapCallback: (() -> Unit)? = remember(onOpenMindMap != null) {
        if (onOpenMindMap != null) ({ latestOpenMindMap.value?.invoke() }) else null
    }
    val latestTap by rememberUpdatedState(onTapCard)
    val latestTapState = rememberUpdatedState(onTapCard)
    val latestSource by rememberUpdatedState(onSourceTap)
    val latestConceptSource by rememberUpdatedState(onConceptSourceTap)
    val latestOpenNode by rememberUpdatedState(onOpenNode)
    val latestMode by rememberUpdatedState(mode)
    val latestFlingCard by rememberUpdatedState(onFlingCard)
    val latestDestroyCard by rememberUpdatedState(onDestroyCard)
    val latestBookmarkCard by rememberUpdatedState(onBookmarkCard)
    val latestFlingCards by rememberUpdatedState(cards)
    val flingEnabled = previewMode && longPressActionsEnabled

    fun armFling(dir: Float): Boolean {
        if (!flingEnabled || flingCardId != null || flingDragCardId != null || actionCardId != null) return false
        val list = latestFlingCards
        if (list.isEmpty()) return false
        val idx = mod((position.value + dragSlides()).roundToInt(), list.size)
        val card = list.getOrNull(idx) ?: return false
        flingZoneDir = dir
        flingDragCardId = card.id
        flingDragX = 0f
        flingDragY = 0f
        haptics.confirm()
        return true
    }

    fun armAction(): Boolean {
        if (!longPressActionsEnabled) return false
        if (actionCardId != null || flingCardId != null || flingDragCardId != null) return false
        val list = latestFlingCards
        if (list.isEmpty()) return false
        val idx = mod((position.value + dragSlides()).roundToInt(), list.size)
        val card = list.getOrNull(idx) ?: return false
        actionCardId = card.id
        actionDragY = 0f
        actionDragging = true
        haptics.confirm()
        return true
    }

    fun startFlyOut(cardId: String, dir: Float, startX: Float, startY: Float) {
        if (flingCardId != null) return
        flingDir = if (dir >= 0f) 1f else -1f
        flingStartX = startX
        flingStartY = startY
        flingCardId = cardId
        flingScope.launch {
            flingProgress.snapTo(0f)
            flingProgress.animateTo(
                targetValue = 1f,
                animationSpec = tween(
                    durationMillis = 560,
                    easing = CubicBezierEasing(0.3f, 0f, 0.78f, 0.62f)
                )
            )
            latestFlingCard(cardId)
            flingCardId = null
            flingProgress.snapTo(0f)
        }
    }

    fun cancelFlyOut() {
        val cardId = flingDragCardId ?: return
        val startX = flingDragX
        val startY = flingDragY
        flingScope.launch {
            animate(
                initialValue = 1f,
                targetValue = 0f,
                animationSpec = tween(durationMillis = 240)
            ) { t, _ ->
                flingDragX = startX * t
                flingDragY = startY * t
            }
            if (flingDragCardId == cardId) {
                flingDragCardId = null
                flingDragX = 0f
                flingDragY = 0f
            }
        }
    }

    BoxWithConstraints(
        modifier = modifier
            .clipToBounds()
            .onGloballyPositioned { stageTopPx = it.positionInRoot().y }
    ) {
        val widthScale = when {
            isTablet && !isLandscape -> 1.28f
            isTablet && isLandscape -> 1.12f
            else -> 1f
        }
        val heightScale = if (isTablet && !isLandscape) 1.18f else 1f
        val cardW: Dp = minOf(maxWidth * cardSize.widthFraction, (cardSize.maxWidthDp * widthScale).dp)
        val minCardH = minOf(260.dp, maxHeight)
        val cardH: Dp = (maxHeight - cardSize.heightInsetDp.dp)
            .coerceIn(minCardH, (cardSize.maxHeightDp * heightScale).dp)
        val compact = cardH < 470.dp
        val cardWpx = with(LocalDensity.current) { cardW.toPx() }
        val cardHpx = with(LocalDensity.current) { cardH.toPx() }
        val stageWpx = with(LocalDensity.current) { maxWidth.toPx() }
        val stageHpx = with(LocalDensity.current) { maxHeight.toPx() }
        val penMode = LocalPenMode.current
        val inkVisible = LocalInkVisible.current
        val annotationStore = LocalAnnotationStore.current
        val textMarkController = LocalTextMarkController.current

        val stepPx = when (mode) {
            CarouselMode.PEEK -> cardWpx + 12f * densityScale
            CarouselMode.STACK -> cardWpx * 0.68f
            CarouselMode.FAN -> 56f * densityScale
            CarouselMode.WHEEL -> cardHpx * 0.68f
            CarouselMode.CUBE -> cardWpx * 0.9f
            CarouselMode.SCATTER -> cardWpx * 0.6f
            CarouselMode.PHOTO -> cardWpx * 0.62f
        }

        val count = cards.size
        val base by remember(count) {
            derivedStateOf {
                if (count > 0) (position.value + latestDragSlides.value()).roundToInt() else 0
            }
        }

        val openNodeCallback = remember {
            { node: KnowledgeNode -> latestOpenNode(node) }
        }
        val sourceCallback = remember {
            { bookId: String, anchor: String?, pageLabel: String?, spans: List<TextSpan> ->
                latestConceptSource(bookId, anchor, pageLabel, spans)
            }
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(mode, count, cardWpx, cardHpx, stepPx, stageWpx, stageHpx, stageTopPx, gesturesEnabled, previewMode, longPressActionsEnabled, penMode) {
                    if (!gesturesEnabled) return@pointerInput
                    val longPressMs = 420L
                    val minUpPx = 56f * densityScale
                    val actionDownReleasePx = 64f * densityScale
                    var longPressJob: Job? = null
                    fun cancelLongPress() {
                        longPressJob?.cancel()
                        longPressJob = null
                    }
                    fun startLongPress(action: () -> Unit) {
                        cancelLongPress()
                        longPressJob = flingScope.launch {
                            delay(longPressMs)
                            action()
                        }
                    }
                    try {
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false)
                            // 笔模式下触控笔与笔活动期间的手掌触摸不参与抛卡/滑动
                            if (shouldIgnoreGestureDown(down, penMode)) {
                                return@awaitEachGesture
                            }
                            // 正在拖动文本选区手柄：不处理卡片手势也不清选区
                            if (textMarkController?.isAdjusting == true) {
                                return@awaitEachGesture
                            }
                            // 存在待确认的文本选区时，先清除选区并忽略本次手势
                            if (textMarkController?.selection != null) {
                                textMarkController.clear()
                                return@awaitEachGesture
                            }
                            val tracker = VelocityTracker()
                            tracker.addPosition(down.uptimeMillis, down.position)
                            var totalX = 0f
                            var totalY = 0f
                            var dragging = false
                            var verticalLocked = false
                            var lastTick = 0
                            var gestureActive = true
                            var movedBeforeArm = false
                            var flingThresholdHit = false
                            var actionUpHit = false
                            var actionDownHit = false
                            val slop = viewConfiguration.touchSlop
                            val screenCenterLocalY = configuration.screenHeightDp * densityScale / 2f - stageTopPx

                            // 长按启动区严格限制在当前居中卡片范围内：
                            // 左下角 → 左抛；右下角 → 右抛；中间竖条 → 上划销毁 / 下滑收藏
                            val cardLeft = stageWpx / 2f - cardWpx / 2f
                            val cardTop = stageHpx / 2f - cardHpx / 2f
                            val downX = down.position.x
                            val downY = down.position.y
                            val inCard = downX >= cardLeft && downX <= cardLeft + cardWpx &&
                                downY >= cardTop && downY <= cardTop + cardHpx
                            val relX = ((downX - cardLeft) / cardWpx).coerceIn(0f, 1f)
                            val relY = ((downY - cardTop) / cardHpx).coerceIn(0f, 1f)
                            val inLeftFlingZone = inCard && relX <= 0.30f && relY >= 0.60f
                            val inRightFlingZone = inCard && relX >= 0.70f && relY >= 0.60f
                            val inActionZone = inCard && relX in 0.30f..0.70f && relY >= 0.35f
                            // 上划/左抛/右抛统一以屏幕水平中线为阈值；起点已在中线以上时退回最小上拖距离
                            val upThresholdY = if (downY > screenCenterLocalY) {
                                screenCenterLocalY
                            } else {
                                downY - minUpPx
                            }

                            if (longPressActionsEnabled) {
                                if (inActionZone) {
                                    startLongPress {
                                        if (gestureActive &&
                                            !movedBeforeArm &&
                                            !dragging &&
                                            !verticalLocked &&
                                            flingCardId == null &&
                                            flingDragCardId == null &&
                                            actionCardId == null &&
                                            textMarkController?.isSelecting != true
                                        ) {
                                            armAction()
                                        }
                                    }
                                } else if (flingEnabled && inLeftFlingZone) {
                                    startLongPress {
                                        if (gestureActive &&
                                            !movedBeforeArm &&
                                            !dragging &&
                                            flingCardId == null &&
                                            flingDragCardId == null &&
                                            actionCardId == null &&
                                            textMarkController?.isSelecting != true
                                        ) {
                                            armFling(-1f)
                                        }
                                    }
                                } else if (flingEnabled && inRightFlingZone) {
                                    startLongPress {
                                        if (gestureActive &&
                                            !movedBeforeArm &&
                                            !dragging &&
                                            flingCardId == null &&
                                            flingDragCardId == null &&
                                            actionCardId == null &&
                                            textMarkController?.isSelecting != true
                                        ) {
                                            armFling(1f)
                                        }
                                    }
                                }
                            }

                            while (true) {
                                val event = awaitPointerEvent(PointerEventPass.Initial)
                                val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                // 笔模式下墨迹层会消费手指事件，这里仍按位置差计算手势位移
                                val delta = if (penMode) {
                                    change.positionChangeIgnoreConsumed()
                                } else {
                                    change.positionChange()
                                }
                                totalX += delta.x
                                totalY += delta.y
                                tracker.addPosition(change.uptimeMillis, change.position)
                                // 书写中或正在选字时取消卡片手势，避免手掌误触或与选字冲突
                                if ((penMode && StylusGate.isStylusActive()) || textMarkController?.isSelecting == true) {
                                    cancelLongPress()
                                    if (flingDragCardId != null) cancelFlyOut()
                                    if (actionDragging) {
                                        actionDragging = false
                                        actionCardId = null
                                        actionDragY = 0f
                                    }
                                    dragging = false
                                    verticalLocked = false
                                    movedBeforeArm = true
                                    break
                                }

                                // 长按已进入抛飞状态：卡片跟随手指移动，松手时判定完成或撤销
                                if (flingDragCardId != null) {
                                    if (!change.pressed) {
                                        change.consume()
                                        break
                                    }
                                    flingDragX = totalX
                                    flingDragY = totalY
                                    val upNow = totalY < 0f && change.position.y <= upThresholdY
                                    if (upNow && !flingThresholdHit) {
                                        flingThresholdHit = true
                                        haptics.confirm()
                                    } else if (!upNow) {
                                        flingThresholdHit = false
                                    }
                                    change.consume()
                                    continue
                                }

                                // 长按已进入销毁/收藏状态：卡片随手指纵向移动
                                if (actionDragging) {
                                    if (!change.pressed) {
                                        change.consume()
                                        break
                                    }
                                    actionDragY = totalY
                                    val fingerY = change.position.y
                                    val upNow = totalY < 0f && fingerY <= upThresholdY
                                    if (upNow && !actionUpHit) {
                                        actionUpHit = true
                                        haptics.confirm()
                                    } else if (!upNow) {
                                        actionUpHit = false
                                    }
                                    val downNow = totalY > 0f && totalY >= actionDownReleasePx
                                    if (downNow && !actionDownHit) {
                                        actionDownHit = true
                                        haptics.confirm()
                                    } else if (!downNow) {
                                        actionDownHit = false
                                    }
                                    change.consume()
                                    continue
                                }

                                if (!change.pressed) break
                                if (!movedBeforeArm && (abs(totalX) > slop || abs(totalY) > slop)) {
                                    movedBeforeArm = true
                                    cancelLongPress()
                                }
                                val primary = if (latestMode == CarouselMode.WHEEL) totalY else totalX
                                val secondary = if (latestMode == CarouselMode.WHEEL) totalX else totalY
                                if (!dragging && !verticalLocked) {
                                    if (abs(primary) > slop && abs(primary) > abs(secondary) * 1.15f) {
                                        dragging = true
                                        latestDragStart()
                                    } else if (
                                        abs(secondary) > slop * 2.2f &&
                                        abs(secondary) > abs(primary) * 1.15f
                                    ) {
                                        verticalLocked = true
                                    }
                                }
                                if (dragging) {
                                    val slides = -primary / stepPx
                                    latestDrag(slides)
                                    // 震动挡位为“多”时细化刻度密度，增加震动次数
                                    val tickStride = if (haptics.isHigh) 4f else 2f
                                    val mark = (abs(slides) * tickStride).toInt()
                                    if (mark != lastTick) {
                                        if (mark > 0) {
                                            haptics.tick()
                                        }
                                        lastTick = mark
                                    }
                                    change.consume()
                                }
                            }

                            cancelLongPress()
                            gestureActive = false

                            val armedCardId = flingDragCardId
                            val actionId = actionCardId
                            if (armedCardId != null) {
                                val shouldFling = flingThresholdHit
                                if (shouldFling) {
                                    val dir = if (flingZoneDir != 0f) flingZoneDir else if (totalX >= 0f) 1f else -1f
                                    flingDragCardId = null
                                    flingDragX = 0f
                                    flingDragY = 0f
                                    startFlyOut(armedCardId, dir, totalX, totalY)
                                } else {
                                    cancelFlyOut()
                                }
                            } else if (actionDragging && actionId != null) {
                                actionDragging = false
                                val absX = abs(totalX)
                                val absY = abs(totalY)
                                val verticalDominant = absY > absX * 1.1f
                                when {
                                    verticalDominant && actionUpHit -> {
                                        val startY = actionDragY
                                        flingScope.launch {
                                            animate(
                                                initialValue = startY,
                                                targetValue = -(stageHpx * 0.9f + cardHpx),
                                                animationSpec = tween(
                                                    durationMillis = 220,
                                                    easing = CubicBezierEasing(0.3f, 0f, 0.72f, 1f)
                                                )
                                            ) { value, _ -> actionDragY = value }
                                            if (actionCardId == actionId) {
                                                actionCardId = null
                                                actionDragY = 0f
                                            }
                                            latestDestroyCard(actionId)
                                        }
                                    }

                                    verticalDominant && actionDownHit -> {
                                        latestBookmarkCard(actionId)
                                        val startY = actionDragY
                                        flingScope.launch {
                                            animate(
                                                initialValue = startY,
                                                targetValue = 0f,
                                                animationSpec = tween(durationMillis = 180)
                                            ) { value, _ -> actionDragY = value }
                                            if (actionCardId == actionId) {
                                                actionCardId = null
                                                actionDragY = 0f
                                            }
                                        }
                                    }

                                    else -> {
                                        val startY = actionDragY
                                        flingScope.launch {
                                            animate(
                                                initialValue = startY,
                                                targetValue = 0f,
                                                animationSpec = tween(durationMillis = 180)
                                            ) { value, _ -> actionDragY = value }
                                            if (actionCardId == actionId) {
                                                actionCardId = null
                                                actionDragY = 0f
                                            }
                                        }
                                    }
                                }
                            } else if (dragging) {
                                val total = if (latestMode == CarouselMode.WHEEL) totalY else totalX
                                val forward = -total / stepPx
                                // 轻扫（位移不足 30% 步长，即使瞬时速度很快）不触发轮转，避免边缘轻滑误翻页
                                val direction = when {
                                    forward > 0.30f -> 1
                                    forward < -0.30f -> -1
                                    else -> 0
                                }
                                if (direction != 0) {
                                    haptics.snap()
                                }
                                latestSwipeEnd(direction, position.value + dragSlides())
                            }
                        }
                    } finally {
                        cancelLongPress()
                        if (flingDragCardId != null && flingCardId == null) {
                            flingDragCardId = null
                            flingDragX = 0f
                            flingDragY = 0f
                        }
                        if (actionDragging) {
                            actionDragging = false
                            actionCardId = null
                            actionDragY = 0f
                        }
                    }
                }
        ) {
        Spacer(
            modifier = Modifier
                .fillMaxSize()
                .drawWithCache {
                    val w = size.width
                    val h = size.height
                    val brush = Brush.radialGradient(
                        colors = listOf(
                            Color(0x1C2F6BFF),
                            Color(0x0D2F6BFF),
                            Color.Transparent
                        ),
                        center = Offset(w / 2f, h / 2f),
                        radius = w * 0.72f
                    )
                    onDrawBehind {
                        drawCircle(
                            brush = brush,
                            radius = w * 0.66f,
                            center = Offset(w / 2f, h / 2f)
                        )
                    }
                }
        )

        val slotRange = when (mode) {
            // 打散模式反向挂载，让旧卡始终绘制在新卡上方，且跨基准卡时保留卡片的相对绘制顺序
            CarouselMode.SCATTER -> 5 downTo -1
            else -> -1..1
        }
        val slots = buildList {
            val seen = HashSet<Int>()
            for (k in slotRange) {
                val idx = mod(base + k, count)
                if (seen.add(idx)) add(idx)
            }
        }

        slots.forEach { idx ->
            key(idx) {
                val baseD = circularOffset(idx, base.toFloat(), count)
                // 两侧卡片以透明度衰减表现景深，移除实时高斯模糊避免滑动掉帧
                Box(
                    modifier = Modifier
                        .align(Alignment.Center)
                        // 打散模式直接用挂载顺序决定绘制层级，避免 zIndex 数值变化触发重排闪烁
                        .then(
                            if (mode == CarouselMode.SCATTER) {
                                Modifier
                            } else {
                                Modifier.zIndex(200f - abs(baseD) * 10f)
                            }
                        )
                        .size(cardW, cardH)
                        .graphicsLayer {
                            val display = position.value + dragSlides()
                            val d = circularOffset(idx, display, count)
                            val frac = abs(display - display.roundToInt())
                            val motionDir = motionTracker.update(display, position.value, position.targetValue)
                            val pose = poseFor(mode, d, cardWpx, cardHpx, densityScale, frac, motionDir)
                            val cardId = cards[idx].id
                            val flingActive = flingCardId != null && flingCardId == cardId
                            val dragActive = flingDragCardId != null && flingDragCardId == cardId
                            val actionActive = actionCardId != null && actionCardId == cardId
                            val p = if (flingActive) flingProgress.value else 0f
                            val dir = flingDir
                            val endX = dir * stageWpx * 2.05f
                            val endY = -stageHpx * 1.45f
                            val flyX = flingStartX + (endX - flingStartX) * p
                            val flyY = flingStartY + (endY - flingStartY) * p
                            translationX = pose.x + when {
                                flingActive -> flyX
                                dragActive -> flingDragX
                                else -> 0f
                            }
                            translationY = pose.y + when {
                                flingActive -> flyY
                                dragActive -> flingDragY
                                actionActive -> actionDragY
                                else -> 0f
                            }
                            rotationX = pose.rotationX
                            rotationY = pose.rotationY - if (flingActive) dir * 30f * p else 0f
                            rotationZ = pose.rotationZ + when {
                                flingActive -> dir * 26f * p
                                dragActive -> (flingDragX / cardWpx) * 14f
                                else -> 0f
                            }
                            val dragScale = if (dragActive) 1.03f else 1f
                            val actionScale = if (actionActive) 1.02f else 1f
                            val scale = pose.scale * dragScale * actionScale * if (flingActive) (1f - 0.14f * p) else 1f
                            scaleX = scale
                            scaleY = scale
                            val baseAlpha = if (pose.visible) pose.alpha else 0f
                            val actionAlpha = if (actionActive) {
                                (1f - smoothstep(cardHpx * 0.45f, cardHpx * 1.15f, abs(actionDragY))).coerceIn(0f, 1f)
                            } else {
                                1f
                            }
                            alpha = baseAlpha * actionAlpha * if (flingActive) (1f - smoothstep(0.5f, 1f, p)) else 1f
                            cameraDistance = 16f * densityScale
                            transformOrigin = TransformOrigin(0.5f, 0.5f)
                            // 平板先栅格进离屏层再按透视/缩放合成，避免每帧对所有卡片子节点逐个做带变换重绘
                            compositingStrategy = if (isTablet) CompositingStrategy.Offscreen else CompositingStrategy.Auto
                        }
                ) {
                    val flashMatched = searchFlashCardId != null && searchFlashCardId == cards[idx].id
                    val fallbackTap = remember(idx) { { latestTapState.value(idx) } }
                    val cardSkin = LocalCardSkin.current
                    val cardAccent = remember(paperTint, cardSkin) {
                        accentForPaperTint(paperTint, cardSkin)
                    }
                    // 卡片内容锚点：多层级/可滚动卡片写入当前层级与滚动偏移，墨迹据此固定
                    val inkAnchor = remember(cards[idx].id) { CardInkAnchor() }
                    val cardBody: @Composable BoxScope.() -> Unit = {
                        CardItem(
                            card = cards[idx],
                            index = idx,
                            flipped = flippedIndex == idx,
                            mastered = mastered.contains(idx),
                            compact = compact,
                            knowledge = knowledge,
                            onOpenNode = openNodeCallback,
                            onOpenSource = sourceCallback,
                            onOpenMindMap = mindMapCallback,
                            examOnly = examOnly,
                            seenCount = seenCounts[cards[idx].id] ?: 0,
                            clozeDefaultVisible = clozeDefaultVisible,
                            layersDefaultCollapsed = layersDefaultCollapsed,
                            highlightField = if (flashMatched) searchFlashField else null,
                            highlightToken = if (flashMatched) searchFlashToken else 0L,
                            paperTint = paperTint
                        )
                        if (cards[idx].id in bookmarkedIds) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .clip(RoundedCornerShape(28.dp))
                            ) {
                                BookmarkRibbon(
                                    compact = compact,
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .padding(end = if (compact) 7.dp else 9.dp)
                                )
                            }
                        }
                    }
                    // 笔模式下轻点卡片空白区域：底部出处区打开来源，其余翻面/切卡（与底部点击层一致）
                    val footerTopPx = cardHpx - 58f * densityScale
                    val inkBlankTap: ((Offset) -> Unit)? = if (penMode) {
                        { pos ->
                            val centerCard = mod((position.value + dragSlides()).roundToInt(), count)
                            if (idx == centerCard && pos.y >= footerTopPx) {
                                latestSource(idx)
                            } else {
                                if (idx != centerCard) haptics.snap()
                                latestTap(idx)
                            }
                        }
                    } else {
                        null
                    }
                    CompositionLocalProvider(
                        LocalCardTapFallback provides fallbackTap,
                        LocalCardAccent provides cardAccent,
                        LocalCardInkAnchor provides inkAnchor
                    ) {
                        // 墨迹层作为卡片内容的父容器挂载在卡片变换容器内部：随卡片移动/旋转/抛掷，
                        // 关闭笔模式时仍显示（只读），手机端由「显示笔迹」开关控制；
                        // 始终挂载，保证本地回显在关闭笔模式或切换层级后不丢失
                        if (inkVisible && annotationStore != null) {
                            InkCanvasLayer(
                                scope = AnnotationScope.CARD,
                                targetId = cards[idx].id,
                                anchor = "",
                                blockIndex = -1,
                                fallbackPage = 0,
                                modifier = Modifier.matchParentSize(),
                                interactive = penMode,
                                cardInkAnchor = inkAnchor,
                                onBlankTap = inkBlankTap,
                                content = cardBody
                            )
                        } else {
                            Box(modifier = Modifier.matchParentSize(), content = cardBody)
                        }
                    }
                }
            }
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .zIndex(-100f)
                .pointerInput(mode, count, cardWpx, cardHpx, gesturesEnabled, penMode) {
                    if (!gesturesEnabled) return@pointerInput
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        // 允许触控笔轻点卡片/控件；仅忽略笔尾橡皮与笔书写期间的手掌触摸
                        if (shouldIgnoreTapDown(down, penMode)) {
                            return@awaitEachGesture
                        }
                        // 按下已被文本选区手柄消费（正在拖动手柄），不处理轻点也不清选区
                        if (down.isConsumed) {
                            return@awaitEachGesture
                        }
                        if (textMarkController?.selection != null) {
                            textMarkController.clear()
                            return@awaitEachGesture
                        }
                        var totalX = 0f
                        var totalY = 0f
                        var moved = false
                        var lastChange: PointerInputChange = down
                        val slop = viewConfiguration.touchSlop

                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            lastChange = change
                            if (!change.pressed) break
                            val delta = if (penMode) {
                                change.positionChangeIgnoreConsumed()
                            } else {
                                change.positionChange()
                            }
                            totalX += delta.x
                            totalY += delta.y
                            if (penMode && (textMarkController?.isSelecting == true ||
                                    (down.type == PointerType.Touch && StylusGate.isStylusActive()))
                            ) {
                                moved = true
                                break
                            }
                            if (abs(totalX) > slop || abs(totalY) > slop) {
                                moved = true
                            }
                        }

                        if (!moved && !lastChange.isConsumed) {
                            val display = position.value + dragSlides()
                            val hit = hitTest(
                                tap = lastChange.position,
                                stageW = stageWpx,
                                stageH = stageHpx,
                                cardW = cardWpx,
                                cardH = cardHpx,
                                mode = latestMode,
                                position = display,
                                count = count,
                                density = densityScale,
                                motionDir = motionTracker.dir
                            )
                            if (hit != null) {
                                val centerCard = mod(display.roundToInt(), count)
                                val footerTop = stageHpx / 2f + cardHpx / 2f - 58f * densityScale
                                val cardBottom = stageHpx / 2f + cardHpx / 2f
                                val onFooter = hit == centerCard &&
                                    lastChange.position.y in footerTop..cardBottom
                                if (onFooter) {
                                    latestSource(hit)
                                } else {
                                    if (hit != centerCard) {
                                        haptics.snap()
                                    }
                                    latestTap(hit)
                                }
                            }
                        }
                    }
                }
        )
        }
    }
}

/** 阅读软件风格的红色书签丝带，挂在卡片右上角 */
@Composable
private fun BookmarkRibbon(
    compact: Boolean,
    modifier: Modifier = Modifier
) {
    val ribbonColor = Color(0xFFE53935)
    Canvas(
        modifier = modifier.size(
            width = if (compact) 11.dp else 13.dp,
            height = if (compact) 24.dp else 28.dp
        )
    ) {
        val w = size.width
        val h = size.height
        val path = Path().apply {
            moveTo(0f, 0f)
            lineTo(w, 0f)
            lineTo(w, h)
            lineTo(w / 2f, h * 0.78f)
            lineTo(0f, h)
            close()
        }
        drawPath(path, color = ribbonColor)
    }
}
