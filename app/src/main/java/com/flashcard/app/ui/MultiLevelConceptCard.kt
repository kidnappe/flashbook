package com.flashcard.app.ui

import android.content.Context
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.flashcard.app.model.Card
import com.flashcard.app.model.ClozeBlock
import com.flashcard.app.model.Concept
import com.flashcard.app.model.KnowledgeGraph
import com.flashcard.app.model.KnowledgeNode
import com.flashcard.app.model.RelationEdge
import com.flashcard.app.model.TextSpan

/**
 * 多层次概念卡片：母概念带解释文本，下位概念逐层展开孙概念，并可进入某一层查看详情。
 */
@Composable
fun MultiLevelConceptCard(
    card: Card,
    concept: Concept,
    index: Int,
    mastered: Boolean,
    compact: Boolean,
    knowledge: KnowledgeGraph,
    onOpenNode: (KnowledgeNode) -> Unit,
    onOpenSource: (String, String?, String?, List<TextSpan>) -> Unit,
    onOpenMindMap: (() -> Unit)? = null,
    examOnly: Boolean = false,
    seenCount: Int = 0,
    clozeBlocks: List<ClozeBlock> = emptyList(),
    clozeDefaultVisible: Boolean = false,
    layersDefaultCollapsed: Boolean = true,
    paperTint: Color? = null,
    modifier: Modifier = Modifier
) {
    var detailId by remember(card.id) { mutableStateOf<String?>(null) }
    // 墨迹按层级独立：根层为 ""，进入子层为 "L:<conceptId>"，返回后恢复根层笔迹
    val inkAnchor = LocalCardInkAnchor.current
    SideEffect { inkAnchor?.layerKey = detailId?.let { "L:$it" } ?: "" }
    val children = remember(concept.id, knowledge, examOnly) {
        knowledge.childItems(concept.id).filter { !examOnly || it.second.examScope }
    }
    val skin = LocalCardSkin.current
    val shape = RoundedCornerShape(skin.radiusDp.dp)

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
        AnimatedContent(
            targetState = detailId,
            transitionSpec = {
                if (targetState != null) {
                    (slideInHorizontally(tween(240)) { it / 3 } + fadeIn(tween(180))) togetherWith
                        (slideOutHorizontally(tween(200)) { -it / 6 } + fadeOut(tween(150)))
                } else {
                    (slideInHorizontally(tween(220)) { -it / 4 } + fadeIn(tween(180))) togetherWith
                        (slideOutHorizontally(tween(200)) { it / 5 } + fadeOut(tween(140)))
                }
            },
            label = "conceptLayerDetail"
        ) { targetId ->
            val target = targetId?.let { knowledge.concept(it) }
            if (target == null) {
                StructureView(
                    card = card,
                    concept = concept,
                    index = index,
                    mastered = mastered,
                    compact = compact,
                    children = children,
                    knowledge = knowledge,
                    onOpenSource = onOpenSource,
                    onOpenMindMap = onOpenMindMap,
                    examOnly = examOnly,
                    seenCount = seenCount,
                    clozeBlocks = clozeBlocks,
                    clozeDefaultVisible = clozeDefaultVisible,
                    layersDefaultCollapsed = layersDefaultCollapsed,
                    onEnterLayer = { detailId = it.id }
                )
            } else {
                val targetEdge = children.firstOrNull { it.second.id == target.id }?.first
                LayerDetailView(
                    card = card,
                    concept = target,
                    edge = targetEdge,
                    compact = compact,
                    knowledge = knowledge,
                    onOpenSource = onOpenSource,
                    examOnly = examOnly,
                    clozeBlocks = clozeBlocks,
                    clozeDefaultVisible = clozeDefaultVisible,
                    layersDefaultCollapsed = layersDefaultCollapsed,
                    onBack = { detailId = null }
                )
            }
        }
    }
}

