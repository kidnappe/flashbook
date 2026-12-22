package com.flashcard.app.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.AwaitPointerEventScope
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.flashcard.app.model.Card
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.max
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

private val ScatterX = floatArrayOf(-82f, 84f, -78f, 80f, 0f)
private val ScatterY = floatArrayOf(-66f, -76f, 66f, 72f, -96f)
private val ScatterRot = floatArrayOf(-18f, 15f, 13f, -14f, 4f)
private val ScatterScale = floatArrayOf(0.84f, 0.82f, 0.80f, 0.80f, 0.78f)

private fun circularOffset(index: Int, position: Float, count: Int): Float {
    var d = (index - position) % count
    if (d > count / 2f) d -= count
    if (d < -count / 2f) d += count
    return d
}

private fun poseFor(
    mode: CarouselMode,
    d: Float,
    cardW: Float,
    cardH: Float,
    density: Float,
    frac: Float
): SlotPose {
    val a = abs(d)
    return when (mode) {
        CarouselMode.COVERFLOW -> {
            if (a > 2.35f) return SlotPose(visible = false)
            val alpha = if (a <= 0.28f) 1f else max(0.08f, 1f - (a - 0.28f) * 0.62f)
            val blur = if (a <= 0.28f) 0f else min(5.4f, (a - 0.28f) * 5.4f)
            SlotPose(
                x = d * cardW * 0.56f,
                rotationY = -d * 24f,
                scale = 1f - min(a, 2f) * 0.05f,
                alpha = alpha,
                blurDp = blur,
                zIndex = 200f - a * 10f
            )
        }

        CarouselMode.STACK -> {
            if (a > 2.2f) return SlotPose(visible = false)
            val fade = if (a > 1.6f) (1f - (a - 1.6f) / 0.6f).coerceIn(0f, 1f) else 1f
            SlotPose(
                x = d * cardW * 0.36f,
                y = a * 9f * density,
                rotationY = -d * 14f,
                rotationZ = -d * 7f,
                scale = 1f - min(a, 2f) * 0.065f,
                alpha = fade,
                zIndex = 200f - a * 10f
            )
        }

        CarouselMode.SNAP -> {
            if (a > 2.4f) return SlotPose(visible = false)
            val fade = if (a > 1.7f) (1f - (a - 1.7f) / 0.7f).coerceIn(0f, 1f) else 1f
            SlotPose(
                x = d * (cardW + 12f * density),
                alpha = fade,
                zIndex = 200f - a * 10f
            )
        }

        CarouselMode.FAN -> {
            if (a > 1.35f) return SlotPose(visible = false)
            val fade = if (a > 1.12f) (1f - (a - 1.12f) / 0.23f).coerceIn(0f, 1f) else 1f
            SlotPose(
                x = d * 64f * density,
                y = a * 12f * density + if (a < 0.05f) -10f * density else 0f,
                rotationZ = d * 10f,
                scale = 1f - a * 0.05f,
                alpha = fade,
                zIndex = 200f - a
            )
        }

        CarouselMode.WHEEL -> {
            if (a > 2.3f) return SlotPose(visible = false)
            SlotPose(
                y = d * cardH * 0.68f,
                rotationX = d * 22f,
                scale = 0.94f - min(a, 2.2f) * 0.13f,
                alpha = max(0.12f, 1f - a * 0.36f),
                zIndex = 200f - a * 10f
            )
        }

        CarouselMode.CUBE -> {
            if (a > 1.6f) return SlotPose(visible = false)
            val fade = if (a > 1.1f) (1f - (a - 1.1f) / 0.5f).coerceIn(0f, 1f) else 1f
            SlotPose(
                x = d * cardW * 0.5f,
                rotationY = -d * 90f,
                alpha = fade,
                zIndex = 200f - a * 10f
            )
        }

        CarouselMode.PEEK -> {
            if (a > 2.3f) return SlotPose(visible = false)
            SlotPose(
                x = d * (cardW + 10f * density),
                scale = 1f - min(a, 1.6f) * 0.07f,
                alpha = max(0.35f, 1f - a * 0.18f),
                zIndex = 200f - a * 10f
            )
        }

        CarouselMode.SCATTER -> {
            if (d < -0.65f || d > 4.55f) return SlotPose(visible = false)
            val k = d.coerceAtLeast(0f)
            val ki = k.roundToInt().coerceIn(0, 4)
            val sign = if (ki % 2 == 0) -1f else 1f
            val baseX = sign * ki * 2.4f * density
            val baseY = ki * 6f * density
            val baseRot = sign * ki * 2.2f
            val baseScale = 1f - ki * 0.035f
            val baseAlpha = if (ki >= 4) 0.72f else 1f
            val scatter = sin((frac / 0.5f) * PI).toFloat().coerceIn(0f, 1f)
            val alphaIn = if (d < 0f) (1f + d / 0.65f).coerceIn(0f, 1f) else 1f
            SlotPose(
                x = baseX + scatter * ScatterX[ki] * density,
                y = baseY + scatter * ScatterY[ki] * density,
                rotationZ = baseRot + scatter * ScatterRot[ki],
                scale = baseScale + scatter * (ScatterScale[ki] - baseScale),
                alpha = baseAlpha * alphaIn,
                zIndex = 200f - k
            )
        }

        CarouselMode.BOUNCE -> {
            if (d < -1.25f || d > 1.35f) return SlotPose(visible = false)
            val fade = (1f - max(0f, a - 0.4f) * 1.2f).coerceIn(0f, 1f)
            SlotPose(
                x = d * cardW * 1.5f,
                y = d * 4f * density,
                rotationZ = d * 12f,
                scale = 1f - a * 0.06f,
                alpha = fade,
                zIndex = 250f - a * 50f
            )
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
    density: Float
): Int? {
    val cx = stageW / 2f
    val cy = stageH / 2f
    val base = position.roundToInt()
    val frac = abs(position - base.toFloat())
    var best: Int? = null
    var bestZ = -Float.MAX_VALUE
    for (k in -4..4) {
        val idx = mod(base + k, count)
        val d = circularOffset(idx, position, count)
        val pose = poseFor(mode, d, cardW, cardH, density, frac)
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
    dragSlides: Float,
    mode: CarouselMode,
    flippedIndex: Int?,
    mastered: Set<Int>,
    onDragSlides: (Float) -> Unit,
    onSnap: (Int) -> Unit,
    onInteraction: () -> Unit,
    onTapCard: (Int) -> Unit,
    onSourceTap: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val densityScale = LocalDensity.current.density
    val latestDrag by rememberUpdatedState(onDragSlides)
    val latestSnap by rememberUpdatedState(onSnap)
    val latestInteraction by rememberUpdatedState(onInteraction)
    val latestTap by rememberUpdatedState(onTapCard)
    val latestSource by rememberUpdatedState(onSourceTap)
    val latestMode by rememberUpdatedState(mode)

    BoxWithConstraints(modifier = modifier.clipToBounds()) {
        val cardW: Dp = minOf(maxWidth * 0.82f, 320.dp)
        val cardH: Dp = (maxHeight - 10.dp).coerceIn(260.dp, 512.dp)
        val compact = cardH < 470.dp
        val cardWpx = with(LocalDensity.current) { cardW.toPx() }
        val cardHpx = with(LocalDensity.current) { cardH.toPx() }
        val stageWpx = with(LocalDensity.current) { maxWidth.toPx() }
        val stageHpx = with(LocalDensity.current) { maxHeight.toPx() }

        val stepPx = when (mode) {
            CarouselMode.COVERFLOW -> cardWpx * 0.72f
            CarouselMode.SNAP, CarouselMode.PEEK -> cardWpx + 12f * densityScale
            CarouselMode.STACK -> cardWpx * 0.62f
            CarouselMode.FAN -> 56f * densityScale
            CarouselMode.WHEEL -> cardHpx * 0.68f
            CarouselMode.CUBE -> cardWpx * 0.9f
            CarouselMode.SCATTER -> cardWpx * 0.6f
            CarouselMode.BOUNCE -> cardWpx * 0.9f
        }

        val displayPos = position.value + dragSlides
        val frac = abs(displayPos - displayPos.roundToInt())
        val base = displayPos.roundToInt()
        val count = cards.size

        Canvas(modifier = Modifier.fillMaxSize()) {
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        Color(0x1C2F6BFF),
                        Color(0x0D2F6BFF),
                        Color.Transparent
                    ),
                    center = Offset(size.width / 2f, size.height / 2f),
                    radius = size.width * 0.72f
                ),
                radius = size.width * 0.66f,
                center = Offset(size.width / 2f, size.height / 2f)
            )
        }

        val slots = buildList {
            // 队列张数少于 9 时同一张卡可能被多个 k 命中，按 idx 去重并保留偏移最小的一份
            val seen = HashMap<Int, Triple<Int, Float, SlotPose>>()
            for (k in -4..4) {
                val idx = mod(base + k, count)
                val d = circularOffset(idx, displayPos, count)
                val pose = poseFor(mode, d, cardWpx, cardHpx, densityScale, frac)
                if (pose.visible && pose.alpha > 0.01f) {
                    val existing = seen[idx]
                    if (existing == null || abs(d) < abs(existing.second)) {
                        seen[idx] = Triple(idx, d, pose)
                    }
                }
            }
            addAll(seen.values)
        }

        slots.forEach { (idx, _, pose) ->
            key(idx) {
                val blurModifier = if (pose.blurDp > 0.05f) {
                    Modifier.blur(pose.blurDp.dp, BlurredEdgeTreatment.Unbounded)
                } else {
                    Modifier
                }
                Box(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .zIndex(pose.zIndex)
                        .size(cardW, cardH)
                        .graphicsLayer {
                            translationX = pose.x
                            translationY = pose.y
                            rotationX = pose.rotationX
                            rotationY = pose.rotationY
                            rotationZ = pose.rotationZ
                            scaleX = pose.scale
                            scaleY = pose.scale
                            alpha = pose.alpha
                            cameraDistance = 16f * densityScale
                            transformOrigin = TransformOrigin(0.5f, 0.5f)
                        }
                        .then(blurModifier)
                ) {
                    CardItem(
                        card = cards[idx],
                        index = idx,
                        flipped = flippedIndex == idx,
                        mastered = mastered.contains(idx),
                        compact = compact
                    )
                }
            }
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(mode, count, cardWpx, cardHpx) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        latestInteraction()
                        val tracker = VelocityTracker()
                        tracker.addPosition(down.uptimeMillis, down.position)
                        var totalX = 0f
                        var totalY = 0f
                        var dragging = false
                        var lastChange: PointerInputChange = down
                        val slop = viewConfiguration.touchSlop

                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            lastChange = change
                            if (!change.pressed) break
                            val delta = change.positionChange()
                            totalX += delta.x
                            totalY += delta.y
                            tracker.addPosition(change.uptimeMillis, change.position)
                            val primary = if (latestMode == CarouselMode.WHEEL) totalY else totalX
                            if (!dragging && abs(primary) > slop) dragging = true
                            if (dragging) {
                                latestDrag(primary / stepPx)
                                change.consume()
                            }
                        }

                        if (dragging) {
                            val velocity = tracker.calculateVelocity()
                            val primaryVel = if (latestMode == CarouselMode.WHEEL) velocity.y else velocity.x
                            val total = if (latestMode == CarouselMode.WHEEL) totalY else totalX
                            val forward = -total / stepPx
                            val flingForward = -primaryVel
                            val basePos = position.value.roundToInt()
                            val target = when {
                                forward > 0.18f || flingForward > 500f -> basePos + 1
                                forward < -0.18f || flingForward < -500f -> basePos - 1
                                else -> basePos
                            }
                            latestDrag(0f)
                            latestSnap(target)
                        } else {
                            val hit = hitTest(
                                tap = lastChange.position,
                                stageW = stageWpx,
                                stageH = stageHpx,
                                cardW = cardWpx,
                                cardH = cardHpx,
                                mode = latestMode,
                                position = position.value,
                                count = count,
                                density = densityScale
                            )
                            if (hit != null) {
                                val centerCard = mod(position.value.roundToInt(), count)
                                val footerTop = stageHpx / 2f + cardHpx / 2f - 58f * densityScale
                                val cardBottom = stageHpx / 2f + cardHpx / 2f
                                val onFooter = hit == centerCard &&
                                    lastChange.position.y in footerTop..cardBottom
                                if (onFooter) latestSource(hit) else latestTap(hit)
                            }
                        }
                    }
                }
        )
    }
}
