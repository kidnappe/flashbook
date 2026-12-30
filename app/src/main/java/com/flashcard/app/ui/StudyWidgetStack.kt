package com.flashcard.app.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.flashcard.app.R
import com.flashcard.app.core.db.AppDatabase
import com.flashcard.app.core.db.MetaDao
import com.flashcard.app.model.Book
import com.flashcard.app.model.Card
import com.flashcard.app.model.ExamEntry
import com.flashcard.app.model.ExerciseItem
import com.flashcard.app.model.formatExamDate
import com.flashcard.app.model.formatExamDateShort
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.temporal.ChronoUnit
import kotlin.math.abs

private val WidgetHeight = 118.dp
private const val WidgetCount = 5
private val WideWidgetBreakpoint = 700.dp
private val WidgetWeekdays = arrayOf("周一", "周二", "周三", "周四", "周五", "周六", "周日")

/**
 * 首页学习进度区的叠加小组件：
 * 参考澎湃 OS 堆叠小组件，上下滑动时新卡片如插页般从前/后叠入，旧卡片在后方缩退，
 * 卡片以实体遮挡的方式交叠切换；第 0 张为学习进度，第 1 张为考试时间安排，
 * 第 2 张为当前选中书籍的收藏入口，第 3 张为当前选中书籍的课后习题，
 * 第 4 张为考试相关文档入口。
 */
@Composable
fun StudyWidgetStack(
    stats: StatsUi,
    exams: List<ExamEntry>,
    bookmarkedCards: List<Card>,
    exercises: List<ExerciseItem>,
    selectedBook: Book?,
    examDocs: List<ExamDoc>,
    onEditExams: () -> Unit,
    onOpenFavorites: (String) -> Unit,
    onOpenExercises: (String) -> Unit,
    onOpenExamDocs: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val haptics = rememberHaptics()
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val meta = remember(context) { MetaDao(AppDatabase.get(context)) }
    val density = LocalDensity.current.density
    val heightPx = with(LocalDensity.current) { WidgetHeight.toPx() }
    // 小组件当前页状态固化：重启应用后停留在上次浏览的小组件
    var current by remember {
        mutableIntStateOf(
            (meta.get("ui.widget_page")?.toIntOrNull() ?: 0).coerceIn(0, WidgetCount - 1)
        )
    }
    var turn by remember { mutableFloatStateOf(0f) }
    var animJob by remember { mutableStateOf<Job?>(null) }
    var hideJob by remember { mutableStateOf<Job?>(null) }
    // 进入应用时默认不显示指示器，仅在拖动或切换时短暂出现
    var indicatorVisible by remember { mutableStateOf(false) }
    val indicatorAlpha by animateFloatAsState(
        targetValue = if (indicatorVisible) 1f else 0f,
        animationSpec = tween(280),
        label = "widgetIndicator"
    )
    val transitioning by remember { derivedStateOf { turn != 0f } }
    val dir by remember { derivedStateOf { if (turn >= 0f) 1 else -1 } }
    val target = ((current + dir) % WidgetCount + WidgetCount) % WidgetCount

    fun showIndicator() {
        hideJob?.cancel()
        indicatorVisible = true
    }

    // 切换完成后稍等片刻再隐去状态指示器
    fun scheduleHide(delayMs: Long = 1300L) {
        hideJob?.cancel()
        hideJob = scope.launch {
            delay(delayMs)
            if (turn == 0f) indicatorVisible = false
        }
    }

    fun settle(direction: Int) {
        animJob?.cancel()
        animJob = scope.launch {
            if (direction != 0) {
                haptics.snap()
                animate(
                    initialValue = turn,
                    targetValue = direction.toFloat(),
                    animationSpec = spring(dampingRatio = 0.86f, stiffness = 520f)
                ) { value, _ -> turn = value }
                val next = ((current + direction) % WidgetCount + WidgetCount) % WidgetCount
                current = next
                meta.put("ui.widget_page", next.toString())
                turn = 0f
            } else if (turn != 0f) {
                animate(
                    initialValue = turn,
                    targetValue = 0f,
                    animationSpec = spring(dampingRatio = 0.9f, stiffness = 520f)
                ) { value, _ -> turn = value }
                turn = 0f
            }
            scheduleHide()
        }
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(start = 18.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .weight(1f)
                .height(WidgetHeight)
                .pointerInput(Unit) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        val tracker = VelocityTracker()
                        tracker.addPosition(down.uptimeMillis, down.position)
                        var totalX = 0f
                        var totalY = 0f
                        var dragging = false
                        var crossed = false
                        var horizontalLocked = false
                        val slop = viewConfiguration.touchSlop
                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            if (!change.pressed) break
                            // 子组件（如考试卡片横滑）已接管手势时不再触发上下切换
                            if (change.isConsumed) {
                                horizontalLocked = true
                                break
                            }
                            val delta = change.positionChange()
                            totalX += delta.x
                            totalY += delta.y
                            tracker.addPosition(change.uptimeMillis, change.position)
                            if (!dragging && !horizontalLocked) {
                                if (abs(totalY) > slop && abs(totalY) > abs(totalX) * 1.2f) {
                                    dragging = true
                                    animJob?.cancel()
                                    showIndicator()
                                } else if (abs(totalX) > slop && abs(totalX) > abs(totalY)) {
                                    // 横向滑动，锁定为横滑手势，不参与上下卡片切换
                                    horizontalLocked = true
                                    break
                                }
                            }
                            if (dragging) {
                                turn = (-totalY / heightPx).coerceIn(-1f, 1f)
                                val over = abs(turn) > 0.32f
                                if (over && !crossed) {
                                    haptics.tick()
                                    crossed = true
                                } else if (!over) {
                                    crossed = false
                                }
                                change.consume()
                            }
                        }
                        if (dragging) {
                            val velocity = tracker.calculateVelocity().y
                            val t = turn
                            val direction = when {
                                t > 0.24f || (abs(velocity) > 450f && velocity < 0f) -> 1
                                t < -0.24f || (abs(velocity) > 450f && velocity > 0f) -> -1
                                else -> 0
                            }
                            settle(direction)
                        }
                    }
                }
        ) {
            if (transitioning) {
                WidgetLayer(
                    turnProvider = { turn },
                    incoming = true,
                    dir = dir,
                    heightPx = heightPx,
                    density = density
                ) {
                    WidgetContent(target, stats, exams, bookmarkedCards, exercises, selectedBook, examDocs, onEditExams, onOpenFavorites, onOpenExercises, onOpenExamDocs, active = false)
                }
                WidgetLayer(
                    turnProvider = { turn },
                    incoming = false,
                    dir = dir,
                    heightPx = heightPx,
                    density = density
                ) {
                    WidgetContent(current, stats, exams, bookmarkedCards, exercises, selectedBook, examDocs, onEditExams, onOpenFavorites, onOpenExercises, onOpenExamDocs, active = false)
                }
            } else {
                WidgetLayer(
                    turnProvider = { 0f },
                    incoming = false,
                    dir = dir,
                    heightPx = heightPx,
                    density = density
                ) {
                    WidgetContent(current, stats, exams, bookmarkedCards, exercises, selectedBook, examDocs, onEditExams, onOpenFavorites, onOpenExercises, onOpenExamDocs, active = true)
                }
            }
        }

        Spacer(Modifier.width(6.dp))

        // 右侧竖向状态指示器，切换完成后延时隐去
        Column(
            modifier = Modifier
                .width(16.dp)
                .graphicsLayer { alpha = indicatorAlpha }
                .padding(vertical = 2.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            repeat(WidgetCount) { idx ->
                val active = idx == current
                Box(
                    modifier = Modifier
                        .size(width = 16.dp, height = 16.dp)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            enabled = indicatorVisible,
                            onClick = {
                                if (idx != current) {
                                    haptics.tap()
                                    showIndicator()
                                    settle(if (idx > current) 1 else -1)
                                }
                            }
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .width(5.dp)
                            .height(if (active) 14.dp else 5.dp)
                            .clip(RoundedCornerShape(99.dp))
                            .background(if (active) Blue else Muted.copy(alpha = 0.35f))
                    )
                }
            }
        }
    }
}

