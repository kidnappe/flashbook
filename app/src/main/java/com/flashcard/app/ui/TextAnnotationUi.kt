package com.flashcard.app.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.flashcard.app.core.annotate.AnnotationKind
import com.flashcard.app.core.annotate.AnnotationRecord
import com.flashcard.app.core.annotate.AnnotationScope
import com.flashcard.app.core.annotate.AnnotationStore
import kotlinx.coroutines.withTimeoutOrNull
import java.util.UUID

/** 文本标注控制器（手机端长按选字后选择荧光/横线/圈选） */
val LocalTextMarkController = staticCompositionLocalOf<TextMarkController?> { null }

/** 当前渲染文本中的一条标注（start/end 为渲染文本内偏移） */
data class TextMarkUi(
    val start: Int,
    val end: Int,
    val kind: String,
    val colorArgb: Int,
    val recordId: String = "",
    val payload: String = "",
    val sourceStart: Int = start,
    val sourceEnd: Int = end
)

const val TextNoteFillArgb = 0x162F6BFF
val TextNoteDotColor = Color(0xFF2F6BFF)
private const val NoteDotRadiusDp = 3.4f
private const val NoteDotRingDp = 1.4f

/** 待确认的文本选择（start/end 为块内或字段内偏移） */
data class TextMarkSelection(
    val scope: String,
    val targetId: String,
    val anchor: String,
    val blockIndex: Int,
    val start: Int,
    val end: Int,
    val owner: String
)

enum class TextMarkStyle(val kind: String, val label: String, val colorArgb: Int) {
    HIGHLIGHT(AnnotationKind.HIGHLIGHT, "荧光", 0x66FFD54F),
    UNDERLINE(AnnotationKind.UNDERLINE, "横线", 0xFFE53935.toInt()),
    CIRCLE(AnnotationKind.CIRCLE, "圈选", 0xFF2F6BFF.toInt())
}

/** 选区放大镜跟随的触点（坐标相对所属文本组件） */
data class TextMarkPointer(val owner: String, val position: Offset)

/** 文本批注编辑草稿（新增或修改） */
data class NoteEditorState(
    val scope: String,
    val targetId: String,
    val anchor: String,
    val blockIndex: Int,
    val start: Int,
    val end: Int,
    val existingId: String? = null,
    val initialText: String = "",
    val quote: String? = null
)

/** 当前打开的文本批注气泡 */
data class ActiveNoteState(
    val record: AnnotationRecord,
    val quote: String
)

class TextMarkController(private val store: AnnotationStore) {
    var selection by mutableStateOf<TextMarkSelection?>(null)
        private set

    var noteEditor by mutableStateOf<NoteEditorState?>(null)
        private set

    var activeNote by mutableStateOf<ActiveNoteState?>(null)
        private set

    /** 拖动手柄时的触点位置，用于绘制跟随放大镜 */
    var pointer by mutableStateOf<TextMarkPointer?>(null)
        private set

    /** 放大镜显隐（抬手后保留最后触点位置用于淡出） */
    var pointerActive by mutableStateOf(false)
        private set

    /** 是否正在拖动手柄调整选区（外层卡片/翻页手势据此让行） */
    var isAdjusting by mutableStateOf(false)
        private set

    val isSelecting: Boolean get() = selection != null

    fun begin(sel: TextMarkSelection) {
        selection = sel
    }

    fun update(start: Int, end: Int) {
        val cur = selection ?: return
        selection = cur.copy(start = start, end = end)
    }

    fun setPointer(owner: String, position: Offset) {
        pointer = TextMarkPointer(owner, position)
        pointerActive = true
    }

    fun clearPointer(owner: String) {
        if (pointer?.owner == owner) pointerActive = false
    }

    fun beginAdjust() {
        isAdjusting = true
    }

    fun endAdjust() {
        isAdjusting = false
    }

    fun clear() {
        selection = null
        pointer = null
        pointerActive = false
        isAdjusting = false
    }

    private fun matchesSelection(rec: AnnotationRecord, sel: TextMarkSelection): Boolean {
        if (rec.scope != sel.scope || rec.targetId != sel.targetId) return false
        if (rec.kind !in AnnotationKind.TEXT_KINDS) return false
        val samePlace = if (sel.scope == AnnotationScope.BOOK) {
            rec.blockIndex == sel.blockIndex
        } else {
            rec.anchor == sel.anchor
        }
        return samePlace && rec.startOffset < sel.end && rec.endOffset > sel.start
    }

    /** 当前选区范围内已有的文本标注 */
    fun marksForSelection(sel: TextMarkSelection): List<AnnotationRecord> =
        store.textMarks(sel.scope, sel.targetId).filter { matchesSelection(it, sel) }

    /** 从指定标注中扣除选区，只删除选中的部分，保留两侧剩余标注 */
    private fun subtractSelection(sel: TextMarkSelection, targets: List<AnnotationRecord>) {
        if (targets.isEmpty() || sel.end <= sel.start) return
        store.softDelete(targets.map { it.id })
        for (rec in targets) {
            if (rec.startOffset < sel.start) {
                store.addTextMark(
                    scope = rec.scope,
                    targetId = rec.targetId,
                    anchor = rec.anchor,
                    blockIndex = rec.blockIndex,
                    start = rec.startOffset,
                    end = sel.start,
                    kind = rec.kind,
                    colorArgb = rec.colorArgb
                )
            }
            if (rec.endOffset > sel.end) {
                store.addTextMark(
                    scope = rec.scope,
                    targetId = rec.targetId,
                    anchor = rec.anchor,
                    blockIndex = rec.blockIndex,
                    start = sel.end,
                    end = rec.endOffset,
                    kind = rec.kind,
                    colorArgb = rec.colorArgb
                )
            }
        }
    }

