package com.flashcard.app.ui

import android.app.DatePickerDialog
import android.app.TimePickerDialog
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.zIndex
import com.flashcard.app.R
import com.flashcard.app.model.ExamEntry
import com.flashcard.app.model.defaultExamEndTime
import com.flashcard.app.model.formatExamDate
import java.time.LocalDate
import java.time.LocalTime
import java.util.UUID

@Composable
fun ExamScheduleEditorDialog(
    entries: List<ExamEntry>,
    onChange: (List<ExamEntry>) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val haptics = rememberHaptics()
    var formOpen by remember { mutableStateOf(false) }
    var editingId by remember { mutableStateOf<String?>(null) }
    var draftTitle by remember { mutableStateOf("") }
    var draftDate by remember { mutableStateOf(LocalDate.now().toString()) }
    var draftTime by remember { mutableStateOf("09:00") }
    var draftEndTime by remember { mutableStateOf("11:00") }
    var draftNote by remember { mutableStateOf("") }

    // 列表顺序即持久化顺序：默认由近到远（见 ExamScheduleStore.load），拖拽后按用户排序保存
    val latestEntries by rememberUpdatedState(entries)
    val latestOnChange by rememberUpdatedState(onChange)
    val itemHeights = remember { mutableStateMapOf<String, Int>() }
    var draggingId by remember { mutableStateOf<String?>(null) }
    var dragOffsetY by remember { mutableFloatStateOf(0f) }

    fun openCreate() {
        editingId = null
        draftTitle = ""
        draftDate = LocalDate.now().plusDays(1).toString()
        draftTime = "09:00"
        draftEndTime = defaultExamEndTime("09:00")
        draftNote = ""
        formOpen = true
    }

    fun openEdit(entry: ExamEntry) {
        editingId = entry.id
        draftTitle = entry.title
        draftDate = entry.date
        draftTime = entry.time
        draftEndTime = entry.resolvedEndTime()
        draftNote = entry.note
        formOpen = true
    }

    fun closeForm() {
        formOpen = false
        editingId = null
    }

    fun dragHandleModifier(id: String): Modifier = Modifier.pointerInput(id) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            // 按住手柄即进入可拖拽状态：立刻震动并浮起，提示现在可以开始拖动
            down.consume()
            haptics.confirm()
            draggingId = id
            dragOffsetY = 0f
            try {
                while (true) {
                    val event = awaitPointerEvent()
                    val change = event.changes.firstOrNull { it.id == down.id } ?: break
                    if (!change.pressed) {
                        change.consume()
                        break
                    }
                    val delta = change.positionChange()
                    change.consume()
                    val list = latestEntries
                    val from = list.indexOfFirst { it.id == id }
                    if (from < 0) continue
                    dragOffsetY += delta.y
                    val ownH = (itemHeights[id] ?: 1).toFloat()
                    if (dragOffsetY > 0f && from < list.size - 1) {
                        val below = list[from + 1]
                        val belowH = (itemHeights[below.id] ?: 1).toFloat()
                        if (dragOffsetY > (ownH + belowH) / 2f) {
                            val updated = list.toMutableList().apply { add(from + 1, removeAt(from)) }
                            latestOnChange(updated)
                            dragOffsetY -= belowH
                            haptics.tick()
                        }
                    } else if (dragOffsetY < 0f && from > 0) {
                        val above = list[from - 1]
                        val aboveH = (itemHeights[above.id] ?: 1).toFloat()
                        if (dragOffsetY < -(ownH + aboveH) / 2f) {
                            val updated = list.toMutableList().apply { add(from - 1, removeAt(from)) }
                            latestOnChange(updated)
                            dragOffsetY += aboveH
                            haptics.tick()
                        }
                    }
                }
            } finally {
                if (draggingId == id) {
                    draggingId = null
                    dragOffsetY = 0f
                }
            }
        }
    }

    fun saveForm() {
        val title = draftTitle.trim()
        if (title.isEmpty()) return
        val start = draftTime
        val end = if (draftEndTime.isBlank() || draftEndTime <= start) {
            defaultExamEndTime(start)
        } else {
            draftEndTime
        }
        val entry = ExamEntry(
            id = editingId ?: UUID.randomUUID().toString(),
            title = title,
            date = draftDate,
            time = start,
            endTime = end,
            note = draftNote.trim()
        )
        onChange(entries.filter { it.id != entry.id } + entry)
        haptics.confirm()
        closeForm()
    }

    Dialog(
        onDismissRequest = { if (formOpen) closeForm() else onDismiss() },
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .imePadding()
                .background(Color(0x880B1220))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = { if (formOpen) closeForm() else onDismiss() }
                ),
            contentAlignment = Alignment.Center
        ) {
            Column(
                modifier = Modifier
                    .padding(horizontal = 18.dp)
                    .widthIn(max = 520.dp)
                    .fillMaxWidth()
                    .heightIn(max = 600.dp)
                    .clip(RoundedCornerShape(24.dp))
                    .background(Color.White)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {}
                    )
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 18.dp, vertical = 16.dp)
            ) {
                if (!formOpen) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        BasicText(
                            text = "考试时间安排",
                            style = TextHeading
                        )
                        Spacer(Modifier.weight(1f))
                        RoundIconButton(
                            iconRes = R.drawable.ic_ip_close,
                            description = "关闭",
                            onClick = onDismiss
                        )
                    }
                    Spacer(Modifier.height(6.dp))
                    if (entries.isEmpty()) {
                        BasicText(
                            text = "还没有考试安排，点击下方按钮添加考试时间",
                            style = TextBodySmall.copy(color = Muted)
                        )
                    } else {
                        entries.forEachIndexed { index, entry ->
                            key(entry.id) {
                                val dragging = draggingId == entry.id
                                val translationY = if (dragging) dragOffsetY else 0f
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .onGloballyPositioned { itemHeights[entry.id] = it.size.height }
                                        .zIndex(if (dragging) 1f else 0f)
                                        .graphicsLayer {
                                            this.translationY = translationY
                                            shadowElevation = if (dragging) 8.dp.toPx() else 0f
                                            alpha = if (dragging) 0.96f else 1f
                                        }
                                        .background(if (dragging) Color.White else Color.Transparent)
                                ) {
                                    if (index > 0) {
                                        Box(
                                            Modifier
                                                .fillMaxWidth()
                                                .height(1.dp)
                                                .background(LineSoft)
                                        )
                                    }
                                    ExamEntryRow(
                                        entry = entry,
                                        dragging = dragging,
                                        dragHandleModifier = dragHandleModifier(entry.id),
                                        onEdit = { openEdit(entry) },
                                        onDelete = {
                                            haptics.tap()
                                            onChange(entries.filter { it.id != entry.id })
                                        }
                                    )
                                }
                            }
                        }
                    }
                    Spacer(Modifier.height(14.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(46.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(BlueSoft)
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                                onClick = {
                                    haptics.tap()
                                    openCreate()
                                }
                            ),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_ip_plus),
                            contentDescription = null,
                            tint = BlueDeep,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        BasicText(
                            text = "添加考试时间",
                            style = TextStyle(
                                fontFamily = AppFont,
                                fontSize = 14.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = BlueDeep
                            )
                        )
                    }
                } else {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        RoundIconButton(
                            iconRes = R.drawable.ic_ip_arrow_left,
                            description = "返回",
                            onClick = { closeForm() }
                        )
                        Spacer(Modifier.width(2.dp))
                        BasicText(
                            text = if (editingId == null) "添加考试" else "编辑考试",
                            style = TextHeading
                        )
                        Spacer(Modifier.weight(1f))
                        RoundIconButton(
                            iconRes = R.drawable.ic_ip_close,
                            description = "关闭",
                            onClick = onDismiss
                        )
                    }
                    Spacer(Modifier.height(14.dp))
                    FieldLabel("考试名称")
                    EditorField(
                        value = draftTitle,
                        onValueChange = { draftTitle = it },
                        placeholder = "例如：马克思主义哲学"
                    )
                    Spacer(Modifier.height(12.dp))
                    FieldLabel("考试日期")
                    PickerField(
                        iconRes = R.drawable.ic_ip_calendar,
                        text = formatExamDate(
                            runCatching { LocalDate.parse(draftDate) }
                                .getOrDefault(LocalDate.now())
                        ),
                        onClick = {
                            val date = runCatching { LocalDate.parse(draftDate) }
                                .getOrDefault(LocalDate.now())
                            DatePickerDialog(
                                context,
                                { _, year, month, day ->
                                    draftDate = LocalDate.of(year, month + 1, day).toString()
                                },
                                date.year,
                                date.monthValue - 1,
                                date.dayOfMonth
                            ).show()
                        }
                    )
                    Spacer(Modifier.height(12.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Column(Modifier.weight(1f)) {
                            FieldLabel("开始时间")
                            PickerField(
                                iconRes = R.drawable.ic_ip_time,
                                text = draftTime,
                                onClick = {
                                    val time = runCatching { LocalTime.parse(draftTime) }
                                        .getOrDefault(LocalTime.of(9, 0))
                                    TimePickerDialog(
                                        context,
                                        { _, hour, minute ->
                                            val picked = "%02d:%02d".format(hour, minute)
                                            draftTime = picked
                                            if (draftEndTime <= picked) {
                                                draftEndTime = defaultExamEndTime(picked)
                                            }
                                        },
                                        time.hour,
                                        time.minute,
                                        true
                                    ).show()
                                }
                            )
                        }
                        Column(Modifier.weight(1f)) {
                            FieldLabel("结束时间")
                            PickerField(
                                iconRes = R.drawable.ic_ip_time,
                                text = draftEndTime,
                                onClick = {
                                    val time = runCatching { LocalTime.parse(draftEndTime) }
                                        .getOrDefault(LocalTime.of(11, 0))
                                    TimePickerDialog(
                                        context,
                                        { _, hour, minute ->
                                            val picked = "%02d:%02d".format(hour, minute)
                                            draftEndTime = if (picked <= draftTime) {
                                                defaultExamEndTime(draftTime)
                                            } else {
                                                picked
                                            }
                                        },
                                        time.hour,
                                        time.minute,
                                        true
                                    ).show()
                                }
                            )
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    FieldLabel("备注（可选）")
                    EditorField(
                        value = draftNote,
                        onValueChange = { draftNote = it },
                        placeholder = "考点 / 考场 / 座位号"
                    )
                    Spacer(Modifier.height(18.dp))
                    val canSave = draftTitle.isNotBlank()
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(46.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(if (canSave) Blue else Color(0xFFD5DBE6))
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                                enabled = canSave,
                                onClick = { saveForm() }
                            ),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        BasicText(
                            text = "保存",
                            style = TextStyle(
                                fontFamily = AppFont,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = Color.White
                            )
                        )
                    }
                    if (editingId != null) {
                        Spacer(Modifier.height(10.dp))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(40.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .clickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = null,
                                    onClick = {
                                        val id = editingId ?: return@clickable
                                        haptics.tap()
                                        onChange(entries.filter { it.id != id })
                                        closeForm()
                                    }
                                ),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.ic_ip_delete),
                                contentDescription = null,
                                tint = Red,
                                modifier = Modifier.size(15.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            BasicText(
                                text = "删除这场考试",
                                style = TextStyle(
                                    fontFamily = AppFont,
                                    fontSize = 13.5.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = Red
                                )
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ExamEntryRow(
    entry: ExamEntry,
    dragging: Boolean,
    dragHandleModifier: Modifier,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    val haptics = rememberHaptics()
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = dragHandleModifier
                .size(34.dp)
                .clip(CircleShape),
            contentAlignment = Alignment.Center
        ) {
            DragHandleIcon(tint = if (dragging) Blue else Muted)
        }
        Spacer(Modifier.width(4.dp))
        Column(
            modifier = Modifier
                .weight(1f)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {
                        haptics.tap()
                        onEdit()
                    }
                )
        ) {
            BasicText(
                text = entry.title,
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
            Spacer(Modifier.height(3.dp))
            val date = entry.localDate()
            BasicText(
                text = buildString {
                    if (date != null) append(formatExamDate(date)).append(" · ")
                    append(entry.timeRange())
                },
                style = TextStyle(
                    fontFamily = AppFont,
                    fontSize = 12.5.sp,
                    color = Muted
                )
            )
            if (entry.note.isNotBlank()) {
                Spacer(Modifier.height(2.dp))
                BasicText(
                    text = entry.note,
                    style = TextStyle(
                        fontFamily = AppFont,
                        fontSize = 12.sp,
                        color = Muted
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        Spacer(Modifier.width(6.dp))
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(CircleShape)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onDelete
                ),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_ip_delete),
                contentDescription = "删除",
                tint = Muted,
                modifier = Modifier.size(16.dp)
            )
        }
    }
}

@Composable
private fun DragHandleIcon(tint: Color) {
    Canvas(modifier = Modifier.size(18.dp)) {
        val stroke = 1.8.dp.toPx()
        val gap = size.height / 4f
        for (i in 0..2) {
            val y = gap * (i + 1)
            drawLine(
                color = tint,
                start = Offset(size.width * 0.2f, y),
                end = Offset(size.width * 0.8f, y),
                strokeWidth = stroke,
                cap = StrokeCap.Round
            )
        }
    }
}

@Composable
private fun RoundIconButton(
    iconRes: Int,
    description: String,
    onClick: () -> Unit
) {
    val haptics = rememberHaptics()
    Box(
        modifier = Modifier
            .size(36.dp)
            .clip(CircleShape)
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
        Icon(
            painter = painterResource(iconRes),
            contentDescription = description,
            tint = Ink,
            modifier = Modifier.size(18.dp)
        )
    }
}

@Composable
private fun FieldLabel(text: String) {
    BasicText(
        text = text,
        modifier = Modifier.padding(start = 2.dp, bottom = 6.dp),
        style = TextOverline
    )
}

@Composable
private fun EditorField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(46.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(Color(0xFFF5F7FB))
            .border(1.dp, Line, RoundedCornerShape(12.dp))
            .padding(horizontal = 12.dp),
        contentAlignment = Alignment.CenterStart
    ) {
        if (value.isEmpty()) {
            BasicText(
                text = placeholder,
                style = TextStyle(fontFamily = AppFont, fontSize = 14.sp, color = Muted)
            )
        }
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            singleLine = true,
            textStyle = TextStyle(fontFamily = AppFont, fontSize = 14.sp, color = Ink),
            cursorBrush = SolidColor(Blue),
            modifier = Modifier.fillMaxWidth()
        )
    }
}

@Composable
private fun PickerField(
    iconRes: Int,
    text: String,
    onClick: () -> Unit
) {
    val haptics = rememberHaptics()
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(46.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(Color(0xFFF5F7FB))
            .border(1.dp, Line, RoundedCornerShape(12.dp))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = {
                    haptics.tap()
                    onClick()
                }
            )
            .padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            painter = painterResource(iconRes),
            contentDescription = null,
            tint = Blue,
            modifier = Modifier.size(15.dp)
        )
        Spacer(Modifier.width(6.dp))
        BasicText(
            text = text,
            style = TextStyle(
                fontFamily = AppFont,
                fontSize = 13.5.sp,
                fontWeight = FontWeight.Medium,
                color = Ink,
                fontFeatureSettings = "tnum"
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
