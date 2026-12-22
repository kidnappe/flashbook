package com.flashcard.app.ui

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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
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

@Composable
fun CardItem(
    card: Card,
    index: Int,
    flipped: Boolean,
    mastered: Boolean,
    compact: Boolean,
    modifier: Modifier = Modifier
) {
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
            CardFace(card, index, mastered, back = false, compact = compact)
        } else {
            Box(
                modifier = Modifier.fillMaxSize().graphicsLayer {
                    rotationY = 180f
                    transformOrigin = TransformOrigin(0.5f, 0.5f)
                }
            ) {
                CardFace(card, index, mastered, back = true, compact = compact)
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
    compact: Boolean
) {
    val shape = RoundedCornerShape(28.dp)
    val number = (index + 1).toString().padStart(2, '0')
    val padH = if (compact) 19.dp else 24.dp
    val padTop = if (compact) 19.dp else 24.dp
    val padBottom = if (compact) 14.dp else 18.dp
    val statusColor = if (mastered) Green else Muted

    Box(
        modifier = Modifier
            .fillMaxSize()
            .shadow(
                elevation = 18.dp,
                shape = shape,
                ambientColor = Color(0x440F172A),
                spotColor = Color(0x440F172A)
            )
            .clip(shape)
            .background(
                Brush.verticalGradient(
                    listOf(Color.White, if (back) Color(0xFFFBFCFF) else Color(0xFFFCFDFF))
                )
            )
            .border(1.dp, Color(0xE6DDE3EE), shape)
            .drawBehind {
                val centerX = if (back) size.width * 0.12f else size.width * 0.88f
                drawRect(
                    brush = Brush.radialGradient(
                        colors = listOf(Color(0x162F6BFF), Color.Transparent),
                        center = Offset(centerX, -size.height * 0.06f),
                        radius = size.width * 0.9f
                    )
                )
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
                            .background(BlueSoft)
                            .padding(horizontal = 8.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        BasicText(
                            text = if (back) "解析" else card.kind,
                            style = TextStyle(
                                fontFamily = AppFont,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = BlueDeep
                            )
                        )
                    }
                    BasicText(
                        text = card.chapter,
                        modifier = Modifier.weight(1f),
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
                            .background(Blue)
                    )
                    BasicText(
                        text = "答题思路",
                        style = TextStyle(
                            fontFamily = AppFont,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            letterSpacing = 1.1.sp,
                            color = BlueDeep
                        )
                    )
                }
                Spacer(Modifier.height(8.dp))
            }

            AutoFitContent(
                text = if (back) card.analysis else card.content,
                compact = compact,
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
                    tint = Blue,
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
    modifier: Modifier = Modifier
) {
    val base = if (compact) 14f else 15.5f
    var fontSize by remember(text) { mutableFloatStateOf(base) }
    BasicText(
        text = text,
        modifier = modifier.clipToBounds(),
        style = TextStyle(
            fontFamily = AppFont,
            fontSize = fontSize.sp,
            lineHeight = (fontSize * 1.72f).sp,
            letterSpacing = 0.1.sp,
            color = ContentInk,
            textAlign = TextAlign.Justify,
            fontWeight = FontWeight.Normal
        ),
        onTextLayout = { result ->
            if (result.hasVisualOverflow && fontSize > 10f) {
                fontSize = maxOf(10f, fontSize - 0.4f)
            }
        }
    )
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