    private fun coveredByKind(marks: List<AnnotationRecord>, sel: TextMarkSelection, kind: String): Boolean {
        if (sel.end <= sel.start) return false
        val covered = BooleanArray(sel.end - sel.start)
        for (rec in marks) {
            if (rec.kind != kind) continue
            val s = maxOf(rec.startOffset, sel.start)
            val e = minOf(rec.endOffset, sel.end)
            for (i in s until e) covered[i - sel.start] = true
        }
        return covered.all { it }
    }

    /** 选区是否已被指定类型的标注完全覆盖（覆盖满时点击对应按钮为取消） */
    fun isCoveredBy(sel: TextMarkSelection, kind: String): Boolean =
        coveredByKind(marksForSelection(sel), sel, kind)

    /** 按样式落库当前选择，返回是否成功；选区已被同样式标注完全覆盖时取消选中范围 */
    private fun noteOverlapFor(sel: TextMarkSelection): AnnotationRecord? {
        if (sel.end <= sel.start) return null
        return store.textMarks(sel.scope, sel.targetId)
            .asSequence()
            .filter { rec ->
                if (rec.kind != AnnotationKind.NOTE) return@filter false
                val samePlace = if (sel.scope == AnnotationScope.BOOK) {
                    rec.blockIndex == sel.blockIndex
                } else {
                    rec.anchor == sel.anchor
                }
                samePlace && rec.startOffset < sel.end && rec.endOffset > sel.start
            }
            .maxByOrNull { minOf(it.endOffset, sel.end) - maxOf(it.startOffset, sel.start) }
    }

    fun hasNoteFor(sel: TextMarkSelection): Boolean = noteOverlapFor(sel) != null

    /** 为当前选区新增文本批注；命中已有批注时改为编辑该批注 */
    fun beginNote(): Boolean {
        val sel = selection ?: return false
        if (sel.end <= sel.start) return false
        val existing = noteOverlapFor(sel)
        noteEditor = NoteEditorState(
            scope = sel.scope,
            targetId = sel.targetId,
            anchor = sel.anchor,
            blockIndex = sel.blockIndex,
            start = existing?.startOffset ?: sel.start,
            end = existing?.endOffset ?: sel.end,
            existingId = existing?.id,
            initialText = existing?.payload.orEmpty()
        )
        clear()
        return true
    }

    fun saveNote(text: String): Boolean {
        val draft = noteEditor ?: return false
        val body = text.trim()
        if (body.isEmpty()) return false
        val ok = if (draft.existingId != null) {
            store.updateTextMarkPayload(draft.existingId, body) != null
        } else {
            store.addTextMark(
                scope = draft.scope,
                targetId = draft.targetId,
                anchor = draft.anchor,
                blockIndex = draft.blockIndex,
                start = draft.start,
                end = draft.end,
                kind = AnnotationKind.NOTE,
                colorArgb = TextNoteFillArgb,
                payload = body
            ) != null
        }
        if (ok) {
            noteEditor = null
            activeNote = null
        }
        return ok
    }

    fun deleteNote(id: String) {
        store.softDelete(listOf(id))
        if (noteEditor?.existingId == id) noteEditor = null
        if (activeNote?.record?.id == id) activeNote = null
    }

    fun dismissNoteEditor() {
        noteEditor = null
    }

    fun openNote(record: AnnotationRecord, quote: String) {
        clear()
        activeNote = ActiveNoteState(record, quote)
    }

    fun editActiveNote() {
        val active = activeNote ?: return
        val rec = active.record
        noteEditor = NoteEditorState(
            scope = rec.scope,
            targetId = rec.targetId,
            anchor = rec.anchor,
            blockIndex = rec.blockIndex,
            start = rec.startOffset,
            end = rec.endOffset,
            existingId = rec.id,
            initialText = rec.payload,
            quote = active.quote
        )
        activeNote = null
    }

    fun closeActiveNote() {
        activeNote = null
    }

    fun apply(style: TextMarkStyle): Boolean {
        val sel = selection ?: return false
        val sameKind = if (sel.end > sel.start) {
            store.textMarks(sel.scope, sel.targetId).filter { rec ->
                val samePlace = if (sel.scope == AnnotationScope.BOOK) {
                    rec.blockIndex == sel.blockIndex
                } else {
                    rec.anchor == sel.anchor
                }
                samePlace && rec.kind == style.kind &&
                    rec.startOffset < sel.end && rec.endOffset > sel.start
            }
        } else {
            emptyList()
        }
        val ok = if (coveredByKind(sameKind, sel, style.kind)) {
            // 选区全部已有同样式标注：只取消选中部分，两侧保留
            subtractSelection(sel, sameKind)
            true
        } else if (sel.end > sel.start) {
            // 选区含未标记部分：整个选区补成该标记，合并/裁剪旧同类标记并保留外侧
            subtractSelection(sel, sameKind)
            store.addTextMark(
                scope = sel.scope,
                targetId = sel.targetId,
                anchor = sel.anchor,
                blockIndex = sel.blockIndex,
                start = sel.start,
                end = sel.end,
                kind = style.kind,
                colorArgb = style.colorArgb
            ) != null
        } else {
            false
        }
        clear()
        return ok
    }
}

