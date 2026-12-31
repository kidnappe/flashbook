package com.flashcard.app.ui

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.os.SystemClock
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.flashcard.app.core.AppKernel
import com.flashcard.app.core.content.ContentImportResult
import com.flashcard.app.core.content.ContentStore
import com.flashcard.app.core.db.MetaDao
import com.flashcard.app.core.fsrs.Rating
import com.flashcard.app.model.Book
import com.flashcard.app.model.BooksRepository
import com.flashcard.app.model.Card
import com.flashcard.app.model.ExerciseRepository
import com.flashcard.app.model.KnowledgeNode
import com.flashcard.app.model.KnowledgeRepository
import com.flashcard.app.model.ObjectiveRepository
import com.flashcard.app.model.TextSpan
import org.json.JSONArray
import org.json.JSONObject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

private data class ReaderRequest(
    val bookId: String,
    val anchor: String?,
    val pageLabel: String?,
    val spans: List<TextSpan>
)

private data class SearchFlash(
    val cardId: String,
    val field: String,
    val token: Long
)

private const val KEY_DESTROYED_CARDS = "cards.destroyed"
private const val KEY_DESTROYED_AT = "cards.destroyed_at"
private const val KEY_BOOKMARKED_CARDS = "cards.bookmarked"
private const val KEY_BOOKMARKED_AT = "cards.bookmarked_at"

private fun writeFlagAt(meta: MetaDao, key: String, cardId: String, at: Long = System.currentTimeMillis()) {
    val obj = runCatching { JSONObject(meta.get(key) ?: "{}") }.getOrDefault(JSONObject())
    obj.put(cardId, at)
    meta.put(key, obj.toString())
}

private fun readSeenCounts(meta: MetaDao): Map<String, Int> = runCatching {
    val obj = JSONObject(meta.get("preview.seen_counts") ?: "{}")
    obj.keys().asSequence().associateWith { key -> obj.optInt(key) }
}.getOrDefault(emptyMap())

private fun readIdSet(meta: MetaDao, key: String): Set<String> = runCatching {
    val array = JSONArray(meta.get(key) ?: "[]")
    buildSet {
        for (i in 0 until array.length()) {
            val id = array.optString(i)
            if (id.isNotEmpty()) add(id)
        }
    }
}.getOrDefault(emptySet())

private fun writeIdSet(meta: MetaDao, key: String, ids: Set<String>) {
    meta.put(key, JSONArray(ids.toList()).toString())
}

private class SwipeState {
    var snapJob: Job? = null
    var snapGeneration: Int = 0
    var snapTarget: Int = 0
    var dragOrigin: Int = 0
    var dragBase: Float = 0f
    var dragStartVisual: Float = 0f
    var interruptedSnap: Boolean = false
}

private sealed interface AppScreen {
    data object Review : AppScreen
    data object Shelf : AppScreen
    data class Reader(
        val bookId: String,
        val anchor: String?,
        val pageLabel: String?,
        val spans: List<TextSpan> = emptyList()
    ) : AppScreen
}

private data class SearchCardOrigin(
    val screen: AppScreen,
    val bookId: String,
    val previewMode: Boolean,
    val previewQueueIds: List<String>,
    val reviewQueueIds: List<String>,
    val index: Int,
    val waitingDue: Long?
)

/** 空内容包版本内置的《使用说明》书籍 id */
private const val GUIDE_BOOK_ID = "guide"

/** 空内容包版本启动页：引导导入内容包 */
@Composable
private fun EmptyContentScreen() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val stream = context.contentResolver.openInputStream(uri)
                        ?: return@runCatching ContentImportResult(false, "无法读取所选内容包文件")
                    stream.use { ContentStore.get(context).importZip(it) }
                }.getOrElse { ContentImportResult(false, "导入失败：${it.message}") }
            }
            Toast.makeText(context, result.message, Toast.LENGTH_LONG).show()
        }
    }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.White)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        Column(
            modifier = Modifier.align(Alignment.Center),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            BasicText(
                text = "纸牌书",
                style = TextStyle(
                    fontFamily = AppFont,
                    fontSize = 22.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Ink
                )
            )
            Spacer(Modifier.height(10.dp))
            BasicText(
                text = "尚未导入内容包",
                style = TextStyle(fontFamily = AppFont, fontSize = 14.sp, color = Ink2)
            )
            Spacer(Modifier.height(20.dp))
            BasicText(
                text = "导入内容包",
                modifier = Modifier
                    .clip(RoundedCornerShape(12.dp))
                    .background(Blue)
                    .clickable { picker.launch(arrayOf("*/*")) }
                    .padding(horizontal = 24.dp, vertical = 11.dp),
                style = TextStyle(
                    fontFamily = AppFont,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Color.White
                )
            )
        }
    }
}

