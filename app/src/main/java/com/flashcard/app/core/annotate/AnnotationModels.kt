package com.flashcard.app.core.annotate

/** 标注作用范围：卡片或书籍 */
object AnnotationScope {
    const val CARD = "card"
    const val BOOK = "book"
}

/** 标注类型：墨迹与三种文本标注 */
object AnnotationKind {
    const val INK = "ink"
    const val HIGHLIGHT = "highlight"
    const val UNDERLINE = "underline"
    const val CIRCLE = "circle"
    const val NOTE = "note"

    val TEXT_KINDS = setOf(HIGHLIGHT, UNDERLINE, CIRCLE, NOTE)
}

/** 书籍墨迹页锚点前缀：a:标题锚点 / b:页首块索引 */
object InkPageAnchor {
    const val ANCHOR_PREFIX = "a:"
    const val BLOCK_PREFIX = "b:"

    fun fromPage(firstAnchor: String?, firstBlockIndex: Int): String =
        if (!firstAnchor.isNullOrEmpty()) ANCHOR_PREFIX + firstAnchor else BLOCK_PREFIX + firstBlockIndex

    fun anchorOf(key: String): String? =
        if (key.startsWith(ANCHOR_PREFIX)) key.removePrefix(ANCHOR_PREFIX) else null

    fun blockIndexOf(key: String): Int? =
        if (key.startsWith(BLOCK_PREFIX)) key.removePrefix(BLOCK_PREFIX).toIntOrNull() else null
}

/** 墨迹采样的通用结构（自绘渲染与命中检测使用，不依赖原生 Ink 对象） */
data class InkSample(
    val x: Float,
    val y: Float,
    val pressure: Float,
    val timeMs: Long
)

/** 一条解码后的墨迹笔画 */
data class InkStrokeData(val samples: List<InkSample>)

/**
 * 一条标注记录（墨迹笔画或文本标注）。
 *
 * - 书籍墨迹：anchor 为页面锚点（见 [InkPageAnchor]），blockIndex 为页首块索引，
 *   startOffset 记录绘制时的页码作为锚点失效时的回退。
 * - 卡片墨迹：anchor 为空，坐标归一化到绘制时的卡片图层尺寸 layerW/layerH。
 * - 文本标注：书籍存块内偏移 [startOffset, endOffset)；卡片存展示文本内偏移，
 *   anchor 为字段/子项标识。
 */
data class AnnotationRecord(
    val id: String,
    val scope: String,
    val targetId: String,
    val anchor: String = "",
    val blockIndex: Int = -1,
    val blockOffset: Int = 0,
    val startOffset: Int = 0,
    val endOffset: Int = 0,
    val kind: String = AnnotationKind.INK,
    val payload: String = "",
    val colorArgb: Int = 0xFF1F2937.toInt(),
    val brushKind: String = "pen",
    val brushSize: Float = 0f,
    val brushEpsilon: Float = 0.01f,
    val layerW: Float = 0f,
    val layerH: Float = 0f,
    val createdAt: Long = 0L,
    val updatedAt: Long = 0L,
    val deleted: Boolean = false
) {
    val isInk: Boolean get() = kind == AnnotationKind.INK
    val isTextMark: Boolean get() = kind in AnnotationKind.TEXT_KINDS
}
