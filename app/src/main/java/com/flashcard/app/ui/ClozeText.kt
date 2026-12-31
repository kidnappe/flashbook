package com.flashcard.app.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.flashcard.app.core.annotate.AnnotationKind
import com.flashcard.app.core.annotate.AnnotationRecord
import com.flashcard.app.core.annotate.AnnotationScope
import com.flashcard.app.model.ClozeBlock
import kotlinx.coroutines.flow.MutableStateFlow
import java.util.UUID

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

private class ClozeBuilt(
    val annotated: AnnotatedString,
    val ranges: List<Triple<Int, Int, Int>>,
    val annToSrc: IntArray
)

/**
 * 渲染带挖空的文本块：默认按 [defaultVisible] 显示答案或挖空占位，点击单个挖空可切换显隐。
 * 没有挖空标注时退化为普通文本（可选自动缩放字号）。
 *
 * 传入 [annotationTargetId] 与 [annotationAnchor] 后，支持卡片文本标注：
 * 渲染荧光/横线/圈选，并在非笔模式下长按选字添加标注。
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
    minFontSize: Float = 10f,
    annotationTargetId: String? = null,
    annotationAnchor: String? = null,
    tapToFallback: Boolean = false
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

    val store = LocalAnnotationStore.current
    val controller = LocalTextMarkController.current
    val penMode = LocalPenMode.current
    val haptics = rememberHaptics()
    val owner = remember { UUID.randomUUID().toString() }
    val textMeasurer = rememberTextMeasurer()
    val density = LocalDensity.current

    // 监听标注变化，读取当前卡片字段/子项的文本标注
    val emptyRevision = remember { MutableStateFlow(0) }
    val revision by (store?.revision ?: emptyRevision).collectAsState()
    val records = remember(revision, store, annotationTargetId, annotationAnchor) {
        if (store != null && annotationTargetId != null && annotationAnchor != null) {
            store.textMarks(AnnotationScope.CARD, annotationTargetId)
                .filter { it.anchor == annotationAnchor }
        } else {
            emptyList()
        }
    }

    val haptic = haptics
    var visibleFlags by remember(block?.id, text, defaultVisible) {
        mutableStateOf(List(clozes.size) { defaultVisible })
    }

    val built = remember(text, clozes, visibleFlags) {
        if (clozes.isEmpty()) {
            ClozeBuilt(AnnotatedString(text), emptyList(), IntArray(text.length) { it })
        } else {
            val rangeList = ArrayList<Triple<Int, Int, Int>>()
            val mapping = ArrayList<Int>(text.length + 16)
            val builtString = buildAnnotatedString {
                var cursor = 0
                clozes.forEachIndexed { idx, cloze ->
                    if (cloze.start < cursor || cloze.end > text.length) return@forEachIndexed
                    append(text.substring(cursor, cloze.start))
                    for (k in cursor until cloze.start) mapping.add(k)
                    val start = length
                    val visible = visibleFlags.getOrElse(idx) { defaultVisible }
                    if (visible) {
                        append(text.substring(cloze.start, cloze.end))
                        for (k in cloze.start until cloze.end) mapping.add(k)
                    } else {
                        val placeholderLen = cloze.answer.length.coerceIn(2, 6)
                        append("＿".repeat(placeholderLen))
                        val clozeLen = (cloze.end - cloze.start).coerceAtLeast(1)
                        for (j in 0 until placeholderLen) {
                            mapping.add(cloze.start + (j * clozeLen) / placeholderLen)
                        }
                    }
                    val end = length
                    addStyle(if (visible) ClozeRevealedStyle else ClozeHiddenStyle, start, end)
                    rangeList.add(Triple(start, end, idx))
                    cursor = cloze.end
                }
                if (cursor < text.length) {
                    append(text.substring(cursor))
                    for (k in cursor until text.length) mapping.add(k)
                }
            }
            ClozeBuilt(builtString, rangeList, mapping.toIntArray())
        }
    }

    val layoutRef = remember { arrayOfNulls<TextLayoutResult>(1) }
    var textLayout by remember { mutableStateOf<TextLayoutResult?>(null) }

    // 待确认选区（源文本坐标）映射到渲染文本
    val selection = controller?.selection?.takeIf { it.owner == owner }
    val pendingMark = selection?.let { sel ->
        sourceRangeToRendered(built.annToSrc, sel.start, sel.end)
            ?.let { TextMarkUi(it.first, it.second, AnnotationKind.HIGHLIGHT, SelectionMarkColor) }
    }
    val displayMarks = ArrayList<TextMarkUi>(records.size + 1)
    for (rec in records) {
        val range = sourceRangeToRendered(built.annToSrc, rec.startOffset, rec.endOffset) ?: continue
        displayMarks += TextMarkUi(
            start = range.first,
            end = range.second,
            kind = rec.kind,
            colorArgb = rec.colorArgb,
            recordId = rec.id,
            payload = rec.payload,
            sourceStart = rec.startOffset,
            sourceEnd = rec.endOffset
        )
    }
    if (pendingMark != null) displayMarks += pendingMark

    val magnifierActive = controller?.pointerActive == true
    val magnifierAlpha by animateFloatAsState(
        targetValue = if (magnifierActive) 1f else 0f,
        animationSpec = tween(durationMillis = if (magnifierActive) 80 else 140),
        label = "selectionMagnifier"
    )

    val fallbackTap = LocalCardTapFallback.current

    // 挖空点击（保留原有交互）
    val clozeTapModifier = if (clozes.isNotEmpty()) {
        Modifier.pointerInput(built.annotated, built.ranges, fallbackTap, penMode) {
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false)
                var up: androidx.compose.ui.input.pointer.PointerInputChange? = null
                var moved = false
                val slop = viewConfiguration.touchSlop
                while (true) {
                    val event = awaitPointerEvent(PointerEventPass.Main)
                    val change = event.changes.firstOrNull { it.id == down.id } ?: break
                    // 触控笔书写事件会被墨迹层消费，挖空点击只响应手指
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
                // 笔模式下允许触控笔轻点挖空；仅屏蔽笔书写期间的手掌触摸
                if (up != null && !moved &&
                    !(penMode && down.type == PointerType.Touch && StylusGate.isStylusActive())
                ) {
                    val layout = layoutRef[0]
                    val pos = up.position
                    val hit = if (layout != null) {
                        built.ranges.firstOrNull { range ->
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
                        haptic.tap()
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
        }
    } else {
        Modifier
    }

    // 长按选字添加标注（手机端 / 平板未开启笔模式时）
    val selectable = controller != null && annotationTargetId != null && annotationAnchor != null && !penMode
    val hasNotes = records.any { it.kind == AnnotationKind.NOTE }
    val fallbackTapEnabled = clozes.isEmpty() && tapToFallback && fallbackTap != null
    // 标注会在编辑后实时变化，手势协程需读取最新快照，不能用启动时的闭包值
    val latestHasNotes by rememberUpdatedState(hasNotes)
    val latestRecords by rememberUpdatedState(records)
    val latestDisplayMarks by rememberUpdatedState(displayMarks)
    fun findNoteHit(tapPos: Offset): Pair<AnnotationRecord, String>? {
        if (!latestHasNotes) return null
        val layout = layoutRef[0] ?: return null
        val hitRadius = with(density) { 16.dp.toPx() }
        val pad = with(density) { 4.dp.toPx() }
        val hitNote = latestDisplayMarks.asReversed().firstOrNull { mark ->
            if (mark.kind != AnnotationKind.NOTE) return@firstOrNull false
            val dotHit = noteDotCenter(layout, mark, density.density)
                ?.let { (it - tapPos).getDistance() <= hitRadius } == true
            val areaHit = markLineRects(layout, mark.start, mark.end).any { rect ->
                tapPos.x >= rect.left - pad && tapPos.x <= rect.right + pad &&
                    tapPos.y >= rect.top - pad && tapPos.y <= rect.bottom + pad
            }
            dotHit || areaHit
        }
        val rec = hitNote?.let { mark -> latestRecords.firstOrNull { it.id == mark.recordId } } ?: return null
        val s = rec.startOffset.coerceIn(0, text.length)
        val e = rec.endOffset.coerceIn(s, text.length)
        return rec to text.substring(s, e)
    }
    val onTextTap: ((Offset) -> Unit)? = if (hasNotes || fallbackTapEnabled) {
        {
            if (controller?.selection != null) {
                controller?.clear()
            } else if (fallbackTapEnabled) {
                fallbackTap?.invoke()
            }
        }
    } else {
        null
    }
    // 文本批注区域（批注文字 + 右上角蓝点）：在 Initial 阶段抢先识别并消费整次手势，只弹批注弹窗，不触发外层翻牌/切卡
    val noteTapModifier = if (selectable) {
        Modifier.pointerInput(annotationTargetId, annotationAnchor) {
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                if (down.type != PointerType.Touch) return@awaitEachGesture
                val ctrl = controller ?: return@awaitEachGesture
                val hit = findNoteHit(down.position) ?: return@awaitEachGesture
                down.consume()
                ctrl.openNote(hit.first, hit.second)
                while (true) {
                    val event = awaitPointerEvent(PointerEventPass.Initial)
                    val change = event.changes.firstOrNull { it.id == down.id } ?: break
                    change.consume()
                    if (!change.pressed) break
                }
                return@awaitEachGesture
            }
        }
    } else {
        Modifier
    }
    val selectionModifier = if (selectable) {
        Modifier.pointerInput(annotationTargetId, annotationAnchor, built) {
            detectTextMarkSelection(
                owner = owner,
                controller = controller,
                sourceText = { text },
                layout = { layoutRef[0] },
                renderedToSource = { rendered ->
                    val mapping = built.annToSrc
                    when {
                        mapping.isEmpty() -> 0
                        rendered >= mapping.size -> text.length
                        rendered <= 0 -> 0
                        else -> mapping[rendered]
                    }
                },
                renderedRange = {
                    controller?.selection?.takeIf { it.owner == owner }?.let { sel ->
                        sourceRangeToRendered(built.annToSrc, sel.start, sel.end)
                    }
                },
                onBegin = { s, e ->
                    controller?.begin(
                        TextMarkSelection(
                            scope = AnnotationScope.CARD,
                            targetId = annotationTargetId,
                            anchor = annotationAnchor,
                            blockIndex = -1,
                            start = s,
                            end = e,
                            owner = owner
                        )
                    )
                },
                onUpdate = { s, e -> controller?.update(s, e) },
                haptic = { haptic.confirm() },
                onTap = onTextTap
            )
        }
    } else {
        Modifier
    }

    BasicText(
        text = built.annotated,
        modifier = modifier
            .then(noteTapModifier)
            .then(clozeTapModifier)
            .then(selectionModifier)
            .textMarkOverlay(
                layoutProvider = { textLayout },
                marksProvider = { displayMarks },
                textMeasurer = textMeasurer,
                magnifierPointerProvider = {
                    controller?.pointer?.takeIf { it.owner == owner }?.position
                },
                magnifierAlphaProvider = { magnifierAlpha }
            )
            .then(if (autoFit) Modifier.clipToBounds() else Modifier),
        style = if (autoFit) {
            style.copy(fontSize = fontSize.sp, lineHeight = (fontSize * 1.72f).sp)
        } else {
            style
        },
        onTextLayout = { result ->
            layoutRef[0] = result
            textLayout = result
            if (autoFit && result.hasVisualOverflow && fontSize > minFontSize) {
                fontSize = maxOf(minFontSize, fontSize - 0.4f)
            }
        }
    )
}
