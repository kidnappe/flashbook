package com.flashcard.app.ui

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.flashcard.app.model.ClozeBlock

/** 挖空文本未命中具体字段时，回退到卡片翻面/切卡 */
val LocalCardTapFallback = staticCompositionLocalOf<(() -> Unit)?> { null }

private val ClozeHiddenStyle = SpanStyle(
    color = BlueDeep,
    fontWeight = FontWeight.SemiBold,
    background = Color(0xFFEFF3FB)
)

private val ClozeRevealedStyle = SpanStyle(
    color = Color(0xFF1D4ED8),
    fontWeight = FontWeight.SemiBold,
    background = Color(0xFFE3ECFF)
)

fun List<ClozeBlock>.clozeById(id: String): ClozeBlock? = firstOrNull { it.id == id }

fun List<ClozeBlock>.clozeByLabel(prefix: String, name: String): ClozeBlock? {
    if (name.isBlank()) return null
    val target = prefix + name
    return firstOrNull { it.label == target }
}

/**
 * 渲染带挖空的文本块：默认按 [defaultVisible] 显示答案或挖空占位，点击单个挖空可切换显隐。
 * 没有挖空标注时退化为普通文本（可选自动缩放字号）。
 */
@Suppress("DEPRECATION")
@Composable
fun ClozeText(
    block: ClozeBlock?,
    fallbackText: String,
    style: TextStyle,
    defaultVisible: Boolean,
    modifier: Modifier = Modifier,
    autoFit: Boolean = false,
    minFontSize: Float = 10f
) {
    val text = block?.text?.takeIf { it.isNotEmpty() } ?: fallbackText
    val clozes = remember(block) {
        block?.clozes
            ?.filter { it.start >= 0 && it.end <= text.length && it.start < it.end }
            ?.sortedBy { it.start }
            .orEmpty()
    }
    val baseFontSize = style.fontSize.value.takeIf { it > 0f } ?: 14f
    var fontSize by remember(text, baseFontSize) { mutableFloatStateOf(baseFontSize) }

    if (clozes.isEmpty()) {
        BasicText(
            text = text,
            modifier = if (autoFit) modifier.clipToBounds() else modifier,
            style = if (autoFit) {
                style.copy(fontSize = fontSize.sp, lineHeight = (fontSize * 1.72f).sp)
            } else {
                style
            },
            onTextLayout = { result ->
                if (autoFit && result.hasVisualOverflow && fontSize > minFontSize) {
                    fontSize = maxOf(minFontSize, fontSize - 0.4f)
                }
            }
        )
        return
    }

    val haptics = rememberHaptics()
    var visibleFlags by remember(block?.id, text, defaultVisible) {
        mutableStateOf(List(clozes.size) { defaultVisible })
    }

    val (annotated, ranges) = remember(text, clozes, visibleFlags) {
        val rangeList = ArrayList<Triple<Int, Int, Int>>()
        val built = buildAnnotatedString {
            var cursor = 0
            clozes.forEachIndexed { idx, cloze ->
                if (cloze.start < cursor || cloze.end > text.length) return@forEachIndexed
                append(text.substring(cursor, cloze.start))
                val start = length
                val visible = visibleFlags.getOrElse(idx) { defaultVisible }
                if (visible) {
                    append(text.substring(cloze.start, cloze.end))
                } else {
                    append("＿".repeat(cloze.answer.length.coerceIn(2, 6)))
                }
                val end = length
                addStyle(if (visible) ClozeRevealedStyle else ClozeHiddenStyle, start, end)
                rangeList.add(Triple(start, end, idx))
                cursor = cloze.end
            }
            if (cursor < text.length) append(text.substring(cursor))
        }
        built to rangeList
    }

    val layoutRef = remember { arrayOfNulls<TextLayoutResult>(1) }
    val fallbackTap = LocalCardTapFallback.current
    BasicText(
        text = annotated,
        modifier = (if (autoFit) modifier.clipToBounds() else modifier).pointerInput(annotated, ranges, fallbackTap) {
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false)
                var up: androidx.compose.ui.input.pointer.PointerInputChange? = null
                var moved = false
                val slop = viewConfiguration.touchSlop
                while (true) {
                    val event = awaitPointerEvent(PointerEventPass.Main)
                    val change = event.changes.firstOrNull { it.id == down.id } ?: break
                    if (change.isConsumed) break
                    if ((change.position - down.position).getDistance() > slop) {
                        moved = true
                        break
                    }
                    if (!change.pressed) {
                        up = change
                        break
                    }
                }
                if (up != null && !moved) {
                    val layout = layoutRef[0]
                    val pos = up.position
                    val hit = if (layout != null) {
                        ranges.firstOrNull { range ->
                            (range.first until range.second).any { offset ->
                                val box = layout.getBoundingBox(offset)
                                pos.x >= box.left && pos.x <= box.right &&
                                    pos.y >= box.top && pos.y <= box.bottom
                            }
                        }
                    } else {
                        null
                    }
                    if (hit != null) {
                        haptics.tap()
                        val next = visibleFlags.toMutableList()
                        if (hit.third in next.indices) {
                            next[hit.third] = !next[hit.third]
                            visibleFlags = next
                        }
                    } else {
                        fallbackTap?.invoke()
                    }
                    up.consume()
                }
            }
        },
        style = if (autoFit) {
            style.copy(fontSize = fontSize.sp, lineHeight = (fontSize * 1.72f).sp)
        } else {
            style
        },
        onTextLayout = { result ->
            layoutRef[0] = result
            if (autoFit && result.hasVisualOverflow && fontSize > minFontSize) {
                fontSize = maxOf(minFontSize, fontSize - 0.4f)
            }
        }
    )
}