/** 选区高亮色 */
val SelectionMarkColor = 0x663B82F6

/** 把块内标注换算成某段渲染文本内的标注范围 */
fun mapBlockMarks(
    marks: List<AnnotationRecord>,
    blockIndex: Int,
    blockOffset: Int,
    length: Int
): List<TextMarkUi> {
    if (marks.isEmpty() || length <= 0) return emptyList()
    val result = ArrayList<TextMarkUi>()
    for (rec in marks) {
        if (rec.blockIndex != blockIndex || rec.kind !in AnnotationKind.TEXT_KINDS) continue
        val s = (rec.startOffset - blockOffset).coerceIn(0, length)
        val e = (rec.endOffset - blockOffset).coerceIn(0, length)
        if (e > s) result += TextMarkUi(
            start = s,
            end = e,
            kind = rec.kind,
            colorArgb = rec.colorArgb,
            recordId = rec.id,
            payload = rec.payload,
            sourceStart = rec.startOffset,
            sourceEnd = rec.endOffset
        )
    }
    return result
}

/** 把源文本范围映射为渲染文本范围（用于挖空占位后的文本） */
fun sourceRangeToRendered(annToSrc: IntArray, startSrc: Int, endSrc: Int): Pair<Int, Int>? {
    if (annToSrc.isEmpty() || endSrc <= startSrc) return null
    var first = -1
    var last = -1
    for (i in annToSrc.indices) {
        val s = annToSrc[i]
        if (s in startSrc until endSrc) {
            if (first < 0) first = i
            last = i
        }
    }
    return if (first >= 0) first to (last + 1) else null
}

/** 按行计算 [start, end) 的矩形区域（文本布局坐标） */
fun markLineRects(layout: TextLayoutResult, start: Int, end: Int): List<Rect> {
    val textLength = layout.layoutInput.text.length
    if (textLength <= 0 || start >= end) return emptyList()
    val s = start.coerceIn(0, textLength - 1)
    val e = (end - 1).coerceIn(s, textLength - 1)
    val firstLine = layout.getLineForOffset(s)
    val lastLine = layout.getLineForOffset(e)
    val rects = ArrayList<Rect>(lastLine - firstLine + 1)
    for (line in firstLine..lastLine) {
        val lineStart = layout.getLineStart(line)
        val lineEnd = layout.getLineEnd(line)
        val segStart = maxOf(s, lineStart)
        val segEnd = minOf(e + 1, lineEnd) - 1
        if (segEnd < segStart) continue
        val b1 = layout.getBoundingBox(segStart)
        val b2 = layout.getBoundingBox(segEnd)
        val left = minOf(b1.left, b2.left)
        val right = maxOf(b1.right, b2.right)
        val top = layout.getLineTop(line)
        val bottom = layout.getLineBottom(line)
        if (right > left && bottom > top) rects += Rect(left, top, right, bottom)
    }
    return rects
}

private fun DrawScope.drawMarkFill(layout: TextLayoutResult, mark: TextMarkUi) {
    val color = Color(mark.colorArgb)
    val padY = 1.dp.toPx()
    for (rect in markLineRects(layout, mark.start, mark.end)) {
        drawRoundRect(
            color = color,
            topLeft = Offset(rect.left, rect.top + padY),
            size = Size(rect.width, (rect.height - padY * 2).coerceAtLeast(1f)),
            cornerRadius = CornerRadius(3.dp.toPx())
        )
    }
}

private fun DrawScope.drawMarkStroke(layout: TextLayoutResult, mark: TextMarkUi) {
    val color = Color(mark.colorArgb)
    val strokeW = 1.6.dp.toPx()
    val rects = markLineRects(layout, mark.start, mark.end)
    when (mark.kind) {
        AnnotationKind.UNDERLINE -> {
            for (rect in rects) {
                val y = rect.bottom - strokeW
                drawLine(
                    color = color,
                    start = Offset(rect.left, y),
                    end = Offset(rect.right, y),
                    strokeWidth = strokeW,
                    cap = StrokeCap.Round
                )
            }
        }

        AnnotationKind.CIRCLE -> {
            val expand = 3.dp.toPx()
            for (rect in rects) {
                drawRoundRect(
                    color = color,
                    topLeft = Offset(rect.left - expand, rect.top + expand * 0.4f),
                    size = Size(rect.width + expand * 2, (rect.height - expand * 0.4f).coerceAtLeast(4f)),
                    cornerRadius = CornerRadius(rect.height / 2f),
                    style = Stroke(width = strokeW)
                )
            }
        }
    }
}

private fun DrawScope.drawNoteFill(layout: TextLayoutResult, mark: TextMarkUi) {
    val fill = Color(mark.colorArgb)
    val lineColor = Color(0x552F6BFF)
    val padY = 1.dp.toPx()
    val lineW = 1.dp.toPx()
    for (rect in markLineRects(layout, mark.start, mark.end)) {
        drawRoundRect(
            color = fill,
            topLeft = Offset(rect.left, rect.top + padY),
            size = Size(rect.width, (rect.height - padY * 2).coerceAtLeast(1f)),
            cornerRadius = CornerRadius(3.dp.toPx())
        )
        val y = rect.bottom - lineW
        drawLine(
            color = lineColor,
            start = Offset(rect.left, y),
            end = Offset(rect.right, y),
            strokeWidth = lineW
        )
    }
}

