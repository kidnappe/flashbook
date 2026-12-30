package com.flashcard.app.ui

import android.os.SystemClock
import android.widget.Toast
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke as DrawStroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import android.util.Log
import com.flashcard.app.core.annotate.AnnotationRecord
import com.flashcard.app.core.annotate.AnnotationScope
import com.flashcard.app.core.annotate.AnnotationStore
import com.flashcard.app.core.annotate.InkSample
import com.flashcard.app.core.annotate.InkStrokeData
import kotlin.math.abs
import kotlin.math.hypot

/** 笔模式：仅大屏平板可开启 */
val LocalPenMode = staticCompositionLocalOf { false }

/** 是否显示已保存的笔迹（平板始终显示；手机由设置项控制） */
val LocalInkVisible = staticCompositionLocalOf { true }

/** 当前设备是否为大屏平板（smallestScreenWidthDp >= 600） */
val LocalIsTablet = staticCompositionLocalOf { false }

/** 标注仓库 */
val LocalAnnotationStore = staticCompositionLocalOf<AnnotationStore?> { null }

/** 笔会话（工具、颜色、粗细、撤销栈） */
val LocalPenSession = staticCompositionLocalOf<PenSession?> { null }

/**
 * 触控笔活动闸门：仅在笔尖实际接触屏幕书写期间（按下/移动刷新）短时间忽略手指触摸，
 * 避免持笔书写时手掌误触翻页、抛卡或切换挖空；笔仅悬停不刷新，保证手指可与笔共存。
 */
object StylusGate {
    private const val ACTIVE_WINDOW_MS = 400L

    @Volatile
    private var lastStylusAt: Long = 0L

    fun noteStylus() {
        lastStylusAt = SystemClock.elapsedRealtime()
    }

    fun isStylusActive(): Boolean =
        SystemClock.elapsedRealtime() - lastStylusAt < ACTIVE_WINDOW_MS
}

/** 手势（拖动/抛卡/翻页）是否应忽略本次按下：触控笔用于书写，笔接触期间的手指视为手掌 */
fun shouldIgnoreGestureDown(down: PointerInputChange, penMode: Boolean): Boolean {
    if (!penMode) return false
    return when (down.type) {
        PointerType.Stylus, PointerType.Eraser -> true
        PointerType.Touch -> StylusGate.isStylusActive()
        else -> false
    }
}

/** 轻点是否应忽略：允许触控笔轻点控件/卡片，只忽略笔尾橡皮与笔接触期间的手掌触摸 */
fun shouldIgnoreTapDown(down: PointerInputChange, penMode: Boolean): Boolean {
    if (!penMode) return false
    return when (down.type) {
        PointerType.Eraser -> true
        PointerType.Touch -> StylusGate.isStylusActive()
        else -> false
    }
}

/** 结构化卡片内的内容块（某一行/展开区域）在墨迹图层坐标系中的纵向位置 */
data class CardInkBlock(
    val key: String,
    val top: Float,
    val bottom: Float
) {
    val height: Float get() = bottom - top
}

private const val INK_BLOCK_SEP = "\u0001"

private fun inkBaseAnchor(anchor: String): String = anchor.substringBefore(INK_BLOCK_SEP)

private fun inkBlockKey(anchor: String): String =
    anchor.substringAfter(INK_BLOCK_SEP, "")

/**
 * 卡片墨迹锚点：由卡片内容（滚动位置、当前层级、结构块布局）写入，
 * 墨迹层据此把笔迹固定在内容坐标而非视口坐标，并做到逐层独立。
 * 结构化内容展开/收起时，各结构块位置变化会同步更新，笔迹随所属块移动。
 */
class CardInkAnchor {
    /** 当前层级键：根层为 ""，进入子层为 "L:<conceptId>" */
    var layerKey by mutableStateOf("")
    /** 当前内容竖向滚动偏移（px） */
    var scrollY by mutableIntStateOf(0)

    private var rootCoords: LayoutCoordinates? = null
    private val blockCoords = HashMap<String, LayoutCoordinates>()
    val blocks = mutableStateMapOf<String, CardInkBlock>()

    fun setRoot(coords: LayoutCoordinates) {
        if (rootCoords === coords) return
        rootCoords = coords
        blockCoords.keys.toList().forEach { refreshBlock(it) }
    }

    fun registerBlock(key: String, coords: LayoutCoordinates) {
        blockCoords[key] = coords
        refreshBlock(key)
    }

    fun unregisterBlock(key: String) {
        blockCoords.remove(key)
        blocks.remove(key)
    }

    private fun refreshBlock(key: String) {
        val coords = blockCoords[key] ?: return
        val root = rootCoords ?: return
        if (!coords.isAttached || !root.isAttached) return
        val pos = root.localPositionOf(coords, Offset.Zero)
        val next = CardInkBlock(key, pos.y, pos.y + coords.size.height)
        if (blocks[key] != next) blocks[key] = next
    }

    fun blocksForLayer(layerKey: String): List<CardInkBlock> {
        val prefix = if (layerKey.startsWith("L:")) "detail:" else "struct:"
        return blocks.values.filter { it.key.startsWith(prefix) }
    }

