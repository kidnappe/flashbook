package com.flashcard.app.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.flashcard.app.model.Card
import com.flashcard.app.model.ClozeBlock
import com.flashcard.app.model.KnowledgeGraph
import com.flashcard.app.model.KnowledgeNode

private data class StructureLayer(
    val ordinal: String,
    val name: String,
    val summary: String,
    val details: List<String>,
    val conceptId: String
)

private val structureLayers = listOf(
    StructureLayer(
        ordinal = "第一层次",
        name = "哲学方法",
        summary = "最普遍、最一般的方法",
        details = listOf("历史与逻辑方法", "归纳与演绎方法", "分析与综合方法"),
        conceptId = "METH-C-027"
    ),
    StructureLayer(
        ordinal = "第二层次",
        name = "一般科学方法",
        summary = "各门具体科学的共同方法",
        details = listOf("信息论方法", "系统分析方法", "反馈方法", "数学方法"),
        conceptId = "METH-C-025"
    ),
    StructureLayer(
        ordinal = "第三层次",
        name = "具体的科学方法",
        summary = "各门学科的专有方法",
        details = listOf("思想政治教育学科专有方法", "原则方法", "具体方法", "操作方式", "运用艺术和技巧"),
        conceptId = "METH-C-026"
    )
)

@Composable
fun LayersStructureCard(
    card: Card,
    index: Int,
    mastered: Boolean,
    compact: Boolean,
    knowledge: KnowledgeGraph,
    onOpenNode: (KnowledgeNode) -> Unit,
    onOpenMindMap: (() -> Unit)? = null,
    seenCount: Int = 0,
    clozeBlocks: List<ClozeBlock> = emptyList(),
    clozeDefaultVisible: Boolean = false,
    layersDefaultCollapsed: Boolean = true,
    paperTint: Color? = null,
    modifier: Modifier = Modifier
) {
    val skin = LocalCardSkin.current
    val shape = RoundedCornerShape(skin.radiusDp.dp)
    val padH = if (compact) 19.dp else 24.dp
    val padTop = if (compact) 19.dp else 24.dp
    val padBottom = if (compact) 14.dp else 18.dp
    val badge = if (!skin.holo) kindBadgeColors(card.kind) else KindBadgeColors(skin.badgeBg, skin.badgeInk)
    // 墨迹锚点：滚动时同步偏移，让笔迹跟随卡片内容
    val inkAnchor = LocalCardInkAnchor.current
    val scroll = rememberScrollState()
    LaunchedEffect(scroll.value) { inkAnchor?.scrollY = scroll.value }

    Box(
        modifier = modifier
            .fillMaxSize()
            .cardSkinSurface(
                skin = skin,
                shape = shape,
                paperTint = paperTint,
                back = false,
                softElevationDp = 18f
            )
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = padH, vertical = padTop)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(badge.background)
                            .padding(horizontal = 7.dp, vertical = 3.dp)
                    ) {
                        BasicText(
                            text = card.kind,
                            style = TextStyle(
                                fontFamily = AppFont,
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = badge.foreground
                            )
                        )
                    }
                    BasicText(
                        text = "知识结构",
                        style = TextStyle(
                            fontFamily = AppFont,
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.Medium,
                            color = skin.muted
                        )
                    )
                    val cardTags = remember(card.tagsJson) { card.tags() }
                    if (cardTags.isNotEmpty()) {
                        CardMetaBadge(tags = cardTags)
                    }
                    if (onOpenMindMap != null) {
                        MindMapChip(onClick = onOpenMindMap)
                    }
                    BasicText(
                        text = card.chapter,
                        modifier = Modifier.weight(1f),
                        style = TextStyle(
                            fontFamily = AppFont,
                            fontSize = 10.5.sp,
                            color = skin.muted
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(9.dp)
                ) {
                    SeenCountBadge(count = seenCount, fontSize = 10.5.sp)
                    CardReviewStatus(mastered = mastered, fontSize = 10.5.sp)
                }
            }

            Spacer(Modifier.height(if (compact) 10.dp else 12.dp))
            ClozeText(
                block = null,
                fallbackText = "思想政治教育方法论的层次结构",
                style = TextStyle(
                    fontFamily = AppFont,
                    fontSize = if (compact) 17.sp else 19.sp,
                    lineHeight = if (compact) 23.sp else 26.sp,
                    fontWeight = FontWeight.Bold,
                    color = skin.ink
                ),
                defaultVisible = true,
                annotationTargetId = card.id,
                annotationAnchor = "card_title"
            )
            Spacer(Modifier.height(4.dp))
            BasicText(
                text = "点击层次展开细节，进入该层后可返回",
                style = TextStyle(
                    fontFamily = AppFont,
                    fontSize = 11.5.sp,
                    color = skin.muted
                )
            )

            Spacer(Modifier.height(if (compact) 10.dp else 12.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(0.dp)
                    .inkBlockAnchor("struct:header")
            )
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .verticalScroll(scroll),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                structureLayers.forEach { layer ->
                    LayerRow(
                        layer = layer,
                        cardId = card.id,
                        initiallyExpanded = !layersDefaultCollapsed,
                        knowledge = knowledge,
                        clozeBlocks = clozeBlocks,
                        clozeDefaultVisible = clozeDefaultVisible,
                        onOpenNode = onOpenNode
                    )
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(0.dp)
                        .inkBlockAnchor("struct:end")
                )
            }

            Spacer(Modifier.height(8.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(0.dp)
                    .inkBlockAnchor("struct:footer")
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                BasicText(
                    text = "出处 · ${card.page}",
                    style = TextStyle(
                        fontFamily = AppFont,
                        fontSize = 10.5.sp,
                        color = skin.muted
                    )
                )
                BasicText(
                    text = if (skin.holo) "DROP / ${(index + 1).toString().padStart(2, '0')}" else (index + 1).toString().padStart(2, '0'),
                    style = TextStyle(
                        fontFamily = if (skin.holo) androidx.compose.ui.text.font.FontFamily.Monospace else AppFont,
                        fontSize = 10.5.sp,
                        fontWeight = if (skin.holo) FontWeight.Bold else FontWeight.Medium,
                        color = if (!skin.holo) Color(0xFF9AA4B5) else skin.accentDeep
                    )
                )
            }
        }
    }
}