@Composable
fun FlashcardApp(kernel: AppKernel) {
    val contentRevision by kernel.contentRevision.collectAsState()
    val meta = kernel.meta
    val allCards = remember(contentRevision) { kernel.reloadCards() }
    val context = LocalContext.current
    val books = remember(contentRevision) { BooksRepository.load(context) }
    if (allCards.isEmpty() && books.isEmpty()) {
        EmptyContentScreen()
        return
    }
    /** 使用说明书默认打开 PDF，其余书籍默认文字模式；用户切换后按偏好存储 */
    fun isPdfMode(bookId: String): Boolean =
        meta.get("ui.reader_pdf.$bookId")?.let { it == "1" } ?: (bookId == GUIDE_BOOK_ID)
    val haptics = rememberHaptics()
    val allExercises = remember(contentRevision) { ExerciseRepository.load(context) }
    val allObjectives = remember(contentRevision) { ObjectiveRepository.load(context) }
    val knowledge = remember(contentRevision) { KnowledgeRepository.load(context) }
    val review = kernel.review
    var destroyedIds by remember { mutableStateOf(readIdSet(meta, KEY_DESTROYED_CARDS)) }
    var bookmarkedIds by remember { mutableStateOf(readIdSet(meta, KEY_BOOKMARKED_CARDS)) }
    val cards = remember(allCards, destroyedIds) { allCards.filter { it.id !in destroyedIds } }

    val defaultBookId = remember(books) {
        books.firstOrNull { it.id == "methodology" }?.id ?: books.firstOrNull()?.id ?: ""
    }
    var currentBookId by remember {
        mutableStateOf(
            meta.get("ui.current_book_id")?.takeIf { id -> books.any { it.id == id } } ?: defaultBookId
        )
    }
    var openHistory by remember {
        val validIds = books.map { it.id }.toSet()
        val stored = meta.get("ui.book_open_history")
            ?.split(",")
            ?.map { it.trim() }
            ?.filter { it in validIds }
            ?.distinct()
            .orEmpty()
        val fallback = meta.get("ui.last_opened_book_id")?.takeIf { it in validIds }
        mutableStateOf(if (stored.isNotEmpty()) stored else listOfNotNull(fallback))
    }
    val currentBook = books.firstOrNull { it.id == currentBookId } ?: books.firstOrNull()
    LaunchedEffect(currentBook?.id) {
        val book = currentBook ?: return@LaunchedEffect
        withContext(Dispatchers.IO) {
            runCatching { BooksRepository.readParsed(context, book) }
        }
    }
    val bookCards = remember(cards, currentBookId) { cards.filter { it.bookId == currentBookId } }
    val cardById = remember(bookCards) { bookCards.associateBy { it.id } }
    val allCardById = remember(cards) { cards.associateBy { it.id } }

    val examCardIds = remember(cards, knowledge) {
        cards.filter { card ->
            val ids = knowledge.conceptIdsForCard(card.id)
            ids.isEmpty() || ids.all { knowledge.concept(it)?.examScope == true }
        }.map { it.id }.toSet()
    }
    val bookExamCardIds = remember(bookCards, examCardIds) {
        bookCards.filter { it.id in examCardIds }.map { it.id }.toSet()
    }
    var examOnly by remember { mutableStateOf(meta.get("ui.exam_only") == "1") }
    val showExamToggle = bookExamCardIds.isNotEmpty() && bookExamCardIds.size < bookCards.size
    LaunchedEffect(showExamToggle) {
        if (!showExamToggle && examOnly) {
            examOnly = false
            meta.put("ui.exam_only", "0")
        }
    }
    val visibleBookCards = remember(bookCards, examOnly, bookExamCardIds) {
        if (examOnly) bookCards.filter { it.id in bookExamCardIds } else bookCards
    }

    fun examAllowedIds(bookId: String): Set<String>? {
        if (!examOnly) return null
        return cards.asSequence()
            .filter { it.bookId == bookId && it.id in examCardIds }
            .map { it.id }
            .toSet()
    }

    /** 队列构建时同时排除已销毁卡片（直接读取最新销毁集合，避免状态重组前的陈旧队列） */
    fun aliveAllowedIds(bookId: String): Set<String> {
        val exam = examAllowedIds(bookId)
        val base = exam ?: allCards.asSequence()
            .filter { it.bookId == bookId }
            .map { it.id }
            .toSet()
        return base.filterTo(HashSet()) { it !in destroyedIds }
    }

    var screen by remember { mutableStateOf<AppScreen>(AppScreen.Shelf) }
    var knowledgeStack by remember { mutableStateOf<List<KnowledgeNode>>(emptyList()) }
    var lastKnowledgeStack by remember { mutableStateOf<List<KnowledgeNode>>(emptyList()) }
    var readerReturn by remember { mutableStateOf<AppScreen>(AppScreen.Review) }
    var readerRequest by remember { mutableStateOf<ReaderRequest?>(null) }
    var readerContentReady by remember { mutableStateOf(false) }
    var readerPdfPrefsRevision by remember { mutableIntStateOf(0) }
    var reviewReturn by remember { mutableStateOf<AppScreen?>(null) }

    var shelfOpenMode by remember {
        mutableStateOf(ShelfOpenMode.fromId(meta.get("ui.shelf_open_mode")))
    }
    var mode by remember {
        mutableStateOf(CarouselMode.fromId(meta.get("ui.carousel_mode")))
    }
    var cardSizeLevel by remember {
        mutableStateOf(CardSizeLevel.fromId(meta.get("ui.card_size_level")))
    }
    val initialSkin = remember {
        val storedSkin = meta.get("ui.skin")
        if (storedSkin == null) {
            AppSkin.migrateLegacy(meta.get("ui.card_skin"))
        } else {
            storedSkin to (meta.get("ui.acid_palette") ?: "acid")
        }
    }
    var skinId by remember { mutableStateOf(initialSkin.first) }
    var acidPaletteId by remember { mutableStateOf(initialSkin.second) }
    val acidPalette = AppSkin.holoPalette(acidPaletteId)
    val cardSkin = if (skinId == AppSkin.HOLO_ID) acidPalette else CardSkin.Classic
    // 皮肤（原版 / 酸性全息）+ 配色同时驱动全局外壳与卡片外壳
    SideEffect { activeAppSkin = cardSkin }
    var hapticLevel by remember {
        mutableStateOf(HapticLevel.fromId(meta.get("ui.haptic_level")))
    }
    LaunchedEffect(hapticLevel) {
        AppHaptics.level = hapticLevel
    }
    var dailyNewLimit by remember {
        mutableStateOf(meta.get("review.daily_new_limit")?.toIntOrNull()?.coerceIn(1, 200) ?: 20)
    }
    var desiredRetention by remember {
        mutableStateOf(
            meta.get("review.desired_retention")?.toDoubleOrNull()?.coerceIn(0.7, 0.97) ?: 0.9
        )
    }
    var clozeDefaultVisible by remember {
        mutableStateOf(meta.get("ui.cloze_default_visible") == "1")
    }
    var layersDefaultCollapsed by remember {
        mutableStateOf(meta.get("ui.layers_default_collapsed") != "0")
    }
    val initialNow = remember { System.currentTimeMillis() }
    fun savedModeFor(bookId: String): Boolean = meta.get("ui.book_mode.$bookId") == "preview"
    fun savedIndexFor(bookId: String, queue: List<String>, preview: Boolean = false): Int {
        if (queue.isEmpty()) return 0
        val prefix = if (preview) "ui.preview_card_progress" else "ui.card_progress"
        val savedId = meta.get("$prefix.$bookId")
        if (!savedId.isNullOrEmpty()) {
            val byId = queue.indexOf(savedId)
            if (byId >= 0) return byId
        }
        val savedIndex = meta.get("${prefix}_index.$bookId")?.toIntOrNull() ?: 0
        return savedIndex.coerceIn(0, queue.size - 1)
    }
    fun visibleCardIdsFor(bookId: String): List<String> =
        cards.filter { it.bookId == bookId && (!examOnly || it.id in examCardIds) }.map { it.id }
    val initialPreviewMode = remember { savedModeFor(currentBookId) }
    val initialReviewQueue = remember {
        review.buildQueue(currentBookId, initialNow, false, aliveAllowedIds(currentBookId))
    }
    val initialPreviewQueue = remember {
        if (initialPreviewMode) visibleCardIdsFor(currentBookId) else emptyList()
    }
    val initialQueue = if (initialPreviewMode) initialPreviewQueue else initialReviewQueue
    val initialCardIndex = remember {
        savedIndexFor(currentBookId, initialQueue, initialPreviewMode)
    }
    val position = remember { Animatable(initialCardIndex.toFloat(), Float.VectorConverter) }
    var dragSlides by remember { mutableFloatStateOf(0f) }
    var carouselSnapping by remember { mutableStateOf(false) }
    // 逻辑索引只在落位/跳转时更新，避免拖动过程中触发整页重组
    var committedIndex by remember { mutableIntStateOf(initialCardIndex) }
    val swipe = remember { SwipeState() }
    var flippedIndex by remember { mutableStateOf<Int?>(null) }
    var reviewQueueIds by remember { mutableStateOf(initialReviewQueue) }
    var previewQueueIds by remember { mutableStateOf(initialPreviewQueue) }
    var previewMode by remember { mutableStateOf(initialPreviewMode) }
    var thrownCardIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var seenCounts by remember { mutableStateOf(readSeenCounts(meta)) }
    val queueIds = if (previewMode) previewQueueIds else reviewQueueIds
    var tocOpen by remember { mutableStateOf(false) }
    var searchOpen by remember { mutableStateOf(false) }
    var examDocId by remember { mutableStateOf<String?>(null) }
    var searchFlash by remember { mutableStateOf<SearchFlash?>(null) }
    var waitingDue by remember {
        mutableStateOf(
            if (!initialPreviewMode && initialQueue.isEmpty() && bookCards.isNotEmpty()) {
                review.nextWaitingDue(currentBookId, initialNow, aliveAllowedIds(currentBookId))
            } else {
                null
            }
        )
    }
    var nowTick by remember { mutableLongStateOf(initialNow) }
    var stats by remember { mutableStateOf(review.stats(currentBookId, initialNow)) }
    var masteredIds by remember { mutableStateOf(review.masteredIds(currentBookId)) }
    var cardShownAt by remember { mutableLongStateOf(initialNow) }
    var settingsOpen by remember { mutableStateOf(false) }
    var syncOpen by remember { mutableStateOf(false) }
    var favoriteOpen by remember { mutableStateOf(false) }
    var favoriteInitialBookId by remember { mutableStateOf(currentBookId) }
    var exerciseOpen by remember { mutableStateOf(false) }
    var exerciseBookId by remember { mutableStateOf(currentBookId) }
    var exerciseReturn by remember { mutableStateOf(false) }
    var searchReturn by remember { mutableStateOf(false) }
    var searchCardOrigin by remember { mutableStateOf<SearchCardOrigin?>(null) }
    var exerciseAnimateIn by remember { mutableStateOf(true) }
    var mindMapOpen by remember { mutableStateOf(false) }
    var undoDestroyedId by remember { mutableStateOf<String?>(null) }
    var lastShelfBackAt by remember { mutableLongStateOf(0L) }
    val activity = remember(context) {
        var current: Context? = context
        while (current is ContextWrapper && current !is Activity) {
            current = current.baseContext
        }
        current as? Activity
    }
    val scope = rememberCoroutineScope()

    LaunchedEffect(kernel) {
        kernel.syncCoordinator.startAutoSync { msg ->
            scope.launch {
                Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
            }
        }
    }

    val syncFlagsRevision by kernel.sync.flagsRevision.collectAsState()
    LaunchedEffect(syncFlagsRevision) {
        destroyedIds = readIdSet(meta, KEY_DESTROYED_CARDS)
        bookmarkedIds = readIdSet(meta, KEY_BOOKMARKED_CARDS)
        seenCounts = readSeenCounts(meta)
    }

    val queueCards = remember(queueIds, cardById) { queueIds.mapNotNull { cardById[it] } }
    val n = queueCards.size
    val centerIndex = if (n > 0) mod(committedIndex, n) else 0
    val masteredIndices = remember(queueCards, masteredIds) {
        queueCards.mapIndexedNotNull { index, card ->
            if (card.id in masteredIds) index else null
        }.toSet()
    }

    fun refreshStats(bookId: String, now: Long) {
        stats = review.stats(bookId, now)
        masteredIds = review.masteredIds(bookId)
    }

    fun cancelSnap() {
        swipe.snapGeneration++
        swipe.snapJob?.cancel()
        swipe.snapJob = null
        carouselSnapping = false
    }

    fun snapTo(target: Int) {
        val spec = springFor(mode)
        val dragStart = dragSlides
        cancelSnap()
        committedIndex = target
        swipe.snapTarget = target
        val generation = swipe.snapGeneration
        carouselSnapping = true
        swipe.snapJob = scope.launch {
            try {
                // 位置与拖拽偏移用同一弹簧同时收敛，避免松手瞬间跳变；
                // 动画期间锁定手势，保证每次切换完整播完
                if (dragStart == 0f) {
                    position.animateTo(target.toFloat(), spec)
                } else {
                    coroutineScope {
                        launch { position.animateTo(target.toFloat(), spec) }
                        launch {
                            animate(
                                initialValue = dragStart,
                                targetValue = 0f,
                                animationSpec = spec
                            ) { value, _ -> dragSlides = value }
                        }
                    }
                }
            } finally {
                if (swipe.snapGeneration == generation) {
                    dragSlides = 0f
                    carouselSnapping = false
                    swipe.snapJob = null
                }
            }
        }
    }

    fun jumpPosition(target: Int) {
        cancelSnap()
        committedIndex = target
        swipe.snapTarget = target
        dragSlides = 0f
        swipe.snapJob = scope.launch { position.snapTo(target.toFloat()) }
    }

    fun beginSwipe() {
        // 记录被中断吸附动画的目标与当前视觉位置，避免打断后继续拖动多跳一张
        val running = swipe.snapJob?.isActive == true
        swipe.interruptedSnap = running
        val visual = position.value + dragSlides
        swipe.dragStartVisual = visual
        swipe.dragOrigin = if (running) swipe.snapTarget else visual.roundToInt()
        swipe.dragBase = dragSlides
        cancelSnap()
    }

    fun endSwipe(direction: Int, visual: Float) {
        val target = if (swipe.interruptedSnap) {
            when {
                direction == 0 -> swipe.snapTarget
                (swipe.snapTarget - swipe.dragStartVisual) * direction > 0f -> swipe.snapTarget
                else -> visual.roundToInt()
            }
        } else {
            when (direction) {
                1 -> swipe.dragOrigin + 1
                -1 -> swipe.dragOrigin - 1
                else -> visual.roundToInt()
            }
        }
        snapTo(target)
    }

    fun hasCards(bookId: String): Boolean = cards.any { it.bookId == bookId }

    fun markBookOpened(bookId: String) {
        val updated = listOf(bookId) + openHistory.filter { it != bookId }
        openHistory = updated
        meta.put("ui.book_open_history", updated.joinToString(","))
        meta.put("ui.last_opened_book_id", bookId)
    }

    fun saveBookMode(bookId: String, preview: Boolean) {
        meta.put("ui.book_mode.$bookId", if (preview) "preview" else "review")
    }

    fun previewQueueFor(bookId: String): List<String> =
        visibleCardIdsFor(bookId).filter { it !in thrownCardIds }

    fun startSession(
        bookId: String = currentBookId,
        includeEarlyLearning: Boolean = false,
        restoreProgress: Boolean = false,
        restoreMode: Boolean = false
    ) {
        val now = System.currentTimeMillis()
        val allowed = aliveAllowedIds(bookId)
        val preview = restoreMode && savedModeFor(bookId)
        if (preview) {
            if (!previewMode) thrownCardIds = emptySet()
            val queue = previewQueueFor(bookId)
            previewMode = true
            previewQueueIds = queue
            reviewQueueIds = review.buildQueue(bookId, now, includeEarlyLearning, allowed)
            waitingDue = null
            flippedIndex = null
            nowTick = now
            val targetIndex = if (restoreProgress) savedIndexFor(bookId, queue, true) else 0
            jumpPosition(targetIndex)
            refreshStats(bookId, now)
        } else {
            val queue = review.buildQueue(bookId, now, includeEarlyLearning, allowed)
            previewMode = false
            previewQueueIds = emptyList()
            thrownCardIds = emptySet()
            reviewQueueIds = queue
            waitingDue = if (queue.isEmpty() && hasCards(bookId)) {
                review.nextWaitingDue(bookId, now, allowed)
            } else {
                null
            }
            flippedIndex = null
            nowTick = now
            val targetIndex = if (restoreProgress) savedIndexFor(bookId, queue, false) else 0
            jumpPosition(targetIndex)
            refreshStats(bookId, now)
        }
    }

    fun switchModeToPreview(selectIndex: Int? = null, restoreProgress: Boolean = false) {
        val now = System.currentTimeMillis()
        if (!previewMode) thrownCardIds = emptySet()
        val queue = previewQueueFor(currentBookId)
        val currentId = queueCards.getOrNull(centerIndex)?.id
        previewMode = true
        previewQueueIds = queue
        waitingDue = null
        saveBookMode(currentBookId, true)
        flippedIndex = null
        nowTick = now
        val target = when {
            selectIndex != null -> selectIndex.coerceIn(0, (queue.size - 1).coerceAtLeast(0))
            restoreProgress -> savedIndexFor(currentBookId, queue, true)
            else -> {
                val byId = if (currentId != null) queue.indexOf(currentId) else -1
                if (byId >= 0) byId else savedIndexFor(currentBookId, queue, true)
            }
        }
        jumpPosition(target)
        refreshStats(currentBookId, now)
    }

    fun switchModeToReview(selectIndex: Int? = null, restoreProgress: Boolean = false) {
        val now = System.currentTimeMillis()
        val allowed = aliveAllowedIds(currentBookId)
        val queue = review.buildQueue(currentBookId, now, false, allowed)
        val currentId = queueCards.getOrNull(centerIndex)?.id
        previewMode = false
        previewQueueIds = emptyList()
        reviewQueueIds = queue
        waitingDue = if (queue.isEmpty() && bookCards.isNotEmpty()) {
            review.nextWaitingDue(currentBookId, now, allowed)
        } else {
            null
        }
        saveBookMode(currentBookId, false)
        flippedIndex = null
        nowTick = now
        val target = when {
            selectIndex != null -> selectIndex.coerceIn(0, (queue.size - 1).coerceAtLeast(0))
            restoreProgress -> savedIndexFor(currentBookId, queue, false)
            else -> {
                val byId = if (currentId != null) queue.indexOf(currentId) else -1
                if (byId >= 0) byId else savedIndexFor(currentBookId, queue, false)
            }
        }
        jumpPosition(target)
        refreshStats(currentBookId, now)
    }

    fun switchBook(book: Book) {
        markBookOpened(book.id)
        if (book.id == currentBookId) return
        currentBookId = book.id
        meta.put("ui.current_book_id", book.id)
        startSession(bookId = book.id, restoreProgress = true, restoreMode = true)
    }

    fun toggleOpenMode() {
        val next = if (shelfOpenMode == ShelfOpenMode.READ) {
            ShelfOpenMode.CARDS
        } else {
            ShelfOpenMode.READ
        }
        shelfOpenMode = next
        meta.put("ui.shelf_open_mode", next.id)
    }

    fun goToCard(targetIndex: Int) {
        if (n <= 0) return
        flippedIndex = null
        val base = if (swipe.snapJob?.isActive == true) {
            swipe.snapTarget
        } else {
            position.value.roundToInt()
        }
        val current = mod(base, n)
        var diff = mod(targetIndex, n) - current
        if (diff > n / 2) diff -= n
        if (diff < -n / 2) diff += n
        snapTo(base + diff)
    }

    fun submitRating(rating: Rating) {
        val idx = centerIndex
        val card = queueCards.getOrNull(idx) ?: return
        val now = System.currentTimeMillis()
        val elapsed = (now - cardShownAt).coerceAtLeast(0L)
        review.rate(card.id, rating, now, elapsed)
        val activeIds = if (previewMode) previewQueueIds else reviewQueueIds
        val remaining = activeIds.toMutableList()
        if (idx in remaining.indices) remaining.removeAt(idx)
        flippedIndex = null
        cancelSnap()
        dragSlides = 0f
        refreshStats(currentBookId, now)
        if (remaining.isEmpty()) {
            if (previewMode) {
                saveBookMode(currentBookId, false)
                startSession(bookId = currentBookId)
            } else {
                val allowed = aliveAllowedIds(currentBookId)
                val refreshed = review.buildQueue(currentBookId, now, false, allowed)
                if (refreshed.isNotEmpty()) {
                    reviewQueueIds = refreshed
                    waitingDue = null
                } else {
                    reviewQueueIds = emptyList()
                    waitingDue = review.nextWaitingDue(currentBookId, now, allowed)
                }
                jumpPosition(0)
            }
        } else {
            if (previewMode) {
                previewQueueIds = remaining
            } else {
                reviewQueueIds = remaining
            }
            waitingDue = null
            val nextIdx = if (idx >= remaining.size) 0 else idx
            jumpPosition(nextIdx)
        }
    }

    LaunchedEffect(centerIndex, queueIds, previewMode) {
        cardShownAt = System.currentTimeMillis()
        if (flippedIndex != null && flippedIndex != centerIndex) {
            flippedIndex = null
        }
        val card = queueCards.getOrNull(centerIndex) ?: return@LaunchedEffect
        val idKey: String
        val indexKey: String
        if (previewMode) {
            idKey = "ui.preview_card_progress.${card.bookId}"
            indexKey = "ui.preview_card_progress_index.${card.bookId}"
        } else {
            idKey = "ui.card_progress.${card.bookId}"
            indexKey = "ui.card_progress_index.${card.bookId}"
        }
        val savedIndex = centerIndex
        withContext(Dispatchers.IO) {
            // 合并连续翻卡，进度落库放到后台线程，避免卡顿与拖动抢主线程
            delay(120L)
            meta.put(idKey, card.id)
            meta.put(indexKey, savedIndex.toString())
        }
    }

    LaunchedEffect(waitingDue) {
        val due = waitingDue ?: return@LaunchedEffect
        while (true) {
            val now = System.currentTimeMillis()
            nowTick = now
            if (now >= due) {
                startSession()
                break
            }
            delay(500)
        }
    }

    fun openReader(
        book: Book?,
        anchor: String?,
        pageLabel: String?,
        from: AppScreen,
        spans: List<TextSpan> = emptyList()
    ) {
        if (book == null) return
        markBookOpened(book.id)
        readerContentReady = false
        readerRequest = ReaderRequest(book.id, anchor, pageLabel, spans)
    }

    fun openKnowledgeNode(node: KnowledgeNode) {
        when (node) {
            is KnowledgeNode.CardNode -> if (allCardById[node.cardId] == null) return
            is KnowledgeNode.ConceptNode -> if (knowledge.concept(node.conceptId) == null) return
        }
        if (knowledgeStack.lastOrNull() == node) return
        knowledgeStack = knowledgeStack + node
    }

    fun closeKnowledgeNode() {
        knowledgeStack = knowledgeStack.dropLast(1)
    }

    fun jumpToReviewCard(index: Int) {
        tocOpen = false
        if (previewMode) {
            previewMode = false
        }
        saveBookMode(currentBookId, false)
        if (screen is AppScreen.Shelf) {
            reviewReturn = AppScreen.Shelf
            screen = AppScreen.Review
        }
        waitingDue = if (reviewQueueIds.isEmpty() && bookCards.isNotEmpty()) {
            review.nextWaitingDue(currentBookId, allowedIds = aliveAllowedIds(currentBookId))
        } else {
            null
        }
        flippedIndex = null
        val target = index.coerceIn(0, (reviewQueueIds.size - 1).coerceAtLeast(0))
        jumpPosition(target)
    }

    fun jumpToPreviewCard(index: Int) {
        tocOpen = false
        if (!previewMode) {
            thrownCardIds = emptySet()
        }
        val targetIds = previewQueueFor(currentBookId)
        previewMode = true
        previewQueueIds = targetIds
        waitingDue = null
        saveBookMode(currentBookId, true)
        if (screen is AppScreen.Shelf) {
            reviewReturn = AppScreen.Shelf
            screen = AppScreen.Review
        }
        flippedIndex = null
        val target = index.coerceIn(0, (targetIds.size - 1).coerceAtLeast(0))
        jumpPosition(target)
    }

    fun openBookFromShelf(book: Book) {
        if (book.id == GUIDE_BOOK_ID) {
            // 使用说明书没有卡片，直接进入阅读器查看 PDF
            openReader(book, null, null, AppScreen.Shelf)
            return
        }
        if (shelfOpenMode == ShelfOpenMode.CARDS) {
            if (hasCards(book.id)) {
                markBookOpened(book.id)
                if (book.id != currentBookId) {
                    currentBookId = book.id
                    meta.put("ui.current_book_id", book.id)
                }
                // 重新进入书籍时恢复本轮已抛出的卡片，保持原队列位置
                thrownCardIds = emptySet()
                startSession(bookId = book.id, restoreProgress = true, restoreMode = true)
                reviewReturn = AppScreen.Shelf
                screen = AppScreen.Review
            } else {
                Toast.makeText(context, "《${book.title}》暂无卡片", Toast.LENGTH_SHORT).show()
            }
        } else {
            openReader(book, null, null, AppScreen.Shelf)
        }
    }

    fun openBookFromSearch(book: Book) {
        searchOpen = false
        if (book.id == GUIDE_BOOK_ID) {
            openReader(book, null, null, AppScreen.Shelf)
            return
        }
        if (screen is AppScreen.Shelf) {
            openBookFromShelf(book)
            return
        }
        // 卡片页内搜索结果：直接进入该书的卡片页
        if (hasCards(book.id)) {
            markBookOpened(book.id)
            if (book.id != currentBookId) {
                currentBookId = book.id
                meta.put("ui.current_book_id", book.id)
            }
            thrownCardIds = emptySet()
            startSession(bookId = book.id, restoreProgress = true, restoreMode = true)
            screen = AppScreen.Review
        } else {
            Toast.makeText(context, "《${book.title}》暂无卡片", Toast.LENGTH_SHORT).show()
        }
    }

    fun openCardFromSearch(card: Card, field: String? = null) {
        searchOpen = false
        val allBookCards = cards.filter { it.bookId == card.bookId }
        if (allBookCards.isEmpty()) return
        markBookOpened(card.bookId)
        if (card.bookId != currentBookId) {
            currentBookId = card.bookId
            meta.put("ui.current_book_id", card.bookId)
        }
        if (examOnly && card.id !in examCardIds) {
            examOnly = false
            meta.put("ui.exam_only", "0")
        }
        val queue = allBookCards
            .filter { !examOnly || it.id in examCardIds }
            .map { it.id }
        val target = queue.indexOf(card.id).coerceAtLeast(0)
        thrownCardIds = emptySet()
        previewMode = true
        previewQueueIds = queue
        reviewQueueIds = emptyList()
        waitingDue = null
        saveBookMode(card.bookId, true)
        if (screen is AppScreen.Shelf) {
            reviewReturn = AppScreen.Shelf
        }
        screen = AppScreen.Review
        tocOpen = false
        // 搜索命中的解析字段在背面，自动翻到背面；其余字段直接正面展示并闪烁定位
        flippedIndex = if (field == "解析") target else null
        val token = System.nanoTime()
        if (field != null) {
            searchFlash = SearchFlash(card.id, field, token)
            scope.launch {
                delay(1700L)
                if (searchFlash?.token == token) searchFlash = null
            }
        } else {
            searchFlash = null
        }
        val now = System.currentTimeMillis()
        nowTick = now
        jumpPosition(target)
        refreshStats(card.bookId, now)
    }

    fun saveSeenCounts() {
        val obj = JSONObject()
        seenCounts.forEach { (cardId, count) -> obj.put(cardId, count) }
        meta.put("preview.seen_counts", obj.toString())
    }

    fun onCardFlung(cardId: String) {
        if (!previewMode) return
        val idx = previewQueueIds.indexOf(cardId)
        if (idx < 0) return
        thrownCardIds = thrownCardIds + cardId
        seenCounts = seenCounts + (cardId to ((seenCounts[cardId] ?: 0) + 1))
        saveSeenCounts()
        val remaining = previewQueueIds.toMutableList()
        if (idx in remaining.indices) remaining.removeAt(idx)
        flippedIndex = null
        if (remaining.isEmpty()) {
            saveBookMode(currentBookId, false)
            startSession(bookId = currentBookId)
        } else {
            previewQueueIds = remaining
            waitingDue = null
            val nextIdx = if (idx >= remaining.size) 0 else idx
            jumpPosition(nextIdx)
        }
    }

    fun onCardDestroyed(cardId: String) {
        if (cardId in destroyedIds) return
        destroyedIds = destroyedIds + cardId
        writeIdSet(meta, KEY_DESTROYED_CARDS, destroyedIds)
        writeFlagAt(meta, KEY_DESTROYED_AT, cardId)
        undoDestroyedId = cardId
        flippedIndex = null
        if (previewMode) {
            val oldIdx = previewQueueIds.indexOf(cardId)
            val remaining = previewQueueIds.filterNot { it == cardId }
            if (remaining.isEmpty()) {
                previewQueueIds = emptyList()
                saveBookMode(currentBookId, false)
                startSession(bookId = currentBookId)
            } else {
                previewQueueIds = remaining
                waitingDue = null
                val nextIdx = if (oldIdx >= remaining.size) 0 else oldIdx.coerceAtLeast(0)
                jumpPosition(nextIdx)
            }
        } else {
            val oldIdx = reviewQueueIds.indexOf(cardId)
            val remaining = reviewQueueIds.filterNot { it == cardId }
            if (remaining.isEmpty()) {
                val now = System.currentTimeMillis()
                val allowed = aliveAllowedIds(currentBookId)
                val refreshed = review.buildQueue(currentBookId, now, false, allowed)
                if (refreshed.isNotEmpty()) {
                    reviewQueueIds = refreshed
                    waitingDue = null
                } else {
                    reviewQueueIds = emptyList()
                    waitingDue = review.nextWaitingDue(currentBookId, now, allowed)
                }
                jumpPosition(0)
            } else {
                reviewQueueIds = remaining
                waitingDue = null
                val nextIdx = if (oldIdx >= remaining.size) 0 else oldIdx.coerceAtLeast(0)
                jumpPosition(nextIdx)
            }
            refreshStats(currentBookId, System.currentTimeMillis())
        }
    }

    fun onCardBookmarked(cardId: String) {
        val wasBookmarked = cardId in bookmarkedIds
        bookmarkedIds = if (wasBookmarked) bookmarkedIds - cardId else bookmarkedIds + cardId
        writeIdSet(meta, KEY_BOOKMARKED_CARDS, bookmarkedIds)
        writeFlagAt(meta, KEY_BOOKMARKED_AT, cardId)
        Toast.makeText(context, if (wasBookmarked) "已取消收藏" else "已收藏", Toast.LENGTH_SHORT).show()
    }

    var pendingRestore by remember { mutableStateOf(false) }
    fun restoreDestroyedCard(cardId: String, message: String) {
        if (cardId !in destroyedIds) return
        destroyedIds = destroyedIds - cardId
        thrownCardIds = thrownCardIds - cardId
        writeIdSet(meta, KEY_DESTROYED_CARDS, destroyedIds)
        writeFlagAt(meta, KEY_DESTROYED_AT, cardId)
        Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
        pendingRestore = true
    }
    fun onRestoreCard(cardId: String) {
        restoreDestroyedCard(cardId, "已恢复卡片")
    }
    fun undoDestroyCard(cardId: String) {
        undoDestroyedId = null
        restoreDestroyedCard(cardId, "已撤回销毁")
    }
    LaunchedEffect(undoDestroyedId) {
        val id = undoDestroyedId ?: return@LaunchedEffect
        delay(3500L)
        if (undoDestroyedId == id) undoDestroyedId = null
    }
    LaunchedEffect(pendingRestore) {
        if (pendingRestore) {
            pendingRestore = false
            startSession(bookId = currentBookId, restoreProgress = true, restoreMode = true)
        }
    }

    val destroyedCards = remember(allCards, destroyedIds) {
        allCards.filter { it.id in destroyedIds }
    }
    val bookmarkedCards = remember(allCards, bookmarkedIds, destroyedIds) {
        allCards.filter { it.id in bookmarkedIds && it.id !in destroyedIds }
    }
    val favoriteMasteredIds = remember(bookmarkedCards, stats, masteredIds) {
        bookmarkedCards.map { it.bookId }.distinct()
            .flatMap { bookId -> review.masteredIds(bookId) }
            .toSet()
    }
    val bookBookmarkedCards = remember(bookmarkedCards, currentBookId) {
        bookmarkedCards.filter { it.bookId == currentBookId }
    }
    var showSyncIndicator by remember { mutableStateOf(meta.get("ui.sync_indicator") != "0") }
    val syncIndicator by kernel.syncCoordinator.indicator.collectAsState()
    val syncing by kernel.syncCoordinator.syncing.collectAsState()

    val reviewTocItems = remember(reviewQueueIds, cardById) {
        reviewQueueIds.mapIndexedNotNull { idx, id ->
            cardById[id]?.let { idx to it }
        }
    }
    val previewTocItems = remember(visibleBookCards, thrownCardIds) {
        visibleBookCards.filter { it.id !in thrownCardIds }
            .mapIndexed { idx, card -> idx to card }
    }

    LaunchedEffect(screen) {
        lastShelfBackAt = 0L
    }

    BackHandler(enabled = true) {
        when {
            readerRequest != null -> readerRequest = null
            knowledgeStack.isNotEmpty() -> closeKnowledgeNode()
            syncOpen -> syncOpen = false
            settingsOpen -> settingsOpen = false
            favoriteOpen -> favoriteOpen = false
            examDocId != null -> examDocId = null
            tocOpen -> tocOpen = false
            searchOpen -> searchOpen = false
            screen is AppScreen.Reader -> screen = readerReturn
            screen is AppScreen.Review -> {
                if (exerciseReturn) {
                    exerciseReturn = false
                    reviewReturn = null
                    screen = AppScreen.Shelf
                    // 返回习题页时直接显示，避免书架闪现一帧
                    exerciseAnimateIn = false
                    exerciseOpen = true
                } else if (searchReturn) {
                    searchReturn = false
                    val origin = searchCardOrigin
                    searchCardOrigin = null
                    reviewReturn = null
                    tocOpen = false
                    searchFlash = null
                    if (origin != null && origin.screen is AppScreen.Review) {
                        if (origin.bookId != currentBookId) {
                            currentBookId = origin.bookId
                            meta.put("ui.current_book_id", origin.bookId)
                        }
                        previewMode = origin.previewMode
                        previewQueueIds = origin.previewQueueIds
                        reviewQueueIds = origin.reviewQueueIds
                        waitingDue = origin.waitingDue
                        flippedIndex = null
                        jumpPosition(origin.index)
                        val now = System.currentTimeMillis()
                        nowTick = now
                        refreshStats(origin.bookId, now)
                        screen = AppScreen.Review
                    } else {
                        screen = AppScreen.Shelf
                    }
                    searchOpen = true
                } else {
                    screen = reviewReturn ?: AppScreen.Shelf
                    reviewReturn = null
                }
            }
            screen is AppScreen.Shelf -> {
                if (reviewReturn != null) {
                    reviewReturn = null
                } else {
                    val now = SystemClock.elapsedRealtime()
                    if (now - lastShelfBackAt <= 2000L) {
                        activity?.finish()
                    } else {
                        lastShelfBackAt = now
                        Toast.makeText(context, "再按一次返回退出应用", Toast.LENGTH_SHORT).show()
                    }
                }
            }
            else -> Unit
        }
    }

    // 标注能力：仅大屏平板启用笔模式；文本标注在所有设备可用
    val isTablet = LocalConfiguration.current.smallestScreenWidthDp >= 600
    var penModePref by remember { mutableStateOf(meta.get("ui.pen_mode") == "1") }
    val penMode = isTablet && penModePref
    // 显示笔迹：平板始终显示（关闭笔模式后仅保留显示）；手机由「显示笔迹」开关控制同步来的笔迹显隐
    var showInkPref by remember { mutableStateOf(meta.get("ui.show_ink") != "0") }
    val inkVisible = isTablet || showInkPref
    val penSession = remember(kernel) { PenSession(kernel.annotations) }
    val textMarkController = remember(kernel) { TextMarkController(kernel.annotations) }
    val density = LocalDensity.current
    var rootSize by remember { mutableStateOf(IntSize.Zero) }
    var penBarSize by remember { mutableStateOf(IntSize.Zero) }
    var penBarPos by remember { mutableStateOf<Offset?>(null) }

    CompositionLocalProvider(
        LocalIsTablet provides isTablet,
        LocalPenMode provides penMode,
        LocalInkVisible provides inkVisible,
        LocalAnnotationStore provides kernel.annotations,
        LocalPenSession provides penSession,
        LocalTextMarkController provides textMarkController,
        LocalCardSkin provides cardSkin
    ) {
    Box(
        Modifier
            .fillMaxSize()
            .background(if (screen is AppScreen.Shelf) AppBg else StageBg)
            .onSizeChanged { rootSize = it }
    ) {
        Column(Modifier.fillMaxSize().statusBarsPadding()) {
            val centerCard = queueCards.getOrNull(centerIndex)
            val tocSubtitle = when {
                bookCards.isEmpty() -> "暂无卡片"
                screen is AppScreen.Review && centerCard != null ->
                    centerCard.chapter.ifBlank { "目录" }
                else -> "目录"
            }
            TopBar(
                bookTitle = currentBook?.title ?: "纸牌书",
                bookSubtitle = tocSubtitle,
                books = books,
                currentBookId = currentBookId,
                onSelectBook = { switchBook(it) },
                onOpenSettings = {
                    settingsOpen = true
                },
                onOpenSearch = {
                    searchOpen = true
                },
                cardCounter = if (screen is AppScreen.Review && queueCards.isNotEmpty()) {
                    "${centerIndex + 1}/${queueCards.size}"
                } else {
                    null
                },
                onSubtitleClick = {
                    if (bookCards.isNotEmpty()) tocOpen = true
                },
                showExamToggle = showExamToggle,
                examOnly = examOnly,
                onToggleExamOnly = {
                    val next = !examOnly
                    examOnly = next
                    meta.put("ui.exam_only", if (next) "1" else "0")
                    if (previewMode) {
                        switchModeToPreview()
                    } else {
                        startSession(bookId = currentBookId)
                    }
                },
                penButton = if (isTablet && screen is AppScreen.Review) {
                    {
                        PenModeToggleButton(
                            active = penMode,
                            onClick = {
                                val next = !penModePref
                                penModePref = next
                                meta.put("ui.pen_mode", if (next) "1" else "0")
                            }
                        )
                    }
                } else {
                    null
                }
            )
            Box(Modifier.fillMaxWidth().weight(1f)) {
                val due = waitingDue
                when {
                    bookCards.isEmpty() -> NoCardsView(
                        bookTitle = currentBook?.title ?: "",
                        modifier = Modifier.fillMaxSize()
                    )

                    queueCards.isNotEmpty() -> CarouselStage(
                        cards = queueCards,
                        position = position,
                        dragSlides = { dragSlides },
                        mode = mode,
                        flippedIndex = flippedIndex,
                        mastered = masteredIndices,
                        onDragStart = { beginSwipe() },
                        onDragSlides = { slides ->
                            dragSlides = (swipe.dragBase + slides).coerceIn(-1.5f, 1.5f)
                        },
                        onSwipeEnd = { direction, visual -> endSwipe(direction, visual) },
                        onTapCard = { idx ->
                            if (idx == centerIndex) {
                                haptics.tap()
                                flippedIndex = if (flippedIndex == idx) null else idx
                            } else {
                                goToCard(idx)
                            }
                        },
                        onSourceTap = { idx ->
                            val card = queueCards.getOrNull(idx) ?: return@CarouselStage
                            val anchor = Regex("b\\d{5}").find(card.source)?.value
                            val book = books.firstOrNull { it.id == card.bookId } ?: currentBook
                            openReader(book, anchor, card.page, AppScreen.Review)
                        },
                        onConceptSourceTap = { bookId, anchor, pageLabel, spans ->
                            val book = books.firstOrNull { it.id == bookId } ?: currentBook
                            openReader(book, anchor, pageLabel, AppScreen.Review, spans)
                        },
                        knowledge = knowledge,
                        onOpenNode = { node -> openKnowledgeNode(node) },
                        onOpenMindMap = { mindMapOpen = true },
                        gesturesEnabled = !tocOpen && !settingsOpen && !mindMapOpen && !favoriteOpen && knowledgeStack.isEmpty() && !carouselSnapping,
                        previewMode = previewMode,
                        bookmarkedIds = bookmarkedIds,
                        seenCounts = seenCounts,
                        onFlingCard = { cardId -> onCardFlung(cardId) },
                        onDestroyCard = { cardId -> onCardDestroyed(cardId) },
                        onBookmarkCard = { cardId -> onCardBookmarked(cardId) },
                        cardSize = cardSizeLevel,
                        examOnly = examOnly,
                        clozeDefaultVisible = clozeDefaultVisible,
                        layersDefaultCollapsed = layersDefaultCollapsed,
                        searchFlashCardId = searchFlash?.cardId,
                        searchFlashField = searchFlash?.field,
                        searchFlashToken = searchFlash?.token ?: 0L,
                        modifier = Modifier.fillMaxSize().padding(bottom = cardSizeLevel.bottomPaddingDp.dp)
                    )

                    due != null -> WaitingView(
                        dueAt = due,
                        now = nowTick,
                        onStartNow = { startSession(includeEarlyLearning = true) },
                        modifier = Modifier.fillMaxSize()
                    )

                    else -> TodayCompleteView(stats = stats, modifier = Modifier.fillMaxSize())
                }
            }
        }

        if (queueCards.isNotEmpty()) {
            RatingBar(
                onKnow = { submitRating(Rating.GOOD) },
                onFuzzy = { submitRating(Rating.HARD) },
                onForgot = { submitRating(Rating.AGAIN) },
                modifier = Modifier.align(Alignment.BottomCenter)
            )
        }

        undoDestroyedId?.let { cardId ->
            Row(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .windowInsetsPadding(WindowInsets.navigationBars)
                    .padding(bottom = 78.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color(0xEE1F2937))
                    .padding(start = 16.dp, end = 8.dp, top = 6.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                BasicText(
                    text = "卡片已移入回收站",
                    style = TextStyle(
                        fontFamily = AppFont,
                        fontSize = 13.5.sp,
                        color = Color.White
                    )
                )
                Spacer(Modifier.width(16.dp))
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = {
                                haptics.tap()
                                undoDestroyCard(cardId)
                            }
                        )
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    contentAlignment = Alignment.Center
                ) {
                    BasicText(
                        text = "撤回",
                        style = TextStyle(
                            fontFamily = AppFont,
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = Color(0xFF8AB4FF)
                        )
                    )
                }
            }
        }

        when (val current = screen) {
            is AppScreen.Shelf -> {
                ShelfScreen(
                    books = books,
                    stats = StatsUi(stats.mastered, stats.total, stats.todayReviews),
                    openHistory = openHistory,
                    openMode = shelfOpenMode,
                    readerOpen = readerRequest != null,
                    onToggleOpenMode = { toggleOpenMode() },
                    onOpenSettings = { settingsOpen = true },
                    onOpenSearch = { searchOpen = true },
                    onOpenBook = { book -> openBookFromShelf(book) },
                    bookmarkedCards = bookmarkedCards,
                    onOpenFavorites = { bookId ->
                        favoriteInitialBookId = bookId
                        favoriteOpen = true
                    },
                    exercises = allExercises,
                    onOpenExercises = { bookId ->
                        exerciseBookId = bookId
                        exerciseAnimateIn = true
                        exerciseOpen = true
                    },
                    onOpenExamDocs = { id -> examDocId = id },
                    onManualSync = {
                        kernel.syncCoordinator.startManualSync { msg ->
                            scope.launch {
                                Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                            }
                        }
                    },
                    syncIndicator = syncIndicator,
                    showSyncIndicator = showSyncIndicator,
                    syncing = syncing
                )
            }

            is AppScreen.Reader -> {
                val book = books.firstOrNull { it.id == current.bookId }
                if (book != null) {
                    val readerPdfMode = remember(book.id, readerPdfPrefsRevision) {
                        isPdfMode(book.id)
                    }
                    ReaderScreen(
                        book = book,
                        anchor = current.anchor,
                        pageLabel = current.pageLabel,
                        spans = current.spans,
                        onBack = { screen = readerReturn },
                        penModeAvailable = isTablet,
                        onTogglePenMode = {
                            if (isTablet) {
                                val next = !penModePref
                                penModePref = next
                                meta.put("ui.pen_mode", if (next) "1" else "0")
                            }
                        },
                        pdfMode = readerPdfMode,
                        onTogglePdfMode = {
                            val next = !isPdfMode(book.id)
                            meta.put("ui.reader_pdf.${book.id}", if (next) "1" else "0")
                            readerPdfPrefsRevision++
                        }
                    )
                }
            }

            else -> Unit
        }

        SettingsScreen(
            visible = settingsOpen,
            stats = StatsUi(stats.mastered, stats.total, stats.todayReviews),
            currentMode = mode,
            onSelectMode = { newMode ->
                if (newMode != mode) {
                    mode = newMode
                    meta.put("ui.carousel_mode", newMode.id)
                }
            },
            cardSizeLevel = cardSizeLevel,
            onSelectCardSize = { level ->
                if (level != cardSizeLevel) {
                    cardSizeLevel = level
                    meta.put("ui.card_size_level", level.id)
                }
            },
            skinId = skinId,
            acidPalette = acidPalette,
            cardSkin = cardSkin,
            onSelectSkin = { newSkinId ->
                if (newSkinId != skinId) {
                    skinId = newSkinId
                    activeAppSkin = if (newSkinId == AppSkin.HOLO_ID) acidPalette else CardSkin.Classic
                    meta.put("ui.skin", newSkinId)
                    meta.put("ui.acid_palette", acidPaletteId)
                }
            },
            onSelectAcidPalette = { palette ->
                if (palette.id != acidPaletteId || skinId != AppSkin.HOLO_ID) {
                    acidPaletteId = palette.id
                    skinId = AppSkin.HOLO_ID
                    activeAppSkin = palette
                    meta.put("ui.skin", AppSkin.HOLO_ID)
                    meta.put("ui.acid_palette", palette.id)
                }
            },
            hapticLevel = hapticLevel,
            onSelectHapticLevel = { level ->
                if (level != hapticLevel) {
                    hapticLevel = level
                    meta.put("ui.haptic_level", level.id)
                }
            },
            dailyNewLimit = dailyNewLimit,
            onChangeDailyNewLimit = { value ->
                val clamped = value.coerceIn(5, 100)
                if (clamped != dailyNewLimit) {
                    dailyNewLimit = clamped
                    meta.put("review.daily_new_limit", clamped.toString())
                    if (!previewMode) {
                        startSession(bookId = currentBookId)
                    }
                }
            },
            desiredRetention = desiredRetention,
            onChangeRetention = { value ->
                val clamped = value.coerceIn(0.7, 0.95)
                if (clamped != desiredRetention) {
                    desiredRetention = clamped
                    meta.put("review.desired_retention", clamped.toString())
                    refreshStats(currentBookId, System.currentTimeMillis())
                }
            },
            clozeDefaultVisible = clozeDefaultVisible,
            onToggleClozeDefault = { next ->
                clozeDefaultVisible = next
                meta.put("ui.cloze_default_visible", if (next) "1" else "0")
            },
            layersDefaultCollapsed = layersDefaultCollapsed,
            onToggleLayersDefaultCollapsed = { next ->
                layersDefaultCollapsed = next
                meta.put("ui.layers_default_collapsed", if (next) "1" else "0")
            },
            showSyncIndicator = showSyncIndicator,
            onToggleSyncIndicator = { next ->
                showSyncIndicator = next
                meta.put("ui.sync_indicator", if (next) "1" else "0")
            },
            penMode = penMode,
            penModePref = penModePref,
            penModeAvailable = isTablet,
            onTogglePenMode = { next ->
                if (isTablet) {
                    penModePref = next
                    meta.put("ui.pen_mode", if (next) "1" else "0")
                }
            },
            showInk = showInkPref,
            onToggleShowInk = { next ->
                showInkPref = next
                meta.put("ui.show_ink", if (next) "1" else "0")
            },
            onOpenSync = {
                syncOpen = true
            },
            destroyedCards = destroyedCards,
            onRestoreCard = { cardId -> onRestoreCard(cardId) },
            onClose = { settingsOpen = false }
        )

        SyncScreen(
            visible = syncOpen,
            kernel = kernel,
            onClose = { syncOpen = false }
        )

        CardTocDrawer(
            visible = tocOpen,
            mode = if (previewMode) TocMode.PREVIEW else TocMode.REVIEW,
            onModeChange = { newMode ->
                if (newMode == TocMode.PREVIEW && !previewMode) {
                    switchModeToPreview()
                } else if (newMode == TocMode.REVIEW && previewMode) {
                    switchModeToReview()
                }
            },
            reviewItems = reviewTocItems,
            previewItems = previewTocItems,
            currentCardId = queueCards.getOrNull(centerIndex)?.id,
            bookmarkedItems = bookBookmarkedCards,
            onSelectReview = { idx -> jumpToReviewCard(idx) },
            onSelectPreview = { idx -> jumpToPreviewCard(idx) },
            onSelectBookmark = {},
            onOpenBookmarks = {
                tocOpen = false
                favoriteInitialBookId = currentBookId
                favoriteOpen = true
            },
            onDismiss = { tocOpen = false }
        )

        ExerciseScreen(
            visible = exerciseOpen,
            animateIn = exerciseAnimateIn,
            book = books.firstOrNull { it.id == exerciseBookId } ?: currentBook,
            exercises = allExercises,
            objectives = allObjectives,
            cardById = allCardById,
            examOnly = examOnly,
            examCardIds = examCardIds,
            onToggleExamOnly = {
                val next = !examOnly
                examOnly = next
                meta.put("ui.exam_only", if (next) "1" else "0")
            },
            onOpenCard = { card ->
                exerciseOpen = false
                exerciseReturn = true
                searchReturn = false
                searchCardOrigin = null
                openCardFromSearch(card)
            },
            onClose = {
                exerciseOpen = false
                exerciseReturn = false
            }
        )

        ExamDocsScreen(
            visible = examDocId != null,
            initialDocId = examDocId,
            onClose = { examDocId = null }
        )

        FavoriteCardsScreen(
            visible = favoriteOpen,
            books = books,
            initialBookId = favoriteInitialBookId,
            cards = bookmarkedCards,
            mode = mode,
            cardSizeLevel = cardSizeLevel,
            clozeDefaultVisible = clozeDefaultVisible,
            layersDefaultCollapsed = layersDefaultCollapsed,
            knowledge = knowledge,
            masteredIds = favoriteMasteredIds,
            onOpenNode = { node -> openKnowledgeNode(node) },
            onOpenMindMap = { mindMapOpen = true },
            onOpenSource = { card ->
                val anchor = Regex("b\\d{5}").find(card.source)?.value
                val book = books.firstOrNull { it.id == card.bookId } ?: currentBook
                openReader(book, anchor, card.page, AppScreen.Review)
            },
            onOpenConceptSource = { bookId, anchor, pageLabel, spans ->
                val book = books.firstOrNull { it.id == bookId } ?: currentBook
                openReader(book, anchor, pageLabel, AppScreen.Review, spans)
            },
            backEnabled = readerRequest == null && knowledgeStack.isEmpty(),
            onClose = { favoriteOpen = false }
        )

        AnimatedVisibility(
            visible = mindMapOpen,
            enter = pageEnterFromRight(),
            exit = pageExitToRight(),
            modifier = Modifier.fillMaxSize()
        ) {
            MindMapScreen(
                graph = knowledge,
                bookId = currentBookId,
                bookTitle = currentBook?.title ?: "纸牌书",
                focusCard = if (screen is AppScreen.Review) queueCards.getOrNull(centerIndex) else null,
                onOpenNode = { node -> openKnowledgeNode(node) },
                onClose = { mindMapOpen = false }
            )
        }

        if (knowledgeStack.isNotEmpty()) lastKnowledgeStack = knowledgeStack
        AnimatedVisibility(
            visible = knowledgeStack.isNotEmpty(),
            enter = pageEnterFromRight(),
            exit = pageExitToRight(),
            modifier = Modifier.fillMaxSize()
        ) {
            KnowledgeOverlay(
                graph = knowledge,
                stack = lastKnowledgeStack,
                cardsById = allCardById,
                masteredIds = masteredIds,
                onPush = { node -> openKnowledgeNode(node) },
                onPop = { closeKnowledgeNode() },
                onOpenSource = { bookId, anchor, pageLabel, spans ->
                    val book = books.firstOrNull { it.id == bookId } ?: currentBook
                    knowledgeStack = emptyList()
                    mindMapOpen = false
                    openReader(book, anchor, pageLabel, AppScreen.Review, spans)
                },
                onClose = { knowledgeStack = emptyList() }
            )
        }

        AppSearchOverlay(
            visible = searchOpen,
            books = books,
            cards = cards,
            onOpenBook = { book ->
                searchReturn = true
                searchCardOrigin = SearchCardOrigin(
                    screen = screen,
                    bookId = currentBookId,
                    previewMode = previewMode,
                    previewQueueIds = previewQueueIds,
                    reviewQueueIds = reviewQueueIds,
                    index = committedIndex,
                    waitingDue = waitingDue
                )
                openBookFromSearch(book)
            },
            onOpenCard = { card, field ->
                searchReturn = true
                searchCardOrigin = SearchCardOrigin(
                    screen = screen,
                    bookId = currentBookId,
                    previewMode = previewMode,
                    previewQueueIds = previewQueueIds,
                    reviewQueueIds = reviewQueueIds,
                    index = committedIndex,
                    waitingDue = waitingDue
                )
                openCardFromSearch(card, field)
            },
            onDismiss = { searchOpen = false }
        )

        readerRequest?.let { req ->
            val book = books.firstOrNull { it.id == req.bookId } ?: currentBook
            if (book != null) {
                val readerPdfMode = remember(book.id, readerPdfPrefsRevision) {
                    isPdfMode(book.id)
                }
                val overlayAlpha by animateFloatAsState(
                    targetValue = if (readerContentReady) 1f else 0f,
                    animationSpec = tween(140),
                    label = "readerOverlayAlpha"
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .alpha(overlayAlpha)
                ) {
                    ReaderScreen(
                        book = book,
                        anchor = req.anchor,
                        pageLabel = req.pageLabel,
                        spans = req.spans,
                        onBack = { readerRequest = null },
                        onReady = { readerContentReady = true },
                        visible = readerContentReady,
                        penModeAvailable = isTablet,
                        onTogglePenMode = {
                            if (isTablet) {
                                val next = !penModePref
                                penModePref = next
                                meta.put("ui.pen_mode", if (next) "1" else "0")
                            }
                        },
                        pdfMode = readerPdfMode,
                        onTogglePdfMode = {
                            val next = !isPdfMode(book.id)
                            meta.put("ui.reader_pdf.${book.id}", if (next) "1" else "0")
                            readerPdfPrefsRevision++
                        }
                    )
                }
            }
        }

        // 笔模式竖向悬浮工具栏（仅平板开启笔模式且在卡片/阅读页时显示），可拖拽到页面任意位置
        val showPenToolbar = penMode && !settingsOpen && !syncOpen && !favoriteOpen &&
            !tocOpen && !searchOpen && !mindMapOpen && knowledgeStack.isEmpty() &&
            (screen is AppScreen.Review || readerRequest != null)
        if (showPenToolbar) {
            val barDefaultX = (rootSize.width - penBarSize.width - with(density) { 12.dp.toPx() })
                .coerceAtLeast(0f)
            val barDefaultY = ((rootSize.height - penBarSize.height) / 2f).coerceAtLeast(0f)
            val barX = (penBarPos?.x ?: barDefaultX)
                .coerceIn(0f, (rootSize.width - penBarSize.width).coerceAtLeast(0).toFloat())
            val barY = (penBarPos?.y ?: barDefaultY)
                .coerceIn(0f, (rootSize.height - penBarSize.height).coerceAtLeast(0).toFloat())
            PenToolbar(
                session = penSession,
                onDrag = { dx, dy ->
                    val maxX = (rootSize.width - penBarSize.width).coerceAtLeast(0).toFloat()
                    val maxY = (rootSize.height - penBarSize.height).coerceAtLeast(0).toFloat()
                    penBarPos = Offset(
                        (barX + dx).coerceIn(0f, maxX),
                        (barY + dy).coerceIn(0f, maxY)
                    )
                },
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .offset { IntOffset(barX.roundToInt(), barY.roundToInt()) }
                    .onSizeChanged { penBarSize = it }
            )
        }
        // 文本标注操作条：长按选字后出现（所有设备可用）
        TextMarkActionBar(
            controller = textMarkController,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(bottom = if (readerRequest != null) 108.dp else 132.dp)
        )
        TextNoteEditorDialog(controller = textMarkController)
        TextNotePopup(controller = textMarkController)
    }
    }
}
