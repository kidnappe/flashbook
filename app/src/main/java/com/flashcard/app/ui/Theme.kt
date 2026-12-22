package com.flashcard.app.ui

import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.spring
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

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

enum class CarouselMode(
    val id: String,
    val no: String,
    val short: String,
    val title: String,
    val desc: String
) {
    STACK("stack", "01", "层叠", "层叠滑走", "顶卡旋转飞出，下一张顶上回弹"),
    COVERFLOW("coverflow", "02", "封面", "封面流", "中间最大，两侧立起带透视"),
    SNAP("snap", "03", "吸附", "横向吸附", "滑过中线自动咬住回正"),
    FAN("fan", "04", "扇形", "扇形展开", "手牌一样展开，抽中的滑到最前"),
    WHEEL("wheel", "06", "滚轮", "纵向滚轮", "上下拨着换，正对的卡最大"),
    CUBE("cube", "07", "立方", "立方体面", "卡片贴在立方体上，整块转过去"),
    PEEK("peek", "08", "窥视", "侧边窥视", "后面的卡从两侧探出来"),
    SCATTER("scatter", "09", "打散", "打散聚拢", "先炸开再收回成新一叠"),
    BOUNCE("bounce", "10", "过冲", "过冲滑入", "冲过中线再多滑一点，弹回");

    companion object {
        fun fromId(id: String?): CarouselMode =
            entries.firstOrNull { it.id == id } ?: COVERFLOW
    }
}

fun springFor(mode: CarouselMode): SpringSpec<Float> = when (mode) {
    CarouselMode.BOUNCE -> spring(dampingRatio = 0.42f, stiffness = 220f)
    CarouselMode.STACK -> spring(dampingRatio = 0.72f, stiffness = 320f)
    CarouselMode.FAN, CarouselMode.SCATTER -> spring(dampingRatio = 0.78f, stiffness = 280f)
    CarouselMode.SNAP -> spring(dampingRatio = 0.9f, stiffness = 480f)
    else -> spring(dampingRatio = 0.85f, stiffness = 360f)
}

fun mod(value: Int, n: Int): Int = ((value % n) + n) % n