    /**
     * 按触点纵向位置选择所属结构块：
     * 落在块内选块；落在间隙优先归属下一个块（随下一个块一起下移）；末尾归属最后一个块。
     */
    fun blockKeyForY(layerKey: String, y: Float): String? {
        val list = blocksForLayer(layerKey)
        if (list.isEmpty()) return null
        val containing = list
            .filter { y >= it.top && y <= it.bottom }
            .minByOrNull { it.height }
        if (containing != null) return containing.key
        val next = list.filter { it.top >= y }.minByOrNull { it.top }
        if (next != null) return next.key
        return list.maxByOrNull { it.top }?.key
    }
}

val LocalCardInkAnchor = staticCompositionLocalOf<CardInkAnchor?> { null }

/** 将结构化内容块注册到卡片墨迹锚点，布局变化时自动更新位置 */
@Composable
fun Modifier.inkBlockAnchor(key: String): Modifier {
    val anchor = LocalCardInkAnchor.current
    val latestAnchor = rememberUpdatedState(anchor)
    DisposableEffect(key, anchor) {
        onDispose { anchor?.unregisterBlock(key) }
    }
    return onGloballyPositioned { coords ->
        latestAnchor.value?.registerBlock(key, coords)
    }
}

enum class PenTool(val label: String) {
    PEN("钢笔"),
    BALLPOINT("圆珠"),
    HIGHLIGHTER("荧光"),
    ERASER("橡皮")
}

sealed interface PenUndo {
    data class Added(val ids: List<String>) : PenUndo
    data class Erased(val records: List<AnnotationRecord>) : PenUndo
}

/** 笔模式会话状态，在卡片与阅读页之间共享 */
class PenSession(private val store: AnnotationStore) {
    var tool by mutableStateOf(PenTool.PEN)
        private set
    var color by mutableStateOf(Color(0xFF1F2937))
        private set
    var widthDp by mutableFloatStateOf(4f)
        private set
    var canUndo by mutableStateOf(false)
        private set

    private val undoStack = ArrayDeque<PenUndo>()

    val brushKind: String get() = brushKindFor(tool)

    fun brushKindFor(tool: PenTool): String = when (tool) {
        PenTool.HIGHLIGHTER -> AnnotationStore.BRUSH_HIGHLIGHTER
        PenTool.BALLPOINT -> AnnotationStore.BRUSH_BALLPOINT
        else -> AnnotationStore.BRUSH_PEN
    }

    fun widthsFor(tool: PenTool): List<Float> = when (tool) {
        PenTool.PEN, PenTool.BALLPOINT -> listOf(2.2f, 4f, 6.5f)
        PenTool.HIGHLIGHTER -> listOf(12f, 18f, 26f)
        PenTool.ERASER -> listOf(12f)
    }

    fun colorsFor(tool: PenTool): List<Color> = if (tool == PenTool.HIGHLIGHTER) {
        listOf(
            Color(0xFFFFD54F), Color(0xFFFF8A80), Color(0xFF81D4FA),
            Color(0xFFA5D6A7), Color(0xFFFFCC80)
        )
    } else {
        listOf(
            Color(0xFF1F2937), Color(0xFFE53935), Color(0xFF2F6BFF),
            Color(0xFF2E7D32), Color(0xFFF59E0B)
        )
    }

    fun selectTool(next: PenTool) {
        tool = next
        when (next) {
            PenTool.PEN -> {
                if (color.alpha < 0.9f) color = Color(0xFF1F2937)
                widthDp = 4f
            }

            PenTool.BALLPOINT -> {
                if (color.alpha < 0.9f) color = Color(0xFF1F2937)
                widthDp = 4f
            }

            PenTool.HIGHLIGHTER -> {
                color = Color(0x66FFD54F)
                widthDp = 18f
            }

            PenTool.ERASER -> widthDp = 12f
        }
    }

    fun selectColor(next: Color) {
        if (tool == PenTool.HIGHLIGHTER) {
            color = next.copy(alpha = 0.40f)
        } else if (tool != PenTool.ERASER) {
            color = next.copy(alpha = 1f)
        }
    }

    fun selectWidth(next: Float) {
        widthDp = next.coerceIn(1f, 48f)
    }

    fun pushUndo(op: PenUndo) {
        undoStack.addLast(op)
        canUndo = true
    }

    fun undo() {
        val op = undoStack.removeLastOrNull() ?: return
        when (op) {
            is PenUndo.Added -> store.softDelete(op.ids)
            is PenUndo.Erased -> store.restore(op.records)
        }
        canUndo = undoStack.isNotEmpty()
    }
}

private data class LiveInkPoint(
    val x: Float,
    val y: Float,
    val pressure: Float,
    val timeMs: Long
)

private data class LiveInkStyle(
    val tool: PenTool,
    val color: Color,
    val widthDp: Float
)

/** 刚落笔的本地笔画：等待仓库回读记录期间先在本地保持显示 */
private data class LocalInkStroke(
    val recordId: String?,
    val targetId: String,
    val layerKey: String,
    val blockKey: String?,
    val points: List<LiveInkPoint>,
    val color: Color,
    val widthPx: Float,
    val highlighter: Boolean,
    val layerW: Float,
    val layerH: Float
)

