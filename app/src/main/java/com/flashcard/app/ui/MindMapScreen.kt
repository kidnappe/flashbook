package com.flashcard.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.flashcard.app.model.Card
import com.flashcard.app.model.Concept
import com.flashcard.app.model.KnowledgeGraph
import com.flashcard.app.model.KnowledgeNode
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

private data class MindTree(
    val rootId: String,
    val focusId: String?,
    val concepts: Map<String, Concept>,
    val children: Map<String, List<String>>,
    val initialExpanded: Set<String>
)

private data class MindNodeLayout(
    val id: String,
    val x: Float,
    val y: Float,
    val width: Float,
    val height: Float,
    val depth: Int,
    val childCount: Int,
    val expanded: Boolean,
    val textLayout: TextLayoutResult,
    val isFocus: Boolean,
    val isRoot: Boolean
)

private data class MindEdgeLayout(val fromId: String, val toId: String)

private data class MindLayout(
    val nodes: List<MindNodeLayout>,
    val nodeById: Map<String, MindNodeLayout>,
    val edges: List<MindEdgeLayout>,
    val width: Float,
    val height: Float
)

private fun buildMindTree(
    graph: KnowledgeGraph,
    bookId: String,
    focusConceptId: String?
): MindTree {
    val bookConcepts = graph.concepts.values
        .filter { bookId.isBlank() || it.bookId == bookId }
        .associateBy { it.id }
    if (bookConcepts.isEmpty()) {
        return MindTree("", null, emptyMap(), emptyMap(), emptySet())
    }
    var focus = focusConceptId?.takeIf { it in bookConcepts }
    if (focus == null) {
        val roots = bookConcepts.values.filter { c ->
            graph.parentItems(c.id).none { it.second.id in bookConcepts }
        }
        val chosen = roots.firstOrNull { c ->
            graph.childItems(c.id).any { it.second.id in bookConcepts }
        } ?: roots.firstOrNull() ?: bookConcepts.values.first()
        focus = chosen.id
    }

    // 向上找到当前概念的祖先链，脑图从最上层根概念展开
    val chain = ArrayList<String>()
    var cur: String? = focus
    val seen = HashSet<String>()
    while (cur != null && seen.add(cur)) {
        chain.add(cur)
        val parents = graph.parentItems(cur)
            .map { it.second.id }
            .filter { it in bookConcepts && it != cur }
        cur = parents.firstOrNull()
    }
    chain.reverse()
    val rootId = chain.first()
    val pathChild = chain.zipWithNext().toMap()

    val children = LinkedHashMap<String, List<String>>()
    val visited = HashSet<String>()
    val maxNodes = 260
    fun build(id: String) {
        if (!visited.add(id)) return
        if (visited.size > maxNodes) return
        val kids = graph.childItems(id)
            .map { it.second.id }
            .filter { it in bookConcepts && it != id }
            .distinct()
        val priority = pathChild[id]
        val ordered = if (priority != null && priority in kids) {
            listOf(priority) + kids.filter { it != priority }
        } else {
            kids
        }
        val allowed = ArrayList<String>()
        for (kid in ordered) {
            if (visited.size >= maxNodes && kid !in chain) break
            allowed.add(kid)
        }
        children[id] = allowed
        for (kid in allowed) {
            if (visited.size >= maxNodes) break
            build(kid)
        }
    }
    build(rootId)

    val initialExpanded = LinkedHashSet<String>()
    initialExpanded.addAll(chain)
    return MindTree(
        rootId = rootId,
        focusId = focus,
        concepts = bookConcepts,
        children = children,
        initialExpanded = initialExpanded
    )
}

