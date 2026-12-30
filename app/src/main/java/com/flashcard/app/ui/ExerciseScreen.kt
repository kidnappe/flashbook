package com.flashcard.app.ui

import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.flashcard.app.R
import com.flashcard.app.model.Book
import com.flashcard.app.model.Card
import com.flashcard.app.model.ExerciseItem
import com.flashcard.app.model.ObjectiveQuestion
import kotlinx.coroutines.launch

private val ExerciseBg = Color(0xFFF3FAF6)
private val ExerciseGreen = Color(0xFF2E8B6E)
private val ExerciseDeep = Color(0xFF1E6350)
private val ExerciseSoft = Color(0xFFDDF1E7)
private val ExerciseMuted = Color(0xFF648578)
private val ExerciseCardBorder = Color(0xFFE2EFE8)

private const val CalcCategory = "calc"
private const val ChaoxingCategory = "chaoxing"
private const val KaodianCategory = "kaodian"
private const val LunshuCategory = "lunshu"

private val SpecialCategories = setOf(CalcCategory, ChaoxingCategory, KaodianCategory, LunshuCategory)

private enum class ExerciseMode(val label: String) {
    EXERCISE("课后题"),
    OBJECTIVE("客观题"),
    CHAOXING("学习通"),
    CALC("计算题"),
    KAODIAN("考点"),
    LUNSHU("论述题")
}

private val CircledNumbers = arrayOf(
    "①", "②", "③", "④", "⑤", "⑥", "⑦", "⑧", "⑨", "⑩",
    "⑪", "⑫", "⑬", "⑭", "⑮", "⑯", "⑰", "⑱", "⑲", "⑳"
)

internal fun exerciseCircledNumber(index: Int): String =
    CircledNumbers.getOrElse(index) { "${index + 1}." }

/** 习题答案中的 Markdown 表格（首行为表头，第二行为分隔行） */
private data class ExerciseTableData(
    val header: List<String>,
    val rows: List<List<String>>
)

private fun parseExerciseTableRow(line: String): List<String> =
    line.trim().trim('|').split('|').map { it.trim() }

private fun parseExerciseTable(text: String): ExerciseTableData? {
    val lines = text.lines().map { it.trim() }.filter { it.isNotEmpty() }
    if (lines.size < 3) return null
    if (!lines[0].startsWith("|") || !lines[1].startsWith("|")) return null
    val separator = lines[1].trim().trim('|').replace("|", "").trim()
    if (separator.isEmpty() || separator.any { it != '-' && it != ':' && it != ' ' }) return null
    if (!separator.contains('-')) return null
    val header = parseExerciseTableRow(lines[0])
    val rows = lines.drop(2)
        .filter { it.startsWith("|") }
        .map { parseExerciseTableRow(it) }
        .filter { row -> row.any { it.isNotEmpty() } }
    if (header.isEmpty() || rows.isEmpty()) return null
    return ExerciseTableData(header, rows)
}

/** 小组件单行预览：多行要点取首行，表格压成一行摘要 */
internal fun exercisePointPreview(point: String): String {
    val firstLine = point.lineSequence().map { it.trim() }.firstOrNull { it.isNotEmpty() }.orEmpty()
    return if (firstLine.startsWith("|")) {
        parseExerciseTableRow(firstLine).filter { it.isNotEmpty() }.joinToString(" · ")
    } else {
        firstLine
    }
}

private data class ExerciseTocEntry(
    val number: Int,
    val item: ExerciseItem,
    val listIndex: Int
)

private data class ExerciseTocChapter(
    val chapter: String,
    val headerIndex: Int,
    val entries: List<ExerciseTocEntry>
)

private fun buildTocChapters(groups: List<Pair<String, List<ExerciseItem>>>): List<ExerciseTocChapter> {
    var index = 0
    return groups.map { (chapter, items) ->
        val headerIndex = index
        index += 1
        val entries = items.mapIndexed { itemIndex, item ->
            ExerciseTocEntry(
                number = itemIndex + 1,
                item = item,
                listIndex = index + itemIndex
            )
        }
        index += items.size
        ExerciseTocChapter(chapter = chapter, headerIndex = headerIndex, entries = entries)
    }
}

