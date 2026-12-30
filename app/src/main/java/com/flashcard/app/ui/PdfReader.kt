package com.flashcard.app.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color as AndroidColor
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.Closeable
import java.io.File
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

data class PdfPageInfo(val width: Float, val height: Float, val printed: Int)

data class PdfBlockTarget(val page: Int, val norm: List<Float>)

data class PdfAnchorIndex(
    val pageCount: Int,
    val pages: Map<Int, PdfPageInfo>,
    val blocks: Map<String, PdfBlockTarget>
) {
    fun resolve(anchor: String?, pageLabel: String?): Pair<Int, List<Float>?>? {
        if (!anchor.isNullOrEmpty()) {
            blocks[anchor]?.let { return it.page to it.norm }
        }
        val printed = Regex("p\\.(\\d+)").find(pageLabel.orEmpty())
            ?.groupValues?.get(1)?.toIntOrNull() ?: return null
        // 先找同印刷页的任意块定位高亮矩形
        blocks.values.firstOrNull { target ->
            pages[target.page]?.printed == printed
        }?.let { return it.page to it.norm }
        val pageNo = pages.entries.firstOrNull { it.value.printed == printed }?.key
            ?: pages.entries.firstOrNull { it.value.printed >= printed }?.key
            ?: printed
        return pageNo.coerceIn(1, pageCount) to null
    }
}

object PdfBookRepository {
    private const val ROOT = "content"
    private const val PREF_NAME = "pdf_reader"

    private fun packPath(bookId: String, suffix: String) =
        "books/$bookId/pdf/${bookId}$suffix"

    private fun localFile(context: Context, relative: String) =
        File(File(context.filesDir, ROOT), relative)

    private fun assetExists(context: Context, relative: String): Boolean = runCatching {
        context.assets.open("$ROOT/$relative").use { true }
    }.getOrDefault(false)

    private fun exists(context: Context, relative: String): Boolean {
        val local = localFile(context, relative)
        return (local.exists() && local.length() > 0) || assetExists(context, relative)
    }

    fun hasPdf(context: Context, bookId: String): Boolean =
        exists(context, packPath(bookId, ".pdf")) &&
            exists(context, packPath(bookId, "_index.json"))

    fun loadIndex(context: Context, bookId: String): PdfAnchorIndex? {
        val relative = packPath(bookId, "_index.json")
        if (!exists(context, relative)) return null
        return runCatching {
            val local = localFile(context, relative)
            val text = if (local.exists() && local.length() > 0) {
                local.readText(Charsets.UTF_8)
            } else {
                context.assets.open("$ROOT/$relative")
                    .bufferedReader(Charsets.UTF_8).use { it.readText() }
            }
            val root = JSONObject(text)
            val pagesObj = root.optJSONObject("pages") ?: JSONObject()
            val pages = HashMap<Int, PdfPageInfo>()
            val pageKeys = pagesObj.keys()
            while (pageKeys.hasNext()) {
                val key = pageKeys.next()
                val pageNo = key.toIntOrNull() ?: continue
                val p = pagesObj.optJSONObject(key) ?: continue
                pages[pageNo] = PdfPageInfo(
                    width = p.optDouble("width", 0.0).toFloat(),
                    height = p.optDouble("height", 0.0).toFloat(),
                    printed = p.optInt("printed", pageNo)
                )
            }
            val blocksObj = root.optJSONObject("blocks") ?: JSONObject()
            val blocks = HashMap<String, PdfBlockTarget>()
            val blockKeys = blocksObj.keys()
            while (blockKeys.hasNext()) {
                val key = blockKeys.next()
                val b = blocksObj.optJSONObject(key) ?: continue
                val arr = b.optJSONArray("norm") ?: continue
                if (arr.length() < 4) continue
                val norm = List(4) { arr.optDouble(it).toFloat() }
                blocks[key] = PdfBlockTarget(
                    page = b.optInt("page", 1),
                    norm = norm
                )
            }
            PdfAnchorIndex(
                pageCount = root.optInt("pageCount", 0),
                pages = pages,
                blocks = blocks
            )
        }.getOrNull()
    }

    fun ensurePdfFile(context: Context, bookId: String): File? {
        val relative = packPath(bookId, ".pdf")
        val local = localFile(context, relative)
        if (local.exists() && local.length() > 0) return local
        val asset = "$ROOT/$relative"
        if (!assetExists(context, relative)) return null
        val dir = File(context.cacheDir, "pdf").apply { mkdirs() }
        val target = File(dir, "$bookId.pdf")
        val expected = runCatching {
            context.assets.openFd(asset).use { it.length }
        }.getOrNull()
        if (target.exists() && target.length() > 0 && (expected == null || target.length() == expected)) {
            return target
        }
        if (target.exists() && target.length() > 0) return target
        return runCatching {
            context.assets.open(asset).use { input ->
                target.outputStream().use { output -> input.copyTo(output) }
            }
            target
        }.getOrNull()
    }

