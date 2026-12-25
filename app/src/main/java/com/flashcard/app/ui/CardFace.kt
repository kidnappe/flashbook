package com.flashcard.app.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.flashcard.app.R
import com.flashcard.app.model.Card
import com.flashcard.app.model.ClozeBlock
import com.flashcard.app.model.KnowledgeGraph
import com.flashcard.app.model.KnowledgeNode
import com.flashcard.app.model.TextSpan
import com.flashcard.app.model.cachedClozeBlocks
import com.flashcard.app.model.parseClozeBlocks

internal data class KindBadgeColors(
    val background: Color,
    val foreground: Color
)

internal data class CardAccent(
    val warm: Boolean,
    val primary: Color,
    val deep: Color,
    val soft: Color,
    val softBorder: Color,
    val rowBg: Color
)

private val DefaultCardAccent = CardAccent(
    warm = false,
    primary = Blue,
    deep = BlueDeep,
    soft = BlueSoft,
    softBorder = Color(0xFFD6E2FF),
    rowBg = Color(0xFFF8FAFD)
)

internal val LocalCardAccent = staticCompositionLocalOf { DefaultCardAccent }

internal fun accentForPaperTint(tint: Color?): CardAccent = if (tint == null) {
    DefaultCardAccent
} else {
    CardAccent(
        warm = true,
        primary = Color(0xFFC94A43),
        deep = Color(0xFF9E3631),
        soft = Color(0xFFFBE7E2),
        softBorder = Color(0xFFF0CFC8),
        rowBg = Color(0xFFFFF8F6)
    )
}

internal fun kindBadgeColors(kind: String): KindBadgeColors = when (kind) {
    "概念" -> KindBadgeColors(Color(0xFFEAF1FF), Color(0xFF2158E6))
    "方法" -> KindBadgeColors(Color(0xFFE6F6EC), Color(0xFF177A46))
    "原则" -> KindBadgeColors(Color(0xFFFFEDE2), Color(0xFFB3480B))
    "过程" -> KindBadgeColors(Color(0xFFF0EBFF), Color(0xFF6537C7))
    "要点" -> KindBadgeColors(Color(0xFFFFF3D6), Color(0xFF9A6400))
    "关系" -> KindBadgeColors(Color(0xFFE4F6F2), Color(0xFF0E7C70))
    else -> KindBadgeColors(BlueSoft, BlueDeep)
}

@Composable
fun CardItem(
    card: Card,
    index: Int,
    flipped: Boolean,
    mastered: Boolean,
    compact: Boolean,
    knowledge: KnowledgeGraph,
    onOpenNode: (KnowledgeNode) -> Unit,
    onOpenSource: (String, String?, String?, List<TextSpan>) -> Unit,
    onOpenMindMap: (() -> Unit)? = null,
    examOnly: Boolean = false,
    seenCount: Int = 0,
    clozeDefaultVisible: Boolean = false,
    layersDefaultCollapsed: Boolean = true,
    highlightField: String? = null,
    highlightToken: Long = 0L,
    paperTint: Color? = null,
    modifier: Modifier = Modifier
) {
    val clozeBlocks = remember(card.clozeJson) { cachedClozeBlocks(card.clozeJson) }
    if (card.id == "METH-01-04-05") {
        LayersStructureCard(
            card = card,
            index = index,
            mastered = mastered,
            compact = compact,
            knowledge = knowledge,
            onOpenNode = onOpenNode,
            onOpenMindMap = onOpenMindMap,
            seenCount = seenCount,
            clozeBlocks = clozeBlocks,
            clozeDefaultVisible = clozeDefaultVisible,
            layersDefaultCollapsed = layersDefaultCollapsed,
            paperTint = paperTint,
            modifier = modifier
        )
        return
    }
    val primaryConcept = knowledge.primaryConceptForCard(card.id)?.let { knowledge.concept(it) }
    if (primaryConcept != null) {
        val children = knowledge.childItems(primaryConcept.id)
            .filter { !examOnly || it.second.examScope }
        val hasStructure = children.size >= 2 ||
            (children.size == 1 && knowledge.childItems(children[0].second.id).any { !examOnly || it.second.examScope })
        if (hasStructure) {
            MultiLevelConceptCard(
                card = card,
                concept = primaryConcept,
                index = index,
                mastered = mastered,
                compact = compact,
                knowledge = knowledge,
                onOpenNode = onOpenNode,
                onOpenSource = onOpenSource,
                onOpenMindMap = onOpenMindMap,
                examOnly = examOnly,
                seenCount = seenCount,
                clozeBlocks = clozeBlocks,
                clozeDefaultVisible = clozeDefaultVisible,
                layersDefaultCollapsed = layersDefaultCollapsed,
                paperTint = paperTint,
                modifier = modifier
            )
            return
        }
    }
    val rotation by animateFloatAsState(
        targetValue = if (flipped) 180f else 0f,
        animationSpec = tween(
            durationMillis = 620,
            easing = CubicBezierEasing(0.3f, 0.08f, 0.2f, 1f)
        ),
        label = "cardFlip"
    )
    val density = LocalDensity.current.density

    Box(
        modifier = modifier.fillMaxSize().graphicsLayer {
            rotationY = rotation
            cameraDistance = 12f * density
            transformOrigin = TransformOrigin(0.5f, 0.5f)
        }
    ) {
        if (rotation <= 90f) {
            CardFace(
                card,
                index,
                mastered,
                back = false,
                compact = compact,
                clozeBlocks = clozeBlocks,
                clozeDefaultVisible = clozeDefaultVisible,
                onOpenMindMap = onOpenMindMap,
                seenCount = seenCount,
                searchHighlightField = highlightField,
                searchHighlightToken = highlightToken,
                paperTint = paperTint
            )
        } else {
            Box(
                modifier = Modifier.fillMaxSize().graphicsLayer {
                    rotationY = 180f
                    transformOrigin = TransformOrigin(0.5f, 0.5f)
                }
            ) {
                CardFace(
                    card,
                    index,
                    mastered,
                    back = true,
                    compact = compact,
                    clozeBlocks = clozeBlocks,
                    clozeDefaultVisible = clozeDefaultVisible,
                    onOpenMindMap = onOpenMindMap,
                    seenCount = seenCount,
                    searchHighlightField = highlightField,
                    searchHighlightToken = highlightToken,
                    paperTint = paperTint
                )
            }
        }
    }
}

