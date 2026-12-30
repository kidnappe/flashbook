package com.flashcard.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.dp
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

/**
 * 一套皮肤内部的配色方案：
 * - 原版（holo = false）：原有柔光投影、纸白卡片与蓝白界面。
 * - 酸性全息（holo = true）：粗墨描边、偏移硬投影、顶部色带、半调网点、几何星芒与条形码；
 *   同一套外壳样式下只切换配色（酸绿 / 冰蓝 / 鎏金）。
 * 只换壳、不换内容；正文区始终浅底深字，阅读页与答题页保持低饱和浅底。
 */
data class CardSkin(
    val id: String,
    val label: String,
    val desc: String,
    val holo: Boolean,
    val radiusDp: Float = 20f,
    val borderDp: Float = 2.5f,
    val borderColor: Color = Color(0xFF0B0E1A),
    val shadowColor: Color = Color(0xFF6B2BFF),
    val hardShadowDp: Float = 6f,
    val bodyTop: Color,
    val bodyBottom: Color,
    val backTop: Color,
    val backBottom: Color,
    val headerTop: Color,
    val headerBottom: Color,
    val accent: Color,
    val accentDeep: Color,
    val accentSoft: Color,
    val accentSoftBorder: Color,
    val accentRowBg: Color,
    val ink: Color,
    val bodyInk: Color,
    val muted: Color,
    val tagBg: Color,
    val tagInk: Color,
    val badgeBg: Color,
    val badgeInk: Color,
    val numberColor: Color,
    val dotColor: Color,
    val glowColor: Color,
    val previewBg: Color,
    val previewCard: Color,
    val previewAccent: Color,
    /** 外壳页面背景（书架、设置、收藏等） */
    val shellBg: Color,
    /** 阅读/答题页背景（低饱和大面积留白，避免干扰阅读） */
    val stageBg: Color,
    /** 外壳面板渐变的上下色（设置分组、按钮、弹层等） */
    val panelTop: Color,
    val panelBottom: Color
) {
    companion object {
        /** 原版皮肤（唯一配色） */
        val Classic = CardSkin(
            id = "classic",
            label = "原版",
            desc = "纸白卡片 · 柔和投影 · 蓝白界面",
            holo = false,
            radiusDp = 28f,
            borderDp = 1f,
            borderColor = Color(0xE6DDE3EE),
            shadowColor = Color(0x440F172A),
            hardShadowDp = 0f,
            bodyTop = Color.White,
            bodyBottom = Color(0xFFFCFDFF),
            backTop = Color.White,
            backBottom = Color(0xFFFBFCFF),
            headerTop = Color.White,
            headerBottom = Color(0xFFFCFDFF),
            accent = BaseBlue,
            accentDeep = BaseBlueDeep,
            accentSoft = BaseBlueSoft,
            accentSoftBorder = Color(0xFFD6E2FF),
            accentRowBg = Color(0xFFF8FAFD),
            ink = BaseInk,
            bodyInk = BaseContentInk,
            muted = BaseMuted,
            tagBg = Color(0xFFE4F6F2),
            tagInk = Color(0xFF0E7C70),
            badgeBg = BaseBlueSoft,
            badgeInk = BaseBlueDeep,
            numberColor = Color(0x090F1729),
            dotColor = Color.Transparent,
            glowColor = Color(0x162F6BFF),
            previewBg = Color(0xFFEEF2F8),
            previewCard = Color.White,
            previewAccent = BaseBlue,
            shellBg = BaseAppBg,
            stageBg = BaseAppBg,
            panelTop = Color.White,
            panelBottom = Color.White
        )

        /** 酸性全息 · 配色一：酸绿 */
        val Acid = CardSkin(
            id = "acid",
            label = "酸绿",
            desc = "荧光酸绿 · 电光紫硬投影 · 潮流拆卡",
            holo = true,
            radiusDp = 16f,
            borderDp = 2.5f,
            borderColor = Color(0xFF0B0E1A),
            shadowColor = Color(0xFF6B2BFF),
            hardShadowDp = 6f,
            bodyTop = Color(0xFFF8FFD2),
            bodyBottom = Color(0xFFEAFFA4),
            backTop = Color(0xFFFBFFE8),
            backBottom = Color(0xFFF0FFC0),
            headerTop = Color(0xFFDFFF3A),
            headerBottom = Color(0xFFF6FF3B),
            accent = Color(0xFF6B2BFF),
            accentDeep = Color(0xFF4A1FD6),
            accentSoft = Color(0xFFEFEAFF),
            accentSoftBorder = Color(0xFFD3C6FF),
            accentRowBg = Color(0xFFFBFAFF),
            ink = Color(0xFF0B0E1A),
            bodyInk = Color(0xFF141828),
            muted = Color(0xFF2F3850),
            tagBg = Color(0xFFDFFF3A),
            tagInk = Color(0xFF0B0E1A),
            badgeBg = Color(0xFF0B0E1A),
            badgeInk = Color(0xFFDFFF3A),
            numberColor = Color(0x336B2BFF),
            dotColor = Color(0x246B2BFF),
            glowColor = Color(0x3D6B2BFF),
            previewBg = Color(0xFFDFFF3A),
            previewCard = Color(0xFFEAFFA4),
            previewAccent = Color(0xFF6B2BFF),
            shellBg = Color(0xFFDFFF3A),
            stageBg = Color(0xFFFBF8F1),
            panelTop = Color.White,
            panelBottom = Color(0xFFFBFFEA)
        )

        /** 酸性全息 · 配色二：冰蓝 */
        val Cyan = CardSkin(
            id = "cyan",
            label = "冰蓝",
            desc = "薄荷冰蓝 · 电光紫硬投影 · 清爽冷调",
            holo = true,
            radiusDp = 16f,
            borderDp = 2.5f,
            borderColor = Color(0xFF0D1424),
            shadowColor = Color(0xFF5B2BFF),
            hardShadowDp = 6f,
            bodyTop = Color(0xFFD9F7FD),
            bodyBottom = Color(0xFFC2F0F9),
            backTop = Color(0xFFE8FBFF),
            backBottom = Color(0xFFD4F4FB),
            headerTop = Color(0xFF8FE3F2),
            headerBottom = Color(0xFFA3E9F4),
            accent = Color(0xFF5B2BFF),
            accentDeep = Color(0xFF4420C4),
            accentSoft = Color(0xFFEDE9FF),
            accentSoftBorder = Color(0xFFCFC4FF),
            accentRowBg = Color(0xFFF8FAFF),
            ink = Color(0xFF0D1424),
            bodyInk = Color(0xFF132033),
            muted = Color(0xFF2E4A66),
            tagBg = Color(0xFFA3E9F4),
            tagInk = Color(0xFF0D1424),
            badgeBg = Color(0xFF0D1424),
            badgeInk = Color(0xFFA3E9F4),
            numberColor = Color(0x335B2BFF),
            dotColor = Color(0x240D1424),
            glowColor = Color(0x385B2BFF),
            previewBg = Color(0xFFA3E9F4),
            previewCard = Color(0xFFC2F0F9),
            previewAccent = Color(0xFF5B2BFF),
            shellBg = Color(0xFFA3E9F4),
            stageBg = Color(0xFFF4FCFF),
            panelTop = Color.White,
            panelBottom = Color(0xFFEFFCFF)
        )

        /** 酸性全息 · 配色三：鎏金 */
        val Gold = CardSkin(
            id = "gold",
            label = "鎏金",
            desc = "鎏金箔面 · 暖棕硬投影 · 稀有卡质感",
            holo = true,
            radiusDp = 16f,
            borderDp = 2.5f,
            borderColor = Color(0xFF1B1305),
            shadowColor = Color(0xFF8A4B12),
            hardShadowDp = 6f,
            bodyTop = Color(0xFFFCE29A),
            bodyBottom = Color(0xFFF6D273),
            backTop = Color(0xFFFFF0C2),
            backBottom = Color(0xFFFBE3A0),
            headerTop = Color(0xFFB8862B),
            headerBottom = Color(0xFFF2C14E),
            accent = Color(0xFF8A4B12),
            accentDeep = Color(0xFF6B3A0C),
            accentSoft = Color(0xFFFFF1CC),
            accentSoftBorder = Color(0xFFE8C98A),
            accentRowBg = Color(0xFFFFFAEB),
            ink = Color(0xFF1B1305),
            bodyInk = Color(0xFF2E2312),
            muted = Color(0xFF5A4620),
            tagBg = Color(0xFFFFF3C4),
            tagInk = Color(0xFF1B1305),
            badgeBg = Color(0xFF1B1305),
            badgeInk = Color(0xFFF2C14E),
            numberColor = Color(0x338A4B12),
            dotColor = Color(0x268A4B12),
            glowColor = Color(0x40F2C14E),
            previewBg = Color(0xFFE9FF52),
            previewCard = Color(0xFFF6D273),
            previewAccent = Color(0xFF8A4B12),
            shellBg = Color(0xFFE9FF52),
            stageBg = Color(0xFFFFFBEA),
            panelTop = Color(0xFFFFFDF2),
            panelBottom = Color(0xFFFFF3CC)
        )

        val all: List<CardSkin> = listOf(Classic, Acid, Cyan, Gold)

        fun fromId(id: String?): CardSkin = when (id) {
            "classic", null -> Classic
            "acid", "lime" -> Acid
            "cyan" -> Cyan
            "gold", "warm" -> Gold
            else -> Classic
        }
    }
}