/** 文本批注右上角蓝点圆心（文本布局坐标） */
internal fun noteDotCenter(
    layout: TextLayoutResult,
    mark: TextMarkUi,
    pxPerDp: Float
): Offset? {
    val rects = markLineRects(layout, mark.start, mark.end)
    val last = rects.lastOrNull() ?: return null
    val r = NoteDotRadiusDp * pxPerDp
    val edge = (NoteDotRingDp + 1f) * pxPerDp
    val cx = (last.right + 1.5f * pxPerDp).coerceIn(r + edge, maxOf(r + edge, layout.size.width - r - edge))
    val cy = (last.top + 1.5f * pxPerDp).coerceIn(r + edge, maxOf(r + edge, layout.size.height - r - edge))
    return Offset(cx, cy)
}

private fun DrawScope.drawNoteDot(layout: TextLayoutResult, mark: TextMarkUi) {
    val center = noteDotCenter(layout, mark, 1.dp.toPx()) ?: return
    val r = NoteDotRadiusDp.dp.toPx()
    val ring = NoteDotRingDp.dp.toPx()
    drawCircle(Color.White, radius = r + ring, center = center)
    drawCircle(TextNoteDotColor, radius = r, center = center)
}

private const val SelectionHandleRadiusDp = 7.5f
private const val SelectionHandleRingDp = 1.5f

/**
 * 选区两端手柄圆心（文本布局坐标，已按 [inset] 收进组件范围，保证手柄落在可触摸区域内）。
 * 起点手柄位于选区首行左下角，终点手柄位于末行右下角。
 */
internal fun selectionHandlePositions(
    layout: TextLayoutResult,
    start: Int,
    end: Int,
    bounds: Size,
    inset: Float
): Pair<Offset, Offset>? {
    val length = layout.layoutInput.text.length
    if (length <= 0 || end <= start) return null
    val s = start.coerceIn(0, length - 1)
    val e = (end - 1).coerceIn(0, length - 1)
    val sBox = layout.getBoundingBox(s)
    val eBox = layout.getBoundingBox(e)
    val sBottom = layout.getLineBottom(layout.getLineForOffset(s))
    val eBottom = layout.getLineBottom(layout.getLineForOffset(e))
    fun clamp(p: Offset): Offset = Offset(
        x = p.x.coerceIn(inset, maxOf(inset, bounds.width - inset)),
        y = p.y.coerceIn(inset, maxOf(inset, bounds.height - inset))
    )
    return clamp(Offset(sBox.left, sBottom)) to clamp(Offset(eBox.right, eBottom))
}

private fun DrawScope.drawSelectionHandles(layout: TextLayoutResult, mark: TextMarkUi) {
    val radius = SelectionHandleRadiusDp.dp.toPx()
    val ring = SelectionHandleRingDp.dp.toPx()
    val (start, end) = selectionHandlePositions(layout, mark.start, mark.end, size, radius + ring) ?: return
    val color = Color(0xFF2F6BFF)
    for (center in listOf(start, end)) {
        drawCircle(color = Color.White, radius = radius + ring, center = center)
        drawCircle(color = color, radius = radius, center = center)
        drawCircle(color = Color.White, radius = radius * 0.38f, center = center)
    }
}

/** 选区放大镜：仅在拖动手柄时显示，轻量半透明胶囊，放大触点附近 3 个字 */
private fun DrawScope.drawSelectionMagnifier(
    layout: TextLayoutResult,
    pointer: Offset,
    selectionRange: Pair<Int, Int>?,
    textMeasurer: TextMeasurer,
    alpha: Float
) {
    if (alpha <= 0.01f) return
    val text = layout.layoutInput.text
    val len = text.length
    if (len <= 0) return
    val idx = layout.getOffsetForPosition(pointer).coerceIn(0, len - 1)
    val windowStart = (idx - 1).coerceIn(0, maxOf(0, len - 3))
    val windowEnd = minOf(len, windowStart + 3)
    if (windowEnd <= windowStart) return
    val baseStyle = layout.layoutInput.style
    val baseSp = baseStyle.fontSize.value.takeIf { it.isFinite() && it > 0f } ?: 14f
    val magStyle = baseStyle.copy(
        fontSize = (baseSp * 1.5f).sp,
        lineHeight = (baseSp * 1.8f).sp,
        color = baseStyle.color.takeIf { it != Color.Unspecified } ?: Color(0xFF1F2937)
    )
    val snippet = buildAnnotatedString {
        append(text.subSequence(windowStart, windowEnd))
        if (selectionRange != null) {
            val s = maxOf(selectionRange.first, windowStart)
            val e = minOf(selectionRange.second, windowEnd)
            if (e > s) addStyle(SpanStyle(color = Color(0xFF2F6BFF)), s - windowStart, e - windowStart)
        }
    }
    val measured = textMeasurer.measure(
        text = snippet,
        style = magStyle,
        maxLines = 1,
        softWrap = false
    )
    val padH = 10.dp.toPx()
    val padV = 6.dp.toPx()
    val bubbleW = maxOf(measured.size.width + padH * 2, 54.dp.toPx())
    val bubbleH = maxOf(measured.size.height + padV * 2, 32.dp.toPx())
    val tailW = 5.dp.toPx()
    val tailH = 5.dp.toPx()
    val gap = 4.dp.toPx()
    val halfW = bubbleW / 2f
    val edge = 2.dp.toPx()
    val cx = if (size.width >= bubbleW + edge * 2) {
        pointer.x.coerceIn(halfW + edge, size.width - halfW - edge)
    } else {
        size.width / 2f
    }
    val aboveTop = pointer.y - gap - tailH - bubbleH
    val placeAbove = aboveTop >= 0f
    val top = if (placeAbove) aboveTop else pointer.y + gap + tailH
    val bottom = top + bubbleH
    val capsule = Path().apply {
        addRoundRect(RoundRect(cx - halfW, top, cx + halfW, bottom, bubbleH / 2f, bubbleH / 2f))
    }
    val tail = Path().apply {
        if (placeAbove) {
            moveTo(cx - tailW, bottom - 1f)
            lineTo(cx + tailW, bottom - 1f)
            lineTo(cx, bottom + tailH)
        } else {
            moveTo(cx - tailW, top + 1f)
            lineTo(cx + tailW, top + 1f)
            lineTo(cx, top - tailH)
        }
        close()
    }
    val bubble = Path().apply { op(capsule, tail, PathOperation.Union) }
    clipPath(bubble) {
        drawPath(bubble, color = Color(0xFFFFFDF7).copy(alpha = 0.92f * alpha))
        drawText(
            textLayoutResult = measured,
            topLeft = Offset(cx - measured.size.width / 2f, top + (bubbleH - measured.size.height) / 2f),
            alpha = alpha
        )
    }
    drawPath(
        path = bubble,
        color = Color(0xFF2F6BFF).copy(alpha = 0.55f * alpha),
        style = Stroke(width = 1.dp.toPx())
    )
}