@Composable
private fun WidgetLayer(
    turnProvider: () -> Float,
    incoming: Boolean,
    dir: Int,
    heightPx: Float,
    density: Float,
    content: @Composable () -> Unit
) {
    val skin = LocalCardSkin.current
    val shape = RoundedCornerShape(if (skin.holo) 20.dp else 24.dp)
    val surface = if (skin.holo) {
        Modifier.shellPanelSurface(skin, shape, shadowDp = 5f)
    } else {
        Modifier
            .shadow(
                elevation = 12.dp,
                shape = shape,
                ambientColor = Color(0x300F172A),
                spotColor = Color(0x300F172A)
            )
            .clip(shape)
            .background(Color.White)
    }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .zIndex(if (incoming) 2f else 1f)
            .graphicsLayer {
                val p = abs(turnProvider()).coerceIn(0f, 1f)
                if (incoming) {
                    // 新卡片从手指拖动的来向叠入，压在旧卡片前方，整体不透明
                    val e = 1f - p
                    translationY = -dir * e * heightPx * 0.62f
                    rotationX = -dir * 62f * e
                    val s = 0.93f + 0.07f * p
                    scaleX = s
                    scaleY = s
                    alpha = 1f
                    transformOrigin = TransformOrigin(0.5f, if (dir > 0) 0.16f else 0.84f)
                } else {
                    // 旧卡片退到后方并缩退、略带倾斜，作为被插页覆盖的底页
                    translationY = -dir * p * heightPx * 0.22f
                    rotationX = -dir * 14f * p
                    val s = 1f - 0.10f * p
                    scaleX = s
                    scaleY = s
                    val fadeStart = 0.68f
                    alpha = if (p <= fadeStart) 1f else ((1f - p) / (1f - fadeStart)).coerceIn(0f, 1f)
                    transformOrigin = TransformOrigin(0.5f, 0.5f)
                }
                cameraDistance = 16f * density
            }
            .then(surface)
    ) {
        content()
    }
}

@Composable
private fun WidgetContent(
    index: Int,
    stats: StatsUi,
    exams: List<ExamEntry>,
    bookmarkedCards: List<Card>,
    exercises: List<ExerciseItem>,
    selectedBook: Book?,
    examDocs: List<ExamDoc>,
    onEditExams: () -> Unit,
    onOpenFavorites: (String) -> Unit,
    onOpenExercises: (String) -> Unit,
    onOpenExamDocs: (String) -> Unit,
    active: Boolean
) {
    when (index) {
        0 -> StudyProgressWidget(stats)
        1 -> ExamScheduleWidget(exams, onEditExams, active)
        2 -> FavoritesWidget(bookmarkedCards, selectedBook, onOpenFavorites, active)
        3 -> ExercisesWidget(exercises, selectedBook, onOpenExercises, active)
        else -> ExamDocsWidget(examDocs, onOpenExamDocs, active)
    }
}

@Composable
private fun StudyProgressWidget(stats: StatsUi) {
    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        if (maxWidth >= WideWidgetBreakpoint) WideStudyProgressWidget(stats) else CompactStudyProgressWidget(stats)
    }
}