private fun layoutMindMap(
    tree: MindTree,
    expanded: Set<String>,
    textMeasurer: TextMeasurer,
    density: Density
): MindLayout {
    if (tree.rootId.isEmpty()) {
        return MindLayout(emptyList(), emptyMap(), emptyList(), 0f, 0f)
    }
    val nodeWidth = with(density) { 150.dp.toPx() }
    val hGap = with(density) { 44.dp.toPx() }
    val vGap = with(density) { 12.dp.toPx() }
    val padH = with(density) { 10.dp.toPx() }
    val padV = with(density) { 8.dp.toPx() }
    val minHeight = with(density) { 34.dp.toPx() }
    val maxTextWidth = (nodeWidth - padH * 2).toInt().coerceAtLeast(40)
    val baseStyle = TextStyle(
        fontFamily = AppFont,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        fontWeight = FontWeight.Medium,
        color = Ink
    )

    val textLayouts = HashMap<String, TextLayoutResult>()
    val heights = HashMap<String, Float>()
    fun visibleChildren(id: String): List<String> =
        if (id in expanded) tree.children[id].orEmpty() else emptyList()

    fun textLayout(id: String): TextLayoutResult = textLayouts.getOrPut(id) {
        val concept = tree.concepts[id]
        val style = if (id == tree.focusId || id == tree.rootId) {
            baseStyle.copy(fontWeight = FontWeight.SemiBold)
        } else {
            baseStyle
        }
        textMeasurer.measure(
            text = AnnotatedString(concept?.name ?: id),
            style = style,
            overflow = TextOverflow.Ellipsis,
            maxLines = 4,
            constraints = Constraints(maxWidth = maxTextWidth)
        )
    }

    fun nodeHeight(id: String): Float = heights.getOrPut(id) {
        max(minHeight, textLayout(id).size.height + padV * 2)
    }

    val subtree = HashMap<String, Float>()
    fun measure(id: String): Float {
        subtree[id]?.let { return it }
        val kids = visibleChildren(id)
        val childrenTotal = if (kids.isEmpty()) {
            0f
        } else {
            kids.sumOf { measure(it).toDouble() }.toFloat() + vGap * (kids.size - 1)
        }
        val total = max(nodeHeight(id), childrenTotal)
        subtree[id] = total
        return total
    }

    val nodes = ArrayList<MindNodeLayout>()
    val edges = ArrayList<MindEdgeLayout>()
    var maxX = 0f
    var maxY = 0f
    fun place(id: String, depth: Int, centerY: Float) {
        val h = nodeHeight(id)
        val x = depth * (nodeWidth + hGap)
        val y = centerY - h / 2f
        val kids = visibleChildren(id)
        val childrenTotal = if (kids.isEmpty()) {
            0f
        } else {
            kids.sumOf { subtree[it]?.toDouble() ?: measure(it).toDouble() }.toFloat() +
                vGap * (kids.size - 1)
        }
        var cursor = centerY - childrenTotal / 2f
        for (kid in kids) {
            val kh = subtree.getOrPut(kid) { measure(kid) }
            val childCenter = cursor + kh / 2f
            edges += MindEdgeLayout(id, kid)
            place(kid, depth + 1, childCenter)
            cursor += kh + vGap
        }
        nodes += MindNodeLayout(
            id = id,
            x = x,
            y = y,
            width = nodeWidth,
            height = h,
            depth = depth,
            childCount = tree.children[id].orEmpty().size,
            expanded = id in expanded,
            textLayout = textLayout(id),
            isFocus = id == tree.focusId,
            isRoot = depth == 0
        )
        maxX = max(maxX, x + nodeWidth)
        maxY = max(maxY, y + h)
    }

    measure(tree.rootId)
    val rootCenter = (subtree[tree.rootId] ?: nodeHeight(tree.rootId)) / 2f
    place(tree.rootId, 0, rootCenter)

    return MindLayout(
        nodes = nodes,
        nodeById = nodes.associateBy { it.id },
        edges = edges,
        width = maxX,
        height = maxY
    )
}

private fun hitNodeAt(
    pos: Offset,
    layout: MindLayout,
    offset: Offset,
    scale: Float
): MindNodeLayout? {
    val wx = (pos.x - offset.x) / scale
    val wy = (pos.y - offset.y) / scale
    return layout.nodes.lastOrNull { node ->
        wx >= node.x && wx <= node.x + node.width &&
            wy >= node.y && wy <= node.y + node.height
    }
}

private fun hitBadgeAt(
    pos: Offset,
    layout: MindLayout,
    offset: Offset,
    scale: Float,
    touchRadiusPx: Float
): MindNodeLayout? {
    return layout.nodes.lastOrNull { node ->
        if (node.childCount <= 0) return@lastOrNull false
        val cx = (node.x + node.width) * scale + offset.x
        val cy = (node.y + node.height / 2f) * scale + offset.y
        val dx = pos.x - cx
        val dy = pos.y - cy
        dx * dx + dy * dy <= touchRadiusPx * touchRadiusPx
    }
}