/** 文本标注绘制：荧光在文字下方，横线/圈选、选区手柄与放大镜在文字上方 */
internal fun Modifier.textMarkOverlay(
    layoutProvider: () -> TextLayoutResult?,
    marksProvider: () -> List<TextMarkUi>,
    textMeasurer: TextMeasurer,
    magnifierPointerProvider: () -> Offset? = { null },
    magnifierAlphaProvider: () -> Float = { 1f }
): Modifier = this
    .drawBehind {
        val layout = layoutProvider() ?: return@drawBehind
        for (mark in marksProvider()) {
            if (mark.kind == AnnotationKind.HIGHLIGHT) drawMarkFill(layout, mark)
            else if (mark.kind == AnnotationKind.NOTE) drawNoteFill(layout, mark)
        }
    }
    .drawWithContent {
        drawContent()
        val layout = layoutProvider() ?: return@drawWithContent
        val marks = marksProvider()
        for (mark in marks) {
            if (mark.kind == AnnotationKind.UNDERLINE || mark.kind == AnnotationKind.CIRCLE) {
                drawMarkStroke(layout, mark)
            } else if (mark.kind == AnnotationKind.NOTE) {
                drawNoteDot(layout, mark)
            } else if (mark.kind == AnnotationKind.HIGHLIGHT && mark.colorArgb == SelectionMarkColor) {
                drawSelectionHandles(layout, mark)
            }
        }
        val pointer = magnifierPointerProvider()
        val alpha = magnifierAlphaProvider()
        if (pointer != null && alpha > 0.01f) {
            val selection = marks.firstOrNull {
                it.kind == AnnotationKind.HIGHLIGHT && it.colorArgb == SelectionMarkColor
            }
            drawSelectionMagnifier(
                layout = layout,
                pointer = pointer,
                selectionRange = selection?.let { it.start to it.end },
                textMeasurer = textMeasurer,
                alpha = alpha
            )
        }
    }

private fun isAsciiWord(c: Char): Boolean = c.code < 0x2E80 && (c.isLetterOrDigit() || c == '_')

/** 长按选词范围（源文本坐标） */
internal fun wordRangeAt(text: String, offset: Int): Pair<Int, Int> {
    if (text.isEmpty()) return 0 to 0
    val s = offset.coerceIn(0, text.length - 1)
    val c = text[s]
    if (c.isWhitespace()) return s to (s + 1)
    if (isAsciiWord(c)) {
        var a = s
        var b = s + 1
        while (a > 0 && isAsciiWord(text[a - 1])) a--
        while (b < text.length && isAsciiWord(text[b])) b++
        return a to b
    }
    return s to (s + 1)
}

/** 拖动选区边界时按词吸附：起点取所在词起点，终点取所在词终点 */
internal fun snapWordStart(text: String, offset: Int): Int {
    if (text.isEmpty()) return 0
    val o = offset.coerceIn(0, text.length)
    if (o >= text.length) return text.length
    val (a, b) = wordRangeAt(text, o)
    return if (o == b) b else a
}

internal fun snapWordEnd(text: String, offset: Int): Int {
    if (text.isEmpty()) return 0
    val o = offset.coerceIn(0, text.length)
    if (o >= text.length) return text.length
    val (a, b) = wordRangeAt(text, o)
    return if (o == a) a else b
}

/**
 * 长按选词 + 拖动手柄/拖动扩选的手势。
 * 已有选区时，按住起点/终点手柄直接拖动调整边界（按词吸附）；按住文本其他位置并长按则重新选词，
 * 随后拖动按词扩选；长按前移动或抬手则不处理，交还翻页/卡片手势。
 */