    fun loadPage(context: Context, bookId: String): Int =
        context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE).getInt("page_$bookId", 0)

    fun savePage(context: Context, bookId: String, page: Int) {
        context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            .edit().putInt("page_$bookId", page).apply()
    }
}

class PdfPageRenderer(private val file: File) : Closeable {
    private val pfd = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
    private val renderer = PdfRenderer(pfd)

    val pageCount: Int get() = renderer.pageCount

    @Synchronized
    fun renderPage(index: Int, targetWidth: Int): Bitmap {
        val safeIndex = index.coerceIn(0, renderer.pageCount - 1)
        renderer.openPage(safeIndex).use { page ->
            val width = targetWidth.coerceAtLeast(360)
            val height = (width * page.height / page.width.toFloat()).roundToInt().coerceAtLeast(1)
            val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
            bitmap.eraseColor(AndroidColor.WHITE)
            page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
            return bitmap
        }
    }

    @Synchronized
    override fun close() {
        runCatching { renderer.close() }
        runCatching { pfd.close() }
    }
}

@Composable
fun PdfReaderContent(
    bookId: String,
    index: PdfAnchorIndex,
    pageNumber: Int,
    highlightNorm: List<Float>?,
    highlightNonce: Int,
    onPageChange: (Int) -> Unit,
    onToggleChrome: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val pageCount = index.pageCount.coerceAtLeast(1)

    var renderer by remember(bookId) { mutableStateOf<PdfPageRenderer?>(null) }
    var loadError by remember(bookId) { mutableStateOf<String?>(null) }
    DisposableEffect(bookId) {
        onDispose { renderer?.close() }
    }
    LaunchedEffect(bookId) {
        val opened = withContext(Dispatchers.IO) {
            runCatching {
                val file = PdfBookRepository.ensurePdfFile(context, bookId)
                    ?: error("未找到 PDF 文件")
                PdfPageRenderer(file)
            }
        }
        opened.onSuccess { renderer = it }
        opened.onFailure { loadError = it.message ?: "PDF 打开失败" }
    }

    var pageBitmap by remember(bookId) { mutableStateOf<ImageBitmap?>(null) }
    var bitmapPage by remember(bookId) { mutableIntStateOf(-1) }
    var renderError by remember(bookId) { mutableStateOf<String?>(null) }
    var flashedNonce by remember(bookId) { mutableIntStateOf(-1) }
    var zoom by remember(bookId) { mutableFloatStateOf(1f) }
    var pan by remember(bookId) { mutableStateOf(Offset.Zero) }
    val flash = remember { Animatable(0f) }

    LaunchedEffect(pageNumber) {
        zoom = 1f
        pan = Offset.Zero
    }

    LaunchedEffect(highlightNonce, highlightNorm, pageBitmap, bitmapPage, pageNumber) {
        if (highlightNorm != null && pageBitmap != null && bitmapPage == pageNumber && flashedNonce != highlightNonce) {
            flashedNonce = highlightNonce
            flash.snapTo(0f)
            repeat(3) {
                flash.animateTo(0.72f, tween(160))
                flash.animateTo(0.12f, tween(160))
            }
            flash.animateTo(0f, tween(260))
        } else if (highlightNorm == null) {
            flash.snapTo(0f)
        }
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(Color(0xFF14110D))
    ) {
        val maxW = with(density) { maxWidth.toPx() }.roundToInt().coerceAtLeast(1)
        val maxH = with(density) { maxHeight.toPx() }.roundToInt().coerceAtLeast(1)
        val targetWidth = min(maxW, 1600).coerceAtLeast(360)

        LaunchedEffect(renderer, pageNumber, targetWidth) {
            val r = renderer ?: return@LaunchedEffect
            pageBitmap = null
            bitmapPage = -1
            renderError = null
            val rendered = withContext(Dispatchers.IO) {
                runCatching { r.renderPage(pageNumber, targetWidth) }
            }
            rendered.onSuccess {
                pageBitmap = it.asImageBitmap()
                bitmapPage = pageNumber
            }
            rendered.onFailure { renderError = it.message ?: "PDF 渲染失败" }
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(pageNumber, pageCount, pageBitmap) {
                    fun clampPan(candidate: Offset, z: Float): Offset {
                        val image = pageBitmap ?: return Offset.Zero
                        val fit = min(
                            size.width / image.width.toFloat(),
                            size.height / image.height.toFloat()
                        )
                        val drawW = image.width * fit * z
                        val drawH = image.height * fit * z
                        val maxX = max(0f, (drawW - size.width) / 2f)
                        val maxY = max(0f, (drawH - size.height) / 2f)
                        return Offset(
                            candidate.x.coerceIn(-maxX, maxX),
                            candidate.y.coerceIn(-maxY, maxY)
                        )
                    }
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        var totalX = 0f
                        var totalY = 0f
                        var dragging = false
                        var multiTouch = false
                        var prevCentroid: Offset? = null
                        var prevDist = 0f
                        while (true) {
                            val event = awaitPointerEvent()
                            val pressed = event.changes.filter { it.pressed }
                            if (pressed.isEmpty()) {
                                val slop = viewConfiguration.touchSlop
                                if (!multiTouch && !dragging && abs(totalX) < slop && abs(totalY) < slop) {
                                    onToggleChrome()
                                } else if (!multiTouch && dragging && zoom <= 1.001f &&
                                    abs(totalX) > size.width * 0.16f
                                ) {
                                    val next = if (totalX < 0) pageNumber + 1 else pageNumber - 1
                                    if (next in 0 until pageCount) onPageChange(next)
                                }
                                break
                            }
                            if (pressed.size >= 2) {
                                multiTouch = true
                                dragging = false
                                val cx = pressed.map { it.position.x }.average().toFloat()
                                val cy = pressed.map { it.position.y }.average().toFloat()
                                val centroid = Offset(cx, cy)
                                val a = pressed[0].position
                                val b = pressed[1].position
                                val dx = a.x - b.x
                                val dy = a.y - b.y
                                val dist = sqrt(dx * dx + dy * dy)
                                val prev = prevCentroid
                                if (prev != null && prevDist > 0f && dist > 0f) {
                                    val newZoom = (zoom * (dist / prevDist)).coerceIn(1f, 4f)
                                    val center = Offset(size.width / 2f, size.height / 2f)
                                    val ratio = newZoom / zoom
                                    val anchored = centroid - center - (prev - center - pan) * ratio
                                    zoom = newZoom
                                    pan = if (newZoom <= 1.001f) Offset.Zero else clampPan(anchored, newZoom)
                                }
                                prevCentroid = centroid
                                prevDist = dist
                                event.changes.forEach { it.consume() }
                            } else {
                                prevCentroid = null
                                prevDist = 0f
                                val change = pressed.firstOrNull { it.id == down.id } ?: pressed.first()
                                val delta = change.positionChange()
                                if (zoom > 1.001f) {
                                    pan = clampPan(pan + delta, zoom)
                                    totalX = 0f
                                    totalY = 0f
                                    dragging = false
                                    if (delta != Offset.Zero) change.consume()
                                } else {
                                    totalX += delta.x
                                    totalY += delta.y
                                    if (abs(totalX) > viewConfiguration.touchSlop && abs(totalX) > abs(totalY)) {
                                        dragging = true
                                        change.consume()
                                    }
                                }
                            }
                        }
                    }
                }
        ) {
            val bmp = pageBitmap
            val errorText = loadError ?: renderError
            if (errorText != null) {
                androidx.compose.foundation.text.BasicText(
                    text = errorText,
                    modifier = Modifier.align(Alignment.Center),
                    style = androidx.compose.ui.text.TextStyle(color = Color.White.copy(alpha = 0.8f))
                )
            } else if (bmp == null) {
                CircularProgressIndicator(
                    modifier = Modifier.align(Alignment.Center).size(26.dp),
                    color = Color(0xFFD3924A),
                    strokeWidth = 3.dp
                )
            }
            Canvas(Modifier.fillMaxSize()) {
                val image = pageBitmap ?: return@Canvas
                val scale = min(size.width / image.width, size.height / image.height) * zoom
                val drawW = image.width * scale
                val drawH = image.height * scale
                val left = (size.width - drawW) / 2f + pan.x
                val top = (size.height - drawH) / 2f + pan.y
                drawImage(
                    image = image,
                    srcOffset = IntOffset.Zero,
                    srcSize = IntSize(image.width, image.height),
                    dstOffset = IntOffset(left.roundToInt(), top.roundToInt()),
                    dstSize = IntSize(drawW.roundToInt(), drawH.roundToInt())
                )
                val norm = highlightNorm
                val alpha = flash.value
                if (norm != null && norm.size >= 4 && alpha > 0.01f) {
                    val rectLeft = left + norm[0] * drawW
                    val rectTop = top + norm[1] * drawH
                    val rectW = (norm[2] - norm[0]) * drawW
                    val rectH = (norm[3] - norm[1]) * drawH
                    val corner = CornerRadius(5.dp.toPx(), 5.dp.toPx())
                    drawRoundRect(
                        color = Color(0xFFFFD54F).copy(alpha = alpha),
                        topLeft = Offset(rectLeft, rectTop),
                        size = Size(rectW, rectH),
                        cornerRadius = corner
                    )
                    drawRoundRect(
                        color = Color(0xFFFF9800).copy(alpha = min(1f, alpha * 1.4f)),
                        topLeft = Offset(rectLeft, rectTop),
                        size = Size(rectW, rectH),
                        cornerRadius = corner,
                        style = Stroke(width = 2.5.dp.toPx())
                    )
                }
            }
        }
    }
}
