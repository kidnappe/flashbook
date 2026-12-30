package com.flashcard.app.ui

import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.flashcard.app.R
import com.flashcard.app.model.Card
import com.flashcard.app.model.Concept
import com.flashcard.app.model.KnowledgeGraph
import com.flashcard.app.model.KnowledgeNode
import com.flashcard.app.model.TextSpan

@Composable
fun KnowledgeOverlay(
    graph: KnowledgeGraph,
    stack: List<KnowledgeNode>,
    cardsById: Map<String, Card>,
    masteredIds: Set<String>,
    onPush: (KnowledgeNode) -> Unit,
    onPop: () -> Unit,
    onOpenSource: (String, String?, String?, List<TextSpan>) -> Unit,
    onClose: () -> Unit
) {
    val top = stack.lastOrNull() ?: return
    val haptics = rememberHaptics()
    BackHandler {
        if (stack.size > 1) onPop() else onClose()
    }
    when (top) {
        is KnowledgeNode.ConceptNode -> {
            val concept = graph.concept(top.conceptId) ?: return
            ConceptDetailPage(
                graph = graph,
                concept = concept,
                canGoBack = stack.size > 1,
                onBack = { if (stack.size > 1) onPop() else onClose() },
                onClose = onClose,
                onPush = onPush,
                onOpenSource = onOpenSource
            )
        }

        is KnowledgeNode.CardNode -> {
            val card = cardsById[top.cardId] ?: return
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0xEB0F172A))
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .statusBarsPadding()
                        .padding(horizontal = 18.dp, vertical = 14.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OverlayButton(
                            text = if (stack.size > 1) "返回" else "关闭",
                            onClick = { if (stack.size > 1) onPop() else onClose() }
                        )
                        BasicText(
                            text = card.title,
                            modifier = Modifier.weight(1f).padding(horizontal = 12.dp),
                            style = TextStyle(
                                fontFamily = AppFont,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = Color.White
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (stack.size > 1) {
                            OverlayButton(text = "关闭", onClick = onClose)
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    var flipped by remember(top.cardId) { mutableStateOf(false) }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .clickable {
                                haptics.tap()
                                flipped = !flipped
                            }
                    ) {
                        CompositionLocalProvider(
                            LocalCardAccent provides accentForPaperTint(null, LocalCardSkin.current)
                        ) {
                            CardItem(
                                card = card,
                                index = 0,
                                flipped = flipped,
                                mastered = card.id in masteredIds,
                                compact = false,
                                knowledge = graph,
                                onOpenNode = onPush,
                                onOpenSource = onOpenSource
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ConceptDetailPage(
    graph: KnowledgeGraph,
    concept: Concept,
    canGoBack: Boolean,
    onBack: () -> Unit,
    onClose: () -> Unit,
    onPush: (KnowledgeNode) -> Unit,
    onOpenSource: (String, String?, String?, List<TextSpan>) -> Unit
) {
    val scroll = rememberScrollState()
    val haptics = rememberHaptics()
    val parents = graph.parentItems(concept.id)
    val children = graph.childItems(concept.id)
    val related = graph.relatedItems(concept.id)
    val crumb = listOf(concept.chapter, concept.section)
        .filter { it.isNotBlank() }
        .joinToString(" · ")

    Column(
        modifier = Modifier
            .fillMaxSize()
            .skinBackdrop(LocalCardSkin.current)
            .statusBarsPadding()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(56.dp)
                .padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {
                            haptics.tap()
                            onBack()
                        }
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_ip_arrow_left),
                    contentDescription = if (canGoBack) "返回上一级" else "返回脑图",
                    tint = Ink,
                    modifier = Modifier.size(20.dp)
                )
            }
            Spacer(Modifier.width(2.dp))
            Column(Modifier.weight(1f)) {
                BasicText(text = "概念详情", style = TextPageTitle)
                if (crumb.isNotBlank()) {
                    BasicText(
                        text = crumb,
                        style = TextCaption,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            if (concept.page.isNotBlank()) {
                BasicText(
                    text = concept.page,
                    modifier = Modifier.padding(end = 10.dp),
                    style = TextCaption
                )
            }
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(Color.White)
                    .border(1.dp, Line, CircleShape)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {
                            haptics.tap()
                            onClose()
                        }
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_ip_close),
                    contentDescription = "关闭详情，返回脑图",
                    tint = Ink,
                    modifier = Modifier.size(18.dp)
                )
            }
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .verticalScroll(scroll)
                .padding(start = 16.dp, end = 16.dp, bottom = 28.dp)
                .navigationBarsPadding()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(Color.White)
                    .border(1.dp, Line, RoundedCornerShape(18.dp))
                    .padding(16.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    DetailKindBadge(concept.kind.ifBlank { "概念" })
                    BasicText(
                        text = listOf(concept.chapter, concept.section, concept.page)
                            .filter { it.isNotBlank() }
                            .joinToString(" · "),
                        modifier = Modifier.weight(1f),
                        style = TextCaption,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(Modifier.height(10.dp))
                BasicText(
                    text = concept.name,
                    style = TextStyle(
                        fontFamily = AppFont,
                        fontSize = 22.sp,
                        lineHeight = 28.sp,
                        fontWeight = FontWeight.Bold,
                        color = Ink
                    )
                )
                if (concept.aliases.isNotEmpty()) {
                    Spacer(Modifier.height(5.dp))
                    BasicText(
                        text = "又称：${concept.aliases.joinToString("、")}",
                        style = TextCaption
                    )
                }
                if (concept.summary.isNotBlank()) {
                    Spacer(Modifier.height(12.dp))
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color(0xFFF7F8FB))
                            .padding(12.dp)
                    ) {
                        BasicText(text = concept.summary, style = TextBody)
                    }
                }
                if (concept.anchors.isNotEmpty()) {
                    Spacer(Modifier.height(14.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        DetailActionButton(
                            text = if (concept.page.isNotBlank()) {
                                "查看教材原文 · ${concept.page}"
                            } else {
                                "查看教材原文"
                            },
                            primary = true,
                            onClick = {
                                onOpenSource(
                                    concept.bookId,
                                    concept.anchors.first(),
                                    concept.page.ifBlank { null },
                                    emptyList()
                                )
                            }
                        )
                    }
                }
            }

            if (parents.isNotEmpty()) {
                DetailSectionHeader(title = "上位概念", count = parents.size)
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    parents.forEach { (edge, item) ->
                        DetailRelationCard(
                            relation = graph.relationLabel(edge.type),
                            name = item.name,
                            description = "",
                            tone = RelationTone.PARENT,
                            onClick = { onPush(KnowledgeNode.ConceptNode(item.id)) }
                        )
                    }
                }
            }

            if (children.isNotEmpty()) {
                DetailSectionHeader(title = "下位概念 / 步骤", count = children.size)
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    children.forEach { (edge, item) ->
                        DetailRelationCard(
                            relation = graph.relationLabel(edge.type),
                            name = item.name,
                            description = edge.description,
                            tone = RelationTone.CHILD,
                            onClick = { onPush(KnowledgeNode.ConceptNode(item.id)) }
                        )
                    }
                }
            }

            if (related.isNotEmpty()) {
                DetailSectionHeader(title = "关联概念", count = related.size)
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    related.forEach { (edge, item) ->
                        DetailRelationCard(
                            relation = graph.relationLabel(edge.type),
                            name = item.name,
                            description = edge.description.ifBlank { edge.evidence },
                            tone = RelationTone.RELATED,
                            onClick = { onPush(KnowledgeNode.ConceptNode(item.id)) }
                        )
                    }
                }
            }

            if (parents.isEmpty() && children.isEmpty() && related.isEmpty()) {
                Spacer(Modifier.height(22.dp))
                BasicText(
                    text = "暂无关联概念",
                    modifier = Modifier.align(Alignment.CenterHorizontally),
                    style = TextCaption
                )
            }
        }
    }
}