/**
 * 触控笔墨迹图层：包裹卡片/书页内容，并在其上方绘制已保存笔画与实时笔迹（Compose Canvas 自绘）。
 *
 * 关键点：pointerInput 挂在本层容器（内容与 Canvas 的共同父节点）上，而不是覆盖在同级卡片之上的独立节点，
 * 否则 Compose 命中测试会在顶层节点截断，导致卡片内控件与点击完全收不到事件。
 *
 * 输入策略（与控件/手势共存）：
 * - 触控笔轻点（位移未超过阈值）不落墨、不消费事件，控件点击/挖空/翻层/卡片点击照常生效；
 * - 触控笔移动超过阈值后才进入书写并消费事件，绘制笔画；
 * - 橡皮工具下，触控笔与手指都用于擦除（整笔命中删除），并消费事件避免误触其他控件；
 * - 手指默认不拦截；仅笔尖接触屏幕书写期间由 [StylusGate] 消费手指事件屏蔽手掌误触；
 * - 轻点未被内容消费时回调 [onBlankTap]（卡片翻面/切卡/出处）；
 * - 卡片通过 [cardInkAnchor] 提供当前层级与滚动偏移，笔迹按内容坐标固定、逐层独立。
 *
 * @param content 与墨迹共存的内容（卡片内容或书页内容），墨迹绘制在其上方
 */