@Composable
private fun StructureView(
    card: Card,
    concept: Concept,
    index: Int,
    mastered: Boolean,
    compact: Boolean,
    children: List<Pair<RelationEdge, Concept>>,
    knowledge: KnowledgeGraph,
    onOpenSource: (String, String?, String?, List<TextSpan>) -> Unit,
    onOpenMindMap: (() -> Unit)? = null,
    examOnly: Boolean = false,
    seenCount: Int = 0,
    clozeBlocks: List<ClozeBlock> = emptyList(),
    clozeDefaultVisible: Boolean = false,
    layersDefaultCollapsed: Boolean = true,
    onEnterLayer: (Concept) -> Unit
) {
    val padH = if (compact) 19.dp else 24.dp
    val padTop = if (compact) 19.dp else 24.dp
    val padBottom = if (compact) 14.dp else 18.dp
    val skin = LocalCardSkin.current
    val accent = LocalCardAccent.current
    val badge = when {
        accent.warm -> KindBadgeColors(accent.soft, accent.deep)
        !skin.holo -> kindBadgeColors(card.kind)
        else -> KindBadgeColors(skin.badgeBg, skin.badgeInk)
    }
    val scroll = rememberScrollState()
    val inkAnchor = LocalCardInkAnchor.current
    LaunchedEffect(scroll.value) { inkAnchor?.scrollY = scroll.value }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(start = padH, end = padH, top = padTop, bottom = padBottom)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(7.dp)
            ) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(7.dp))
                        .background(badge.background)
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                ) {
                    BasicText(
                        text = card.kind,
                        style = TextStyle(
                            fontFamily = AppFont,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = badge.foreground
                        )
                    )
                }
                BasicText(
                    text = "知识结构",
                    style = TextStyle(
                        fontFamily = AppFont,
                        fontSize = 11.sp,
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
                        fontSize = 11.sp,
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
                SeenCountBadge(count = seenCount, fontSize = 11.sp)
                CardReviewStatus(mastered = mastered, fontSize = 11.sp)
            }
        }

        Spacer(Modifier.height(14.dp))
        ClozeText(
            block = null,
            fallbackText = concept.name,
            style = TextStyle(
                fontFamily = AppFont,
                fontSize = if (compact) 19.sp else 21.sp,
                lineHeight = if (compact) 25.sp else 28.sp,
                fontWeight = FontWeight.Bold,
                color = skin.ink
            ),
            defaultVisible = true,
            annotationTargetId = card.id,
            annotationAnchor = "concept_name"
        )

        val parentBlock = clozeBlocks.clozeById("parent")
        if (concept.summary.isNotBlank() || parentBlock != null) {
            Spacer(Modifier.height(12.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .skinInnerBlock(
                        skin = skin,
                        shape = RoundedCornerShape(14.dp),
                        classicBg = accent.soft,
                        classicBorder = accent.softBorder,
                        shadowDp = 2.5f,
                        borderDp = 1.8f
                    )
                    .padding(horizontal = 13.dp, vertical = 11.dp)
            ) {
                ClozeText(
                    block = parentBlock,
                    fallbackText = concept.summary,
                    style = TextStyle(
                        fontFamily = AppFont,
                        fontSize = 12.5.sp,
                        lineHeight = 19.sp,
                        color = skin.bodyInk
                    ),
                    defaultVisible = clozeDefaultVisible,
                    annotationTargetId = card.id,
                    annotationAnchor = parentBlock?.id ?: "parent"
                )
            }
        }

        Spacer(Modifier.height(14.dp))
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
            verticalArrangement = Arrangement.spacedBy(9.dp)
        ) {
            children.forEachIndexed { idx, (edge, child) ->
                val grandchildren = remember(child.id, knowledge, examOnly) {
                    knowledge.childItems(child.id).filter { !examOnly || it.second.examScope }
                }
                LayerRow(
                    index = idx + 1,
                    concept = child,
                    edge = edge,
                    grandchildren = grandchildren,
                    cardId = card.id,
                    bookId = card.bookId,
                    defaultCollapsed = layersDefaultCollapsed,
                    clozeBlocks = clozeBlocks,
                    clozeDefaultVisible = clozeDefaultVisible,
                    onOpenSource = onOpenSource,
                    onEnter = { onEnterLayer(child) }
                )
            }
            Spacer(Modifier.height(2.dp))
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

@Composable
private fun LayerRow(
    index: Int,
    concept: Concept,
    edge: RelationEdge,
    grandchildren: List<Pair<RelationEdge, Concept>>,
    cardId: String,
    bookId: String,
    defaultCollapsed: Boolean = true,
    clozeBlocks: List<ClozeBlock> = emptyList(),
    clozeDefaultVisible: Boolean = false,
    onOpenSource: (String, String?, String?, List<TextSpan>) -> Unit,
    onEnter: () -> Unit
) {
    var expanded by remember(concept.id, defaultCollapsed) { mutableStateOf(!defaultCollapsed) }
    val hasChildren = grandchildren.isNotEmpty()
    val layerCloze = clozeBlocks.clozeByLabel("子项：", concept.name)
    val description = edge.description.ifBlank { concept.summary }
    val hasDetails = description.isNotBlank() || concept.page.isNotBlank() || layerCloze != null
    val canExpand = hasChildren || hasDetails
    val chevronRotation by animateFloatAsState(
        targetValue = if (expanded) 180f else 0f,
        animationSpec = tween(200),
        label = "layerChevron"
    )
    val shape = RoundedCornerShape(16.dp)
    val rowInteraction = remember { MutableInteractionSource() }
    val enterInteraction = remember { MutableInteractionSource() }
    val haptics = rememberHaptics()
    val accent = LocalCardAccent.current
    val skin = LocalCardSkin.current

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .inkBlockAnchor("struct:row:${concept.id}")
            .skinInnerBlock(
                skin = skin,
                shape = shape,
                classicBg = if (expanded && canExpand) accent.soft else accent.rowBg,
                classicBorder = if (expanded && canExpand) accent.softBorder else accent.softBorder.copy(alpha = 0.55f),
                expanded = expanded && canExpand
            )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 12.dp, end = 10.dp, top = 11.dp, bottom = 11.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Top
            ) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .then(
                            if (canExpand) {
                                Modifier.clickable(
                                    interactionSource = rowInteraction,
                                    indication = null
                                ) {
                                    haptics.tap()
                                    expanded = !expanded
                                }
                            } else {
                                Modifier
                            }
                        ),
                    verticalAlignment = Alignment.Top
                ) {
                    Box(
                        modifier = Modifier
                            .size(26.dp)
                            .clip(RoundedCornerShape(9.dp))
                            .background(
                                when {
                                    expanded && canExpand -> if (skin.holo) skin.badgeBg else accent.deep
                                    skin.holo -> Color.White.copy(alpha = 0.82f)
                                    else -> Color.White
                                }
                            )
                            .border(
                                if (skin.holo) 1.5.dp else 1.dp,
                                when {
                                    skin.holo -> skin.borderColor
                                    expanded && canExpand -> accent.deep
                                    else -> accent.softBorder
                                },
                                RoundedCornerShape(9.dp)
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        BasicText(
                            text = index.toString(),
                            style = TextStyle(
                                fontFamily = AppFont,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = when {
                                    expanded && canExpand -> if (skin.holo) skin.badgeInk else Color.White
                                    skin.holo -> skin.ink
                                    else -> Ink2
                                }
                            )
                        )
                    }
                    Spacer(Modifier.width(9.dp))
                    ClozeText(
                        block = null,
                        fallbackText = concept.name,
                        modifier = Modifier.weight(1f),
                        style = TextStyle(
                            fontFamily = AppFont,
                            fontSize = 14.5.sp,
                            lineHeight = 20.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = skin.ink
                        ),
                        defaultVisible = true,
                        annotationTargetId = cardId,
                        annotationAnchor = "layer_name:${concept.id}"
                    )
                    if (canExpand) {
                        Spacer(Modifier.width(4.dp))
                        BasicText(
                            text = "▾",
                            modifier = Modifier.padding(top = 4.dp).rotate(chevronRotation),
                            style = TextStyle(
                                fontFamily = AppFont,
                                fontSize = 13.sp,
                                color = skin.muted
                            )
                        )
                    }
                }
                Spacer(Modifier.width(8.dp))
                Box(
                    modifier = Modifier
                        .skinInnerBlock(
                            skin = skin,
                            shape = RoundedCornerShape(9.dp),
                            classicBg = Color.White,
                            classicBorder = accent.softBorder,
                            shadowDp = 1.5f,
                            borderDp = 1.2f
                        )
                        .clickable(
                            interactionSource = enterInteraction,
                            indication = null,
                            onClick = {
                                haptics.tap()
                                onEnter()
                            }
                        )
                        .padding(horizontal = 8.dp, vertical = 5.dp)
                ) {
                    BasicText(
                        text = "进入该层 ›",
                        style = TextStyle(
                            fontFamily = AppFont,
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = accent.deep
                        )
                    )
                }
            }
            AnimatedVisibility(
                visible = expanded && hasDetails,
                enter = expandVertically(animationSpec = tween(220)) + fadeIn(animationSpec = tween(160)),
                exit = shrinkVertically(animationSpec = tween(180)) + fadeOut(animationSpec = tween(120))
            ) {
                Column {
                    if (description.isNotBlank() || layerCloze != null) {
                        Spacer(Modifier.height(4.dp))
                        ClozeText(
                            block = layerCloze,
                            fallbackText = description,
                            modifier = Modifier.padding(start = 35.dp),
                            style = TextStyle(
                                fontFamily = AppFont,
                                fontSize = 12.sp,
                                lineHeight = 17.sp,
                                color = skin.bodyInk
                            ),
                            defaultVisible = clozeDefaultVisible,
                            annotationTargetId = cardId,
                            annotationAnchor = layerCloze?.id ?: "child:${concept.id}"
                        )
                    }
                    if (concept.page.isNotBlank()) {
                        Spacer(Modifier.height(5.dp))
                        Box(Modifier.padding(start = 35.dp)) {
                            SourceLink(
                                page = concept.page,
                                onClick = {
                                    val anchor = edge.spans.firstOrNull()?.anchor
                                        ?: concept.anchors.firstOrNull()
                                    onOpenSource(bookId, anchor, concept.page, edge.spans)
                                }
                            )
                        }
                    }
                }
            }
        }

        AnimatedVisibility(
            visible = hasChildren && expanded,
            enter = expandVertically(animationSpec = tween(220)) + fadeIn(animationSpec = tween(160)),
            exit = shrinkVertically(animationSpec = tween(180)) + fadeOut(animationSpec = tween(120))
        ) {
            Column(
                modifier = Modifier.padding(start = 12.dp, end = 12.dp, bottom = 11.dp)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(if (skin.holo) 1.5.dp else 1.dp)
                        .background(if (skin.holo) skin.borderColor.copy(alpha = 0.35f) else accent.softBorder)
                )
                Spacer(Modifier.height(9.dp))
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    grandchildren.forEach { (grandEdge, grand) ->
                        val grandCloze = clozeBlocks.clozeByLabel("孙项：", grand.name)
                        val grandDesc = grandEdge.description.ifBlank { grand.summary }
                        val hasGrandDetails = grandDesc.isNotBlank() || grandCloze != null || grand.page.isNotBlank()
                        var grandExpanded by remember(grand.id, defaultCollapsed) {
                            mutableStateOf(!defaultCollapsed)
                        }
                        val grandChevron by animateFloatAsState(
                            targetValue = if (grandExpanded) 180f else 0f,
                            animationSpec = tween(200),
                            label = "grandChevron"
                        )
                        val grandInteraction = remember { MutableInteractionSource() }
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .skinInnerBlock(
                                    skin = skin,
                                    shape = RoundedCornerShape(10.dp),
                                    classicBg = Color.White,
                                    classicBorder = accent.softBorder,
                                    shadowDp = 1.5f,
                                    borderDp = 1.2f
                                )
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .then(
                                        if (hasGrandDetails) {
                                            Modifier.clickable(
                                                interactionSource = grandInteraction,
                                                indication = null
                                            ) {
                                                haptics.tap()
                                                grandExpanded = !grandExpanded
                                            }
                                        } else {
                                            Modifier
                                        }
                                    )
                                    .padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                ClozeText(
                                    block = null,
                                    fallbackText = grand.name,
                                    modifier = Modifier.weight(1f),
                                    style = TextStyle(
                                        fontFamily = AppFont,
                                        fontSize = 12.sp,
                                        lineHeight = 17.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = skin.ink
                                    ),
                                    defaultVisible = true,
                                    annotationTargetId = cardId,
                                    annotationAnchor = "grand_name:${grand.id}"
                                )
                                if (hasGrandDetails) {
                                    Spacer(Modifier.width(4.dp))
                                    BasicText(
                                        text = "▾",
                                        modifier = Modifier.rotate(grandChevron),
                                        style = TextStyle(
                                            fontFamily = AppFont,
                                            fontSize = 12.sp,
                                            color = skin.muted
                                        )
                                    )
                                }
                            }
                            AnimatedVisibility(
                                visible = grandExpanded && hasGrandDetails,
                                enter = expandVertically(animationSpec = tween(200)) + fadeIn(animationSpec = tween(140)),
                                exit = shrinkVertically(animationSpec = tween(160)) + fadeOut(animationSpec = tween(100))
                            ) {
                                Column(
                                    modifier = Modifier.padding(start = 10.dp, end = 10.dp, bottom = 9.dp)
                                ) {
                                    if (grandDesc.isNotBlank() || grandCloze != null) {
                                        ClozeText(
                                            block = grandCloze,
                                            fallbackText = grandDesc,
                                            style = TextStyle(
                                                fontFamily = AppFont,
                                                fontSize = 11.sp,
                                                lineHeight = 16.sp,
                                                color = skin.bodyInk
                                            ),
                                            defaultVisible = clozeDefaultVisible,
                                            annotationTargetId = cardId,
                                            annotationAnchor = grandCloze?.id ?: "grand:${grand.id}"
                                        )
                                    }
                                    if (grand.page.isNotBlank()) {
                                        Spacer(Modifier.height(4.dp))
                                        SourceLink(
                                            page = grand.page,
                                            onClick = {
                                                val anchor = grandEdge.spans.firstOrNull()?.anchor
                                                    ?: grand.anchors.firstOrNull()
                                                onOpenSource(bookId, anchor, grand.page, grandEdge.spans)
                                            }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun FontStepButton(
    text: String,
    enabled: Boolean,
    onClick: () -> Unit
) {
    val haptics = rememberHaptics()
    val accent = LocalCardAccent.current
    val skin = LocalCardSkin.current
    Box(
        modifier = Modifier
            .size(width = 38.dp, height = 30.dp)
            .skinInnerBlock(
                skin = skin,
                shape = RoundedCornerShape(9.dp),
                classicBg = Color.White,
                classicBorder = Line,
                shadowDp = 1.5f,
                borderDp = 1.2f
            )
            .clickable(
                enabled = enabled,
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = {
                    haptics.tick()
                    onClick()
                }
            ),
        contentAlignment = Alignment.Center
    ) {
        BasicText(
            text = text,
            style = TextStyle(
                fontFamily = AppFont,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                color = if (enabled) accent.deep else Muted.copy(alpha = 0.5f)
            )
        )
    }
}

@Composable
private fun SourceLink(page: String, onClick: () -> Unit) {
    val haptics = rememberHaptics()
    val accent = LocalCardAccent.current
    BasicText(
        text = "出处 · $page ›",
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = {
                    haptics.tap()
                    onClick()
                }
            )
            .padding(horizontal = 2.dp, vertical = 1.dp),
        style = TextStyle(
            fontFamily = AppFont,
            fontSize = 10.5.sp,
            fontWeight = FontWeight.Medium,
            color = accent.primary
        )
    )
}

@Composable
private fun LayerDetailView(
    card: Card,
    concept: Concept,
    edge: RelationEdge?,
    compact: Boolean,
    knowledge: KnowledgeGraph,
    onOpenSource: (String, String?, String?, List<TextSpan>) -> Unit,
    examOnly: Boolean = false,
    clozeBlocks: List<ClozeBlock> = emptyList(),
    clozeDefaultVisible: Boolean = false,
    layersDefaultCollapsed: Boolean = true,
    onBack: () -> Unit
) {
    val padH = if (compact) 19.dp else 24.dp
    val padTop = if (compact) 19.dp else 24.dp
    val padBottom = if (compact) 14.dp else 18.dp
    val scroll = rememberScrollState()
    val inkAnchor = LocalCardInkAnchor.current
    LaunchedEffect(scroll.value) { inkAnchor?.scrollY = scroll.value }
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("layer_detail_prefs", Context.MODE_PRIVATE) }
    // 字号缩放按「卡片 + 层级概念」单独记忆，仅作用于该层级详情页
    val scaleKey = "font_scale_${card.id}_${concept.id}"
    var fontScale by remember(scaleKey) { mutableStateOf(prefs.getFloat(scaleKey, 1f)) }
    fun changeFontScale(delta: Float) {
        val next = (fontScale + delta).coerceIn(0.8f, 1.5f)
        if (next != fontScale) {
            fontScale = next
            prefs.edit().putFloat(scaleKey, next).apply()
        }
    }
    val children = remember(concept.id, knowledge, examOnly) {
        knowledge.childItems(concept.id).filter { !examOnly || it.second.examScope }
    }
    val haptics = rememberHaptics()
    val accent = LocalCardAccent.current
    val skin = LocalCardSkin.current

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(scroll)
            .padding(start = padH, end = padH, top = padTop, bottom = padBottom)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Box(
                modifier = Modifier
                    .skinInnerBlock(
                        skin = skin,
                        shape = RoundedCornerShape(9.dp),
                        classicBg = accent.soft,
                        classicBorder = accent.softBorder,
                        shadowDp = 1.5f,
                        borderDp = 1.2f
                    )
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {
                            haptics.tap()
                            onBack()
                        }
                    )
                    .padding(horizontal = 11.dp, vertical = 7.dp)
            ) {
                BasicText(
                    text = "‹ 返回结构",
                    style = TextStyle(
                        fontFamily = AppFont,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = accent.deep
                    )
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                FontStepButton(
                    text = "A−",
                    enabled = fontScale > 0.8f,
                    onClick = { changeFontScale(-0.1f) }
                )
                FontStepButton(
                    text = "A+",
                    enabled = fontScale < 1.5f,
                    onClick = { changeFontScale(0.1f) }
                )
            }
        }

        Spacer(Modifier.height(18.dp))
        BasicText(
            text = concept.name,
            style = TextStyle(
                fontFamily = AppFont,
                fontSize = if (compact) 22.sp else 24.sp,
                lineHeight = if (compact) 29.sp else 32.sp,
                fontWeight = FontWeight.Bold,
                color = skin.ink
            )
        )
        val detailBlock = clozeBlocks.clozeByLabel("子项：", concept.name)
            ?: clozeBlocks.clozeByLabel("孙项：", concept.name)
        val detailText = edge?.description?.takeIf { it.isNotBlank() }
            ?: concept.summary
        if (detailText.isNotBlank() || detailBlock != null) {
            Spacer(Modifier.height(8.dp))
            ClozeText(
                block = detailBlock,
                fallbackText = detailText,
                style = TextStyle(
                    fontFamily = AppFont,
                    fontSize = (15.5f * fontScale).sp,
                    lineHeight = (24f * fontScale).sp,
                    color = skin.bodyInk
                ),
                defaultVisible = clozeDefaultVisible
            )
        }
        if (concept.page.isNotBlank()) {
            Spacer(Modifier.height(8.dp))
            SourceLink(
                page = concept.page,
                onClick = {
                    val anchor = edge?.spans?.firstOrNull()?.anchor
                        ?: concept.anchors.firstOrNull()
                    onOpenSource(card.bookId, anchor, concept.page, edge?.spans.orEmpty())
                }
            )
        }

        if (children.isNotEmpty()) {
            Spacer(Modifier.height(18.dp))
            Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                children.forEach { (childEdge, item) ->
                    val childCloze = clozeBlocks.clozeByLabel("孙项：", item.name)
                    val childDesc = childEdge.description.ifBlank { item.summary }
                    val hasChildDetails = childDesc.isNotBlank() || childCloze != null || item.page.isNotBlank()
                    var childExpanded by remember(item.id, layersDefaultCollapsed) {
                        mutableStateOf(!layersDefaultCollapsed)
                    }
                    val childChevron by animateFloatAsState(
                        targetValue = if (childExpanded) 180f else 0f,
                        animationSpec = tween(200),
                        label = "childChevron"
                    )
                    val childInteraction = remember { MutableInteractionSource() }
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .inkBlockAnchor("detail:row:${item.id}")
                            .skinInnerBlock(
                                skin = skin,
                                shape = RoundedCornerShape(12.dp),
                                classicBg = accent.rowBg,
                                classicBorder = accent.softBorder.copy(alpha = 0.6f),
                                expanded = childExpanded
                            )
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .then(
                                    if (hasChildDetails) {
                                        Modifier.clickable(
                                            interactionSource = childInteraction,
                                            indication = null
                                        ) {
                                            haptics.tap()
                                            childExpanded = !childExpanded
                                        }
                                    } else {
                                        Modifier
                                    }
                                )
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.Top
                        ) {
                            Box(
                                modifier = Modifier
                                    .padding(top = 6.dp)
                                    .size(6.dp)
                                    .clip(CircleShape)
                                    .background(accent.deep)
                            )
                            Spacer(Modifier.width(9.dp))
                            BasicText(
                                text = item.name,
                                modifier = Modifier.weight(1f),
                                style = TextStyle(
                                    fontFamily = AppFont,
                                    fontSize = (14.5f * fontScale).sp,
                                    lineHeight = (21f * fontScale).sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = skin.ink
                                )
                            )
                            if (hasChildDetails) {
                                Spacer(Modifier.width(4.dp))
                                BasicText(
                                    text = "▾",
                                    modifier = Modifier.padding(top = 2.dp).rotate(childChevron),
                                    style = TextStyle(
                                        fontFamily = AppFont,
                                        fontSize = 12.sp,
                                        color = skin.muted
                                    )
                                )
                            }
                        }
                        AnimatedVisibility(
                            visible = childExpanded && hasChildDetails,
                            enter = expandVertically(animationSpec = tween(200)) + fadeIn(animationSpec = tween(140)),
                            exit = shrinkVertically(animationSpec = tween(160)) + fadeOut(animationSpec = tween(100))
                        ) {
                            Column(
                                modifier = Modifier.padding(start = 27.dp, end = 12.dp, bottom = 10.dp)
                            ) {
                                if (childDesc.isNotBlank() || childCloze != null) {
                                    ClozeText(
                                        block = childCloze,
                                        fallbackText = childDesc,
                                        style = TextStyle(
                                            fontFamily = AppFont,
                                            fontSize = (13.5f * fontScale).sp,
                                            lineHeight = (20f * fontScale).sp,
                                            color = skin.bodyInk
                                        ),
                                        defaultVisible = clozeDefaultVisible
                                    )
                                }
                                if (item.page.isNotBlank()) {
                                    Spacer(Modifier.height(4.dp))
                                    SourceLink(
                                        page = item.page,
                                        onClick = {
                                            val anchor = childEdge.spans.firstOrNull()?.anchor
                                                ?: item.anchors.firstOrNull()
                                            onOpenSource(card.bookId, anchor, item.page, childEdge.spans)
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(16.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(0.dp)
                .inkBlockAnchor("detail:end")
        )
    }
}