internal suspend fun PointerInputScope.detectTextMarkSelection(
    owner: String,
    controller: TextMarkController?,
    sourceText: () -> String,
    layout: () -> TextLayoutResult?,
    renderedToSource: (Int) -> Int,
    renderedRange: () -> Pair<Int, Int>? = { null },
    onBegin: (startSource: Int, endSource: Int) -> Unit,
    onUpdate: (startSource: Int, endSource: Int) -> Unit,
    haptic: () -> Unit,
    onTap: ((Offset) -> Unit)? = null,
    onTapDown: ((Offset) -> Boolean)? = null
) {
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false)
        if (down.type != PointerType.Touch) return@awaitEachGesture
        // 按下已被更高优先级手势（如批注蓝点点击）消费，不再参与选字/点击
        if (down.isConsumed) return@awaitEachGesture
        val ctrl = controller ?: return@awaitEachGesture
        val current = ctrl.selection
        if (current != null && current.owner != owner) {
            ctrl.clear()
            return@awaitEachGesture
        }
        val downPos = down.position
        // 命中批注蓝点时立即消费按下与抬起，避免外层翻牌/换卡手势同时响应
        if (onTapDown?.invoke(downPos) == true) {
            down.consume()
            while (true) {
                val event = awaitPointerEvent(PointerEventPass.Main)
                val change = event.changes.firstOrNull { it.id == down.id } ?: break
                change.consume()
                if (!change.pressed) break
            }
            return@awaitEachGesture
        }
        val slop = viewConfiguration.touchSlop
        val srcText = sourceText()
        if (srcText.isEmpty()) return@awaitEachGesture

        // 已有选区：先判断是否按住起点/终点手柄
        if (current != null && current.owner == owner) {
            val lr0 = layout()
            val range0 = renderedRange()
            val handleRadius = SelectionHandleRadiusDp.dp.toPx() + SelectionHandleRingDp.dp.toPx()
            val handles = if (lr0 != null && range0 != null) {
                selectionHandlePositions(
                    layout = lr0,
                    start = range0.first,
                    end = range0.second,
                    bounds = Size(size.width.toFloat(), size.height.toFloat()),
                    inset = handleRadius
                )
            } else {
                null
            }
            if (handles != null) {
                val touchRadius = 22.dp.toPx() + handleRadius
                val dStart = (handles.first - downPos).getDistance()
                val dEnd = (handles.second - downPos).getDistance()
                if (dStart <= touchRadius || dEnd <= touchRadius) {
                    val hitStart = dStart <= dEnd
                    // 消费按下事件，避免外层翻页/选卡手势清掉当前选区
                    down.consume()
                    ctrl.beginAdjust()
                    ctrl.setPointer(owner, downPos)
                    haptic()
                    try {
                        while (true) {
                            val event = awaitPointerEvent(PointerEventPass.Main)
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            ctrl.setPointer(owner, change.position)
                            val lr = layout()
                            val sel = ctrl.selection
                            if (lr != null && sel != null && sel.owner == owner) {
                                val raw = renderedToSource(lr.getOffsetForPosition(change.position))
                                if (hitStart) {
                                    val snapped = snapWordStart(srcText, raw)
                                    val newStart = minOf(snapped, sel.end - 1).coerceAtLeast(0)
                                    ctrl.update(newStart, sel.end)
                                } else {
                                    val snapped = snapWordEnd(srcText, raw)
                                    val newEnd = maxOf(snapped, sel.start + 1).coerceAtMost(srcText.length)
                                    ctrl.update(sel.start, newEnd)
                                }
                            }
                            change.consume()
                            if (!change.pressed) break
                        }
                    } finally {
                        ctrl.endAdjust()
                        ctrl.clearPointer(owner)
                    }
                    return@awaitEachGesture
                }
            }
        }

        // 长按选词，随后拖动扩选
        val longPressTimeout = minOf(viewConfiguration.longPressTimeoutMillis, 360L)
        val result: Boolean? = withTimeoutOrNull<Boolean>(longPressTimeout) {
            while (true) {
                val event = awaitPointerEvent(PointerEventPass.Main)
                val change = event.changes.firstOrNull { it.id == down.id } ?: return@withTimeoutOrNull false
                if (!change.pressed) return@withTimeoutOrNull true
                if ((change.position - downPos).getDistance() > slop) return@withTimeoutOrNull false
            }
            @Suppress("UNREACHABLE_CODE")
            false
        }
        if (result != null) {
            if (result && onTap != null) onTap(downPos)
            return@awaitEachGesture
        }
        val lr = layout() ?: return@awaitEachGesture
        val srcAtDown = renderedToSource(lr.getOffsetForPosition(downPos))
        val (wordStart, wordEnd) = wordRangeAt(srcText, srcAtDown)
        if (wordEnd <= wordStart) return@awaitEachGesture
        onBegin(wordStart, wordEnd)
        haptic()
        while (true) {
            val event = awaitPointerEvent(PointerEventPass.Main)
            val change = event.changes.firstOrNull { it.id == down.id } ?: break
            val cur = renderedToSource(lr.getOffsetForPosition(change.position)).coerceIn(0, srcText.length)
            val newStart: Int
            val newEnd: Int
            when {
                cur < wordStart -> {
                    newStart = snapWordStart(srcText, cur).coerceAtMost(wordStart)
                    newEnd = wordEnd
                }
                cur > wordEnd -> {
                    newStart = wordStart
                    newEnd = snapWordEnd(srcText, cur).coerceAtLeast(wordEnd)
                }
                else -> {
                    newStart = wordStart
                    newEnd = wordEnd
                }
            }
            onUpdate(newStart, newEnd)
            change.consume()
            if (!change.pressed) break
        }
    }
}

/**
 * 带文本标注渲染与长按选字能力的文本组件（书籍段落使用）。
 * [blockOffset] 用于把渲染文本的局部偏移换算为块内偏移。
 */
