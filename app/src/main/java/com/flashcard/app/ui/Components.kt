package com.flashcard.app.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.flashcard.app.R
import com.flashcard.app.model.Book
import kotlin.math.roundToInt

data class StatsUi(
    val masteredCount: Int,
    val total: Int,
    val todayReviews: Int
) {
    val percent: Int get() = if (total == 0) 0 else ((masteredCount * 100f) / total).roundToInt()
}

@Composable
fun TopBar(
    bookTitle: String,
    bookSubtitle: String,
    books: List<Book>,
    currentBookId: String,
    onSelectBook: (Book) -> Unit,
    onOpenShelf: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    var menuOpen by remember { mutableStateOf(false) }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 20.dp, top = 13.dp),
        verticalAlignment = Alignment.Top
    ) {
        Row(
            modifier = Modifier.weight(1f),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(9.dp)
        ) {
            Column(Modifier.weight(1f)) {
                Box {
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                                onClick = { menuOpen = true }
                            ),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        BasicText(
                            text = bookTitle,
                            modifier = Modifier.weight(1f, fill = false),
                            style = TextStyle(
                                fontSize = 21.sp,
                                lineHeight = 25.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 0.2.sp,
                                color = Ink
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(Modifier.width(5.dp))
                        Icon(
                            painter = painterResource(R.drawable.ic_ip_down),
                            contentDescription = "切换书籍",
                            tint = Ink2,
                            modifier = Modifier.size(13.dp)
                        )
                    }

                    DropdownMenu(
                        expanded = menuOpen,
                        onDismissRequest = { menuOpen = false },
                        modifier = Modifier.background(Color.White)
                    ) {
                        books.forEach { book ->
                            DropdownMenuItem(
                                onClick = {
                                    menuOpen = false
                                    onSelectBook(book)
                                },
                                text = {
                                    Row(
                                        modifier = Modifier.width(236.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(32.dp)
                                                .clip(RoundedCornerShape(8.dp))
                                                .background(
                                                    Brush.verticalGradient(
                                                        listOf(
                                                            parseCoverColor(book.coverStart),
                                                            parseCoverColor(book.coverEnd)
                                                        )
                                                    )
                                                )
                                        )
                                        Spacer(Modifier.width(10.dp))
                                        Column(Modifier.weight(1f)) {
                                            BasicText(
                                                text = book.title,
                                                style = TextStyle(
                                                    fontSize = 14.sp,
                                                    fontWeight = FontWeight.SemiBold,
                                                    color = Ink
                                                ),
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Spacer(Modifier.height(2.dp))
                                            BasicText(
                                                text = book.subtitle,
                                                style = TextStyle(fontSize = 11.sp, color = Muted),
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        if (book.id == currentBookId) {
                                            Spacer(Modifier.width(6.dp))
                                            Icon(
                                                painter = painterResource(R.drawable.ic_ip_check),
                                                contentDescription = "当前书籍",
                                                tint = Blue,
                                                modifier = Modifier.size(15.dp)
                                            )
                                        }
                                    }
                                }
                            )
                        }
                    }
                }

                Spacer(Modifier.height(3.dp))
                BasicText(
                    text = bookSubtitle,
                    style = TextStyle(fontSize = 11.5.sp, color = Muted),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        Spacer(Modifier.width(8.dp))

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            IpIconButton(
                iconRes = R.drawable.ic_ip_bookshelf,
                contentDescription = "打开书架",
                onClick = onOpenShelf
            )

            IpIconButton(
                iconRes = R.drawable.ic_ip_setting,
                contentDescription = "打开设置",
                onClick = onOpenSettings
            )
        }
    }
}

private fun parseCoverColor(value: String): Color =
    Color(("FF" + value.removePrefix("#")).toLong(16))

@Composable
fun IpIconButton(
    iconRes: Int,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    tint: Color = Ink2,
    size: androidx.compose.ui.unit.Dp = 32.dp,
    iconSize: androidx.compose.ui.unit.Dp = 16.dp
) {
    Box(
        modifier = modifier
            .size(size)
            .clip(RoundedCornerShape(9.dp))
            .background(Color.White)
            .border(1.dp, Line, RoundedCornerShape(9.dp))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick
            ),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            painter = painterResource(iconRes),
            contentDescription = contentDescription,
            tint = tint,
            modifier = Modifier.size(iconSize)
        )
    }
}

@Composable
fun RatingBar(
    onKnow: () -> Unit,
    onFuzzy: () -> Unit,
    onForgot: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .background(Color(0xB8F7F8FB))
            .drawBehind {
                drawLine(
                    color = Color(0xD9FFFFFF),
                    start = Offset(0f, 0f),
                    end = Offset(size.width, 0f),
                    strokeWidth = 1.dp.toPx()
                )
            }
            .windowInsetsPadding(WindowInsets.navigationBars)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(64.dp)
                .padding(horizontal = 22.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            RateButton("认识", Teal, onKnow, Modifier.weight(1f))
            RateButton("模糊", Amber, onFuzzy, Modifier.weight(1f))
            RateButton("忘记了", Red, onForgot, Modifier.weight(1f))
        }
    }
}

@Composable
fun StudyProgressContent(
    stats: StatsUi,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.Bottom
    ) {
        Column(Modifier.weight(1f)) {
            BasicText(
                text = "本轮掌握度",
                style = TextStyle(fontSize = 11.sp, color = Muted)
            )
            Spacer(Modifier.height(2.dp))
            Row(verticalAlignment = Alignment.Bottom) {
                BasicText(
                    text = stats.percent.toString(),
                    style = TextStyle(
                        fontSize = 40.sp,
                        lineHeight = 40.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = (-0.8).sp,
                        color = Ink
                    )
                )
                Spacer(Modifier.width(2.dp))
                BasicText(
                    text = "%",
                    modifier = Modifier.padding(bottom = 4.dp),
                    style = TextStyle(
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Ink2
                    )
                )
            }
            Spacer(Modifier.height(8.dp))
            val fraction by animateFloatAsState(
                targetValue = (stats.percent / 100f).coerceIn(0f, 1f),
                animationSpec = tween(450),
                label = "meter"
            )
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(3.dp)
                    .clip(RoundedCornerShape(99.dp))
                    .background(Color(0xFFE3E9F2))
            ) {
                Box(
                    Modifier
                        .fillMaxWidth(fraction)
                        .height(3.dp)
                        .clip(RoundedCornerShape(99.dp))
                        .background(Blue)
                )
            }
        }

        Spacer(Modifier.width(14.dp))

        Row(
            modifier = Modifier.padding(bottom = 3.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            StudyStatItem(label = "已掌握") {
                BasicText(
                    text = stats.masteredCount.toString(),
                    style = TextStyle(
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        color = Ink
                    )
                )
                BasicText(
                    text = " / ${stats.total} 张",
                    style = TextStyle(fontSize = 11.sp, color = Muted)
                )
            }
            StudyStatItem(label = "今日复习") {
                BasicText(
                    text = stats.todayReviews.toString(),
                    style = TextStyle(
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        color = Ink
                    )
                )
                BasicText(
                    text = " 张",
                    style = TextStyle(fontSize = 11.sp, color = Muted)
                )
            }
        }
    }
}

@Composable
private fun StudyStatItem(label: String, value: @Composable () -> Unit) {
    Column {
        BasicText(
            text = label,
            style = TextStyle(fontSize = 11.sp, color = Muted),
            maxLines = 1
        )
        Spacer(Modifier.height(3.dp))
        Row(verticalAlignment = Alignment.Bottom) {
            value()
        }
    }
}

@Composable
private fun RateButton(
    label: String,
    accent: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.94f else 1f,
        animationSpec = tween(120),
        label = "ratePress"
    )
    Column(
        modifier = modifier
            .height(64.dp)
            .clickable(
                interactionSource = interaction,
                indication = null,
                onClick = onClick
            )
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        BasicText(
            text = label,
            style = TextStyle(
                fontSize = 16.5.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 1.sp,
                color = Color(0xFF182033)
            )
        )
        Spacer(Modifier.height(7.dp))
        Box(
            Modifier
                .width(18.dp)
                .height(4.dp)
                .clip(RoundedCornerShape(99.dp))
                .background(accent)
        )
    }
}