@Composable
fun MindMapScreen(
    graph: KnowledgeGraph,
    bookId: String,
    bookTitle: String,
    focusCard: Card?,
    onOpenNode: (KnowledgeNode) -> Unit,
    onClose: () -> Unit
) {
    val focusConceptId = remember(focusCard?.id, graph) {
        focusCard?.let { graph.primaryConceptForCard(it.id) }
    }
    val tree = remember(graph, bookId, focusConceptId) {
        buildMindTree(graph, bookId, focusConceptId)
    }
    var expanded by remember(tree) { mutableStateOf(tree.initialExpanded) }
    var detailNodeId by remember(tree) { mutableStateOf<String?>(null) }
    BackHandler {
        if (detailNodeId != null) detailNodeId = null else onClose()
    }
    val textMeasurer = rememberTextMeasurer(cacheSize = 64)
    val density = LocalDensity.current
    val haptics = rememberHaptics()
    val layout = remember(tree, expanded, textMeasurer, density) {
        layoutMindMap(tree, expanded, textMeasurer, density)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .skinBackdrop(LocalCardSkin.current)
            .statusBarsPadding()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            MindMapButton(text = "关闭", onClick = onClose)
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                BasicText(
                    text = "知识脑图",
                    style = TextHeading,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                BasicText(
                    text = focusCard?.title ?: bookTitle,
                    style = TextCaption,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        if (tree.rootId.isEmpty() || layout.nodes.isEmpty()) {
            Box(
                modifier = Modifier.fillMaxWidth().weight(1f),
                contentAlignment = Alignment.Center
            ) {
                BasicText(text = "本书暂无可展示的概念结构", style = TextCaption)
            }
        } else {
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .background(Color.White)
            ) {
                val viewportW = constraints.maxWidth.toFloat()
                val viewportH = constraints.maxHeight.toFloat()
                var scale by remember(layout, viewportW, viewportH) { mutableFloatStateOf(1f) }
                var offset by remember(layout, viewportW, viewportH) {
                    mutableStateOf(Offset.Zero)
                }
                LaunchedEffect(layout, viewportW, viewportH) {
                    if (layout.width > 0f && layout.height > 0f && viewportW > 0f && viewportH > 0f) {
                        val pad = with(density) { 26.dp.toPx() }
                        val fit = min(
                            (viewportW - pad * 2f) / layout.width,
                            (viewportH - pad * 2f) / layout.height
                        ).coerceIn(0.3f, 1.1f)
                        scale = fit
                        offset = Offset(
                            (viewportW - layout.width * fit) / 2f,
                            (viewportH - layout.height * fit) / 2f
                        )
                    }
                }
                Canvas(
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(layout, expanded) {
                            val badgeTouchRadius = 18.dp.toPx()
                            awaitEachGesture {
                                val down = awaitFirstDown(requireUnconsumed = false)
                                val downPos = down.position
                                var lastPos = downPos
                                var totalMove = 0f
                                var transformed = false
                                var longPressFired = false
                                var pointerCount = 1
                                val slop = viewConfiguration.touchSlop
                                val longPressTimeout = viewConfiguration.longPressTimeoutMillis
                                var lastEventTime = down.uptimeMillis
                                while (true) {
                                    val remaining = (longPressTimeout - (lastEventTime - down.uptimeMillis))
                                        .coerceAtLeast(1L)
                                    val event = if (!longPressFired && !transformed && pointerCount == 1) {
                                        withTimeoutOrNull(remaining) { awaitPointerEvent() }
                                    } else {
                                        awaitPointerEvent()
                                    }
                                    if (event == null) {
                                        if (!longPressFired && !transformed && pointerCount == 1) {
                                            longPressFired = true
                                            val hit = hitNodeAt(downPos, layout, offset, scale)
                                            if (hit != null) {
                                                haptics.snap()
                                                detailNodeId = hit.id
                                            }
                                        }
                                        continue
                                    }
                                    val pressed = event.changes.filter { it.pressed }
                                    if (pressed.isEmpty()) break
                                    if (pressed.size >= 2) {
                                        pointerCount = pressed.size
                                        val zoom = event.calculateZoom()
                                        val pan = event.calculatePan()
                                        val centroid = event.calculateCentroid(useCurrent = true)
                                        val old = scale
                                        val next = (old * zoom).coerceIn(0.3f, 2.6f)
                                        if (zoom != 1f || pan != Offset.Zero) {
                                            val factor = next / old
                                            offset = (offset - centroid) * factor + centroid + pan
                                            scale = next
                                        }
                                        transformed = true
                                        event.changes.forEach { it.consume() }
                                    } else {
                                        val change = pressed.first()
                                        if (pointerCount != 1) {
                                            // 双指缩放抬起一根手指后，重置基准点，避免位置突跳
                                            pointerCount = 1
                                            lastPos = change.position
                                            lastEventTime = change.uptimeMillis
                                            continue
                                        }
                                        val delta = change.position - lastPos
                                        lastPos = change.position
                                        lastEventTime = change.uptimeMillis
                                        totalMove += delta.getDistance()
                                        if (totalMove > slop) {
                                            offset += delta
                                            change.consume()
                                            transformed = true
                                        }
                                    }
                                }
                                if (!transformed && !longPressFired) {
                                    val badge = hitBadgeAt(
                                        downPos, layout, offset, scale, badgeTouchRadius
                                    )
                                    if (badge != null) {
                                        haptics.tap()
                                        expanded = if (badge.id in expanded) {
                                            expanded - badge.id
                                        } else {
                                            expanded + badge.id
                                        }
                                        detailNodeId = null
                                    } else {
                                        detailNodeId = null
                                    }
                                }
                            }
                        }
                ) {
                    withTransform({
                        translate(offset.x, offset.y)
                        scale(scale, scale, Offset.Zero)
                    }) {
                        val edgeStroke = Stroke(width = 1.6.dp.toPx())
                        for (edge in layout.edges) {
                            val from = layout.nodeById[edge.fromId] ?: continue
                            val to = layout.nodeById[edge.toId] ?: continue
                            val start = Offset(from.x + from.width, from.y + from.height / 2f)
                            val end = Offset(to.x, to.y + to.height / 2f)
                            val midX = (start.x + end.x) / 2f
                            val path = Path().apply {
                                moveTo(start.x, start.y)
                                cubicTo(midX, start.y, midX, end.y, end.x, end.y)
                            }
                            drawPath(
                                path = path,
                                color = if (to.isFocus || from.isFocus) Blue.copy(alpha = 0.45f) else Line,
                                style = edgeStroke
                            )
                        }
                        val padH = 10.dp.toPx()
                        val padV = 8.dp.toPx()
                        val cornerRadius = CornerRadius(10.dp.toPx(), 10.dp.toPx())
                        for (node in layout.nodes) {
                            val bg = when {
                                node.isFocus -> Blue
                                node.isRoot -> BlueSoft
                                else -> Color.White
                            }
                            val border = when {
                                node.isFocus -> BlueDeep
                                node.isRoot -> Blue.copy(alpha = 0.6f)
                                else -> Line
                            }
                            drawRoundRect(
                                color = bg,
                                topLeft = Offset(node.x, node.y),
                                size = Size(node.width, node.height),
                                cornerRadius = cornerRadius
                            )
                            drawRoundRect(
                                color = border,
                                topLeft = Offset(node.x, node.y),
                                size = Size(node.width, node.height),
                                cornerRadius = cornerRadius,
                                style = Stroke(width = 1.2.dp.toPx())
                            )
                            drawText(
                                textLayoutResult = node.textLayout,
                                color = if (node.isFocus) Color.White else Ink,
                                topLeft = Offset(node.x + padH, node.y + padV)
                            )
                            if (node.childCount > 0) {
                                val cx = node.x + node.width
                                val cy = node.y + node.height / 2f
                                val r = 8.dp.toPx()
                                drawCircle(
                                    color = if (node.isFocus) Color.White else BlueSoft,
                                    radius = r,
                                    center = Offset(cx, cy)
                                )
                                drawCircle(
                                    color = Blue,
                                    radius = r,
                                    center = Offset(cx, cy),
                                    style = Stroke(width = 1.2.dp.toPx())
                                )
                                val arm = 3.2.dp.toPx()
                                drawLine(
                                    color = Blue,
                                    start = Offset(cx - arm, cy),
                                    end = Offset(cx + arm, cy),
                                    strokeWidth = 1.5.dp.toPx()
                                )
                                if (!node.expanded) {
                                    drawLine(
                                        color = Blue,
                                        start = Offset(cx, cy - arm),
                                        end = Offset(cx, cy + arm),
                                        strokeWidth = 1.5.dp.toPx()
                                    )
                                }
                            }
                        }
                    }
                }

                // 长按浮出的概念详情卡片：优先放在节点下方/上方，并限制在屏幕内
                detailNodeId?.let { id ->
                    val node = layout.nodeById[id]
                    val concept = tree.concepts[id]
                    if (node != null && concept != null) {
                        val panelWidth = 250.dp
                        val panelWidthPx = with(density) { panelWidth.toPx() }
                            .coerceAtMost(viewportW - with(density) { 24.dp.toPx() })
                        val margin = with(density) { 12.dp.toPx() }
                        val gap = with(density) { 10.dp.toPx() }
                        val estimateHeight = with(density) { 196.dp.toPx() }
                        val screenLeft = node.x * scale + offset.x
                        val screenRight = screenLeft + node.width * scale
                        val screenTop = node.y * scale + offset.y
                        val screenBottom = screenTop + node.height * scale
                        val panelX = ((screenLeft + screenRight) / 2f - panelWidthPx / 2f)
                            .coerceIn(
                                margin,
                                (viewportW - panelWidthPx - margin).coerceAtLeast(margin)
                            )
                        val spaceBelow = viewportH - screenBottom
                        val spaceAbove = screenTop
                        val placeBelow = spaceBelow >= estimateHeight + gap || spaceBelow >= spaceAbove
                        val rawY = if (placeBelow) {
                            screenBottom + gap
                        } else {
                            screenTop - gap - estimateHeight
                        }
                        val panelY = rawY.coerceIn(
                            margin,
                            (viewportH - estimateHeight - margin).coerceAtLeast(margin)
                        )
                        Column(
                            modifier = Modifier
                                .offset { IntOffset(panelX.roundToInt(), panelY.roundToInt()) }
                                .width(panelWidth)
                                .shadow(10.dp, RoundedCornerShape(14.dp))
                                .clip(RoundedCornerShape(14.dp))
                                .background(Color.White)
                                .border(1.dp, Line, RoundedCornerShape(14.dp))
                                .clickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = null,
                                    onClick = {}
                                )
                                .padding(horizontal = 14.dp, vertical = 12.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.Top
                            ) {
                                Column(Modifier.weight(1f)) {
                                    BasicText(
                                        text = concept.name,
                                        style = TextTitle,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    val meta = listOf(concept.kind, concept.chapter)
                                        .filter { it.isNotBlank() }
                                        .joinToString(" · ")
                                    if (meta.isNotBlank()) {
                                        Spacer(Modifier.height(2.dp))
                                        BasicText(
                                            text = meta,
                                            style = TextCaption,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                                Spacer(Modifier.width(8.dp))
                                Box(
                                    modifier = Modifier
                                        .size(24.dp)
                                        .clip(CircleShape)
                                        .background(Color(0xFFF2F5FA))
                                        .clickable(
                                            interactionSource = remember { MutableInteractionSource() },
                                            indication = null,
                                            onClick = {
                                                haptics.tap()
                                                detailNodeId = null
                                            }
                                        ),
                                    contentAlignment = Alignment.Center
                                ) {
                                    BasicText(
                                        text = "×",
                                        style = TextStyle(
                                            fontFamily = AppFont,
                                            fontSize = 14.sp,
                                            fontWeight = FontWeight.Medium,
                                            color = Ink2
                                        )
                                    )
                                }
                            }
                            if (concept.summary.isNotBlank()) {
                                Spacer(Modifier.height(8.dp))
                                BasicText(
                                    text = concept.summary,
                                    style = TextBodySmall,
                                    maxLines = 4,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Spacer(Modifier.height(10.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.End
                            ) {
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(BlueSoft)
                                        .clickable {
                                            haptics.tap()
                                            detailNodeId = null
                                            onOpenNode(KnowledgeNode.ConceptNode(id))
                                        }
                                        .padding(horizontal = 10.dp, vertical = 6.dp)
                                ) {
                                    BasicText(
                                        text = "查看完整详情",
                                        style = TextStyle(
                                            fontFamily = AppFont,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = BlueDeep
                                        )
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

@Composable
private fun MindMapButton(text: String, onClick: () -> Unit) {
    val haptics = rememberHaptics()
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(Color.White)
            .border(1.dp, Line, RoundedCornerShape(8.dp))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = {
                    haptics.tap()
                    onClick()
                }
            )
            .padding(horizontal = 12.dp, vertical = 6.dp)
    ) {
        BasicText(
            text = text,
            style = TextStyle(
                fontFamily = AppFont,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                color = Ink2
            )
        )
    }
}
