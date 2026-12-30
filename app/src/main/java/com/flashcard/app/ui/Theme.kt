package com.flashcard.app.ui

import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.spring
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.flashcard.app.R

// 原版（Classic）固定基准色，皮肤定义里也引用这些常量
internal val BaseBlue = Color(0xFF2F6BFF)
internal val BaseBlueDeep = Color(0xFF2158E6)
internal val BaseBlueSoft = Color(0xFFEAF1FF)
internal val BaseInk = Color(0xFF111827)
internal val BaseInk2 = Color(0xFF4B5563)
internal val BaseMuted = Color(0xFF7B8697)
internal val BaseLine = Color(0xFFE5E9F0)
internal val BaseLineSoft = Color(0xFFEEF1F6)
internal val BaseAppBg = Color(0xFFF6F7FA)
internal val BaseContentInk = Color(0xFF374151)

// 当前皮肤（CompositionLocal 之外供旧代码颜色常量读取；切换时全局重组换色）
private val ActiveSkinState = mutableStateOf<CardSkin?>(null)

internal var activeAppSkin: CardSkin
    get() = ActiveSkinState.value ?: CardSkin.Classic
    set(value) {
        ActiveSkinState.value = value
    }

val Blue: Color get() = activeAppSkin.accent
val BlueDeep: Color get() = activeAppSkin.accentDeep
val BlueSoft: Color get() = activeAppSkin.accentSoft
val Ink: Color get() = activeAppSkin.ink
val Ink2: Color get() = if (activeAppSkin.holo) activeAppSkin.bodyInk else BaseInk2
val Muted: Color get() = activeAppSkin.muted
val Line: Color get() = if (activeAppSkin.holo) activeAppSkin.borderColor.copy(alpha = 0.55f) else BaseLine
val LineSoft: Color get() = if (activeAppSkin.holo) activeAppSkin.borderColor.copy(alpha = 0.16f) else BaseLineSoft
val AppBg: Color get() = activeAppSkin.shellBg
val StageBg: Color get() = activeAppSkin.stageBg
val ShellPanel: Color get() = activeAppSkin.panelTop
val Green = Color(0xFF2F9B75)
val Teal = Color(0xFF12A594)
val Amber = Color(0xFFF1BF35)
val Red = Color(0xFFEF4D5F)
val ContentInk: Color get() = if (activeAppSkin.holo) activeAppSkin.bodyInk else BaseContentInk

/** 全局界面字体：系统无衬线字体，中文回退到系统黑体 */
val AppFont: FontFamily = FontFamily.SansSerif

/** 隶书字体：仅包含“收藏”两字，用于收藏页金色大字虚影 */
val LibianFont: FontFamily = FontFamily(Font(R.font.libian))

private val BaseText = TextStyle(fontFamily = AppFont)

/** 关键数字（统计百分比等） */
val TextDisplay: TextStyle get() = BaseText.copy(
    fontSize = 40.sp,
    lineHeight = 40.sp,
    fontWeight = if (activeAppSkin.holo) FontWeight.Black else FontWeight.Bold,
    letterSpacing = if (activeAppSkin.holo) (-1.2).sp else (-0.8).sp,
    color = Ink,
    fontFeatureSettings = "tnum"
)

/** 页面标题：顶栏书名、设置页标题、状态页标题 */
val TextPageTitle: TextStyle get() = BaseText.copy(
    fontSize = 21.sp,
    lineHeight = 27.sp,
    fontWeight = if (activeAppSkin.holo) FontWeight.Black else FontWeight.Bold,
    letterSpacing = if (activeAppSkin.holo) 0.4.sp else 0.1.sp,
    color = Ink
)

/** 分组/小节标题 */
val TextHeading: TextStyle get() = BaseText.copy(
    fontSize = 17.sp,
    lineHeight = 23.sp,
    fontWeight = if (activeAppSkin.holo) FontWeight.ExtraBold else FontWeight.SemiBold,
    letterSpacing = if (activeAppSkin.holo) 0.3.sp else 0.1.sp,
    color = Ink
)

/** 列表主文案、卡片小标题 */
val TextTitle: TextStyle get() = BaseText.copy(
    fontSize = 15.sp,
    lineHeight = 21.sp,
    fontWeight = if (activeAppSkin.holo) FontWeight.ExtraBold else FontWeight.SemiBold,
    color = Ink
)

/** 正文 */
val TextBody: TextStyle get() = BaseText.copy(
    fontSize = 14.5.sp,
    lineHeight = 22.sp,
    fontWeight = if (activeAppSkin.holo) FontWeight.Medium else FontWeight.Normal,
    color = Ink2
)

/** 次级正文、列表数值 */
val TextBodySmall: TextStyle get() = BaseText.copy(
    fontSize = 13.sp,
    lineHeight = 19.sp,
    fontWeight = if (activeAppSkin.holo) FontWeight.Medium else FontWeight.Normal,
    color = Ink2
)

/** 辅助说明 */
val TextCaption: TextStyle get() = BaseText.copy(
    fontSize = 12.sp,
    lineHeight = 17.sp,
    fontWeight = if (activeAppSkin.holo) FontWeight.SemiBold else FontWeight.Normal,
    color = Muted
)

/** 分组标签、角标文字 */
val TextOverline: TextStyle get() = BaseText.copy(
    fontSize = 11.5.sp,
    lineHeight = 15.sp,
    fontWeight = if (activeAppSkin.holo) FontWeight.Bold else FontWeight.SemiBold,
    letterSpacing = if (activeAppSkin.holo) 0.9.sp else 0.4.sp,
    color = Muted
)

/** 按钮文字 */
val TextButton: TextStyle get() = BaseText.copy(
    fontSize = 15.sp,
    lineHeight = 20.sp,
    fontWeight = if (activeAppSkin.holo) FontWeight.ExtraBold else FontWeight.SemiBold,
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
    val title: String
) {
    STACK("stack", "01", "层叠", "层叠封面"),
    FAN("fan", "02", "扇形", "扇形展开"),
    WHEEL("wheel", "03", "滚轮", "纵向滚轮"),
    CUBE("cube", "04", "立方", "立方体面"),
    PEEK("peek", "05", "窥视", "侧边过冲"),
    SCATTER("scatter", "06", "打散", "打散聚拢"),
    PHOTO("photo", "07", "照片", "照片堆叠");

    companion object {
        fun fromId(id: String?): CarouselMode = when (id) {
            "coverflow" -> STACK
            "bounce" -> PEEK
            else -> entries.firstOrNull { it.id == id } ?: STACK
        }
    }
}

fun springFor(mode: CarouselMode): SpringSpec<Float> = when (mode) {
    CarouselMode.PEEK -> spring(dampingRatio = 0.60f, stiffness = 250f)
    CarouselMode.STACK -> spring(dampingRatio = 0.85f, stiffness = 300f)
    CarouselMode.FAN, CarouselMode.SCATTER -> spring(dampingRatio = 0.84f, stiffness = 260f)
    CarouselMode.CUBE -> spring(dampingRatio = 0.88f, stiffness = 280f)
    CarouselMode.WHEEL -> spring(dampingRatio = 0.88f, stiffness = 260f)
    // 照片堆叠：到位后带一次明显的弹性回摆，模拟旧卡滑走后新卡落定
    CarouselMode.PHOTO -> spring(dampingRatio = 0.66f, stiffness = 320f)
}

fun mod(value: Int, n: Int): Int = ((value % n) + n) % n