@Composable
fun ExerciseScreen(
    visible: Boolean,
    animateIn: Boolean = true,
    book: Book?,
    exercises: List<ExerciseItem>,
    objectives: List<ObjectiveQuestion> = emptyList(),
    cardById: Map<String, Card>,
    examOnly: Boolean = false,
    examCardIds: Set<String> = emptySet(),
    onToggleExamOnly: () -> Unit = {},
    onOpenCard: (Card) -> Unit,
    onClose: () -> Unit
) {
    val haptics = rememberHaptics()
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("study_preferences", Context.MODE_PRIVATE) }
    var showObjectiveAnswers by remember(book?.id) {
        mutableStateOf(prefs.getBoolean("objective_show_answers", false))
    }
    val listState = rememberLazyListState()
    var tocOpen by remember(book?.id) { mutableStateOf(false) }
    var mode by remember(book?.id) { mutableStateOf(ExerciseMode.EXERCISE) }
    LaunchedEffect(visible) {
        if (!visible) {
            // 跳转卡片再返回时需保持原入口（课后题/客观题/学习通等），不能重置 mode
            tocOpen = false
        }
    }
    BackHandler(enabled = visible) {
        if (tocOpen) tocOpen = false else onClose()
    }
    val bookExercises = remember(exercises, book?.id) {
        if (book == null) emptyList() else exercises.filter { it.bookId == book.id }
    }
    val bookObjectives = remember(objectives, book?.id) {
        if (book?.id == "marx_political_economy") objectives else emptyList()
    }
    val hasObjective = bookObjectives.isNotEmpty()
    val hasCalc = remember(bookExercises) { bookExercises.any { it.category == CalcCategory } }
    val hasChaoxing = remember(bookExercises) { bookExercises.any { it.category == ChaoxingCategory } }
    val hasKaodian = remember(bookExercises) { bookExercises.any { it.category == KaodianCategory } }
    val hasLunshu = remember(bookExercises) { bookExercises.any { it.category == LunshuCategory } }
    val availableModes = remember(hasObjective, hasCalc, hasChaoxing, hasKaodian, hasLunshu) {
        ExerciseMode.entries.filter { item ->
            when (item) {
                ExerciseMode.EXERCISE -> true
                ExerciseMode.OBJECTIVE -> hasObjective
                ExerciseMode.CHAOXING -> hasChaoxing
                ExerciseMode.CALC -> hasCalc
                ExerciseMode.KAODIAN -> hasKaodian
                ExerciseMode.LUNSHU -> hasLunshu
            }
        }
    }
    LaunchedEffect(availableModes) {
        if (mode !in availableModes) mode = ExerciseMode.EXERCISE
    }
    val showExamFilter = book?.id == "sociology"
    val pageExercises = remember(bookExercises, mode, examOnly, examCardIds) {
        when (mode) {
            ExerciseMode.EXERCISE -> bookExercises.filter {
                it.category !in SpecialCategories &&
                    (!examOnly || it.cardIds.any { id -> id in examCardIds })
            }
            ExerciseMode.OBJECTIVE -> emptyList()
            ExerciseMode.CHAOXING -> bookExercises.filter { it.category == ChaoxingCategory }
            ExerciseMode.CALC -> bookExercises.filter { it.category == CalcCategory }
            ExerciseMode.KAODIAN -> bookExercises.filter { it.category == KaodianCategory }
            ExerciseMode.LUNSHU -> bookExercises.filter { it.category == LunshuCategory }
        }
    }
    val objectiveItems = remember(bookObjectives) {
        bookObjectives.map {
            ExerciseItem(
                bookId = "marx_political_economy",
                chapter = it.chapter,
                question = it.stem,
                points = emptyList(),
                cardIds = emptyList(),
                category = "objective"
            )
        }
    }
    val pageItems = if (mode == ExerciseMode.OBJECTIVE) objectiveItems else pageExercises
    val objectiveGroups = remember(bookObjectives) {
        bookObjectives.groupBy { it.chapter }.toList()
    }
    val objectiveAnswers = remember(book?.id) { mutableStateMapOf<String, ObjectiveAnswer>() }
    LaunchedEffect(mode, examOnly) {
        listState.scrollToItem(0)
    }
    val groups = remember(pageItems) {
        pageItems.groupBy { it.chapter }.toList()
    }
    val tocChapters = remember(groups) { buildTocChapters(groups) }
    val currentChapter by remember(tocChapters, listState) {
        derivedStateOf {
            if (tocChapters.isEmpty()) {
                ""
            } else {
                val firstIndex = listState.firstVisibleItemIndex
                tocChapters.lastOrNull { firstIndex >= it.headerIndex }?.chapter
                    ?: tocChapters.first().chapter
            }
        }
    }

    fun jumpTo(index: Int) {
        tocOpen = false
        scope.launch { listState.animateScrollToItem(index.coerceAtLeast(0)) }
    }

    AnimatedVisibility(
        visible = visible,
        enter = if (animateIn) pageEnterFromRight() else androidx.compose.animation.EnterTransition.None,
        exit = pageExitToRight(),
        modifier = Modifier.fillMaxSize()
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(ExerciseBg)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {}
                )
        ) {
            ExerciseBackdrop(Modifier.fillMaxSize())
            Column(
                modifier = Modifier
                    .fillMaxSize()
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
                                    onClose()
                                }
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_ip_arrow_left),
                            contentDescription = "返回",
                            tint = Ink,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Spacer(Modifier.width(2.dp))
                    Column(Modifier.weight(1f)) {
                        BasicText(
                            text = book?.title ?: "课后习题",
                            style = TextStyle(
                                fontFamily = AppFont,
                                fontSize = 20.sp,
                                lineHeight = 24.sp,
                                fontWeight = FontWeight.Bold,
                                color = Ink
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (currentChapter.isNotBlank()) {
                            Spacer(Modifier.height(1.dp))
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(6.dp))
                                    .clickable(
                                        interactionSource = remember { MutableInteractionSource() },
                                        indication = null,
                                        onClick = {
                                            haptics.tap()
                                            tocOpen = true
                                        }
                                    )
                                    .padding(vertical = 2.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                BasicText(
                                    text = currentChapter,
                                    modifier = Modifier.weight(1f, fill = false),
                                    style = TextStyle(
                                        fontFamily = AppFont,
                                        fontSize = 12.sp,
                                        lineHeight = 16.sp,
                                        fontWeight = FontWeight.Medium,
                                        color = ExerciseDeep
                                    ),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                    if (mode == ExerciseMode.OBJECTIVE) {
                        Spacer(Modifier.width(6.dp))
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (showObjectiveAnswers) ExerciseGreen else Color.White)
                                .border(
                                    1.dp,
                                    if (showObjectiveAnswers) ExerciseGreen else ExerciseCardBorder,
                                    RoundedCornerShape(8.dp)
                                )
                                .clickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = null,
                                    onClick = {
                                        haptics.tap()
                                        showObjectiveAnswers = !showObjectiveAnswers
                                        prefs.edit().putBoolean("objective_show_answers", showObjectiveAnswers).apply()
                                    }
                                )
                                .padding(horizontal = 10.dp, vertical = 5.dp)
                        ) {
                            BasicText(
                                text = "答案",
                                style = TextStyle(
                                    fontFamily = AppFont,
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (showObjectiveAnswers) Color.White else ExerciseDeep
                                )
                            )
                        }
                    }
                    if (mode == ExerciseMode.EXERCISE && showExamFilter) {
                        Spacer(Modifier.width(6.dp))
                        val shape = RoundedCornerShape(9.dp)
                        Box(
                            modifier = Modifier
                                .size(32.dp)
                                .clip(shape)
                                .background(if (examOnly) Blue else Color.White)
                                .border(1.dp, if (examOnly) Blue else ExerciseCardBorder, shape)
                                .clickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = null,
                                    onClick = {
                                        haptics.tap()
                                        onToggleExamOnly()
                                    }
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            BasicText(
                                text = "考",
                                style = TextStyle(
                                    fontFamily = AppFont,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (examOnly) Color.White else ExerciseDeep
                                )
                            )
                        }
                    }
                    if (pageItems.isNotEmpty()) {
                        Spacer(Modifier.width(8.dp))
                        BasicText(
                            text = "共 ${pageItems.size} 题",
                            modifier = Modifier.padding(end = 8.dp),
                            style = TextStyle(
                                fontFamily = AppFont,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Medium,
                                color = ExerciseDeep
                            )
                        )
                    }
                }
                if (pageItems.isEmpty()) {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        BasicText(
                            text = when (mode) {
                                ExerciseMode.OBJECTIVE -> "暂无客观题"
                                ExerciseMode.CHAOXING -> "暂无学习通主观题"
                                ExerciseMode.CALC -> "暂无计算题"
                                ExerciseMode.KAODIAN -> "暂无考点题"
                                ExerciseMode.LUNSHU -> "暂无论述题"
                                ExerciseMode.EXERCISE -> "本书暂无课后习题"
                            },
                            style = TextStyle(
                                fontFamily = AppFont,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = Ink2
                            )
                        )
                    }
                } else {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier
                            .fillMaxSize()
                            .navigationBarsPadding(),
                        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 28.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        if (mode == ExerciseMode.OBJECTIVE) {
                            objectiveGroups.forEach { (chapter, items) ->
                                item(key = "obj_chapter_$chapter") {
                                    ChapterHeader(chapter)
                                }
                                itemsIndexed(
                                    items = items,
                                    key = { _, question -> question.id }
                                ) { index, question ->
                                    ObjectiveQuestionCard(
                                        question = question,
                                        number = index + 1,
                                        answer = objectiveAnswers[question.id] ?: ObjectiveAnswer(),
                                        showAnswers = showObjectiveAnswers,
                                        linkedCards = question.cardIds.mapNotNull { cardById[it] },
                                        onOpenCard = onOpenCard,
                                        onSelect = { label ->
                                            val current = objectiveAnswers[question.id] ?: ObjectiveAnswer()
                                            if (!current.submitted) {
                                                if (question.type == "multiple") {
                                                    val next = if (label in current.selected) {
                                                        current.selected - label
                                                    } else {
                                                        current.selected + label
                                                    }
                                                    objectiveAnswers[question.id] = current.copy(selected = next)
                                                } else {
                                                    objectiveAnswers[question.id] = ObjectiveAnswer(
                                                        selected = setOf(label),
                                                        submitted = true
                                                    )
                                                }
                                            }
                                        },
                                        onSubmit = {
                                            val current = objectiveAnswers[question.id] ?: ObjectiveAnswer()
                                            if (!current.submitted && current.selected.isNotEmpty()) {
                                                objectiveAnswers[question.id] = current.copy(submitted = true)
                                            }
                                        },
                                        onReset = {
                                            objectiveAnswers.remove(question.id)
                                        }
                                    )
                                }
                            }
                        } else {
                            groups.forEach { (chapter, items) ->
                                item(key = "chapter_$chapter") {
                                    ChapterHeader(chapter)
                                }
                                itemsIndexed(
                                    items = items,
                                    key = { index, item -> "${item.chapter}_${index}_${item.question.hashCode()}" }
                                ) { index, item ->
                                    val linkedCards = item.cardIds.mapNotNull { cardById[it] }
                                    ExerciseCard(
                                        item = item,
                                        number = index + 1,
                                        linkedCards = linkedCards,
                                        onOpenCard = onOpenCard
                                    )
                                }
                            }
                        }
                    }
                }
            }

            CommonTocDrawer(
                visible = tocOpen,
                onDismiss = { tocOpen = false },
                title = "目录",
                meta = "${tocChapters.size} 章 · ${pageItems.size} 题"
            ) {
                Column(modifier = Modifier.fillMaxSize()) {
                    if (availableModes.size > 1) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 8.dp)
                                .padding(bottom = 6.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(Color(0xFFF2F5FA))
                                .padding(3.dp)
                        ) {
                            availableModes.forEach { item ->
                                val selected = item == mode
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(if (selected) Color.White else Color.Transparent)
                                        .clickable(
                                            interactionSource = remember { MutableInteractionSource() },
                                            indication = null,
                                            onClick = {
                                                haptics.tap()
                                                mode = item
                                            }
                                        )
                                        .padding(vertical = 7.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    BasicText(
                                        text = item.label,
                                        style = TextStyle(
                                            fontFamily = AppFont,
                                            fontSize = 12.sp,
                                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                            color = if (selected) ExerciseDeep else ExerciseMuted
                                        )
                                    )
                                }
                            }
                        }
                    }
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        contentPadding = PaddingValues(start = 8.dp, end = 8.dp, top = 2.dp, bottom = 12.dp)
                    ) {
                    tocChapters.forEach { chapter ->
                        val isCurrent = chapter.chapter == currentChapter
                        item(key = "toc_h_${chapter.chapter}") {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(if (isCurrent) ExerciseSoft.copy(alpha = 0.6f) else Color.Transparent)
                                    .clickable(
                                        interactionSource = remember { MutableInteractionSource() },
                                        indication = null,
                                        onClick = {
                                            haptics.tap()
                                            jumpTo(chapter.headerIndex)
                                        }
                                    )
                                    .padding(horizontal = 10.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .width(3.dp)
                                        .height(13.dp)
                                        .clip(RoundedCornerShape(2.dp))
                                        .background(ExerciseGreen)
                                )
                                Spacer(Modifier.width(7.dp))
                                BasicText(
                                    text = chapter.chapter,
                                    modifier = Modifier.weight(1f),
                                    style = TextStyle(
                                        fontFamily = AppFont,
                                        fontSize = 13.5.sp,
                                        lineHeight = 18.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = ExerciseDeep
                                    ),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        itemsIndexed(
                            items = chapter.entries,
                            key = { _, entry -> "toc_${chapter.chapter}_${entry.number}" }
                        ) { _, entry ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable(
                                        interactionSource = remember { MutableInteractionSource() },
                                        indication = null,
                                        onClick = {
                                            haptics.tap()
                                            jumpTo(entry.listIndex)
                                        }
                                    )
                                    .padding(start = 28.dp, end = 10.dp, top = 7.dp, bottom = 7.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                BasicText(
                                    text = entry.number.toString(),
                                    modifier = Modifier.width(20.dp),
                                    style = TextStyle(
                                        fontFamily = AppFont,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Medium,
                                        color = ExerciseMuted,
                                        fontFeatureSettings = "tnum"
                                    )
                                )
                                BasicText(
                                    text = entry.item.question,
                                    modifier = Modifier.weight(1f),
                                    style = TextStyle(
                                        fontFamily = AppFont,
                                        fontSize = 12.5.sp,
                                        lineHeight = 17.sp,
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
            }
        }
    }
}

@Composable
private fun ChapterHeader(chapter: String) {
    Row(
        modifier = Modifier
            .widthIn(max = 820.dp)
            .fillMaxWidth()
            .padding(top = 8.dp, bottom = 2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .width(3.dp)
                .height(14.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(ExerciseGreen)
        )
        Spacer(Modifier.width(7.dp))
        BasicText(
            text = chapter,
            style = TextStyle(
                fontFamily = AppFont,
                fontSize = 14.5.sp,
                lineHeight = 19.sp,
                fontWeight = FontWeight.SemiBold,
                color = ExerciseDeep
            )
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ExerciseCard(
    item: ExerciseItem,
    number: Int,
    linkedCards: List<Card>,
    onOpenCard: (Card) -> Unit
) {
    val haptics = rememberHaptics()
    val shape = RoundedCornerShape(16.dp)
    Column(
        modifier = Modifier
            .widthIn(max = 820.dp)
            .fillMaxWidth()
            .clip(shape)
            .background(Color.White)
            .border(1.dp, ExerciseCardBorder, shape)
            .padding(horizontal = 15.dp, vertical = 13.dp)
    ) {
        Row(verticalAlignment = Alignment.Top) {
            Box(
                modifier = Modifier
                    .size(22.dp)
                    .clip(CircleShape)
                    .background(ExerciseSoft),
                contentAlignment = Alignment.Center
            ) {
                BasicText(
                    text = number.toString(),
                    style = TextStyle(
                        fontFamily = AppFont,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = ExerciseDeep
                    )
                )
            }
            Spacer(Modifier.width(9.dp))
            BasicText(
                text = item.question,
                modifier = Modifier.weight(1f),
                style = TextStyle(
                    fontFamily = AppFont,
                    fontSize = 15.sp,
                    lineHeight = 21.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Ink
                )
            )
        }
        Spacer(Modifier.height(10.dp))
        Row(verticalAlignment = Alignment.Top) {
            Box(
                modifier = Modifier
                    .padding(top = 2.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(ExerciseSoft)
                    .padding(horizontal = 7.dp, vertical = 2.dp)
            ) {
                BasicText(
                    text = "答案",
                    style = TextStyle(
                        fontFamily = AppFont,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = ExerciseDeep
                    )
                )
            }
            Spacer(Modifier.width(8.dp))
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                item.points.forEachIndexed { index, point ->
                    val table = parseExerciseTable(point)
                    Row(verticalAlignment = Alignment.Top) {
                        BasicText(
                            text = exerciseCircledNumber(index),
                            modifier = Modifier.width(19.dp),
                            style = TextStyle(
                                fontFamily = AppFont,
                                fontSize = 13.5.sp,
                                lineHeight = 22.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = ExerciseGreen
                            )
                        )
                        if (table != null) {
                            ExercisePointTable(
                                table = table,
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(top = 2.dp)
                            )
                        } else {
                            BasicText(
                                text = point,
                                modifier = Modifier.weight(1f),
                                style = TextStyle(
                                    fontFamily = AppFont,
                                    fontSize = 13.5.sp,
                                    lineHeight = 22.sp,
                                    color = Ink2
                                )
                            )
                        }
                    }
                }
            }
        }
        if (linkedCards.isNotEmpty()) {
            Spacer(Modifier.height(11.dp))
            Row(verticalAlignment = Alignment.Top) {
                BasicText(
                    text = "相关卡片",
                    modifier = Modifier.padding(top = 5.dp),
                    style = TextStyle(
                        fontFamily = AppFont,
                        fontSize = 10.5.sp,
                        color = ExerciseMuted
                    )
                )
                Spacer(Modifier.width(8.dp))
                FlowRow(
                    modifier = Modifier.weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    linkedCards.forEach { card ->
                        Box(
                            modifier = Modifier
                                .widthIn(max = 210.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(ExerciseSoft.copy(alpha = 0.75f))
                                .clickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = null,
                                    onClick = {
                                        haptics.tap()
                                        onOpenCard(card)
                                    }
                                )
                                .padding(horizontal = 9.dp, vertical = 5.dp)
                        ) {
                            BasicText(
                                text = card.title,
                                style = TextStyle(
                                    fontFamily = AppFont,
                                    fontSize = 11.5.sp,
                                    lineHeight = 15.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = ExerciseDeep
                                ),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ExercisePointTable(table: ExerciseTableData, modifier: Modifier = Modifier) {
    val columnCount = maxOf(
        table.header.size,
        table.rows.maxOfOrNull { it.size } ?: 0
    )
    if (columnCount == 0) return
    val weights = remember(table) {
        List(columnCount) { col ->
            val headerLength = table.header.getOrNull(col)?.length ?: 0
            val maxCellLength = table.rows.maxOfOrNull { it.getOrNull(col)?.length ?: 0 } ?: 0
            maxOf(headerLength, maxCellLength).coerceIn(4, 16).toFloat()
        }
    }
    val cellFontSize = if (columnCount >= 5) 10.5.sp else 11.5.sp
    val cellLineHeight = if (columnCount >= 5) 14.sp else 15.5.sp
    val shape = RoundedCornerShape(10.dp)
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .border(1.dp, ExerciseCardBorder, shape)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(ExerciseSoft.copy(alpha = 0.55f))
                .padding(vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            for (col in 0 until columnCount) {
                BasicText(
                    text = table.header.getOrNull(col).orEmpty(),
                    modifier = Modifier
                        .weight(weights[col])
                        .padding(horizontal = 4.dp),
                    style = TextStyle(
                        fontFamily = AppFont,
                        fontSize = cellFontSize,
                        lineHeight = cellLineHeight,
                        fontWeight = FontWeight.SemiBold,
                        color = ExerciseDeep,
                        textAlign = TextAlign.Center
                    )
                )
            }
        }
        table.rows.forEach { row ->
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(1.dp)
                    .background(ExerciseCardBorder)
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                for (col in 0 until columnCount) {
                    BasicText(
                        text = row.getOrNull(col).orEmpty(),
                        modifier = Modifier
                            .weight(weights[col])
                            .padding(horizontal = 4.dp),
                        style = TextStyle(
                            fontFamily = AppFont,
                            fontSize = cellFontSize,
                            lineHeight = cellLineHeight,
                            color = Ink2,
                            textAlign = TextAlign.Center
                        )
                    )
                }
            }
        }
    }
}

private data class ObjectiveAnswer(
    val selected: Set<String> = emptySet(),
    val submitted: Boolean = false
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ObjectiveQuestionCard(
    question: ObjectiveQuestion,
    number: Int,
    answer: ObjectiveAnswer,
    showAnswers: Boolean,
    linkedCards: List<Card>,
    onOpenCard: (Card) -> Unit,
    onSelect: (String) -> Unit,
    onSubmit: () -> Unit,
    onReset: () -> Unit
) {
    val haptics = rememberHaptics()
    val correctSet = remember(question.answer) {
        question.answer.filter { it.isLetter() }
            .map { it.uppercaseChar().toString() }
            .toSet()
    }
    val reveal = answer.submitted || showAnswers
    val isCorrect = answer.submitted && answer.selected == correctSet
    val shape = RoundedCornerShape(16.dp)
    Column(
        modifier = Modifier
            .widthIn(max = 820.dp)
            .fillMaxWidth()
            .clip(shape)
            .background(Color.White)
            .border(1.dp, ExerciseCardBorder, shape)
            .padding(horizontal = 15.dp, vertical = 13.dp)
    ) {
        Row(verticalAlignment = Alignment.Top) {
            Box(
                modifier = Modifier
                    .size(22.dp)
                    .clip(CircleShape)
                    .background(ExerciseSoft),
                contentAlignment = Alignment.Center
            ) {
                BasicText(
                    text = number.toString(),
                    style = TextStyle(
                        fontFamily = AppFont,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = ExerciseDeep
                    )
                )
            }
            Spacer(Modifier.width(9.dp))
            Column(modifier = Modifier.weight(1f)) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(ExerciseSoft)
                        .padding(horizontal = 7.dp, vertical = 2.dp)
                ) {
                    BasicText(
                        text = question.typeLabel,
                        style = TextStyle(
                            fontFamily = AppFont,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = ExerciseDeep
                        )
                    )
                }
                Spacer(Modifier.height(6.dp))
                BasicText(
                    text = question.stem,
                    style = TextStyle(
                        fontFamily = AppFont,
                        fontSize = 15.sp,
                        lineHeight = 21.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Ink
                    )
                )
            }
        }
        Spacer(Modifier.height(10.dp))
        Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
            question.options.forEach { option ->
                val isSelected = option.label in answer.selected
                val isRight = reveal && option.label in correctSet
                val isWrong = answer.submitted && isSelected && option.label !in correctSet
                val optionShape = RoundedCornerShape(10.dp)
                val bgColor = when {
                    isRight -> ExerciseSoft
                    isWrong -> Color(0xFFFFECEC)
                    isSelected -> ExerciseSoft.copy(alpha = 0.55f)
                    else -> Color.White
                }
                val borderColor = when {
                    isRight -> ExerciseGreen
                    isWrong -> Color(0xFFD9534F)
                    isSelected -> ExerciseGreen
                    else -> ExerciseCardBorder
                }
                val textColor = when {
                    isWrong -> Color(0xFFB23A3A)
                    isRight || isSelected -> ExerciseDeep
                    else -> Ink2
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(optionShape)
                        .background(bgColor)
                        .border(1.dp, borderColor, optionShape)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = {
                                haptics.tap()
                                onSelect(option.label)
                            }
                        )
                        .padding(horizontal = 11.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    BasicText(
                        text = option.label,
                        modifier = Modifier.width(18.dp),
                        style = TextStyle(
                            fontFamily = AppFont,
                            fontSize = 12.sp,
                            lineHeight = 18.sp,
                            fontWeight = FontWeight.Bold,
                            color = textColor
                        )
                    )
                    BasicText(
                        text = option.text,
                        modifier = Modifier.weight(1f),
                        style = TextStyle(
                            fontFamily = AppFont,
                            fontSize = 12.5.sp,
                            lineHeight = 18.sp,
                            color = textColor
                        )
                    )
                }
            }
        }
        if (question.type == "multiple" && !answer.submitted) {
            Spacer(Modifier.height(10.dp))
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(9.dp))
                    .background(if (answer.selected.isEmpty()) ExerciseMuted.copy(alpha = 0.35f) else ExerciseGreen)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {
                            haptics.tap()
                            onSubmit()
                        }
                    )
                    .padding(horizontal = 14.dp, vertical = 7.dp)
            ) {
                BasicText(
                    text = "提交答案",
                    style = TextStyle(
                        fontFamily = AppFont,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White
                    )
                )
            }
        }
        if (answer.submitted) {
            Spacer(Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                BasicText(
                    text = if (isCorrect) "回答正确" else "回答错误",
                    modifier = Modifier.weight(1f),
                    style = TextStyle(
                        fontFamily = AppFont,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = if (isCorrect) ExerciseGreen else Color(0xFFD9534F)
                    )
                )
                BasicText(
                    text = "重做",
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = {
                                haptics.tap()
                                onReset()
                            }
                        )
                        .padding(horizontal = 6.dp, vertical = 3.dp),
                    style = TextStyle(
                        fontFamily = AppFont,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Medium,
                        color = ExerciseMuted
                    )
                )
            }
        }
        if (reveal) {
            Spacer(Modifier.height(if (answer.submitted) 7.dp else 10.dp))
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(ExerciseSoft.copy(alpha = 0.55f))
                    .padding(horizontal = 11.dp, vertical = 9.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                BasicText(
                    text = "正确答案：${question.answer}",
                    style = TextStyle(
                        fontFamily = AppFont,
                        fontSize = 12.sp,
                        lineHeight = 17.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = ExerciseDeep
                    )
                )
                if (question.explanation.isNotBlank()) {
                    BasicText(
                        text = "解析：${question.explanation}",
                        style = TextStyle(
                            fontFamily = AppFont,
                            fontSize = 12.sp,
                            lineHeight = 18.sp,
                            color = Ink2
                        )
                    )
                }
            }
            if (linkedCards.isNotEmpty()) {
                Spacer(Modifier.height(11.dp))
                Row(verticalAlignment = Alignment.Top) {
                    BasicText(
                        text = "相关卡片",
                        modifier = Modifier.padding(top = 5.dp),
                        style = TextStyle(
                            fontFamily = AppFont,
                            fontSize = 10.5.sp,
                            color = ExerciseMuted
                        )
                    )
                    Spacer(Modifier.width(8.dp))
                    FlowRow(
                        modifier = Modifier.weight(1f),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        linkedCards.forEach { card ->
                            Box(
                                modifier = Modifier
                                    .widthIn(max = 210.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(ExerciseSoft.copy(alpha = 0.75f))
                                    .clickable(
                                        interactionSource = remember { MutableInteractionSource() },
                                        indication = null,
                                        onClick = {
                                            haptics.tap()
                                            onOpenCard(card)
                                        }
                                    )
                                    .padding(horizontal = 9.dp, vertical = 5.dp)
                            ) {
                                BasicText(
                                    text = card.title,
                                    style = TextStyle(
                                        fontFamily = AppFont,
                                        fontSize = 11.5.sp,
                                        lineHeight = 15.sp,
                                        fontWeight = FontWeight.Medium,
                                        color = ExerciseDeep
                                    ),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ExerciseBackdrop(modifier: Modifier = Modifier) {
    Box(modifier = modifier) {
        Canvas(Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            val topArc = Path().apply {
                moveTo(w * 0.72f, -h * 0.05f)
                cubicTo(w * 0.95f, h * 0.01f, w * 1.02f, h * 0.10f, w * 0.93f, h * 0.21f)
            }
            drawPath(
                path = topArc,
                color = ExerciseSoft.copy(alpha = 0.75f),
                style = Stroke(width = 40.dp.toPx(), cap = StrokeCap.Round)
            )
            val bottomArc = Path().apply {
                moveTo(-w * 0.06f, h * 0.72f)
                cubicTo(w * 0.05f, h * 0.79f, w * 0.12f, h * 0.90f, w * 0.07f, h * 1.02f)
            }
            drawPath(
                path = bottomArc,
                color = ExerciseSoft.copy(alpha = 0.55f),
                style = Stroke(width = 32.dp.toPx(), cap = StrokeCap.Round)
            )
            drawCircle(
                color = Color(0xFFDFF2EA).copy(alpha = 0.6f),
                radius = w * 0.22f,
                center = Offset(w * 0.93f, h * 0.96f)
            )
        }
        BasicText(
            text = "习题",
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 24.dp, bottom = 16.dp),
            style = TextStyle(
                fontFamily = LibianFont,
                fontSize = 92.sp,
                lineHeight = 96.sp,
                fontWeight = FontWeight.Bold,
                color = ExerciseGreen.copy(alpha = 0.09f)
            )
        )
    }
}