@Composable
private fun CardFace(
    card: Card,
    index: Int,
    mastered: Boolean,
    back: Boolean,
    compact: Boolean,
    clozeBlocks: List<ClozeBlock> = emptyList(),
    clozeDefaultVisible: Boolean = false,
    onOpenMindMap: (() -> Unit)? = null,
    seenCount: Int = 0,
    searchHighlightField: String? = null,
    searchHighlightToken: Long = 0L,
    paperTint: Color? = null
) {
    val fieldFlash = rememberFieldFlash(
        active = searchHighlightField != null && searchHighlightToken != 0L,
        token = searchHighlightToken
    )
    val chapterFlash = if (searchHighlightField == "章节") fieldFlash else 0f
    val titleFlash = if (searchHighlightField == "标题") fieldFlash else 0f
    val bodyFlash = if (
        searchHighlightField == "正面" ||
        searchHighlightField == "背面" ||
        searchHighlightField == "解析"
    ) fieldFlash else 0f
    val shape = RoundedCornerShape(28.dp)
    val number = (index + 1).toString().padStart(2, '0')
    val padH = if (compact) 19.dp else 24.dp
    val padTop = if (compact) 19.dp else 24.dp
    val padBottom = if (compact) 14.dp else 18.dp
    val statusColor = if (mastered) Green else Muted
    val accent = LocalCardAccent.current
    val badge = if (accent.warm) KindBadgeColors(accent.soft, accent.deep) else kindBadgeColors(card.kind)
    val paperTop = paperTint ?: Color.White
    val paperBottom = if (paperTint != null) {
        lerp(paperTint, Color(0xFFD64545), 0.05f)
    } else if (back) {
        Color(0xFFFBFCFF)
    } else {
        Color(0xFFFCFDFF)
    }
    val paperBorder = if (paperTint != null) Color(0xE6EFD3CD) else Color(0xE6DDE3EE)
    val paperGlow = if (paperTint != null) Color(0x1AD64545) else Color(0x162F6BFF)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .shadow(
                elevation = 12.dp,
                shape = shape,
                ambientColor = Color(0x440F172A),
                spotColor = Color(0x440F172A)
            )
            .clip(shape)
            .background(
                Brush.verticalGradient(
                    listOf(paperTop, paperBottom)
                )
            )
            .border(1.dp, paperBorder, shape)
            .drawWithCache {
                val centerX = if (back) size.width * 0.12f else size.width * 0.88f
                val brush = Brush.radialGradient(
                    colors = listOf(paperGlow, Color.Transparent),
                    center = Offset(centerX, -size.height * 0.06f),
                    radius = size.width * 0.9f
                )
                onDrawBehind {
                    drawRect(brush = brush)
                }
            }
    ) {
        BasicText(
            text = number,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 13.dp, bottom = 26.dp),
            style = TextStyle(
                fontSize = if (compact) 76.sp else 96.sp,
                fontWeight = FontWeight.ExtraBold,
                color = Color(0x090F1729),
                letterSpacing = (-3).sp
            )
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(start = padH, end = padH, top = padTop, bottom = padBottom)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(7.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .height(22.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(badge.background)
                            .padding(horizontal = 8.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        BasicText(
                            text = if (back) "解析" else card.kind,
                            style = TextStyle(
                                fontFamily = AppFont,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = badge.foreground
                            )
                        )
                    }
                    if (onOpenMindMap != null) {
                        MindMapChip(onClick = onOpenMindMap)
                    }
                    BasicText(
                        text = card.chapter,
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(6.dp))
                            .background(Blue.copy(alpha = 0.22f * chapterFlash)),
                        style = TextStyle(
                            fontFamily = AppFont,
                            fontSize = 12.sp,
                            color = Muted
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    SeenCountBadge(
                        count = seenCount,
                        fontSize = if (compact) 10.5.sp else 11.5.sp
                    )
                    Box(
                        modifier = Modifier
                            .size(5.dp)
                            .clip(CircleShape)
                            .background(if (mastered) Green else Color(0xFFB9C2D2))
                    )
                    BasicText(
                        text = if (mastered) "已掌握" else "待复习",
                        style = TextStyle(
                            fontFamily = AppFont,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Medium,
                            color = statusColor
                        ),
                        maxLines = 1
                    )
                }
            }

            Spacer(Modifier.height(if (compact) 12.dp else 16.dp))
            BasicText(
                text = card.title,
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(Blue.copy(alpha = 0.20f * titleFlash)),
                style = TextStyle(
                    fontFamily = AppFont,
                    fontSize = if (compact) 20.5.sp else 24.5.sp,
                    lineHeight = if (compact) 28.sp else 34.sp,
                    fontWeight = FontWeight.Bold,
                    color = Ink,
                    letterSpacing = 0.2.sp
                )
            )
            Spacer(Modifier.height(if (compact) 11.dp else 14.dp))
            Box(Modifier.fillMaxWidth().height(1.dp).background(LineSoft))
            Spacer(Modifier.height(if (compact) 10.dp else 13.dp))

            if (back) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(7.dp)
                ) {
                    Box(
                        Modifier
                            .width(12.dp)
                            .height(2.dp)
                            .clip(RoundedCornerShape(2.dp))
                            .background(accent.primary)
                    )
                    BasicText(
                        text = "答题思路",
                        style = TextStyle(
                            fontFamily = AppFont,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            letterSpacing = 1.1.sp,
                            color = accent.deep
                        )
                    )
                }
                Spacer(Modifier.height(8.dp))
            }

            AutoFitContent(
                text = if (back) card.analysis else card.content,
                compact = compact,
                block = clozeBlocks.clozeById(if (back) "analysis" else "content"),
                defaultVisible = clozeDefaultVisible,
                highlightFlash = bodyFlash,
                modifier = Modifier.fillMaxWidth().weight(1f)
            )

            Spacer(Modifier.height(if (compact) 8.dp else 10.dp))
            Box(Modifier.fillMaxWidth().height(1.dp).background(LineSoft))
            Spacer(Modifier.height(if (compact) 9.dp else 11.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                BookIcon(
                    modifier = Modifier.size(12.dp),
                    color = Color(0xFF9AA4B5),
                    strokeWidth = 1.8f
                )
                BasicText(
                    text = if (back) card.source else "出处 · ${card.page}",
                    modifier = Modifier.weight(1f),
                    style = TextStyle(
                        fontFamily = AppFont,
                        fontSize = 11.5.sp,
                        letterSpacing = 0.2.sp,
                        color = if (back) Muted else Ink2
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Icon(
                    painter = painterResource(R.drawable.ic_ip_arrow_right),
                    contentDescription = "打开原文",
                    tint = accent.primary,
                    modifier = Modifier.size(11.dp)
                )
            }
        }
    }
}