@Composable
private fun WideStudyProgressWidget(stats: StatsUi) {
    val fraction by animateFloatAsState(
        targetValue = (stats.percent / 100f).coerceIn(0f, 1f),
        animationSpec = tween(450),
        label = "widgetMeterWide"
    )
    val pending = (stats.total - stats.masteredCount).coerceAtLeast(0)
    val labelStyle = TextStyle(fontFamily = AppFont, fontSize = 10.5.sp, color = Muted)
    val valueStyle = TextStyle(
        fontFamily = AppFont,
        fontSize = 21.sp,
        lineHeight = 23.sp,
        fontWeight = FontWeight.Bold,
        color = Ink,
        fontFeatureSettings = "tnum"
    )
    val unitStyle = TextStyle(
        fontFamily = AppFont,
        fontSize = 11.5.sp,
        color = Muted,
        fontFeatureSettings = "tnum"
    )
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(start = 18.dp, end = 16.dp, top = 11.dp, bottom = 10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .width(3.dp)
                    .height(12.dp)
                    .clip(RoundedCornerShape(99.dp))
                    .background(Blue)
            )
            Spacer(Modifier.width(6.dp))
            BasicText(text = "学习进度", style = TextOverline.copy(color = BlueDeep))
            Spacer(Modifier.weight(1f))
            BasicText(
                text = "共 ${stats.total} 张",
                style = TextStyle(
                    fontFamily = AppFont,
                    fontSize = 11.sp,
                    color = Muted,
                    fontFeatureSettings = "tnum"
                )
            )
        }
        Spacer(Modifier.height(4.dp))
        Row(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.width(112.dp)) {
                Row(verticalAlignment = Alignment.Bottom) {
                    BasicText(
                        text = stats.percent.toString(),
                        style = TextStyle(
                            fontFamily = AppFont,
                            fontSize = 32.sp,
                            lineHeight = 34.sp,
                            fontWeight = FontWeight.Bold,
                            color = Ink,
                            fontFeatureSettings = "tnum"
                        )
                    )
                    BasicText(
                        text = "%",
                        modifier = Modifier.padding(bottom = 4.dp, start = 1.dp),
                        style = TextStyle(
                            fontFamily = AppFont,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = Ink2
                        )
                    )
                }
                BasicText(text = "本轮掌握度", style = labelStyle)
            }
            Box(
                modifier = Modifier
                    .width(1.dp)
                    .height(42.dp)
                    .background(LineSoft)
            )
            Column(modifier = Modifier.weight(1.35f).padding(start = 14.dp)) {
                BasicText(text = "已掌握", style = labelStyle)
                Spacer(Modifier.height(2.dp))
                Row(verticalAlignment = Alignment.Bottom) {
                    BasicText(text = stats.masteredCount.toString(), style = valueStyle)
                    BasicText(text = " / ${stats.total} 张", style = unitStyle)
                }
                Spacer(Modifier.height(6.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(RoundedCornerShape(99.dp))
                        .background(LineSoft)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(fraction)
                            .height(6.dp)
                            .clip(RoundedCornerShape(99.dp))
                            .background(Blue)
                    )
                }
            }
            Box(
                modifier = Modifier
                    .padding(horizontal = 14.dp)
                    .width(1.dp)
                    .height(42.dp)
                    .background(LineSoft)
            )
            Column(modifier = Modifier.weight(0.75f)) {
                BasicText(text = "待掌握", style = labelStyle)
                Spacer(Modifier.height(2.dp))
                Row(verticalAlignment = Alignment.Bottom) {
                    BasicText(text = pending.toString(), style = valueStyle)
                    BasicText(text = " 张", style = unitStyle)
                }
            }
            Box(
                modifier = Modifier
                    .padding(start = 4.dp, end = 14.dp)
                    .width(1.dp)
                    .height(42.dp)
                    .background(LineSoft)
            )
            Column(modifier = Modifier.weight(0.75f)) {
                BasicText(text = "今日复习", style = labelStyle)
                Spacer(Modifier.height(2.dp))
                Row(verticalAlignment = Alignment.Bottom) {
                    BasicText(text = stats.todayReviews.toString(), style = valueStyle)
                    BasicText(text = " 张", style = unitStyle)
                }
            }
        }
    }
}

@Composable
private fun CompactStudyProgressWidget(stats: StatsUi) {
    val fraction by animateFloatAsState(
        targetValue = (stats.percent / 100f).coerceIn(0f, 1f),
        animationSpec = tween(450),
        label = "widgetMeter"
    )
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(start = 18.dp, end = 14.dp, top = 12.dp, bottom = 12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .width(3.dp)
                    .height(12.dp)
                    .clip(RoundedCornerShape(99.dp))
                    .background(Blue)
            )
            Spacer(Modifier.width(6.dp))
            BasicText(
                text = "学习进度",
                style = TextOverline.copy(color = BlueDeep)
            )
            Spacer(Modifier.weight(1f))
            BasicText(
                text = "共 ${stats.total} 张",
                style = TextStyle(
                    fontFamily = AppFont,
                    fontSize = 11.sp,
                    color = Muted,
                    fontFeatureSettings = "tnum"
                )
            )
        }
        Spacer(Modifier.height(4.dp))
        Row(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Row(verticalAlignment = Alignment.Bottom) {
                    BasicText(
                        text = stats.percent.toString(),
                        style = TextStyle(
                            fontFamily = AppFont,
                            fontSize = 32.sp,
                            lineHeight = 34.sp,
                            fontWeight = FontWeight.Bold,
                            color = Ink,
                            fontFeatureSettings = "tnum"
                        )
                    )
                    BasicText(
                        text = "%",
                        modifier = Modifier.padding(bottom = 4.dp, start = 1.dp),
                        style = TextStyle(
                            fontFamily = AppFont,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = Ink2
                        )
                    )
                }
                BasicText(
                    text = "本轮掌握度",
                    style = TextStyle(fontFamily = AppFont, fontSize = 10.5.sp, color = Muted)
                )
            }
            Spacer(Modifier.width(16.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.Bottom
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        BasicText(
                            text = "已掌握",
                            style = TextStyle(fontFamily = AppFont, fontSize = 10.5.sp, color = Muted)
                        )
                        Spacer(Modifier.height(1.dp))
                        Row(verticalAlignment = Alignment.Bottom) {
                            BasicText(
                                text = stats.masteredCount.toString(),
                                style = TextStyle(
                                    fontFamily = AppFont,
                                    fontSize = 16.sp,
                                    lineHeight = 18.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Ink,
                                    fontFeatureSettings = "tnum"
                                )
                            )
                            BasicText(
                                text = " / ${stats.total} 张",
                                style = TextStyle(
                                    fontFamily = AppFont,
                                    fontSize = 11.sp,
                                    color = Muted,
                                    fontFeatureSettings = "tnum"
                                )
                            )
                        }
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        BasicText(
                            text = "今日复习",
                            style = TextStyle(fontFamily = AppFont, fontSize = 10.5.sp, color = Muted)
                        )
                        Spacer(Modifier.height(1.dp))
                        Row(verticalAlignment = Alignment.Bottom) {
                            BasicText(
                                text = stats.todayReviews.toString(),
                                style = TextStyle(
                                    fontFamily = AppFont,
                                    fontSize = 16.sp,
                                    lineHeight = 18.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Ink,
                                    fontFeatureSettings = "tnum"
                                )
                            )
                            BasicText(
                                text = " 张",
                                style = TextStyle(fontFamily = AppFont, fontSize = 11.sp, color = Muted)
                            )
                        }
                    }
                }
                Spacer(Modifier.height(7.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(5.dp)
                        .clip(RoundedCornerShape(99.dp))
                        .background(LineSoft)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(fraction)
                            .height(5.dp)
                            .clip(RoundedCornerShape(99.dp))
                            .background(Blue)
                    )
                }
            }
        }
    }
}

private data class UpcomingExam(
    val entry: ExamEntry,
    val date: LocalDate,
    val startAt: LocalDateTime
)