/** 一套完整皮肤的定义：原版是一套皮肤，酸性全息是一套皮肤（内部含 3 个配色）。 */
internal data class SkinDef(
    val id: String,
    val name: String,
    val subtitle: String,
    val desc: String,
    val holo: Boolean,
    val palettes: List<CardSkin>,
    val defaultPalette: CardSkin
)

internal object AppSkin {
    const val CLASSIC_ID = "classic"
    const val HOLO_ID = "acid-holo"

    val classic = SkinDef(
        id = CLASSIC_ID,
        name = "原版",
        subtitle = "CLASSIC",
        desc = "纸白卡片、柔和投影与蓝白界面，保持原有纸感与克制配色",
        holo = false,
        palettes = listOf(CardSkin.Classic),
        defaultPalette = CardSkin.Classic
    )

    val acidHolo = SkinDef(
        id = HOLO_ID,
        name = "酸性全息",
        subtitle = "ACID HOLO",
        desc = "高饱和撞色、粗墨描边、硬错位投影、放射色块、半调网点与几何星芒，潮流拆卡质感",
        holo = true,
        palettes = listOf(CardSkin.Acid, CardSkin.Cyan, CardSkin.Gold),
        defaultPalette = CardSkin.Acid
    )

    val skins: List<SkinDef> = listOf(classic, acidHolo)