@Composable
private fun AutoFitContent(
    text: String,
    compact: Boolean,
    block: ClozeBlock? = null,
    defaultVisible: Boolean = false,
    highlightFlash: Float = 0f,
    modifier: Modifier = Modifier
) {
    val displayText = block?.text?.takeIf { it.isNotEmpty() } ?: text
    val length = displayText.trim().length
    val base = when {
        length <= 45 -> if (compact) 18.5f else 21.5f
        length <= 110 -> if (compact) 16.5f else 18.5f
        length <= 220 -> if (compact) 14.5f else 16.5f
        else -> if (compact) 13f else 14.5f
    }
    ClozeText(
        block = block,
        fallbackText = text,
        style = TextStyle(
            fontFamily = AppFont,
            fontSize = base.sp,
            lineHeight = (base * 1.72f).sp,
            letterSpacing = 0.1.sp,
            color = ContentInk,
            textAlign = TextAlign.Justify,
            fontWeight = FontWeight.Normal
        ),
        defaultVisible = defaultVisible,
        modifier = if (highlightFlash > 0f) {
            modifier.background(
                Blue.copy(alpha = 0.16f * highlightFlash),
                RoundedCornerShape(10.dp)
            )
        } else {
            modifier
        },
        autoFit = true
    )
}

@Composable
private fun rememberFieldFlash(active: Boolean, token: Long): Float {
    val anim = remember { Animatable(0f) }
    LaunchedEffect(active, token) {
        if (!active) {
            anim.snapTo(0f)
            return@LaunchedEffect
        }
        anim.snapTo(0f)
        repeat(3) {
            anim.animateTo(1f, tween(170))
            anim.animateTo(0f, tween(230))
        }
    }
    return anim.value
}

@Composable
fun BookIcon(
    modifier: Modifier = Modifier,
    color: Color = Muted,
    strokeWidth: Float = 1.8f
) {
    Icon(
        painter = painterResource(R.drawable.ic_ip_book_open),
        contentDescription = null,
        tint = color,
        modifier = modifier
    )
}