@Composable
private fun DetailKindBadge(text: String) {
    val badge = kindBadgeColors(text)
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .background(badge.background)
            .padding(horizontal = 8.dp, vertical = 3.dp)
    ) {
        BasicText(
            text = text,
            style = TextStyle(
                fontFamily = AppFont,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                color = badge.foreground
            )
        )
    }
}

@Composable
private fun DetailActionButton(
    text: String,
    primary: Boolean,
    onClick: () -> Unit
) {
    val haptics = rememberHaptics()
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .background(if (primary) Blue else BlueSoft)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = {
                    if (primary) haptics.confirm() else haptics.tap()
                    onClick()
                }
            )
            .padding(horizontal = 12.dp, vertical = 8.dp)
    ) {
        BasicText(
            text = text,
            style = TextStyle(
                fontFamily = AppFont,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                color = if (primary) Color.White else BlueDeep
            )
        )
    }
}

@Composable
private fun DetailSectionHeader(title: String, count: Int) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 4.dp, top = 18.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        BasicText(text = title, style = TextOverline)
        Spacer(Modifier.width(5.dp))
        BasicText(
            text = count.toString(),
            style = TextOverline.copy(color = Muted.copy(alpha = 0.7f))
        )
    }
}

private enum class RelationTone { PARENT, CHILD, RELATED }

