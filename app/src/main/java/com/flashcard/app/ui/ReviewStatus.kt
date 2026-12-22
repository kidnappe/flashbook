package com.flashcard.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.flashcard.app.R
import com.flashcard.app.core.review.ReviewStats

@Composable
fun TodayCompleteView(
    stats: ReviewStats,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 32.dp)
            .padding(bottom = 74.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Box(
            modifier = Modifier
                .size(88.dp)
                .clip(CircleShape)
                .background(Color(0xFFE7F6EF)),
            contentAlignment = Alignment.Center
        ) {
            Canvas(Modifier.size(40.dp)) {
                val path = Path().apply {
                    moveTo(size.width * 0.16f, size.height * 0.52f)
                    lineTo(size.width * 0.42f, size.height * 0.78f)
                    lineTo(size.width * 0.86f, size.height * 0.24f)
                }
                drawPath(
                    path = path,
                    color = Green,
                    style = Stroke(
                        width = 4.5.dp.toPx(),
                        cap = StrokeCap.Round,
                        join = StrokeJoin.Round
                    )
                )
            }
        }
        Spacer(Modifier.height(22.dp))
        BasicText(
            text = "今日复习完成",
            style = TextStyle(
                fontSize = 23.sp,
                fontWeight = FontWeight.Bold,
                color = Ink
            )
        )
        Spacer(Modifier.height(9.dp))
        BasicText(
            text = "今日已复习 ${stats.todayReviews} 张 · 已掌握 ${stats.mastered} / ${stats.total} 张",
            style = TextStyle(fontSize = 13.sp, color = Muted, textAlign = TextAlign.Center)
        )
        Spacer(Modifier.height(6.dp))
        BasicText(
            text = "按记忆曲线安排，到期后会重新出现在队列中",
            style = TextStyle(fontSize = 12.sp, color = Muted, textAlign = TextAlign.Center)
        )
    }
}

@Composable
fun NoCardsView(
    bookTitle: String,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 32.dp)
            .padding(bottom = 74.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Box(
            modifier = Modifier
                .size(88.dp)
                .clip(CircleShape)
                .background(Color.White)
                .border(1.dp, Line, CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_mode_cards),
                contentDescription = null,
                tint = Muted,
                modifier = Modifier.size(38.dp)
            )
        }
        Spacer(Modifier.height(22.dp))
        BasicText(
            text = "《$bookTitle》暂无卡片",
            style = TextStyle(
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold,
                color = Ink,
                textAlign = TextAlign.Center
            )
        )
        Spacer(Modifier.height(9.dp))
        BasicText(
            text = "当前仅《思想政治教育方法论》有试点卡片\n可在顶部切换回该书，或到书架切换阅读模式阅读本书",
            style = TextStyle(
                fontSize = 12.5.sp,
                lineHeight = 19.sp,
                color = Muted,
                textAlign = TextAlign.Center
            )
        )
    }
}

@Composable
fun WaitingView(
    dueAt: Long,
    now: Long,
    onStartNow: () -> Unit,
    modifier: Modifier = Modifier
) {
    val remainSec = ((dueAt - now) / 1000L).coerceAtLeast(0L)
    val mm = (remainSec / 60).toString().padStart(2, '0')
    val ss = (remainSec % 60).toString().padStart(2, '0')
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 32.dp)
            .padding(bottom = 74.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Box(
            modifier = Modifier
                .size(88.dp)
                .clip(CircleShape)
                .background(Color.White)
                .border(1.dp, Line, CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_ip_time),
                contentDescription = null,
                tint = Blue,
                modifier = Modifier.size(36.dp)
            )
        }
        Spacer(Modifier.height(22.dp))
        BasicText(
            text = "记忆巩固中",
            style = TextStyle(
                fontSize = 23.sp,
                fontWeight = FontWeight.Bold,
                color = Ink
            )
        )
        Spacer(Modifier.height(9.dp))
        BasicText(
            text = "下一张卡片将在 $mm:$ss 后到期",
            style = TextStyle(fontSize = 13.sp, color = Muted, textAlign = TextAlign.Center)
        )
        Spacer(Modifier.height(26.dp))
        val interaction = remember { MutableInteractionSource() }
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(12.dp))
                .background(Blue)
                .clickable(
                    interactionSource = interaction,
                    indication = null,
                    onClick = onStartNow
                )
                .padding(horizontal = 28.dp, vertical = 12.dp),
            contentAlignment = Alignment.Center
        ) {
            BasicText(
                text = "立即复习",
                style = TextStyle(
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Color.White
                )
            )
        }
    }
}