    fun skin(id: String?): SkinDef = skins.firstOrNull { it.id == id } ?: classic

    fun holoPalette(id: String?): CardSkin =
        acidHolo.palettes.firstOrNull { it.id == id } ?: acidHolo.defaultPalette

    /** 旧版 ui.card_skin 迁移：原版的 classic / 酸性全息的各配色 */
    fun migrateLegacy(old: String?): Pair<String, String> = when (old) {
        "classic", null -> CLASSIC_ID to CardSkin.Classic.id
        "cyan" -> HOLO_ID to "cyan"
        "gold", "warm" -> HOLO_ID to "gold"
        else -> HOLO_ID to "acid"
    }
}

internal val LocalCardSkin = staticCompositionLocalOf { CardSkin.Classic }

/** 外壳页面满屏底：原版保持原灰白；酸性全息为高饱和底色 + 放射色块 + 半调网点 + 右上光晕 */
internal fun Modifier.skinBackdrop(skin: CardSkin): Modifier = drawBehind {
    if (!skin.holo) {
        drawRect(BaseAppBg)
        return@drawBehind
    }
    drawRect(
        Brush.verticalGradient(
            listOf(lerp(skin.shellBg, Color.White, 0.14f), skin.shellBg, skin.shellBg)
        )
    )
    // 从画面中部向上炸开的放射色块（潮流拆卡主视觉）
    val pivotY = minOf(size.height * 0.92f, 560.dp.toPx())
    val pivot = Offset(size.width * 0.5f, pivotY)
    val maxR = hypot(size.width.toDouble(), pivotY.toDouble()).toFloat() * 1.06f
    val rays = listOf(
        Triple(-166f, 10f, 0.96f),
        Triple(-138f, 17f, 1f),
        Triple(-106f, 7f, 0.9f),
        Triple(-84f, 13f, 1f),
        Triple(-52f, 15f, 0.96f),
        Triple(-22f, 9f, 0.9f)
    )
    rays.forEach { (startDeg, spanDeg, alpha) ->
        val p1 = polar(pivot, maxR, startDeg)
        val p2 = polar(pivot, maxR, startDeg + spanDeg)
        val path = Path().apply {
            moveTo(pivot.x, pivot.y)
            lineTo(p1.x, p1.y)
            lineTo(p2.x, p2.y)
            close()
        }
        drawPath(path, skin.shadowColor.copy(alpha = alpha))
    }
    // 半调网点（印刷感）
    val step = 18.dp.toPx()
    val dotRadius = 1.25.dp.toPx()
    var y = step
    while (y < size.height) {
        var x = step
        while (x < size.width) {
            drawCircle(skin.dotColor, radius = dotRadius, center = Offset(x, y))
            x += step
        }
        y += step
    }
    drawRect(
        brush = Brush.radialGradient(
            colors = listOf(skin.glowColor, Color.Transparent),
            center = Offset(size.width * 0.88f, 0f),
            radius = size.width * 0.85f
        )
    )
}