@Composable
private fun LayerRow(
    layer: StructureLayer,
    cardId: String,
    initiallyExpanded: Boolean,
    knowledge: KnowledgeGraph,
    clozeBlocks: List<ClozeBlock> = emptyList(),
    clozeDefaultVisible: Boolean = false,
    onOpenNode: (KnowledgeNode) -> Unit
) {
    var expanded by remember(layer.name, initiallyExpanded) { mutableStateOf(initiallyExpanded) }
    val chevronRotation by animateFloatAsState(
        targetValue = if (expanded) 180f else 0f,
        animationSpec = tween(180),
        label = "layerChevron"
    )
    val rowShape = RoundedCornerShape(14.dp)
    val haptics = rememberHaptics()
    val accent = LocalCardAccent.current
    val skin = LocalCardSkin.current

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .inkBlockAnchor("struct:layer:${layer.name}")
            .skinInnerBlock(
                skin = skin,
                shape = rowShape,
                classicBg = if (expanded) accent.soft else accent.rowBg,
                classicBorder = if (expanded) accent.softBorder else accent.softBorder.copy(alpha = 0.45f),
                expanded = expanded
            )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable {
                    haptics.tap()
                    expanded = !expanded
                }
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(24.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(
                        when {
                            expanded -> if (skin.holo) skin.badgeBg else accent.deep
                            skin.holo -> Color.White.copy(alpha = 0.82f)
                            else -> Color.White
                        }
                    )
                    .border(
                        if (skin.holo) 1.5.dp else 1.dp,
                        when {
                            skin.holo -> skin.borderColor
                            expanded -> accent.deep
                            else -> accent.softBorder
                        },
                        RoundedCornerShape(8.dp)
                    ),
                contentAlignment = Alignment.Center
            ) {
                BasicText(
                    text = (structureLayers.indexOf(layer) + 1).toString(),
                    style = TextStyle(
                        fontFamily = AppFont,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = when {
                            expanded -> if (skin.holo) skin.badgeInk else Color.White
                            skin.holo -> skin.ink
                            else -> Ink2
                        }
                    )
                )
            }
            Spacer(Modifier.width(9.dp))
            Column(modifier = Modifier.weight(1f)) {
                BasicText(
                    text = layer.ordinal,
                    style = TextStyle(
                        fontFamily = AppFont,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Medium,
                        color = skin.muted
                    )
                )
                ClozeText(
                    block = null,
                    fallbackText = layer.name,
                    style = TextStyle(
                        fontFamily = AppFont,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = skin.ink
                    ),
                    defaultVisible = true,
                    annotationTargetId = cardId,
                    annotationAnchor = "layer_name:${layer.name}"
                )
                ClozeText(
                    block = null,
                    fallbackText = layer.summary,
                    style = TextStyle(
                        fontFamily = AppFont,
                        fontSize = 11.sp,
                        color = skin.bodyInk
                    ),
                    defaultVisible = true,
                    annotationTargetId = cardId,
                    annotationAnchor = "layer_summary:${layer.name}"
                )
            }
            BasicText(
                text = "▾",
                modifier = Modifier.rotate(chevronRotation),
                style = TextStyle(
                    fontFamily = AppFont,
                    fontSize = 14.sp,
                    color = skin.muted
                )
            )
        }

        AnimatedVisibility(
            visible = expanded,
            enter = expandVertically(animationSpec = tween(180)) + fadeIn(animationSpec = tween(140)),
            exit = shrinkVertically(animationSpec = tween(160)) + fadeOut(animationSpec = tween(100))
        ) {
            Column(
                modifier = Modifier.padding(start = 12.dp, end = 12.dp, bottom = 10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(if (skin.holo) 1.5.dp else 1.dp)
                        .background(if (skin.holo) skin.borderColor.copy(alpha = 0.35f) else accent.softBorder)
                )
                Spacer(Modifier.height(8.dp))
                ClozeText(
                    block = clozeBlocks.clozeByLabel("子项：", layer.name),
                    fallbackText = layer.details.joinToString(" · "),
                    style = TextStyle(
                        fontFamily = AppFont,
                        fontSize = 11.5.sp,
                        lineHeight = 17.sp,
                        color = skin.bodyInk
                    ),
                    defaultVisible = clozeDefaultVisible,
                    annotationTargetId = cardId,
                    annotationAnchor = clozeBlocks.clozeByLabel("子项：", layer.name)?.id
                        ?: "layer_detail:${layer.name}"
                )
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    Box(
                        modifier = Modifier
                            .skinInnerBlock(
                                skin = skin,
                                shape = RoundedCornerShape(8.dp),
                                classicBg = Color.White,
                                classicBorder = accent.softBorder,
                                shadowDp = 1.5f,
                                borderDp = 1.2f
                            )
                            .clickable {
                                haptics.tap()
                                onOpenNode(knowledge.nodeForConcept(layer.conceptId))
                            }
                            .padding(horizontal = 9.dp, vertical = 5.dp)
                    ) {
                        BasicText(
                            text = "进入该层 ›",
                            style = TextStyle(
                                fontFamily = AppFont,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = accent.deep
                            )
                        )
                    }
                }
            }
        }
    }
}
