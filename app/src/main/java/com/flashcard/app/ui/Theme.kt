package com.flashcard.app.ui

import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.spring
import androidx.compose.ui.graphics.Color

val Blue = Color(0xFF2F6BFF)
val BlueDeep = Color(0xFF2158E6)
val BlueSoft = Color(0xFFEAF1FF)
val Ink = Color(0xFF0E1729)
val Ink2 = Color(0xFF475467)
val Muted = Color(0xFF8A95A8)
val Line = Color(0xFFE6EAF1)
val LineSoft = Color(0xFFEEF1F6)
val AppBg = Color(0xFFF6F7FA)
val Green = Color(0xFF2F9B75)
val Teal = Color(0xFF12A594)
val Amber = Color(0xFFF1BF35)
val Red = Color(0xFFEF4D5F)
val ContentInk = Color(0xFF3C4A60)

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