private fun polar(center: Offset, radius: Float, deg: Float): Offset {
    val rad = Math.toRadians(deg.toDouble())
    return Offset(
        center.x + (radius * cos(rad)).toFloat(),
        center.y + (radius * sin(rad)).toFloat()
    )
}

internal fun buildBurstPath(center: Offset, radius: Float, points: Int, innerRatio: Float = 0.48f): Path {
    val path = Path()
    val total = points * 2
    for (i in 0 until total) {
        val angle = (-Math.PI / 2.0) + i * (2.0 * Math.PI / total)
        val r = if (i % 2 == 0) radius else radius * innerRatio
        val x = center.x + (r * cos(angle)).toFloat()
        val y = center.y + (r * sin(angle)).toFloat()
        if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
    }
    path.close()
    return path
}

/** 外壳面板：原版为白底细边；酸性全息为纸面渐变 + 粗墨描边 + 偏移硬投影 + 顶部强调色条 */
internal fun Modifier.shellPanelSurface(
    skin: CardSkin,
    shape: RoundedCornerShape,
    shadowDp: Float = 4f,
    borderDp: Float = 2.5f
): Modifier {
    if (!skin.holo) {
        return this
            .clip(shape)
            .background(Brush.verticalGradient(listOf(skin.panelTop, skin.panelBottom)))
            .border(1.dp, BaseLine, shape)
    }
    return this
        .drawBehind {
            val off = shadowDp.dp.toPx()
            val radius = shape.topStart.toPx(size, this)
            drawRoundRect(
                color = skin.shadowColor,
                topLeft = Offset(off, off),
                size = size,
                cornerRadius = CornerRadius(radius, radius)
            )
        }
        .clip(shape)
        .background(Brush.verticalGradient(listOf(skin.panelTop, skin.panelBottom)))
        .border(borderDp.dp, skin.borderColor, shape)
        .drawWithCache {
            val strip = 4.dp.toPx()
            onDrawBehind {
                drawRect(
                    color = skin.accent,
                    topLeft = Offset.Zero,
                    size = Size(size.width, strip)
                )
            }
        }
}

/**
 * 卡片内部文字块 / 子面板：
 * - 原版保持原有淡色块 + 细边；
 * - 酸性全息改为半透明白纸（透出卡面配色）+ 墨线描边 + 微偏移硬投影，与卡面融合统一。
 */
internal fun Modifier.skinInnerBlock(
    skin: CardSkin,
    shape: RoundedCornerShape,
    classicBg: Color,
    classicBorder: Color,
    classicBorderDp: Float = 1f,
    expanded: Boolean = false,
    shadowDp: Float = 2f,
    borderDp: Float = 1.5f
): Modifier {
    if (!skin.holo) {
        return this
            .clip(shape)
            .background(classicBg)
            .border(classicBorderDp.dp, classicBorder, shape)
    }
    val bg = if (expanded) Color.White.copy(alpha = 0.90f) else Color.White.copy(alpha = 0.72f)
    return this
        .drawBehind {
            val off = shadowDp.dp.toPx()
            val radius = shape.topStart.toPx(this.size, this)
            drawRoundRect(
                color = skin.shadowColor.copy(alpha = 0.85f),
                topLeft = Offset(off, off),
                size = this.size,
                cornerRadius = CornerRadius(radius, radius)
            )
        }
        .clip(shape)
        .background(bg)
        .border(borderDp.dp, skin.borderColor, shape)
}