@Composable
fun InkCanvasLayer(
    scope: String,
    targetId: String,
    anchor: String,
    blockIndex: Int,
    fallbackPage: Int,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    /** 是否可书写/擦除；关闭笔模式或手机端只读显示时为 false */
    interactive: Boolean = true,
    /** 卡片内容锚点（层级键 + 滚动偏移），书页墨迹传 null */
    cardInkAnchor: CardInkAnchor? = null,
    /** 轻点墨迹层且内容未消费时的回调（卡片用于翻面/切卡/出处） */
    onBlankTap: ((Offset) -> Unit)? = null,
    content: @Composable BoxScope.() -> Unit = {}
) {
    val store = LocalAnnotationStore.current
    val session = LocalPenSession.current
    if (!enabled || store == null || session == null) {
        Box(modifier = modifier.fillMaxSize(), content = content)
        return
    }
    val density = LocalDensity.current
    val context = LocalContext.current
    val viewConfiguration = LocalViewConfiguration.current
    var layerSize by remember { mutableStateOf(IntSize.Zero) }
    val latestLayerSize = rememberUpdatedState(layerSize)
    val latestOnBlankTap = rememberUpdatedState(onBlankTap)

    val isCard = scope == AnnotationScope.CARD
    val layerKey = if (isCard) (cardInkAnchor?.layerKey ?: anchor) else anchor
    val scrollY = if (isCard) (cardInkAnchor?.scrollY ?: 0) else 0
    val blockMap = if (isCard) cardInkAnchor?.blocks?.toMap().orEmpty() else emptyMap()

    // 图层自己订阅仓库变更，避免上层重组时序导致刚画的笔迹不显示
    val annotationRevision by store.revision.collectAsState()
    val inkRecords = remember(annotationRevision, scope, targetId, layerKey, store) {
        store.ink(scope, targetId).filter { rec ->
            if (scope == AnnotationScope.BOOK) {
                rec.anchor == anchor
            } else {
                inkBaseAnchor(rec.anchor) == layerKey
            }
        }
    }
    val strokes = remember(inkRecords, store) { inkRecords.map { store.strokeOf(it) } }

    var livePoints by remember { mutableStateOf<List<LiveInkPoint>>(emptyList()) }
    var liveStyle by remember { mutableStateOf<LiveInkStyle?>(null) }
    // 刚落笔但仓库尚未回读到记录的本地笔画：先本地显示，避免松笔瞬间“消失”
    var localStrokes by remember { mutableStateOf<List<LocalInkStroke>>(emptyList()) }
    fun drawnIds(records: List<AnnotationRecord>, list: List<InkStrokeData?>): Set<String> {
        val ids = HashSet<String>()
        records.forEachIndexed { index, rec ->
            if (list.getOrNull(index) != null) ids += rec.id
        }
        return ids
    }
    val pendingLocal = remember(localStrokes, inkRecords, strokes, targetId, layerKey) {
        val ids = drawnIds(inkRecords, strokes)
        localStrokes.filter {
            it.targetId == targetId && it.layerKey == layerKey &&
                (it.recordId == null || it.recordId !in ids)
        }
    }
    // 仅当记录已落库且可解码时移除本地回显；切换层级/滚动时保留本地笔画，避免来回切换后笔迹消失
    LaunchedEffect(annotationRevision, scope, targetId, store) {
        if (localStrokes.isNotEmpty()) {
            val drawn = store.ink(scope, targetId)
                .filter { store.strokeOf(it) != null }
                .map { it.id }
                .toSet()
            if (drawn.isNotEmpty()) {
                localStrokes = localStrokes.filter {
                    it.targetId == targetId && (it.recordId == null || it.recordId !in drawn)
                }
            }
        }
    }

    // 提示去重：同一错误 5 秒内只弹一次，避免连续书写时刷屏
    var lastToastMsg by remember { mutableStateOf("") }
    var lastToastAt by remember { mutableStateOf(0L) }
    fun notifyOnce(msg: String) {
        val now = SystemClock.elapsedRealtime()
        if (msg == lastToastMsg && now - lastToastAt < 5000L) return
        lastToastMsg = msg
        lastToastAt = now
        Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
    }

    // 读取最新层级与滚动（避免 pointerInput 闭包捕获旧值）
    fun currentLayerKey(): String =
        if (scope == AnnotationScope.CARD) (cardInkAnchor?.layerKey ?: anchor) else anchor

    fun currentScrollY(): Int =
        if (scope == AnnotationScope.CARD) (cardInkAnchor?.scrollY ?: 0) else 0

    fun eraseAt(pos: Offset) {
        val size = latestLayerSize.value
        val w = size.width.toFloat()
        val h = size.height.toFloat()
        if (w <= 0f || h <= 0f) return
        // 每次擦除都读取最新记录，避免捕获旧列表导致新笔画擦不掉
        val key = currentLayerKey()
        val scroll = currentScrollY().toFloat()
        val fresh = store.ink(scope, targetId).filter { rec ->
            if (scope == AnnotationScope.BOOK) rec.anchor == anchor else inkBaseAnchor(rec.anchor) == key
        }
        val blocksNow = cardInkAnchor?.blocks?.toMap().orEmpty()
        val threshold = with(density) { 16.dp.toPx() }
        val hits = ArrayList<AnnotationRecord>()
        for (record in fresh) {
            val stroke = store.strokeOf(record) ?: continue
            val blockKey = inkBlockKey(record.anchor)
            if (blockKey.isNotEmpty() && isCard) {
                val block = blocksNow[blockKey] ?: continue
                if (pos.y > block.bottom) continue
                val scale = if (record.layerW > 0f) record.layerW / w else 1f
                val sx = pos.x * scale
                val sy = (pos.y - block.top) * scale
                val hitThreshold = threshold * scale
                if (strokeHit(stroke, sx, sy, hitThreshold)) hits += record
                continue
            }
            val lw = if (record.layerW > 0f) record.layerW else w
            val lh = if (record.layerH > 0f) record.layerH else h
            val sx = pos.x * (lw / w)
            val sy = (pos.y + scroll) * (lh / h)
            val hitThreshold = threshold * maxOf(lw / w, lh / h)
            if (strokeHit(stroke, sx, sy, hitThreshold)) hits += record
        }
        if (hits.isNotEmpty()) {
            store.softDelete(hits.map { it.id })
            session.pushUndo(PenUndo.Erased(hits))
        }
    }

    fun persistStroke(
        style: LiveInkStyle,
        points: List<LiveInkPoint>,
        storedAnchor: String
    ): Result<AnnotationRecord?> {
        val size = latestLayerSize.value
        val w = size.width.toFloat()
        val h = size.height.toFloat()
        if (w <= 0f || h <= 0f || points.isEmpty()) return Result.success(null)
        val result = runCatching {
            // 清洗采样：去掉非有限值，时间非递减，去掉与上一点完全重复的 (x, y, time)
            val clean = ArrayList<InkSample>(points.size + 1)
            val baseTime = points.first().timeMs
            var prevElapsed = 0L
            for (p in points) {
                if (!p.x.isFinite() || !p.y.isFinite() || !p.pressure.isFinite()) continue
                val elapsed = (p.timeMs - baseTime).coerceAtLeast(0L)
                    .let { if (it < prevElapsed) prevElapsed else it }
                prevElapsed = elapsed
                val sample = InkSample(p.x, p.y, p.pressure.coerceIn(0f, 1f), elapsed)
                val prev = clean.lastOrNull()
                if (prev != null && prev.x == sample.x && prev.y == sample.y &&
                    prev.timeMs == sample.timeMs
                ) continue
                clean += sample
            }
            if (clean.isEmpty()) return@runCatching null
            if (clean.size == 1) {
                val p = clean[0]
                clean += p.copy(timeMs = p.timeMs + 1)
            }
            val sizePx = with(density) { style.widthDp.dp.toPx() }
            store.addInkStroke(
                scope = scope,
                targetId = targetId,
                anchor = storedAnchor,
                blockIndex = blockIndex,
                fallbackPage = fallbackPage,
                samples = clean,
                brushKind = session.brushKindFor(style.tool),
                colorArgb = style.color.toArgb(),
                brushSize = sizePx,
                brushEpsilon = 0.01f,
                layerW = w,
                layerH = h
            )
        }
        result.exceptionOrNull()?.let {
            Log.e("InkCanvasLayer", "笔迹保存失败 scope=$scope target=$targetId", it)
        }
        val record = result.getOrNull()
        if (record != null) session.pushUndo(PenUndo.Added(listOf(record.id)))
        return result
    }

    val tapSlop = viewConfiguration.touchSlop

    val inputModifier = if (interactive) {
        Modifier.pointerInput(scope, targetId, anchor, blockIndex, fallbackPage) {
            awaitPointerEventScope {
                var activePointer: PointerId? = null
                var downPos = Offset.Zero
                var strokeActive = false
                while (true) {
                    val event = awaitPointerEvent(PointerEventPass.Initial)
                    val erasing = session.tool == PenTool.ERASER
                    for (change in event.changes) {
                        val type = change.type
                        val isStylus = type == PointerType.Stylus
                        val isTouch = type == PointerType.Touch
                        val isEraserPointer = type == PointerType.Eraser
                        // 仅在笔尖实际接触屏幕时刷新防误触闸门（悬停不刷新，保证手指可用）
                        if (isStylus && change.pressed) {
                            StylusGate.noteStylus()
                        }
                        // 笔尾橡皮，或橡皮工具下的触控笔/手指：整笔擦除并消费事件
                        if (isEraserPointer || (erasing && (isStylus || isTouch))) {
                            if (change.pressed) {
                                eraseAt(change.position)
                                change.consume()
                            }
                            if (activePointer == change.id) {
                                activePointer = null
                                strokeActive = false
                                liveStyle = null
                                livePoints = emptyList()
                            }
                            continue
                        }
                        // 手指、鼠标不进入墨迹；仅在笔书写期间消费触摸，屏蔽手掌误触
                        if (!isStylus) {
                            if (change.pressed && StylusGate.isStylusActive()) change.consume()
                            continue
                        }
                        // 以下是触控笔事件
                        if (!change.pressed) {
                            if (activePointer == change.id) {
                                activePointer = null
                                val style = liveStyle
                                val points = livePoints
                                val movedEnough = strokeActive ||
                                    hypot(
                                        change.position.x - downPos.x,
                                        change.position.y - downPos.y
                                    ) > tapSlop
                                liveStyle = null
                                livePoints = emptyList()
                                strokeActive = false
                                if (movedEnough && style != null && points.isNotEmpty()) {
                                    change.consume()
                                    val size = latestLayerSize.value
                                    val w = size.width.toFloat()
                                    val h = size.height.toFloat()
                                    if (w > 0f && h > 0f) {
                                        val layer = currentLayerKey()
                                        // 结构化卡片：把笔画归到触点所在结构块，坐标存为块内相对坐标，
                                        // 这样展开/收起或滚动导致块位移时，笔迹会随块一起移动。
                                        val avgY = points.sumOf { it.y.toDouble() }.toFloat() / points.size
                                        val blockKey = if (isCard) {
                                            cardInkAnchor?.blockKeyForY(layer, avgY)
                                        } else {
                                            null
                                        }
                                        val block = blockKey?.let { cardInkAnchor?.blocks?.get(it) }
                                        val storedAnchor = if (block != null) {
                                            layer + INK_BLOCK_SEP + block.key
                                        } else {
                                            layer
                                        }
                                        val storedPoints = if (block != null) {
                                            points.map { it.copy(y = it.y - block.top) }
                                        } else {
                                            val scroll = currentScrollY().toFloat()
                                            if (scroll != 0f) points.map { it.copy(y = it.y + scroll) } else points
                                        }
                                        val widthPx = with(density) { style.widthDp.dp.toPx() }
                                        val local = LocalInkStroke(
                                            recordId = null,
                                            targetId = targetId,
                                            layerKey = layer,
                                            blockKey = block?.key,
                                            points = storedPoints,
                                            color = style.color,
                                            widthPx = widthPx,
                                            highlighter = style.tool == PenTool.HIGHLIGHTER,
                                            layerW = w,
                                            layerH = h
                                        )
                                        // 先本地显示，等待仓库回读记录后再由记录渲染接管
                                        localStrokes = localStrokes + local
                                        val result = persistStroke(style, storedPoints, storedAnchor)
                                        val record = result.getOrNull()
                                        if (record != null) {
                                            localStrokes = localStrokes.map {
                                                if (it === local) it.copy(recordId = record.id) else it
                                            }
                                            val stored = store.ink(scope, targetId).firstOrNull { it.id == record.id }
                                            if (stored == null) {
                                                notifyOnce("笔迹已写入但未读回（scope=$scope, target=$targetId）")
                                            } else if (store.strokeOf(stored) == null) {
                                                notifyOnce("笔迹解码失败，无法显示")
                                            }
                                        } else {
                                            val err = result.exceptionOrNull()
                                            val msg = err?.let { "${it.javaClass.simpleName}: ${it.message}" } ?: "编码返回空"
                                            notifyOnce("笔迹保存失败：$msg")
                                        }
                                    }
                                }
                                // 未达到书写阈值：视为轻点，不落墨、不消费，事件继续传给控件/卡片
                                continue
                            }
                            continue
                        }
                        // 触控笔按下/移动
                        val current = activePointer
                        if (current == null) {
                            activePointer = change.id
                            downPos = change.position
                            strokeActive = false
                            liveStyle = LiveInkStyle(session.tool, session.color, session.widthDp)
                            livePoints = listOf(
                                LiveInkPoint(
                                    change.position.x,
                                    change.position.y,
                                    change.pressure,
                                    change.uptimeMillis
                                )
                            )
                            // 按下时不消费，便于轻点命中控件；移动超过阈值后再消费
                        } else if (current == change.id) {
                            livePoints = livePoints + LiveInkPoint(
                                change.position.x,
                                change.position.y,
                                change.pressure,
                                change.uptimeMillis
                            )
                            if (!strokeActive &&
                                hypot(change.position.x - downPos.x, change.position.y - downPos.y) > tapSlop
                            ) {
                                strokeActive = true
                            }
                            if (strokeActive) change.consume()
                        } else if (isTouch) {
                            // 已有书写指针时另一根手指视为手掌
                            change.consume()
                        }
                    }
                }
            }
        }
    } else {
        Modifier
    }

    // 轻点检测：挂在父节点 Main 阶段，子控件会先处理并消费事件；未被消费才视为卡片空白点击
    val tapModifier = if (interactive && onBlankTap != null) {
        Modifier.pointerInput(scope, targetId, anchor, blockIndex, fallbackPage) {
            awaitPointerEventScope {
                var tapId: PointerId? = null
                var tapDown = Offset.Zero
                var moved = false
                while (true) {
                    val event = awaitPointerEvent(PointerEventPass.Main)
                    if (session.tool == PenTool.ERASER) {
                        tapId = null
                        continue
                    }
                    for (change in event.changes) {
                        if (change.type == PointerType.Eraser) continue
                        if (change.type == PointerType.Touch && StylusGate.isStylusActive()) {
                            if (tapId == change.id) tapId = null
                            continue
                        }
                        if (change.pressed) {
                            if (tapId == null) {
                                tapId = change.id
                                tapDown = change.position
                                moved = false
                            } else if (tapId == change.id &&
                                hypot(change.position.x - tapDown.x, change.position.y - tapDown.y) > tapSlop
                            ) {
                                moved = true
                            }
                        } else if (tapId == change.id) {
                            val wasMoved = moved ||
                                hypot(change.position.x - tapDown.x, change.position.y - tapDown.y) > tapSlop
                            tapId = null
                            if (!wasMoved && !change.isConsumed) {
                                latestOnBlankTap.value?.invoke(change.position)
                            }
                        }
                    }
                }
            }
        }
    } else {
        Modifier
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .onGloballyPositioned { if (isCard) cardInkAnchor?.setRoot(it) }
            .onSizeChanged { layerSize = it }
            .then(inputModifier)
            .then(tapModifier)
    ) {
        content()
        Canvas(Modifier.matchParentSize()) {
            val w = size.width
            val h = size.height
            if (w <= 0f || h <= 0f) return@Canvas
            // 已保存笔画：按存储时的图层尺寸缩放到当前图层（跨设备同步时自动缩放），并减去内容滚动偏移
            val scroll = scrollY.toFloat()
            inkRecords.forEachIndexed { index, record ->
                val stroke = strokes.getOrNull(index) ?: return@forEachIndexed
                val blockKey = inkBlockKey(record.anchor)
                if (blockKey.isNotEmpty() && isCard) {
                    val block = blockMap[blockKey] ?: return@forEachIndexed
                    val bottom = block.bottom
                    if (bottom <= 0f) return@forEachIndexed
                    val scale = if (record.layerW > 0f) w / record.layerW else 1f
                    clipRect(left = 0f, top = 0f, right = w, bottom = bottom) {
                        drawInkStrokeTransformed(
                            stroke = stroke,
                            record = record,
                            sx = scale,
                            sy = scale,
                            xOffset = 0f,
                            yOffset = block.top
                        )
                    }
                } else {
                    drawInkStroke(stroke, record, w, h, scroll)
                }
            }
            // 刚落笔、等待仓库回读的本地笔画
            pendingLocal.forEach { local ->
                val scale = if (local.layerW > 0f) w / local.layerW else 1f
                val blockKey = local.blockKey
                if (blockKey != null && isCard) {
                    val block = blockMap[blockKey] ?: return@forEach
                    val bottom = block.bottom
                    if (bottom <= 0f) return@forEach
                    clipRect(left = 0f, top = 0f, right = w, bottom = bottom) {
                        drawPointStroke(
                            points = local.points,
                            color = local.color,
                            baseWidth = local.widthPx * scale,
                            highlighter = local.highlighter,
                            layerW = local.layerW,
                            layerH = local.layerW,
                            w = w,
                            h = w,
                            scrollY = -block.top
                        )
                    }
                } else {
                    drawPointStroke(
                        points = local.points,
                        color = local.color,
                        baseWidth = local.widthPx * scale,
                        highlighter = local.highlighter,
                        layerW = local.layerW,
                        layerH = local.layerH,
                        w = w,
                        h = h,
                        scrollY = scroll
                    )
                }
            }
            // 实时笔迹（湿墨）：按压力调整线宽，与干墨风格一致（视口坐标，不减滚动）
            val style = liveStyle
            val points = livePoints
            if (style != null && points.isNotEmpty()) {
                drawPointStroke(
                    points = points,
                    color = style.color,
                    baseWidth = with(density) { style.widthDp.dp.toPx() },
                    highlighter = style.tool == PenTool.HIGHLIGHTER,
                    layerW = 0f,
                    layerH = 0f,
                    w = w,
                    h = h,
                    scrollY = 0f
                )
            }
        }
    }
}

