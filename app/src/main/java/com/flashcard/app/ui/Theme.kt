package com.flashcard.app.ui

import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.spring
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.flashcard.app.R

val Blue = Color(0xFF2F6BFF)
val BlueDeep = Color(0xFF2158E6)
val BlueSoft = Color(0xFFEAF1FF)
val Ink = Color(0xFF111827)
val Ink2 = Color(0xFF4B5563)
val Muted = Color(0xFF7B8697)
val Line = Color(0xFFE5E9F0)
val LineSoft = Color(0xFFEEF1F6)
val AppBg = Color(0xFFF6F7FA)
val Green = Color(0xFF2F9B75)
val Teal = Color(0xFF12A594)
val Amber = Color(0xFFF1BF35)
val Red = Color(0xFFEF4D5F)
val ContentInk = Color(0xFF374151)

/** 全局界面字体：系统无衬线字体，中文回退到系统黑体 */
val AppFont: FontFamily = FontFamily.SansSerif

/** 隶书字体：仅包含“收藏”两字，用于收藏页金色大字虚影 */
val LibianFont: FontFamily = FontFamily(Font(R.font.libian))

private val BaseText = TextStyle(fontFamily = AppFont)

/** 关键数字（统计百分比等） */
val TextDisplay = BaseText.copy(
    fontSize = 40.sp,
    lineHeight = 40.sp,
    fontWeight = FontWeight.Bold,
    letterSpacing = (-0.8).sp,
    color = Ink,
    fontFeatureSettings = "tnum"
)

/** 页面标题：顶栏书名、设置页标题、状态页标题 */
val TextPageTitle = BaseText.copy(
    fontSize = 21.sp,
    lineHeight = 27.sp,
    fontWeight = FontWeight.Bold,
    letterSpacing = 0.1.sp,
    color = Ink
)

/** 分组/小节标题 */
val TextHeading = BaseText.copy(
    fontSize = 17.sp,
    lineHeight = 23.sp,
    fontWeight = FontWeight.SemiBold,
    letterSpacing = 0.1.sp,
    color = Ink
)

/** 列表主文案、卡片小标题 */
val TextTitle = BaseText.copy(
    fontSize = 15.sp,
    lineHeight = 21.sp,
    fontWeight = FontWeight.SemiBold,
    color = Ink
)

/** 正文 */
val TextBody = BaseText.copy(
    fontSize = 14.5.sp,
    lineHeight = 22.sp,
    fontWeight = FontWeight.Normal,
    color = Ink2
)

/** 次级正文、列表数值 */
val TextBodySmall = BaseText.copy(
    fontSize = 13.sp,
    lineHeight = 19.sp,
    fontWeight = FontWeight.Normal,
    color = Ink2
)

/** 辅助说明 */
val TextCaption = BaseText.copy(
    fontSize = 12.sp,
    lineHeight = 17.sp,
    fontWeight = FontWeight.Normal,
    color = Muted
)

/** 分组标签、角标文字 */
val TextOverline = BaseText.copy(
    fontSize = 11.5.sp,
    lineHeight = 15.sp,
    fontWeight = FontWeight.SemiBold,
    letterSpacing = 0.4.sp,
    color = Muted
)

/** 按钮文字 */
val TextButton = BaseText.copy(
    fontSize = 15.sp,
    lineHeight = 20.sp,
    fontWeight = FontWeight.SemiBold,
    color = Ink
)

enum class CardSizeLevel(
    val id: String,
    val label: String,
    val widthFraction: Float,
    val maxWidthDp: Float,
    val heightInsetDp: Float,
    val maxHeightDp: Float,
    val bottomPaddingDp: Float
) {
    SMALL("small", "小", 0.82f, 320f, 10f, 512f, 74f),
    MEDIUM("medium", "中", 0.85f, 332f, 18f, 552f, 69f),
    LARGE("large", "大", 0.88f, 344f, 26f, 592f, 64f),
    XLARGE("xlarge", "特大", 0.88f, 344f, 26f, 620f, 72f);

    companion object {
        fun fromId(id: String?): CardSizeLevel = entries.firstOrNull { it.id == id } ?: LARGE
    }
}

enum class CarouselMode(
    val id: String,
    val no: String,
    val short: String,
    val title: String,
    val desc: String
) {
    STACK("stack", "01", "层叠", "层叠滑走", "顶卡旋转飞出，下一张顶上回弹"),
    COVERFLOW("coverflow", "02", "封面", "封面流", "中间最大，两侧立起带透视"),
    FAN("fan", "03", "扇形", "扇形展开", "手牌一样展开，抽中的滑到最前"),
    WHEEL("wheel", "04", "滚轮", "纵向滚轮", "上下拨着换，正对的卡最大"),
    CUBE("cube", "05", "立方", "立方体面", "卡片贴在立方体上，整块转过去"),
    PEEK("peek", "06", "窥视", "侧边窥视", "后面的卡从两侧探出来"),
    SCATTER("scatter", "07", "打散", "打散聚拢", "先炸开再收回成新一叠"),
    BOUNCE("bounce", "08", "过冲", "过冲滑入", "冲过中线再多滑一点，弹回");

    companion object {
        fun fromId(id: String?): CarouselMode =
            entries.firstOrNull { it.id == id } ?: COVERFLOW
    }
}

fun springFor(mode: CarouselMode): SpringSpec<Float> = when (mode) {
    CarouselMode.BOUNCE -> spring(dampingRatio = 0.55f, stiffness = 240f)
    CarouselMode.STACK -> spring(dampingRatio = 0.82f, stiffness = 300f)
    CarouselMode.FAN, CarouselMode.SCATTER -> spring(dampingRatio = 0.84f, stiffness = 260f)
    CarouselMode.CUBE -> spring(dampingRatio = 0.88f, stiffness = 280f)
    CarouselMode.WHEEL -> spring(dampingRatio = 0.88f, stiffness = 260f)
    else -> spring(dampingRatio = 0.86f, stiffness = 300f)
}

fun mod(value: Int, n: Int): Int = ((value % n) + n) % n