@Composable
fun MarkedText(
    text: AnnotatedString,
    style: TextStyle,
    modifier: Modifier = Modifier,
    marks: List<TextMarkUi> = emptyList(),
    selectable: Boolean = false,
    selectionScope: String? = null,
    selectionTargetId: String? = null,
    selectionAnchor: String? = null,
    selectionBlockIndex: Int = -1,
    blockOffset: Int = 0,
    maxLines: Int = Int.MAX_VALUE,
    overflow: TextOverflow = TextOverflow.Clip,
    onLayout: ((TextLayoutResult) -> Unit)? = null
) {
    val controller = LocalTextMarkController.current
    val haptics = rememberHaptics()
    val owner = remember { UUID.randomUUID().toString() }
    val textMeasurer = rememberTextMeasurer()
    var layout by remember { mutableStateOf<TextLayoutResult?>(null) }
    val selection = controller?.selection?.takeIf { it.owner == owner }
    val localSelection = selection?.let {
        val s = (it.start - blockOffset).coerceIn(0, text.length)
        val e = (it.end - blockOffset).coerceIn(0, text.length)
        if (e > s) TextMarkUi(s, e, AnnotationKind.HIGHLIGHT, SelectionMarkColor) else null
    }
    val allMarks = if (localSelection != null) marks + localSelection else marks
    val layoutRef = remember { arrayOfNulls<TextLayoutResult>(1) }
    val magnifierActive = controller?.pointerActive == true
    val magnifierAlpha by animateFloatAsState(
        targetValue = if (magnifierActive) 1f else 0f,
        animationSpec = tween(durationMillis = if (magnifierActive) 80 else 140),
        label = "selectionMagnifier"
    )

    val selectionModifier = if (
        selectable && controller != null &&
        selectionScope != null && selectionTargetId != null && selectionAnchor != null
    ) {
        Modifier.pointerInput(selectionScope, selectionTargetId, selectionAnchor, selectionBlockIndex, blockOffset) {
            detectTextMarkSelection(
                owner = owner,
                controller = controller,
                sourceText = { text.text },
                layout = { layoutRef[0] },
                renderedToSource = { rendered -> rendered.coerceIn(0, text.text.length) },
                renderedRange = {
                    controller.selection?.takeIf { it.owner == owner }?.let { sel ->
                        val s = (sel.start - blockOffset).coerceIn(0, text.length)
                        val e = (sel.end - blockOffset).coerceIn(0, text.length)
                        if (e > s) s to e else null
                    }
                },
                onBegin = { s, e ->
                    controller.begin(
                        TextMarkSelection(
                            scope = selectionScope,
                            targetId = selectionTargetId,
                            anchor = selectionAnchor,
                            blockIndex = selectionBlockIndex,
                            start = s + blockOffset,
                            end = e + blockOffset,
                            owner = owner
                        )
                    )
                },
                onUpdate = { s, e -> controller.update(s + blockOffset, e + blockOffset) },
                haptic = { haptics.confirm() }
            )
        }
    } else {
        Modifier
    }

    BasicText(
        text = text,
        modifier = modifier
            .then(selectionModifier)
            .textMarkOverlay(
                layoutProvider = { layout },
                marksProvider = { allMarks },
                textMeasurer = textMeasurer,
                magnifierPointerProvider = {
                    controller?.pointer?.takeIf { it.owner == owner }?.position
                },
                magnifierAlphaProvider = { magnifierAlpha }
            ),
        style = style,
        maxLines = maxLines,
        overflow = overflow,
        onTextLayout = { result ->
            layoutRef[0] = result
            layout = result
            onLayout?.invoke(result)
        }
    )
}

/** 文本标注操作条：荧光 / 横线 / 圈选 / 取消 */
@Composable
fun TextMarkActionBar(
    controller: TextMarkController,
    modifier: Modifier = Modifier
) {
    val selection = controller.selection ?: return
    val haptics = rememberHaptics()
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(22.dp))
            .background(Color(0xF21F2937))
            .padding(horizontal = 6.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        TextMarkStyle.entries.forEach { style ->
            val covered = controller.isCoveredBy(selection, style.kind)
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(14.dp))
                    .background(if (covered) Color(0xFF3B82F6) else Color.Transparent)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {
                            haptics.tap()
                            controller.apply(style)
                        }
                    )
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                contentAlignment = Alignment.Center
            ) {
                BasicText(
                    text = style.label,
                    style = TextStyle(
                        fontFamily = AppFont,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                        color = Color.White
                    )
                )
            }
        }
        if (selection.scope == AnnotationScope.CARD) {
            val hasNote = controller.hasNoteFor(selection)
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(14.dp))
                    .background(if (hasNote) Color(0xFF3B82F6) else Color.Transparent)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {
                            haptics.tap()
                            controller.beginNote()
                        }
                    )
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                contentAlignment = Alignment.Center
            ) {
                BasicText(
                    text = "文本",
                    style = TextStyle(
                        fontFamily = AppFont,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                        color = Color.White
                    )
                )
            }
        }
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(14.dp))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {
                        haptics.tap()
                        controller.clear()
                    }
                )
                .padding(horizontal = 12.dp, vertical = 6.dp),
            contentAlignment = Alignment.Center
        ) {
            BasicText(
                text = "取消",
                style = TextStyle(
                    fontFamily = AppFont,
                    fontSize = 13.sp,
                    color = Color(0xFFB9C2D2)
                )
            )
        }
    }
}