/**
 * 卡片外壳：圆角、投影、渐变底色、描边与装饰。
 * - 原版：柔和投影 + 细描边（收藏页暖色 paperTint 也在此分支生效）。
 * - 酸性全息：粗墨描边 + 偏移硬投影 + 顶部色带/条码 + 星芒爆炸贴 + 半调网点 + 光晕。
 */
internal fun Modifier.cardSkinSurface(
    skin: CardSkin,
    shape: RoundedCornerShape,
    paperTint: Color?,
    back: Boolean,
    softElevationDp: Float,
    classicGlow: Boolean = false
): Modifier {
    if (!skin.holo) {
        val top = paperTint ?: Color.White
        val bottom = if (paperTint != null) {
            lerp(paperTint, Color(0xFFD64545), 0.05f)
        } else if (back) {
            Color(0xFFFBFCFF)
        } else {
            Color(0xFFFCFDFF)
        }
        val borderColor = if (paperTint != null) Color(0xE6EFD3CD) else Color(0xE6DDE3EE)
        val glow = if (paperTint != null) Color(0x1AD64545) else Color(0x162F6BFF)
        val base = this
            .shadow(
                elevation = softElevationDp.dp,
                shape = shape,
                ambientColor = Color(0x440F172A),
                spotColor = Color(0x440F172A)
            )
            .clip(shape)
            .background(Brush.verticalGradient(listOf(top, bottom)))
            .border(1.dp, borderColor, shape)
        return if (classicGlow) {
            base.drawWithCache {
                val centerX = if (back) size.width * 0.12f else size.width * 0.88f
                val brush = Brush.radialGradient(
                    colors = listOf(glow, Color.Transparent),
                    center = Offset(centerX, -size.height * 0.06f),
                    radius = size.width * 0.9f
                )
                onDrawBehind { drawRect(brush = brush) }
            }
        } else {
            base
        }
    }
    val top = if (back) skin.backTop else skin.bodyTop
    val bottom = if (back) skin.backBottom else skin.bodyBottom
    return this
        .drawBehind {
            val off = skin.hardShadowDp.dp.toPx()
            val radius = CornerRadius(skin.radiusDp.dp.toPx(), skin.radiusDp.dp.toPx())
            drawRoundRect(
                color = skin.shadowColor,
                topLeft = Offset(off, off),
                size = size,
                cornerRadius = radius
            )
        }
        .clip(shape)
        .background(Brush.verticalGradient(listOf(top, bottom)))
        .border(skin.borderDp.dp, skin.borderColor, shape)
        .drawWithCache {
            val band = 11.dp.toPx()
            val divider = 2.5.dp.toPx()
            val glowBrush = Brush.radialGradient(
                colors = listOf(skin.glowColor, Color.Transparent),
                center = Offset(if (back) size.width * 0.14f else size.width * 0.86f, -size.height * 0.05f),
                radius = size.width * 0.95f
            )
            val step = 11.dp.toPx()
            val dotRadius = 1.35.dp.toPx()
            val dots = ArrayList<Offset>()
            var y = band + step
            while (y < size.height) {
                var x = step
                while (x < size.width) {
                    dots.add(Offset(x, y))
                    x += step
                }
                y += step
            }
            val burst1 = buildBurstPath(
                center = Offset(
                    size.width * (if (back) 0.20f else 0.82f),
                    size.height * 0.17f
                ),
                radius = size.width * 0.46f,
                points = 12,
                innerRatio = 0.50f
            )
            val burst2 = buildBurstPath(
                center = Offset(
                    size.width * (if (back) 0.84f else 0.16f),
                    size.height * 0.62f
                ),
                radius = size.width * 0.30f,
                points = 10,
                innerRatio = 0.46f
            )
            val inkAlpha = skin.ink.copy(alpha = 0.78f)
            val barcodeBars = ArrayList<Pair<Float, Float>>()
            run {
                var bx = size.width - 82.dp.toPx()
                var i = 0
                while (bx < size.width - 14.dp.toPx()) {
                    val w = (1.2f + (i * 7 % 5) * 0.45f).dp.toPx()
                    val gap = (1.4f + (i * 3 % 4) * 0.35f).dp.toPx()
                    barcodeBars.add(w to gap)
                    bx += w + gap
                    i++
                }
            }
            onDrawBehind {
                drawRect(brush = glowBrush)
                // 几何星芒爆炸贴
                drawPath(burst1, Color.White.copy(alpha = 0.58f))
                drawPath(burst2, skin.accent.copy(alpha = 0.16f))
                // 顶部色带 + 墨线 + 条码
                drawRect(
                    brush = Brush.horizontalGradient(listOf(skin.headerTop, skin.headerBottom)),
                    topLeft = Offset.Zero,
                    size = Size(size.width, band)
                )
                drawRect(
                    color = skin.borderColor,
                    topLeft = Offset(0f, band),
                    size = Size(size.width, divider)
                )
                val barH = band - 4.dp.toPx()
                var bx = size.width - 82.dp.toPx()
                barcodeBars.forEach { (w, gap) ->
                    drawRect(
                        color = inkAlpha,
                        topLeft = Offset(bx, 2.dp.toPx()),
                        size = Size(w, barH)
                    )
                    bx += w + gap
                }
                // 半调网点
                for (dot in dots) drawCircle(skin.dotColor, radius = dotRadius, center = dot)
            }
        }
}