/** 绘制点序列笔画（本地待落库笔画与实时湿墨共用），按压力调整线宽 */
private fun DrawScope.drawPointStroke(
    points: List<LiveInkPoint>,
    color: Color,
    baseWidth: Float,
    highlighter: Boolean,
    layerW: Float,
    layerH: Float,
    w: Float,
    h: Float,
    scrollY: Float = 0f
) {
    if (points.isEmpty()) return
    val sx = if (layerW > 0f && w > 0f) w / layerW else 1f
    val sy = if (layerH > 0f && h > 0f) h / layerH else 1f
    if (points.size == 1) {
        val p = points[0]
        val radius = baseWidth * 0.5f * (0.35f + 0.65f * p.pressure.coerceIn(0f, 1f))
        drawCircle(color = color, radius = radius, center = Offset(p.x * sx, p.y * sy - scrollY))
        return
    }
    if (highlighter) {
        val path = Path()
        points.forEachIndexed { i, p ->
            val x = p.x * sx
            val y = p.y * sy - scrollY
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        drawPath(
            path = path,
            color = color,
            style = DrawStroke(width = baseWidth, cap = StrokeCap.Round, join = StrokeJoin.Round)
        )
        return
    }
    for (i in 1 until points.size) {
        val a = points[i - 1]
        val b = points[i]
        val pressure = ((a.pressure + b.pressure) * 0.5f).coerceIn(0f, 1f)
        drawLine(
            color = color,
            start = Offset(a.x * sx, a.y * sy - scrollY),
            end = Offset(b.x * sx, b.y * sy - scrollY),
            strokeWidth = baseWidth * (0.35f + 0.65f * pressure),
            cap = StrokeCap.Round
        )
    }
}

/** 绘制一条已保存笔画：坐标从存储图层尺寸缩放到当前图层尺寸 */
private fun DrawScope.drawInkStroke(
    stroke: InkStrokeData,
    record: AnnotationRecord,
    w: Float,
    h: Float,
    scrollY: Float = 0f
) {
    val lw = if (record.layerW > 0f) record.layerW else w
    val lh = if (record.layerH > 0f) record.layerH else h
    if (lw <= 0f || lh <= 0f) return
    drawInkStrokeTransformed(
        stroke = stroke,
        record = record,
        sx = w / lw,
        sy = h / lh,
        xOffset = 0f,
        yOffset = -scrollY
    )
}

/** 按给定变换绘制一条已保存笔画（用于结构块相对坐标） */
private fun DrawScope.drawInkStrokeTransformed(
    stroke: InkStrokeData,
    record: AnnotationRecord,
    sx: Float,
    sy: Float,
    xOffset: Float,
    yOffset: Float
) {
    val samples = stroke.samples
    val count = samples.size
    if (count <= 0) return
    val color = Color(record.colorArgb)
    val baseWidth = (if (record.brushSize > 0f) record.brushSize else 8f) * ((sx + sy) / 2f)
    // 荧光笔与半透明颜色用整条路径一次绘制，避免分段叠加变深
    val asPath = record.brushKind == AnnotationStore.BRUSH_HIGHLIGHTER || color.alpha < 0.99f
    if (asPath) {
        if (count == 1) {
            val p = samples[0]
            drawCircle(
                color = color,
                radius = baseWidth * 0.5f,
                center = Offset(xOffset + p.x * sx, yOffset + p.y * sy)
            )
            return
        }
        val path = Path()
        for (i in 0 until count) {
            val p = samples[i]
            val x = xOffset + p.x * sx
            val y = yOffset + p.y * sy
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        drawPath(
            path = path,
            color = color,
            style = DrawStroke(width = baseWidth, cap = StrokeCap.Round, join = StrokeJoin.Round)
        )
        return
    }
    if (count == 1) {
        val p = samples[0]
        drawCircle(
            color = color,
            radius = baseWidth * 0.5f * (0.35f + 0.65f * p.pressure.coerceIn(0f, 1f)),
            center = Offset(xOffset + p.x * sx, yOffset + p.y * sy)
        )
        return
    }
    for (i in 1 until count) {
        val a = samples[i - 1]
        val b = samples[i]
        val pressure = ((a.pressure + b.pressure) * 0.5f).coerceIn(0f, 1f)
        drawLine(
            color = color,
            start = Offset(xOffset + a.x * sx, yOffset + a.y * sy),
            end = Offset(xOffset + b.x * sx, yOffset + b.y * sy),
            strokeWidth = baseWidth * (0.35f + 0.65f * pressure),
            cap = StrokeCap.Round
        )
    }
}

/** 笔画命中检测：到折线任一段的距离在阈值内即整笔命中 */
private fun strokeHit(stroke: InkStrokeData, x: Float, y: Float, threshold: Float): Boolean {
    val samples = stroke.samples
    val count = samples.size
    if (count <= 0) return false
    if (count == 1) {
        val p = samples[0]
        return hypot(p.x - x, p.y - y) <= threshold
    }
    var prev = samples[0]
    for (i in 1 until count) {
        val cur = samples[i]
        if (distanceToSegment(x, y, prev.x, prev.y, cur.x, cur.y) <= threshold) return true
        prev = cur
    }
    return false
}

private fun distanceToSegment(px: Float, py: Float, ax: Float, ay: Float, bx: Float, by: Float): Float {
    val dx = bx - ax
    val dy = by - ay
    val lenSq = dx * dx + dy * dy
    if (lenSq <= 1e-6f) return hypot(px - ax, py - ay)
    val t = (((px - ax) * dx + (py - ay) * dy) / lenSq).coerceIn(0f, 1f)
    return hypot(px - (ax + t * dx), py - (ay + t * dy))
}

/**
 * 竖向悬浮工具栏：拖拽手柄、笔类型（钢笔/圆珠/荧光/橡皮）、粗细、颜色、撤销。
 * 通过 [onDrag] 由外层在整个页面范围内移动。
 */
@Composable
fun PenToolbar(
    session: PenSession,
    onDrag: (dx: Float, dy: Float) -> Unit,
    modifier: Modifier = Modifier
) {
    val haptics = rememberHaptics()
    val colors = session.colorsFor(session.tool)
    val widths = session.widthsFor(session.tool)
    val currentOnDrag by rememberUpdatedState(onDrag)

    Column(
        modifier = modifier
            .clip(RoundedCornerShape(26.dp))
            .background(Color(0xF21F2937))
            .padding(horizontal = 5.dp, vertical = 7.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        // 拖拽手柄
        Box(
            modifier = Modifier
                .size(width = 32.dp, height = 22.dp)
                .clip(RoundedCornerShape(8.dp))
                .pointerInput(Unit) {
                    detectDragGestures { change, dragAmount ->
                        change.consume()
                        currentOnDrag(dragAmount.x, dragAmount.y)
                    }
                },
            contentAlignment = Alignment.Center
        ) {
            Canvas(Modifier.size(width = 14.dp, height = 10.dp)) {
                val radius = 1.4.dp.toPx()
                for (row in 0..2) {
                    for (col in 0..1) {
                        drawCircle(
                            color = Color(0x99FFFFFF),
                            radius = radius,
                            center = Offset(
                                size.width * (0.3f + 0.4f * col),
                                size.height * (0.2f + 0.3f * row)
                            )
                        )
                    }
                }
            }
        }
        // 笔类型
        PenTool.entries.forEach { tool ->
            val selected = session.tool == tool
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .background(if (selected) Color(0xFF3B82F6) else Color.Transparent)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {
                            haptics.tap()
                            session.selectTool(tool)
                        }
                    )
                    .padding(horizontal = 7.dp, vertical = 5.dp),
                contentAlignment = Alignment.Center
            ) {
                BasicText(
                    text = tool.label,
                    style = TextStyle(
                        fontFamily = AppFont,
                        fontSize = 11.sp,
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                        color = Color.White
                    )
                )
            }
        }
        if (session.tool != PenTool.ERASER) {
            Box(Modifier.width(30.dp).height(1.dp).background(Color(0x33FFFFFF)))
            // 粗细：选中项蓝底白点，未选中为浅灰半透明底
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                widths.forEach { width ->
                    val selected = abs(session.widthDp - width) < 0.01f
                    Box(
                        modifier = Modifier
                            .size(22.dp)
                            .clip(CircleShape)
                            .background(if (selected) Color(0xFF3B82F6) else Color(0x1FFFFFFF))
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                                onClick = {
                                    haptics.tap()
                                    session.selectWidth(width)
                                }
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Canvas(Modifier.size(16.dp)) {
                            val dotRadius = when {
                                width <= 3f -> 2.2.dp.toPx()
                                width <= 5f -> 3.6.dp.toPx()
                                width <= 14f -> 5.2.dp.toPx()
                                else -> 6.6.dp.toPx()
                            }
                            drawCircle(
                                color = if (selected) Color.White else Color(0x99FFFFFF),
                                radius = dotRadius
                            )
                        }
                    }
                }
            }
            // 颜色（两列排布，节省竖向高度）
            Column(
                verticalArrangement = Arrangement.spacedBy(4.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                colors.chunked(2).forEach { rowColors ->
                    Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                        rowColors.forEach { color ->
                            val selected = session.color.red == color.red &&
                                session.color.green == color.green &&
                                session.color.blue == color.blue
                            Box(
                                modifier = Modifier
                                    .size(22.dp)
                                    .clip(CircleShape)
                                    .background(if (selected) Color.White else Color.Transparent)
                                    .clickable(
                                        interactionSource = remember { MutableInteractionSource() },
                                        indication = null,
                                        onClick = {
                                            haptics.tap()
                                            session.selectColor(color)
                                        }
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                Box(
                                    Modifier
                                        .size(14.dp)
                                        .clip(CircleShape)
                                        .background(color)
                                )
                            }
                        }
                        if (rowColors.size == 1) Spacer(Modifier.size(22.dp))
                    }
                }
            }
        }
        Box(Modifier.width(30.dp).height(1.dp).background(Color(0x33FFFFFF)))
        // 撤销
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(10.dp))
                .background(if (session.canUndo) Color(0xFF374151) else Color.Transparent)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    enabled = session.canUndo,
                    onClick = {
                        haptics.tap()
                        session.undo()
                    }
                )
                .padding(horizontal = 7.dp, vertical = 5.dp),
            contentAlignment = Alignment.Center
        ) {
            BasicText(
                text = "撤销",
                style = TextStyle(
                    fontFamily = AppFont,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium,
                    color = if (session.canUndo) Color.White else Color(0x66FFFFFF)
                )
            )
        }
    }
}

/** 卡片页右上角的「笔」开关按钮 */
@Composable
fun PenModeToggleButton(active: Boolean, onClick: () -> Unit) {
    val haptics = rememberHaptics()
    Box(
        modifier = Modifier
            .size(32.dp)
            .clip(RoundedCornerShape(9.dp))
            .background(if (active) Blue else Color.White)
            .border(1.dp, if (active) Blue else Line, RoundedCornerShape(9.dp))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = {
                    haptics.tap()
                    onClick()
                }
            ),
        contentAlignment = Alignment.Center
    ) {
        BasicText(
            text = "笔",
            style = TextStyle(
                fontFamily = AppFont,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                color = if (active) Color.White else Ink
            )
        )
    }
}