@Composable
private fun NoteActionText(
    label: String,
    color: Color,
    background: Color = Color.Transparent,
    onClick: () -> Unit
) {
    val haptics = rememberHaptics()
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(12.dp))
            .background(background)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = {
                    haptics.tap()
                    onClick()
                }
            )
            .padding(horizontal = 13.dp, vertical = 7.dp),
        contentAlignment = Alignment.Center
    ) {
        BasicText(
            text = label,
            style = TextStyle(
                fontFamily = AppFont,
                fontSize = 13.5.sp,
                fontWeight = FontWeight.Medium,
                color = color
            )
        )
    }
}

/** 批注引用的原文摘录：与卡片标注一致的浅蓝底块 */
@Composable
private fun NoteQuoteBlock(quote: String, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(BlueSoft.copy(alpha = 0.65f))
            .padding(horizontal = 10.dp, vertical = 7.dp)
    ) {
        BasicText(
            text = quote,
            style = TextStyle(
                fontFamily = AppFont,
                fontSize = 12.5.sp,
                lineHeight = 18.sp,
                color = Ink2
            ),
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/** 文本批注输入/编辑弹窗：与设置、考试安排弹窗一致的白色圆角卡片 */
@Composable
fun TextNoteEditorDialog(controller: TextMarkController) {
    val editor = controller.noteEditor ?: return
    var text by remember(editor) { mutableStateOf(editor.initialText) }
    val focus = remember { FocusRequester() }
    val haptics = rememberHaptics()
    val canSave = text.isNotBlank()
    val shape = RoundedCornerShape(24.dp)
    LaunchedEffect(editor) {
        runCatching { focus.requestFocus() }
    }
    Dialog(onDismissRequest = { controller.dismissNoteEditor() }) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 520.dp)
                .clip(shape)
                .background(Color.White)
                .padding(horizontal = 18.dp, vertical = 16.dp)
        ) {
            BasicText(
                text = "文本批注",
                style = TextHeading
            )
            if (!editor.quote.isNullOrBlank()) {
                Spacer(Modifier.height(10.dp))
                NoteQuoteBlock(quote = editor.quote)
            }
            Spacer(Modifier.height(12.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 96.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color(0xFFF5F7FB))
                    .border(1.dp, Line, RoundedCornerShape(14.dp))
                    .padding(horizontal = 12.dp, vertical = 10.dp)
            ) {
                if (text.isEmpty()) {
                    BasicText(
                        text = "输入批注",
                        style = TextStyle(
                            fontFamily = AppFont,
                            fontSize = 14.sp,
                            color = Muted
                        )
                    )
                }
                BasicTextField(
                    value = text,
                    onValueChange = { text = it },
                    modifier = Modifier
                        .fillMaxWidth()
                        .focusRequester(focus),
                    textStyle = TextStyle(
                        fontFamily = AppFont,
                        fontSize = 14.sp,
                        lineHeight = 21.sp,
                        color = Ink
                    ),
                    cursorBrush = SolidColor(Blue),
                    maxLines = 5
                )
            }
            Spacer(Modifier.height(14.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (editor.existingId != null) {
                    NoteActionText(
                        label = "删除",
                        color = Red
                    ) { controller.deleteNote(editor.existingId) }
                }
                Spacer(Modifier.weight(1f))
                NoteActionText(
                    label = "取消",
                    color = Ink2
                ) { controller.dismissNoteEditor() }
                Spacer(Modifier.width(8.dp))
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (canSave) Blue else Color(0xFFD5DBE6))
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            enabled = canSave,
                            onClick = {
                                if (controller.saveNote(text)) haptics.confirm()
                            }
                        )
                        .padding(horizontal = 20.dp, vertical = 9.dp),
                    contentAlignment = Alignment.Center
                ) {
                    BasicText(
                        text = "保存",
                        style = TextStyle(
                            fontFamily = AppFont,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = Color.White
                        )
                    )
                }
            }
        }
    }
}

/** 点击批注区域后显示的文本批注卡片：白色圆角卡片，与全局风格一致 */
@Composable
fun TextNotePopup(controller: TextMarkController) {
    val active = controller.activeNote ?: return
    val quote = active.quote.trim()
    val shape = RoundedCornerShape(20.dp)
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0x260B1220))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = { controller.closeActiveNote() }
            ),
        contentAlignment = Alignment.BottomCenter
    ) {
        Column(
            modifier = Modifier
                .padding(horizontal = 16.dp)
                .padding(bottom = 84.dp)
                .widthIn(max = 520.dp)
                .fillMaxWidth()
                .shadow(12.dp, shape)
                .clip(shape)
                .background(Color.White)
                .border(1.dp, Line, shape)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {}
                )
                .padding(horizontal = 16.dp, vertical = 14.dp)
        ) {
            if (quote.isNotEmpty()) {
                NoteQuoteBlock(quote = quote)
                Spacer(Modifier.height(10.dp))
            }
            BasicText(
                text = active.record.payload,
                style = TextStyle(
                    fontFamily = AppFont,
                    fontSize = 15.sp,
                    lineHeight = 22.sp,
                    fontWeight = FontWeight.Medium,
                    color = Ink
                )
            )
            Spacer(Modifier.height(12.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(1.dp)
                    .background(LineSoft)
            )
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                NoteActionText(
                    label = "删除",
                    color = Red
                ) { controller.deleteNote(active.record.id) }
                Spacer(Modifier.weight(1f))
                NoteActionText(
                    label = "关闭",
                    color = Ink2
                ) { controller.closeActiveNote() }
                Spacer(Modifier.width(6.dp))
                NoteActionText(
                    label = "修改",
                    color = Color.White,
                    background = Blue
                ) { controller.editActiveNote() }
            }
        }
    }
}
