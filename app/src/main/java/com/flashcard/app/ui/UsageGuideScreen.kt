package com.flashcard.app.ui

import android.content.Context
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.flashcard.app.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.roundToInt

/** 使用说明：读取 assets/guide/guide.pdf 并逐页渲染 */
@Composable
fun UsageGuideScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val haptics = rememberHaptics()
    var renderer by remember { mutableStateOf<PdfPageRenderer?>(null) }
    var pageCount by remember { mutableIntStateOf(0) }
    var error by remember { mutableStateOf<String?>(null) }

    DisposableEffect(Unit) {
        onDispose { renderer?.close() }
    }
    LaunchedEffect(Unit) {
        val opened = withContext(Dispatchers.IO) {
            runCatching {
                val file = copyGuideAsset(context)
                val r = PdfPageRenderer(file)
                r to r.pageCount
            }
        }
        opened.onSuccess { (r, count) ->
            renderer = r
            pageCount = count
        }
        opened.onFailure { error = it.message ?: "使用说明打开失败" }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFFF5F7FB))
            .statusBarsPadding()
            .windowInsetsPadding(WindowInsets.navigationBars)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(58.dp)
                .padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .background(Color.White)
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
                    contentDescription = "返回",
                    tint = Ink,
                    modifier = Modifier.size(18.dp)
                )
            }
            Spacer(Modifier.width(10.dp))
            BasicText(
                text = "使用说明",
                style = TextStyle(
                    fontFamily = AppFont,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                    color = Ink
                )
            )
        }

        val r = renderer
        when {
            error != null -> Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                BasicText(
                    text = error.orEmpty(),
                    style = TextStyle(fontFamily = AppFont, fontSize = 14.sp, color = Muted)
                )
            }

            r == null -> Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator(
                    modifier = Modifier.size(26.dp),
                    color = Blue,
                    strokeWidth = 3.dp
                )
            }

            else -> GuidePages(renderer = r, pageCount = pageCount)
        }
    }
}

@Composable
private fun GuidePages(renderer: PdfPageRenderer, pageCount: Int) {
    Box(
        modifier = Modifier
            .fillMaxSize()
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            items(pageCount) { index ->
                GuidePage(renderer = renderer, index = index)
            }
        }
    }
}

@Composable
private fun GuidePage(renderer: PdfPageRenderer, index: Int) {
    val density = LocalDensity.current
    val targetWidth = with(density) { 360.dp.toPx() }.roundToInt().coerceAtLeast(360)
    val bitmap by produceState<ImageBitmap?>(null, renderer, index) {
        value = withContext(Dispatchers.IO) {
            runCatching {
                renderer.renderPage(index, targetWidth.coerceAtMost(1400)).asImageBitmap()
            }.getOrNull()
        }
    }
    val bmp = bitmap
    if (bmp == null) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(460.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(Color.White),
            contentAlignment = Alignment.Center
        ) {
            CircularProgressIndicator(
                modifier = Modifier.size(22.dp),
                color = Blue,
                strokeWidth = 2.5.dp
            )
        }
    } else {
        Image(
            bitmap = bmp,
            contentDescription = "第 ${index + 1} 页",
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(bmp.width.toFloat() / bmp.height.coerceAtLeast(1).toFloat())
                .clip(RoundedCornerShape(10.dp))
                .background(Color.White),
            contentScale = ContentScale.FillWidth
        )
    }
}

private fun copyGuideAsset(context: Context): File {
    val dir = File(context.cacheDir, "guide").apply { mkdirs() }
    val target = File(dir, "guide.pdf")
    val expected = runCatching { context.assets.openFd("guide/guide.pdf").use { it.length } }.getOrNull()
    if (target.exists() && target.length() > 0 && (expected == null || target.length() == expected)) {
        return target
    }
    context.assets.open("guide/guide.pdf").use { input ->
        target.outputStream().use { output -> input.copyTo(output) }
    }
    return target
}
