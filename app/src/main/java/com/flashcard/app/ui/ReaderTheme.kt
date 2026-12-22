package com.flashcard.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.Random
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

enum class PaperTheme(
    val id: String,
    val label: String,
    val bgStart: Color,
    val bgEnd: Color,
    val textColor: Color,
    val secondaryText: Color,
    val accent: Color,
    val fiberColor: Color,
    val isDark: Boolean
) {
    PARCHMENT(
        id = "parchment",
        label = "羊皮纸",
        bgStart = Color(0xFFF0E2C4),
        bgEnd = Color(0xFFE2CCA3),
        textColor = Color(0xFF2E2418),
        secondaryText = Color(0xFF6E5B43),
        accent = Color(0xFFB5753A),
        fiberColor = Color(0xFF7A5A32),
        isDark = false
    ),
    GREEN(
        id = "green",
        label = "护眼绿",
        bgStart = Color(0xFFD5E3CB),
        bgEnd = Color(0xFFC2D6B5),
        textColor = Color(0xFF243122),
        secondaryText = Color(0xFF596852),
        accent = Color(0xFF4B7B4B),
        fiberColor = Color(0xFF4D6B4A),
        isDark = false
    ),
    WHITE(
        id = "white",
        label = "纯白",
        bgStart = Color(0xFFFCFBF8),
        bgEnd = Color(0xFFF4F2EC),
        textColor = Color(0xFF272523),
        secondaryText = Color(0xFF77736B),
        accent = Color(0xFF2F6BFF),
        fiberColor = Color(0xFF8A7B68),
        isDark = false
    ),
    NIGHT(
        id = "night",
        label = "夜间",
        bgStart = Color(0xFF1C1D20),
        bgEnd = Color(0xFF121315),
        textColor = Color(0xFFCFCBC2),
        secondaryText = Color(0xFF8E8A81),
        accent = Color(0xFF8EA8FF),
        fiberColor = Color(0xFFFFFFFF),
        isDark = true
    );

    companion object {
        fun fromId(id: String?): PaperTheme = entries.firstOrNull { it.id == id } ?: PARCHMENT
    }
}

enum class PageTurnStyle(val id: String, val label: String) {
    SIMULATION("simulation", "仿真翻页"),
    COVER("cover", "覆盖翻页"),
    SCROLL("scroll", "滚动阅读");

    companion object {
        fun fromId(id: String?): PageTurnStyle = entries.firstOrNull { it.id == id }
            ?: if (id == "slide") COVER else SIMULATION
    }
}

enum class ReaderFont(
    val id: String,
    val label: String,
    val family: FontFamily
) {
    SANS("sans", "默认", FontFamily.SansSerif),
    SERIF("serif", "宋体", FontFamily.Serif),
    CURSIVE("cursive", "楷体", FontFamily.Cursive);

    companion object {
        fun fromId(id: String?): ReaderFont = entries.firstOrNull { it.id == id } ?: SERIF
    }
}

data class ReaderTypography(
    val fontSize: Float,
    val lineSpacing: Float,
    val family: FontFamily
)

enum class SegmentKind {
    PARAGRAPH, QUOTE, BULLET, ORDERED, HEADING1, HEADING2, HEADING3, HEADING4
}

fun SegmentKind.isHeading(): Boolean = this == SegmentKind.HEADING1 ||
    this == SegmentKind.HEADING2 || this == SegmentKind.HEADING3 || this == SegmentKind.HEADING4

fun segmentTopGap(kind: SegmentKind, continuation: Boolean): Dp {
    if (continuation) return 0.dp
    return when (kind) {
        SegmentKind.HEADING1 -> 20.dp
        SegmentKind.HEADING2 -> 17.dp
        SegmentKind.HEADING3 -> 14.dp
        SegmentKind.HEADING4 -> 12.dp
        SegmentKind.QUOTE -> 9.dp
        SegmentKind.BULLET, SegmentKind.ORDERED -> 6.dp
        SegmentKind.PARAGRAPH -> 9.dp
    }
}

fun segmentIndent(kind: SegmentKind): Dp = when (kind) {
    SegmentKind.BULLET, SegmentKind.ORDERED -> 22.dp
    SegmentKind.QUOTE -> 14.dp
    else -> 0.dp
}