@Composable
private fun DetailRelationCard(
    relation: String,
    name: String,
    description: String,
    tone: RelationTone,
    onClick: () -> Unit
) {
    val bgColor = when (tone) {
        RelationTone.PARENT -> Color(0xFFFFF9EE)
        RelationTone.CHILD -> Color(0xFFF1F7FF)
        RelationTone.RELATED -> Color.White
    }
    val borderColor = when (tone) {
        RelationTone.PARENT -> Color(0xFFF1DFC2)
        RelationTone.CHILD -> Color(0xFFD5E3FF)
        RelationTone.RELATED -> Line
    }
    val badgeBg = when (tone) {
        RelationTone.PARENT -> Color(0xFFFBEBCF)
        RelationTone.CHILD -> Color(0xFFDFEBFF)
        RelationTone.RELATED -> BlueSoft
    }
    val badgeFg = when (tone) {
        RelationTone.PARENT -> Color(0xFF9A6A18)
        RelationTone.CHILD -> BlueDeep
        RelationTone.RELATED -> BlueDeep
    }
    val haptics = rememberHaptics()
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(bgColor)
            .border(1.dp, borderColor, RoundedCornerShape(14.dp))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = {
                    haptics.tap()
                    onClick()
                }
            )
            .padding(horizontal = 12.dp, vertical = 11.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(5.dp))
                    .background(badgeBg)
                    .padding(horizontal = 6.dp, vertical = 2.dp)
            ) {
                BasicText(
                    text = relation,
                    style = TextStyle(
                        fontFamily = AppFont,
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.Medium,
                        color = badgeFg
                    )
                )
            }
            Spacer(Modifier.width(8.dp))
            BasicText(
                text = name,
                modifier = Modifier.weight(1f),
                style = TextTitle
            )
            Spacer(Modifier.width(6.dp))
            BasicText(
                text = "›",
                style = TextStyle(
                    fontFamily = AppFont,
                    fontSize = 16.sp,
                    color = Muted
                )
            )
        }
        if (description.isNotBlank()) {
            Spacer(Modifier.height(7.dp))
            BasicText(
                text = description.trim(),
                style = TextStyle(
                    fontFamily = AppFont,
                    fontSize = 12.5.sp,
                    lineHeight = 18.sp,
                    color = Ink2
                )
            )
        }
    }
}

@Composable
private fun OverlayButton(text: String, onClick: () -> Unit) {
    val haptics = rememberHaptics()
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(Color.White.copy(alpha = 0.14f))
            .clickable {
                haptics.tap()
                onClick()
            }
            .padding(horizontal = 10.dp, vertical = 6.dp)
    ) {
        BasicText(
            text = text,
            style = TextStyle(
                fontFamily = AppFont,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                color = Color.White
            )
        )
    }
}