/** 设置页里的皮肤/配色缩略预览 */
@Composable
internal fun CardSkinPreview(skin: CardSkin, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        if (!skin.holo) {
            val inset = 2.5.dp.toPx()
            val cardW = size.width - inset
            val cardH = size.height - inset
            val radius = 10.dp.toPx()
            val corner = CornerRadius(radius, radius)
            val cardRect = Rect(Offset.Zero, Size(cardW, cardH))
            drawRoundRect(
                color = Color(0x220F172A),
                topLeft = Offset(0f, 1.5.dp.toPx()),
                size = Size(cardW, cardH),
                cornerRadius = corner
            )
            drawRoundRect(
                color = skin.previewCard,
                topLeft = Offset.Zero,
                size = Size(cardW, cardH),
                cornerRadius = corner
            )
            drawRoundRect(
                color = Color(0xFFDDE3EE),
                topLeft = Offset.Zero,
                size = Size(cardW, cardH),
                cornerRadius = corner,
                style = Stroke(width = 1.dp.toPx())
            )
            val clip = Path().apply { addRoundRect(RoundRect(cardRect, corner)) }
            clipPath(clip) {
                drawRoundRect(
                    color = skin.accentSoft,
                    topLeft = Offset(7.dp.toPx(), 8.dp.toPx()),
                    size = Size(20.dp.toPx(), 7.dp.toPx()),
                    cornerRadius = CornerRadius(3.dp.toPx(), 3.dp.toPx())
                )
                drawRoundRect(
                    color = skin.ink,
                    topLeft = Offset(7.dp.toPx(), 20.dp.toPx()),
                    size = Size(cardW * 0.58f, 5.dp.toPx()),
                    cornerRadius = CornerRadius(2.5.dp.toPx(), 2.5.dp.toPx())
                )
                drawRoundRect(
                    color = skin.muted,
                    topLeft = Offset(7.dp.toPx(), 29.dp.toPx()),
                    size = Size(cardW * 0.74f, 2.5.dp.toPx()),
                    cornerRadius = CornerRadius(1.5.dp.toPx(), 1.5.dp.toPx())
                )
                drawRoundRect(
                    color = skin.muted.copy(alpha = 0.65f),
                    topLeft = Offset(7.dp.toPx(), 34.dp.toPx()),
                    size = Size(cardW * 0.5f, 2.5.dp.toPx()),
                    cornerRadius = CornerRadius(1.5.dp.toPx(), 1.5.dp.toPx())
                )
            }
            return@Canvas
        }
        // 酸性全息预览：外壳底 + 放射色块 + 硬投影卡片（色带/星芒/条码/网点）
        drawRoundRect(
            color = skin.shellBg,
            topLeft = Offset.Zero,
            size = size,
            cornerRadius = CornerRadius(6.dp.toPx(), 6.dp.toPx())
        )
        val ray = Path().apply {
            moveTo(size.width * 0.5f, size.height)
            lineTo(size.width * 0.06f, 0f)
            lineTo(size.width * 0.46f, 0f)
            close()
        }
        drawPath(ray, skin.shadowColor.copy(alpha = 0.95f))
        val ray2 = Path().apply {
            moveTo(size.width * 0.5f, size.height)
            lineTo(size.width * 0.72f, 0f)
            lineTo(size.width * 0.98f, 0f)
            close()
        }
        drawPath(ray2, skin.shadowColor.copy(alpha = 0.9f))

        val ox = 4.dp.toPx()
        val oy = 3.dp.toPx()
        val cardW = size.width - ox - 6.dp.toPx()
        val cardH = size.height - oy - 5.dp.toPx()
        val radius = 6.dp.toPx()
        val corner = CornerRadius(radius, radius)
        val cardRect = Rect(Offset(ox, oy), Size(cardW, cardH))
        val off = 2.5.dp.toPx()
        drawRoundRect(
            color = skin.shadowColor,
            topLeft = Offset(ox + off, oy + off),
            size = Size(cardW, cardH),
            cornerRadius = corner
        )
        drawRoundRect(
            brush = Brush.verticalGradient(
                colors = listOf(skin.bodyTop, skin.bodyBottom),
                startY = oy,
                endY = oy + cardH
            ),
            topLeft = Offset(ox, oy),
            size = Size(cardW, cardH),
            cornerRadius = corner
        )
        drawRoundRect(
            color = skin.borderColor,
            topLeft = Offset(ox, oy),
            size = Size(cardW, cardH),
            cornerRadius = corner,
            style = Stroke(width = 1.4.dp.toPx())
        )
        val clip = Path().apply {
            addRoundRect(RoundRect(cardRect, corner))
        }
        clipPath(clip) {
            // 星芒
            val burst = buildBurstPath(
                center = Offset(ox + cardW * 0.76f, oy + cardH * 0.28f),
                radius = cardW * 0.55f,
                points = 10
            )
            drawPath(burst, Color.White.copy(alpha = 0.62f))
            // 顶部色带 + 墨线
            val bandH = 5.dp.toPx()
            drawRect(
                brush = Brush.horizontalGradient(listOf(skin.headerTop, skin.headerBottom)),
                topLeft = Offset(ox, oy),
                size = Size(cardW, bandH)
            )
            drawRect(
                color = skin.borderColor,
                topLeft = Offset(ox, oy + bandH),
                size = Size(cardW, 1.2.dp.toPx())
            )
            // 网点
            val step = 6.dp.toPx()
            var y = oy + bandH + step
            while (y < oy + cardH) {
                var x = ox + step
                while (x < ox + cardW) {
                    drawCircle(skin.dotColor, radius = 0.7.dp.toPx(), center = Offset(x, y))
                    x += step
                }
                y += step
            }
            // 墨色徽标
            drawRoundRect(
                color = skin.badgeBg,
                topLeft = Offset(ox + 6.dp.toPx(), oy + bandH + 5.dp.toPx()),
                size = Size(18.dp.toPx(), 6.5.dp.toPx()),
                cornerRadius = CornerRadius(2.dp.toPx(), 2.dp.toPx())
            )
            // 标题与正文示意线
            drawRoundRect(
                color = skin.ink,
                topLeft = Offset(ox + 6.dp.toPx(), oy + 22.dp.toPx()),
                size = Size(cardW * 0.55f, 4.dp.toPx()),
                cornerRadius = CornerRadius(1.5.dp.toPx(), 1.5.dp.toPx())
            )
            drawRoundRect(
                color = skin.bodyInk.copy(alpha = 0.78f),
                topLeft = Offset(ox + 6.dp.toPx(), oy + 30.dp.toPx()),
                size = Size(cardW * 0.68f, 2.dp.toPx()),
                cornerRadius = CornerRadius(1.dp.toPx(), 1.dp.toPx())
            )
            // 右下条码
            var bx = ox + cardW - 26.dp.toPx()
            val barBottom = oy + cardH - 5.dp.toPx()
            var i = 0
            while (bx < ox + cardW - 6.dp.toPx()) {
                val w = (0.9f + (i % 3) * 0.45f).dp.toPx()
                drawRect(
                    color = skin.ink.copy(alpha = 0.72f),
                    topLeft = Offset(bx, barBottom - 7.dp.toPx()),
                    size = Size(w, 7.dp.toPx())
                )
                bx += w + 1.1.dp.toPx()
                i++
            }
        }
    }
}