fun segmentFontSizeSp(kind: SegmentKind, typography: ReaderTypography): Float {
    val base = typography.fontSize
    return when (kind) {
        SegmentKind.HEADING1 -> base + 6f
        SegmentKind.HEADING2 -> base + 4f
        SegmentKind.HEADING3 -> base + 2f
        SegmentKind.HEADING4 -> base + 1f
        else -> base
    }
}

fun readerSegmentStyle(
    kind: SegmentKind,
    typography: ReaderTypography,
    color: Color
): TextStyle {
    val size = segmentFontSizeSp(kind, typography)
    val leading = when {
        kind.isHeading() -> size * 1.38f
        kind == SegmentKind.QUOTE -> size * (typography.lineSpacing - 0.05f)
        else -> size * typography.lineSpacing
    }
    return TextStyle(
        fontSize = size.sp,
        lineHeight = leading.sp,
        fontFamily = typography.family,
        fontWeight = if (kind.isHeading()) FontWeight.Bold else FontWeight.Normal,
        letterSpacing = 0.2.sp,
        color = color,
        textAlign = if (kind.isHeading()) TextAlign.Start else TextAlign.Justify
    )
}

fun stripInlineMarkdown(text: String): String {
    var s = text.replace("**", "").replace("`", "")
    s = Regex("\\[([^\\]]+)]\\([^)]*\\)").replace(s, "$1")
    return s
}

fun inlineMarkdown(text: String): AnnotatedString = buildAnnotatedString {
    var i = 0
    while (i < text.length) {
        if (text.startsWith("**", i)) {
            val end = text.indexOf("**", i + 2)
            if (end > i + 2) {
                withStyle(SpanStyle(fontWeight = FontWeight.Bold)) {
                    append(text.substring(i + 2, end))
                }
                i = end + 2
                continue
            }
        }
        if (text[i] == '`') {
            val end = text.indexOf('`', i + 1)
            if (end > i + 1) {
                withStyle(
                    SpanStyle(
                        fontFamily = FontFamily.Monospace,
                        background = Color(0x226E5B43)
                    )
                ) {
                    append(text.substring(i + 1, end))
                }
                i = end + 1
                continue
            }
        }
        if (text[i] == '[') {
            val close = text.indexOf("](", i + 1)
            val end = if (close > 0) text.indexOf(')', close + 2) else -1
            if (close > 0 && end > close + 2) {
                withStyle(SpanStyle(fontWeight = FontWeight.Medium)) {
                    append(text.substring(i + 1, close))
                }
                i = end + 1
                continue
            }
        }
        append(text[i])
        i++
    }
}

@Composable
fun PaperBackground(
    theme: PaperTheme,
    modifier: Modifier = Modifier
) {
    Canvas(modifier) {
        drawRect(Brush.verticalGradient(listOf(theme.bgStart, theme.bgEnd)))
        drawRect(
            brush = Brush.radialGradient(
                colors = listOf(
                    Color.Transparent,
                    Color(0xFF000000).copy(alpha = if (theme.isDark) 0.30f else 0.12f)
                ),
                center = Offset(size.width * 0.5f, size.height * 0.45f),
                radius = size.width * 1.05f
            )
        )
        val rnd = Random(theme.id.hashCode().toLong())
        val fiberBase = if (theme.isDark) 0.032f else 0.055f

        repeat(8) {
            drawCircle(
                color = theme.fiberColor.copy(alpha = if (theme.isDark) 0.018f else 0.022f),
                radius = size.width * (0.07f + rnd.nextFloat() * 0.14f),
                center = Offset(rnd.nextFloat() * size.width, rnd.nextFloat() * size.height)
            )
        }
        repeat(170) {
            val x = rnd.nextFloat() * size.width
            val y = rnd.nextFloat() * size.height
            val length = size.width * (0.008f + rnd.nextFloat() * 0.028f)
            val angle = rnd.nextFloat() * PI.toFloat()
            drawLine(
                color = theme.fiberColor.copy(alpha = fiberBase * (0.5f + rnd.nextFloat() * 0.8f)),
                start = Offset(x, y),
                end = Offset(x + cos(angle) * length, y + sin(angle) * length),
                strokeWidth = (0.6f + rnd.nextFloat() * 0.9f) * density
            )
        }
        repeat(110) {
            drawCircle(
                color = theme.fiberColor.copy(alpha = fiberBase * 0.9f * (0.4f + rnd.nextFloat() * 0.8f)),
                radius = (0.5f + rnd.nextFloat() * 1.3f) * density,
                center = Offset(rnd.nextFloat() * size.width, rnd.nextFloat() * size.height)
            )
        }
    }
}