@Composable
private fun ExamScheduleWidget(
    exams: List<ExamEntry>,
    onEdit: () -> Unit,
    active: Boolean
) {
    val haptics = rememberHaptics()
    val interaction = remember { MutableInteractionSource() }
    val today = LocalDate.now()
    val upcoming = remember(exams, today) {
        exams.mapNotNull { entry ->
            val date = entry.localDate() ?: return@mapNotNull null
            UpcomingExam(entry, date, date.atTime(entry.localTime()))
        }
            .filter { it.date >= today }
            .sortedBy { it.startAt }
    }
    var selectedIndex by remember(upcoming) { mutableIntStateOf(0) }
    var widePage by remember(upcoming) { mutableIntStateOf(0) }
    fun stepSelection(delta: Int) {
        val next = selectedIndex + delta
        if (next !in upcoming.indices) {
            haptics.reject()
            return
        }
        haptics.tick()
        selectedIndex = next
    }
    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val wide = maxWidth >= WideWidgetBreakpoint
        val rightPageCount = if (upcoming.size <= 1) 1 else (upcoming.size - 1 + 2) / 3
        val activeWidePage = widePage.coerceIn(0, rightPageCount - 1)
        fun stepWidePage(delta: Int) {
            val next = activeWidePage + delta
            if (next !in 0 until rightPageCount) {
                haptics.reject()
                return
            }
            haptics.tick()
            widePage = next
        }
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(start = 18.dp, end = 12.dp, top = 12.dp, bottom = 11.dp)
        ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                painter = painterResource(R.drawable.ic_ip_calendar),
                contentDescription = null,
                tint = Blue,
                modifier = Modifier.size(14.dp)
            )
            Spacer(Modifier.width(5.dp))
            BasicText(
                text = "考试时间安排",
                style = TextOverline.copy(color = BlueDeep)
            )
            Spacer(Modifier.weight(1f))
            if (upcoming.isNotEmpty()) {
                val safeIdx = selectedIndex.coerceIn(0, upcoming.size - 1)
                val indicator = if (wide) {
                    if (rightPageCount > 1) "第 ${activeWidePage + 1} / $rightPageCount 组" else "共 ${upcoming.size} 场"
                } else if (upcoming.size > 1) {
                    "${safeIdx + 1} / ${upcoming.size}"
                } else {
                    "共 1 场"
                }
                BasicText(
                    text = indicator,
                    style = TextStyle(fontFamily = AppFont, fontSize = 11.sp, color = Muted)
                )
                Spacer(Modifier.width(8.dp))
            }
            Box(
                modifier = Modifier
                    .size(30.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(BlueSoft)
                    .clickable(
                        interactionSource = interaction,
                        indication = null,
                        enabled = active,
                        onClick = {
                            haptics.tap()
                            onEdit()
                        }
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_ip_edit),
                    contentDescription = "编辑考试时间安排",
                    tint = BlueDeep,
                    modifier = Modifier.size(15.dp)
                )
            }
        }
        Spacer(Modifier.height(4.dp))
        if (upcoming.isEmpty()) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                verticalArrangement = Arrangement.Center
            ) {
                BasicText(
                    text = if (exams.isEmpty()) "还没有考试安排" else "近期没有待考科目",
                    style = TextStyle(
                        fontFamily = AppFont,
                        fontSize = 14.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Ink
                    )
                )
                Spacer(Modifier.height(2.dp))
                BasicText(
                    text = "点击右上角编辑，添加考试时间",
                    style = TextStyle(fontFamily = AppFont, fontSize = 11.5.sp, color = Muted)
                )
            }
        } else {
            val safeIndex = selectedIndex.coerceIn(0, upcoming.size - 1)
            if (wide) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(modifier = Modifier.weight(1f)) {
                        ExamSchedulePage(
                            current = upcoming[0],
                            next = null,
                            today = today,
                            isFirst = true
                        )
                    }
                    Box(
                        modifier = Modifier
                            .padding(horizontal = 12.dp)
                            .width(1.dp)
                            .height(46.dp)
                            .background(LineSoft)
                    )
                    AnimatedContent(
                        targetState = activeWidePage,
                        transitionSpec = {
                            val forward = targetState > initialState
                            (slideInHorizontally(tween(220)) { w -> if (forward) w else -w } +
                                fadeIn(tween(180))) togetherWith
                                (slideOutHorizontally(tween(200)) { w -> if (forward) -w else w } +
                                    fadeOut(tween(150)))
                        },
                        modifier = Modifier
                            .weight(1.6f)
                            .fillMaxSize()
                            .pointerInput(upcoming.size, active, rightPageCount, activeWidePage) {
                                if (!active || rightPageCount <= 1) return@pointerInput
                                awaitEachGesture {
                                    val down = awaitFirstDown(requireUnconsumed = false)
                                    var totalX = 0f
                                    var totalY = 0f
                                    var locked = false
                                    while (true) {
                                        val event = awaitPointerEvent()
                                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                        if (!change.pressed) break
                                        val delta = change.positionChange()
                                        totalX += delta.x
                                        totalY += delta.y
                                        if (!locked && abs(totalX) > viewConfiguration.touchSlop &&
                                            abs(totalX) > abs(totalY) * 1.1f
                                        ) {
                                            locked = true
                                        }
                                        if (locked) change.consume()
                                    }
                                    if (locked && abs(totalX) > 26.dp.toPx()) {
                                        stepWidePage(if (totalX < 0f) 1 else -1)
                                    }
                                }
                            },
                        label = "examWidgetRightPage"
                    ) { page ->
                        val start = page * 3 + 1
                        val groupItems = (start until minOf(start + 3, upcoming.size)).map { it to upcoming[it] }
                        Row(
                            modifier = Modifier.fillMaxSize(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            groupItems.forEach { (_, exam) ->
                                ExamMiniCard(
                                    exam = exam,
                                    today = today,
                                    selected = false,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            repeat(3 - groupItems.size) {
                                Spacer(Modifier.weight(1f))
                            }
                        }
                    }
                }
            } else {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .pointerInput(upcoming.size, active) {
                            if (!active || upcoming.size <= 1) return@pointerInput
                            awaitEachGesture {
                                val down = awaitFirstDown(requireUnconsumed = false)
                                var totalX = 0f
                                var totalY = 0f
                                var locked = false
                                while (true) {
                                    val event = awaitPointerEvent()
                                    val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                    if (!change.pressed) break
                                    val delta = change.positionChange()
                                    totalX += delta.x
                                    totalY += delta.y
                                    if (!locked && abs(totalX) > viewConfiguration.touchSlop &&
                                        abs(totalX) > abs(totalY) * 1.1f
                                    ) {
                                        locked = true
                                    }
                                    if (locked) change.consume()
                                }
                                if (locked && abs(totalX) > 26.dp.toPx()) {
                                    stepSelection(if (totalX < 0f) 1 else -1)
                                }
                            }
                        }
                ) {
                    AnimatedContent(
                        targetState = safeIndex,
                        transitionSpec = {
                            val forward = targetState > initialState
                            (slideInHorizontally(tween(220)) { w -> if (forward) w else -w } +
                                fadeIn(tween(180))) togetherWith
                                (slideOutHorizontally(tween(200)) { w -> if (forward) -w else w } +
                                    fadeOut(tween(150)))
                        },
                        modifier = Modifier.fillMaxSize(),
                        label = "examWidgetPage"
                    ) { pageIndex ->
                        val idx = pageIndex.coerceIn(0, upcoming.size - 1)
                        ExamSchedulePage(
                            current = upcoming[idx],
                            next = upcoming.getOrNull(idx + 1),
                            today = today,
                            isFirst = idx == 0
                        )
                    }
                }
            }
            val dotsCount = if (wide) rightPageCount else upcoming.size.coerceAtMost(6)
            val activeDotIndex = if (wide) activeWidePage else safeIndex.coerceAtMost(5)
            val showDots = if (wide) rightPageCount > 1 else upcoming.size > 1
            if (showDots) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 1.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    repeat(dotsCount) { dot ->
                        val activeDot = dot == activeDotIndex
                        Box(
                            modifier = Modifier
                                .padding(horizontal = 2.dp)
                                .width(if (activeDot) 10.dp else 4.dp)
                                .height(3.dp)
                                .clip(RoundedCornerShape(99.dp))
                                .background(if (activeDot) Blue else Muted.copy(alpha = 0.3f))
                        )
                    }
                }
            }
        }
        }
    }
}

@Composable
private fun ExamMiniCard(
    exam: UpcomingExam,
    today: LocalDate,
    selected: Boolean,
    modifier: Modifier = Modifier
) {
    val days = ChronoUnit.DAYS.between(today, exam.date).coerceAtLeast(0)
    val shape = RoundedCornerShape(10.dp)
    val meta = exam.entry.timeRange() + if (exam.entry.note.isNotBlank()) " · ${exam.entry.note}" else ""
    Column(
        modifier = modifier
            .height(64.dp)
            .clip(shape)
            .background(if (selected) BlueSoft else Color.Transparent)
            .border(1.dp, if (selected) Blue.copy(alpha = 0.55f) else LineSoft, shape)
            .padding(horizontal = 9.dp, vertical = 5.dp),
        verticalArrangement = Arrangement.Center
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            BasicText(
                text = formatExamDateShort(exam.date),
                style = TextStyle(
                    fontFamily = AppFont,
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = if (selected) BlueDeep else Ink,
                    fontFeatureSettings = "tnum"
                )
            )
            Spacer(Modifier.width(4.dp))
            BasicText(
                text = WidgetWeekdays[exam.date.dayOfWeek.value - 1],
                style = TextStyle(fontFamily = AppFont, fontSize = 9.5.sp, color = Muted)
            )
            Spacer(Modifier.weight(1f))
            BasicText(
                text = if (days == 0L) "今天" else "${days}天",
                style = TextStyle(
                    fontFamily = AppFont,
                    fontSize = 9.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = if (days <= 3) Color(0xFFD64545) else Muted,
                    fontFeatureSettings = "tnum"
                )
            )
        }
        Spacer(Modifier.height(2.dp))
        BasicText(
            text = exam.entry.title,
            style = TextStyle(
                fontFamily = AppFont,
                fontSize = 12.5.sp,
                lineHeight = 15.sp,
                fontWeight = FontWeight.SemiBold,
                color = Ink
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(Modifier.height(1.dp))
        BasicText(
            text = meta,
            style = TextStyle(
                fontFamily = AppFont,
                fontSize = 10.sp,
                lineHeight = 12.sp,
                color = Ink2
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun ExamSchedulePage(
    current: UpcomingExam,
    next: UpcomingExam?,
    today: LocalDate,
    isFirst: Boolean
) {
    val days = ChronoUnit.DAYS.between(today, current.date).coerceAtLeast(0)
    Row(
        modifier = Modifier.fillMaxSize(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(
            modifier = Modifier.width(60.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            if (days == 0L) {
                BasicText(
                    text = "今天",
                    style = TextStyle(
                        fontFamily = AppFont,
                        fontSize = 24.sp,
                        lineHeight = 30.sp,
                        fontWeight = FontWeight.Bold,
                        color = Blue
                    )
                )
            } else {
                Row(verticalAlignment = Alignment.Bottom) {
                    BasicText(
                        text = days.toString(),
                        style = TextStyle(
                            fontFamily = AppFont,
                            fontSize = 30.sp,
                            lineHeight = 32.sp,
                            fontWeight = FontWeight.Bold,
                            color = Blue,
                            fontFeatureSettings = "tnum"
                        )
                    )
                    BasicText(
                        text = "天",
                        modifier = Modifier.padding(bottom = 4.dp),
                        style = TextStyle(
                            fontFamily = AppFont,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = Blue
                        )
                    )
                }
            }
            BasicText(
                text = when {
                    days == 0L -> "今日考试"
                    isFirst -> "距下一场"
                    else -> "距考试"
                },
                style = TextStyle(fontFamily = AppFont, fontSize = 10.5.sp, color = Muted)
            )
        }
        Spacer(Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            BasicText(
                text = current.entry.title,
                style = TextStyle(
                    fontFamily = AppFont,
                    fontSize = 15.sp,
                    lineHeight = 20.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Ink
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(2.dp))
            BasicText(
                text = "${formatExamDate(current.date)} · ${current.entry.timeRange()}",
                style = TextStyle(
                    fontFamily = AppFont,
                    fontSize = 12.sp,
                    lineHeight = 16.sp,
                    color = Ink2
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (current.entry.note.isNotBlank()) {
                Spacer(Modifier.height(1.dp))
                BasicText(
                    text = current.entry.note,
                    style = TextStyle(
                        fontFamily = AppFont,
                        fontSize = 11.sp,
                        lineHeight = 15.sp,
                        color = Muted
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (next != null) {
                Spacer(Modifier.height(2.dp))
                BasicText(
                    text = "下一场：${next.entry.title} ${formatExamDateShort(next.date)}",
                    style = TextStyle(
                        fontFamily = AppFont,
                        fontSize = 11.sp,
                        lineHeight = 15.sp,
                        color = BlueDeep
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

private val WidgetFavoriteRed = Color(0xFFD64545)
private val WidgetFavoriteDeep = Color(0xFF9E3631)
private val WidgetFavoriteSoft = Color(0xFFFBE3DE)
private val WidgetFavoriteMuted = Color(0xFF9A5B55)

/**
 * 收藏小组件：延续收藏回廊的暖玫色与丝带语言，展示当前选中书籍的收藏量、
 * 最近一条收藏预览，点击整张卡片进入该书的收藏回廊。
 */
@Composable
private fun FavoritesWidget(
    bookmarkedCards: List<Card>,
    selectedBook: Book?,
    onOpenFavorites: (String) -> Unit,
    active: Boolean
) {
    val haptics = rememberHaptics()
    val interaction = remember { MutableInteractionSource() }
    val bookCards = remember(bookmarkedCards, selectedBook?.id) {
        if (selectedBook == null) emptyList() else bookmarkedCards.filter { it.bookId == selectedBook.id }
    }
    val preview = bookCards.lastOrNull()
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(Color(0xFFFFF9F7), Color(0xFFFBEDE8))
                )
            )
            .clickable(
                interactionSource = interaction,
                indication = null,
                enabled = active,
                onClick = {
                    haptics.tap()
                    selectedBook?.id?.let(onOpenFavorites)
                }
            )
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            val topRibbon = Path().apply {
                moveTo(w * 0.62f, -h * 0.10f)
                cubicTo(w * 0.80f, h * 0.06f, w * 0.72f, h * 0.34f, w * 1.05f, h * 0.42f)
            }
            drawPath(
                topRibbon,
                color = WidgetFavoriteSoft.copy(alpha = 0.85f),
                style = Stroke(width = 26.dp.toPx(), cap = StrokeCap.Round)
            )
            drawPath(
                topRibbon,
                color = WidgetFavoriteRed.copy(alpha = 0.06f),
                style = Stroke(width = 26.dp.toPx(), cap = StrokeCap.Round)
            )
            val bottomRibbon = Path().apply {
                moveTo(-w * 0.05f, h * 0.78f)
                cubicTo(w * 0.12f, h * 0.72f, w * 0.10f, h * 0.92f, w * 0.26f, h * 1.06f)
            }
            drawPath(
                bottomRibbon,
                color = WidgetFavoriteSoft.copy(alpha = 0.55f),
                style = Stroke(width = 32.dp.toPx(), cap = StrokeCap.Round)
            )
            // 右上角垂下的红色书签丝带
            val rw = 13.dp.toPx()
            val rh = 42.dp.toPx()
            val rx = w - rw - 18.dp.toPx()
            val ribbon = Path().apply {
                moveTo(rx, 0f)
                lineTo(rx + rw, 0f)
                lineTo(rx + rw, rh)
                lineTo(rx + rw / 2f, rh - 7.dp.toPx())
                lineTo(rx, rh)
                close()
            }
            drawPath(ribbon, color = WidgetFavoriteRed.copy(alpha = 0.10f))
        }
        // 金色隶书“收藏”大字虚影
        BasicText(
            text = "收藏",
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 10.dp, bottom = 0.dp),
            style = TextStyle(
                fontFamily = LibianFont,
                fontSize = 56.sp,
                lineHeight = 60.sp,
                letterSpacing = 2.sp,
                brush = Brush.verticalGradient(
                    listOf(
                        Color(0xFFE2B45C).copy(alpha = 0.26f),
                        Color(0xFFC08A2E).copy(alpha = 0.08f)
                    )
                )
            )
        )
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(start = 18.dp, end = 14.dp, top = 12.dp, bottom = 11.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .width(3.dp)
                        .height(12.dp)
                        .clip(RoundedCornerShape(99.dp))
                        .background(WidgetFavoriteRed)
                )
                Spacer(Modifier.width(6.dp))
                BasicText(
                    text = "收藏",
                    style = TextOverline.copy(color = WidgetFavoriteDeep)
                )
                Spacer(Modifier.width(8.dp))
                BasicText(
                    text = selectedBook?.let { "《${it.title}》" } ?: "收藏回廊",
                    modifier = Modifier.weight(1f),
                    style = TextStyle(
                        fontFamily = AppFont,
                        fontSize = 11.sp,
                        color = WidgetFavoriteMuted,
                        textAlign = TextAlign.End
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(Modifier.height(4.dp))
            if (bookCards.isEmpty()) {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    verticalArrangement = Arrangement.Center
                ) {
                    BasicText(
                        text = "本书暂无收藏",
                        style = TextStyle(
                            fontFamily = AppFont,
                            fontSize = 14.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = Ink
                        )
                    )
                    Spacer(Modifier.height(2.dp))
                    BasicText(
                        text = "长按卡片下滑即可收藏 · 点击进入收藏回廊",
                        style = TextStyle(fontFamily = AppFont, fontSize = 11.5.sp, color = WidgetFavoriteMuted)
                    )
                }
            } else {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // 左侧：收藏数量
                    Column(modifier = Modifier.width(78.dp)) {
                        Row(verticalAlignment = Alignment.Bottom) {
                            BasicText(
                                text = bookCards.size.toString(),
                                style = TextStyle(
                                    fontFamily = AppFont,
                                    fontSize = 28.sp,
                                    lineHeight = 30.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Ink,
                                    fontFeatureSettings = "tnum"
                                )
                            )
                            BasicText(
                                text = "张",
                                modifier = Modifier.padding(bottom = 4.dp, start = 2.dp),
                                style = TextStyle(
                                    fontFamily = AppFont,
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = WidgetFavoriteDeep
                                )
                            )
                        }
                        BasicText(
                            text = "本书已收藏",
                            style = TextStyle(fontFamily = AppFont, fontSize = 10.5.sp, color = WidgetFavoriteMuted)
                        )
                    }
                    Spacer(Modifier.width(10.dp))
                    Box(
                        modifier = Modifier
                            .width(1.dp)
                            .height(38.dp)
                            .background(WidgetFavoriteSoft)
                    )
                    Spacer(Modifier.width(12.dp))
                    // 右侧：最近一条收藏 + 回廊书签轨道
                    Column(modifier = Modifier.weight(1f)) {
                        if (preview != null) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (preview.chapter.isNotBlank()) {
                                    BasicText(
                                        text = preview.chapter,
                                        style = TextStyle(
                                            fontFamily = AppFont,
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Medium,
                                            color = WidgetFavoriteDeep
                                        ),
                                        maxLines = 1
                                    )
                                    Spacer(Modifier.width(5.dp))
                                }
                                BasicText(
                                    text = preview.title,
                                    modifier = Modifier.weight(1f),
                                    style = TextStyle(
                                        fontFamily = AppFont,
                                        fontSize = 12.5.sp,
                                        lineHeight = 15.5.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = Ink
                                    ),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        Spacer(Modifier.height(5.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            // 横向丝带轨道 + 每个收藏一枚垂挂的红色书签刻度
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(20.dp)
                            ) {
                                val total = bookCards.size
                                val maxTicks = 8
                                val extra = (total - maxTicks).coerceAtLeast(0)
                                Canvas(modifier = Modifier.fillMaxSize()) {
                                    val lineY = 5.dp.toPx()
                                    val startX = 3.dp.toPx()
                                    val endX = size.width - if (extra > 0) 26.dp.toPx() else 3.dp.toPx()
                                    drawLine(
                                        brush = Brush.horizontalGradient(
                                            colors = listOf(
                                                WidgetFavoriteSoft,
                                                WidgetFavoriteRed.copy(alpha = 0.35f),
                                                WidgetFavoriteSoft
                                            ),
                                            startX = startX,
                                            endX = endX
                                        ),
                                        start = Offset(startX, lineY),
                                        end = Offset(endX, lineY),
                                        strokeWidth = 2.dp.toPx(),
                                        cap = StrokeCap.Round
                                    )
                                    val tickCount = total.coerceAtMost(maxTicks)
                                    val step = if (maxTicks > 1) (endX - startX) / (maxTicks - 1) else 0f
                                    for (i in 0 until tickCount) {
                                        val latest = i == tickCount - 1
                                        val x = startX + step * i
                                        val w = if (latest) 7.dp.toPx() else 4.5.dp.toPx()
                                        val h = if (latest) 15.dp.toPx() else 10.dp.toPx()
                                        val top = lineY - if (latest) 1.dp.toPx() else 0f
                                        val path = Path().apply {
                                            moveTo(x - w / 2f, top)
                                            lineTo(x + w / 2f, top)
                                            lineTo(x + w / 2f, top + h)
                                            lineTo(x, top + h - w * 0.45f)
                                            lineTo(x - w / 2f, top + h)
                                            close()
                                        }
                                        drawPath(
                                            path,
                                            color = if (latest) {
                                                WidgetFavoriteRed
                                            } else {
                                                WidgetFavoriteRed.copy(alpha = 0.30f)
                                            }
                                        )
                                    }
                                }
                                if (extra > 0) {
                                    BasicText(
                                        text = "+$extra",
                                        modifier = Modifier.align(Alignment.CenterEnd),
                                        style = TextStyle(
                                            fontFamily = AppFont,
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = WidgetFavoriteRed,
                                            fontFeatureSettings = "tnum"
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

private val WidgetExerciseGreen = Color(0xFF2E8B6E)
private val WidgetExerciseDeep = Color(0xFF1E6350)
private val WidgetExerciseSoft = Color(0xFFDDF1E7)
private val WidgetExerciseMuted = Color(0xFF648578)

private data class ExercisePreview(
    val item: ExerciseItem,
    val chapterShort: String,
    val numberInChapter: Int
)

/**
 * 课后习题小组件：每日展示一道习题的题干与答案要点，
 * 宽屏左侧题干、右侧完整分点答案；点击整张卡片进入课后习题页。
 */
@Composable
private fun ExercisesWidget(
    exercises: List<ExerciseItem>,
    selectedBook: Book?,
    onOpenExercises: (String) -> Unit,
    active: Boolean
) {
    val haptics = rememberHaptics()
    val interaction = remember { MutableInteractionSource() }
    val bookExercises = remember(exercises, selectedBook?.id) {
        if (selectedBook == null) {
            emptyList()
        } else {
            exercises.filter { item ->
                if (item.bookId != selectedBook.id) return@filter false
                if (selectedBook.id != "marx_philosophy") return@filter true
                val inExcludedChapter = item.chapter.startsWith("第五章") ||
                    item.chapter.startsWith("第六章") ||
                    item.chapter.startsWith("第十二章") ||
                    item.chapter.startsWith("第十三章")
                val isNormalOrKaodian = item.category.isBlank() || item.category == "kaodian"
                !(inExcludedChapter && isNormalOrKaodian)
            }
        }
    }
    val preview = remember(bookExercises) {
        if (bookExercises.isEmpty()) {
            null
        } else {
            val item = bookExercises[(LocalDate.now().toEpochDay() % bookExercises.size).toInt()]
            val chapterItems = bookExercises.filter { it.chapter == item.chapter && it.category == item.category }
            ExercisePreview(
                item = item,
                chapterShort = item.chapter.substringBefore(' '),
                numberInChapter = chapterItems.indexOf(item) + 1
            )
        }
    }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(Color(0xFFF6FCF9), Color(0xFFE8F6EF))
                )
            )
            .clickable(
                interactionSource = interaction,
                indication = null,
                enabled = active,
                onClick = {
                    if (bookExercises.isNotEmpty()) {
                        haptics.tap()
                        selectedBook?.id?.let(onOpenExercises)
                    }
                }
            )
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            val topArc = Path().apply {
                moveTo(w * 0.64f, -h * 0.08f)
                cubicTo(w * 0.82f, h * 0.05f, w * 0.74f, h * 0.32f, w * 1.05f, h * 0.40f)
            }
            drawPath(
                topArc,
                color = WidgetExerciseSoft.copy(alpha = 0.85f),
                style = Stroke(width = 26.dp.toPx(), cap = StrokeCap.Round)
            )
            val bottomArc = Path().apply {
                moveTo(-w * 0.05f, h * 0.78f)
                cubicTo(w * 0.12f, h * 0.72f, w * 0.10f, h * 0.92f, w * 0.26f, h * 1.06f)
            }
            drawPath(
                bottomArc,
                color = WidgetExerciseSoft.copy(alpha = 0.55f),
                style = Stroke(width = 32.dp.toPx(), cap = StrokeCap.Round)
            )
            // 右上角垂下的青绿书签
            val rw = 13.dp.toPx()
            val rh = 42.dp.toPx()
            val rx = w - rw - 18.dp.toPx()
            val ribbon = Path().apply {
                moveTo(rx, 0f)
                lineTo(rx + rw, 0f)
                lineTo(rx + rw, rh)
                lineTo(rx + rw / 2f, rh - 7.dp.toPx())
                lineTo(rx, rh)
                close()
            }
            drawPath(ribbon, color = WidgetExerciseGreen.copy(alpha = 0.10f))
        }
        // 青绿隶书“习题”大字虚影
        BasicText(
            text = "习题",
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 10.dp, bottom = 0.dp),
            style = TextStyle(
                fontFamily = LibianFont,
                fontSize = 56.sp,
                lineHeight = 60.sp,
                letterSpacing = 2.sp,
                brush = Brush.verticalGradient(
                    listOf(
                        WidgetExerciseGreen.copy(alpha = 0.22f),
                        Color(0xFF79BFA8).copy(alpha = 0.07f)
                    )
                )
            )
        )
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(start = 18.dp, end = 14.dp, top = 10.dp, bottom = 9.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .width(3.dp)
                        .height(12.dp)
                        .clip(RoundedCornerShape(99.dp))
                        .background(WidgetExerciseGreen)
                )
                Spacer(Modifier.width(6.dp))
                BasicText(
                    text = "课后习题",
                    style = TextOverline.copy(color = WidgetExerciseDeep)
                )
                Spacer(Modifier.width(8.dp))
                BasicText(
                    text = selectedBook?.let { "《${it.title}》" } ?: "课后习题",
                    modifier = Modifier.weight(1f),
                    style = TextStyle(
                        fontFamily = AppFont,
                        fontSize = 11.sp,
                        color = WidgetExerciseMuted,
                        textAlign = TextAlign.End
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(Modifier.height(2.dp))
            if (bookExercises.isEmpty() || preview == null) {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    verticalArrangement = Arrangement.Center
                ) {
                    BasicText(
                        text = "本书暂无课后习题",
                        style = TextStyle(
                            fontFamily = AppFont,
                            fontSize = 14.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = Ink
                        )
                    )
                }
            } else {
                BoxWithConstraints(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                ) {
                    if (maxWidth >= WideWidgetBreakpoint) {
                        WideExercisePreview(preview)
                    } else {
                        CompactExercisePreview(preview)
                    }
                }
            }
        }
    }
}

@Composable
private fun CompactExercisePreview(preview: ExercisePreview) {
    val item = preview.item
    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.Center
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.Top
        ) {
            BasicText(
                text = "${preview.chapterShort} · 第${preview.numberInChapter}题",
                style = TextStyle(
                    fontFamily = AppFont,
                    fontSize = 10.sp,
                    lineHeight = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = WidgetExerciseDeep
                ),
                maxLines = 1
            )
            Spacer(Modifier.width(6.dp))
            BasicText(
                text = item.question,
                modifier = Modifier.weight(1f),
                style = TextStyle(
                    fontFamily = AppFont,
                    fontSize = 12.5.sp,
                    lineHeight = 16.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Ink
                ),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
        Spacer(Modifier.height(3.dp))
        Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
            item.points.take(3).forEachIndexed { index, point ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.Top
                ) {
                    BasicText(
                        text = exerciseCircledNumber(index),
                        style = TextStyle(
                            fontFamily = AppFont,
                            fontSize = 10.5.sp,
                            lineHeight = 13.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = WidgetExerciseGreen
                        )
                    )
                    Spacer(Modifier.width(4.dp))
                    BasicText(
                        text = exercisePointPreview(point),
                        modifier = Modifier.weight(1f),
                        style = TextStyle(
                            fontFamily = AppFont,
                            fontSize = 11.sp,
                            lineHeight = 13.5.sp,
                            color = WidgetExerciseMuted
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
private fun WideExercisePreview(preview: ExercisePreview) {
    val item = preview.item
    Row(
        modifier = Modifier.fillMaxSize(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(0.82f)) {
            BasicText(
                text = "${preview.chapterShort} · 第${preview.numberInChapter}题",
                style = TextStyle(
                    fontFamily = AppFont,
                    fontSize = 10.5.sp,
                    lineHeight = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = WidgetExerciseDeep
                ),
                maxLines = 1
            )
            Spacer(Modifier.height(2.dp))
            BasicText(
                text = item.question,
                style = TextStyle(
                    fontFamily = AppFont,
                    fontSize = 14.sp,
                    lineHeight = 18.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Ink
                ),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
        Spacer(Modifier.width(14.dp))
        Box(
            modifier = Modifier
                .width(1.dp)
                .height(44.dp)
                .background(WidgetExerciseSoft)
        )
        Spacer(Modifier.width(14.dp))
        Column(
            modifier = Modifier.weight(1.65f),
            verticalArrangement = Arrangement.spacedBy(0.5.dp)
        ) {
            item.points.take(6).forEachIndexed { index, point ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.Top
                ) {
                    BasicText(
                        text = exerciseCircledNumber(index),
                        modifier = Modifier.width(15.dp),
                        style = TextStyle(
                            fontFamily = AppFont,
                            fontSize = 10.5.sp,
                            lineHeight = 12.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = WidgetExerciseGreen
                        )
                    )
                    BasicText(
                        text = exercisePointPreview(point),
                        modifier = Modifier.weight(1f),
                        style = TextStyle(
                            fontFamily = AppFont,
                            fontSize = 10.5.sp,
                            lineHeight = 12.5.sp,
                            color = Ink2
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

private val WidgetExamAmber = Color(0xFFC8892A)
private val WidgetExamDeep = Color(0xFF7A5316)

@Composable
private fun ExamDocsWidget(
    docs: List<ExamDoc>,
    onOpenExamDocs: (String) -> Unit,
    active: Boolean
) {
    val haptics = rememberHaptics()
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(Color(0xFFFFFCF5), Color(0xFFF8EEDC))
                )
            )
    ) {
        // 右下角茶色大字虚影
        BasicText(
            text = "考",
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 10.dp, bottom = 0.dp),
            style = TextStyle(
                fontFamily = LibianFont,
                fontSize = 56.sp,
                lineHeight = 60.sp,
                color = WidgetExamAmber.copy(alpha = 0.10f)
            )
        )
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(start = 18.dp, end = 14.dp, top = 12.dp, bottom = 12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .width(3.dp)
                        .height(12.dp)
                        .clip(RoundedCornerShape(99.dp))
                        .background(WidgetExamAmber)
                )
                Spacer(Modifier.width(6.dp))
                BasicText(
                    text = "考试相关",
                    style = TextOverline.copy(color = WidgetExamDeep)
                )
            }
            Spacer(Modifier.height(10.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                docs.forEach { doc ->
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color.White.copy(alpha = 0.82f))
                            .border(
                                1.dp,
                                WidgetExamAmber.copy(alpha = 0.28f),
                                RoundedCornerShape(12.dp)
                            )
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                                enabled = active,
                                onClick = {
                                    haptics.tap()
                                    onOpenExamDocs(doc.id)
                                }
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        BasicText(
                            text = doc.title,
                            style = TextStyle(
                                fontFamily = AppFont,
                                fontSize = 13.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = WidgetExamDeep
                            )
                        )
                    }
                }
            }
        }
    }
}
