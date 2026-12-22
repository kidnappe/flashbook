package com.flashcard.app.ui

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.VectorConverter
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.flashcard.app.core.AppKernel
import com.flashcard.app.core.fsrs.Rating
import com.flashcard.app.model.Book
import com.flashcard.app.model.BooksRepository
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

private sealed interface AppScreen {
    data object Review : AppScreen
    data object Shelf : AppScreen
    data class Reader(
        val bookId: String,
        val anchor: String?,
        val pageLabel: String?
    ) : AppScreen
}

@Composable
fun FlashcardApp(kernel: AppKernel) {
    val cards = kernel.cards
    if (cards.isEmpty()) return
    val context = LocalContext.current
    val books = remember { BooksRepository.load(context) }
    val meta = kernel.meta
    val review = kernel.review

    val defaultBookId = remember(books) {
        books.firstOrNull { it.id == "methodology" }?.id ?: books.firstOrNull()?.id ?: ""
    }
    var currentBookId by remember {
        mutableStateOf(
            meta.get("ui.current_book_id")?.takeIf { id -> books.any { it.id == id } } ?: defaultBookId
        )
    }
    val currentBook = books.firstOrNull { it.id == currentBookId } ?: books.firstOrNull()
    val bookCards = remember(cards, currentBookId) { cards.filter { it.bookId == currentBookId } }
    val cardById = remember(bookCards) { bookCards.associateBy { it.id } }

    var screen by remember { mutableStateOf<AppScreen>(AppScreen.Review) }
    var readerReturn by remember { mutableStateOf<AppScreen>(AppScreen.Review) }
    var reviewReturn by remember { mutableStateOf<AppScreen?>(null) }

    var shelfOpenMode by remember {
        mutableStateOf(ShelfOpenMode.fromId(meta.get("ui.shelf_open_mode")))
    }
    var mode by remember {
        mutableStateOf(CarouselMode.fromId(meta.get("ui.carousel_mode")))
    }
    val position = remember { Animatable(0f, Float.VectorConverter) }
    var dragSlides by remember { mutableFloatStateOf(0f) }
    var flippedIndex by remember { mutableStateOf<Int?>(null) }

    val initialNow = remember { System.currentTimeMillis() }
    val initialQueue = remember { review.buildQueue(currentBookId, initialNow) }
    var queueIds by remember { mutableStateOf(initialQueue) }
    var waitingDue by remember {
        mutableStateOf(
            if (initialQueue.isEmpty() && bookCards.isNotEmpty()) {
                review.nextWaitingDue(currentBookId, initialNow)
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
    val scope = rememberCoroutineScope()

    val queueCards = remember(queueIds, cardById) { queueIds.mapNotNull { cardById[it] } }
    val n = queueCards.size
    val displayPos = position.value + dragSlides
    val centerIndex = if (n > 0) mod(displayPos.roundToInt(), n) else 0
    val masteredIndices = remember(queueCards, masteredIds) {
        queueCards.mapIndexedNotNull { index, card ->
            if (card.id in masteredIds) index else null
        }.toSet()
    }

    fun refreshStats(bookId: String, now: Long) {
        stats = review.stats(bookId, now)
        masteredIds = review.masteredIds(bookId)
    }

    fun hasCards(bookId: String): Boolean = cards.any { it.bookId == bookId }

    fun startSession(bookId: String = currentBookId, includeEarlyLearning: Boolean = false) {
        val now = System.currentTimeMillis()
        val queue = review.buildQueue(bookId, now, includeEarlyLearning)
        queueIds = queue
        waitingDue = if (queue.isEmpty() && hasCards(bookId)) {
            review.nextWaitingDue(bookId, now)
        } else {
            null
        }
        flippedIndex = null
        dragSlides = 0f
        nowTick = now
        scope.launch { position.snapTo(0f) }
        refreshStats(bookId, now)
    }

    fun switchBook(book: Book) {
        if (book.id == currentBookId) return
        currentBookId = book.id
        meta.put("ui.current_book_id", book.id)
        startSession(bookId = book.id)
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

    fun snapTo(target: Int) {
        val start = position.value + dragSlides
        val spec = springFor(mode)
        dragSlides = 0f
        scope.launch {
            position.snapTo(start)
            position.animateTo(target.toFloat(), spec)
        }
    }

    fun goToCard(targetIndex: Int) {
        if (n <= 0) return
        flippedIndex = null
        val base = position.value.roundToInt()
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
        val remaining = queueIds.toMutableList()
        if (idx in remaining.indices) remaining.removeAt(idx)
        flippedIndex = null
        dragSlides = 0f
        refreshStats(currentBookId, now)
        if (remaining.isEmpty()) {
            val refreshed = review.buildQueue(currentBookId, now)
            if (refreshed.isNotEmpty()) {
                queueIds = refreshed
                waitingDue = null
            } else {
                queueIds = emptyList()
                waitingDue = review.nextWaitingDue(currentBookId, now)
            }
            scope.launch { position.snapTo(0f) }
        } else {
            queueIds = remaining
            waitingDue = null
            val nextIdx = if (idx >= remaining.size) 0 else idx
            scope.launch { position.snapTo(nextIdx.toFloat()) }
        }
    }

    LaunchedEffect(centerIndex, queueIds) {
        cardShownAt = System.currentTimeMillis()
        if (flippedIndex != null && flippedIndex != centerIndex) {
            flippedIndex = null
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

    fun openReader(book: Book?, anchor: String?, pageLabel: String?, from: AppScreen) {
        if (book == null) return
        readerReturn = from
        screen = AppScreen.Reader(book.id, anchor, pageLabel)
    }

    BackHandler(enabled = settingsOpen) { settingsOpen = false }
    BackHandler(enabled = !settingsOpen && (screen !is AppScreen.Review || reviewReturn != null)) {
        when (screen) {
            is AppScreen.Reader -> screen = readerReturn
            is AppScreen.Review -> {
                screen = reviewReturn ?: AppScreen.Shelf
                reviewReturn = null
            }

            else -> {
                reviewReturn = null
                screen = AppScreen.Review
            }
        }
    }

    Box(Modifier.fillMaxSize().background(AppBg)) {
        Column(Modifier.fillMaxSize().statusBarsPadding()) {
            TopBar(
                bookTitle = currentBook?.title ?: "闪卡复习",
                bookSubtitle = if (bookCards.isEmpty()) "暂无卡片" else (currentBook?.subtitle ?: ""),
                books = books,
                currentBookId = currentBookId,
                onSelectBook = { switchBook(it) },
                onOpenShelf = {
                    reviewReturn = null
                    screen = AppScreen.Shelf
                },
                onOpenSettings = {
                    settingsOpen = true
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
                        dragSlides = dragSlides,
                        mode = mode,
                        flippedIndex = flippedIndex,
                        mastered = masteredIndices,
                        onDragSlides = { dragSlides = it },
                        onSnap = { target -> snapTo(target) },
                        onTapCard = { idx ->
                            val cur = mod((position.value + dragSlides).roundToInt(), n)
                            if (idx == cur) {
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
                        modifier = Modifier.fillMaxSize().padding(bottom = 74.dp)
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

        when (val current = screen) {
            is AppScreen.Shelf -> {
                ShelfScreen(
                    books = books,
                    stats = StatsUi(stats.mastered, stats.total, stats.todayReviews),
                    openMode = shelfOpenMode,
                    onToggleOpenMode = { toggleOpenMode() },
                    onOpenSettings = { settingsOpen = true },
                    onOpenBook = { book ->
                        if (shelfOpenMode == ShelfOpenMode.CARDS) {
                            if (hasCards(book.id)) {
                                if (book.id != currentBookId) {
                                    currentBookId = book.id
                                    meta.put("ui.current_book_id", book.id)
                                }
                                startSession(bookId = book.id)
                                reviewReturn = AppScreen.Shelf
                                screen = AppScreen.Review
                            } else {
                                Toast.makeText(
                                    context,
                                    "《${book.title}》暂无卡片",
                                    Toast.LENGTH_SHORT
                                ).show()
                            }
                        } else {
                            openReader(book, null, null, AppScreen.Shelf)
                        }
                    }
                )
            }

            is AppScreen.Reader -> {
                val book = books.firstOrNull { it.id == current.bookId }
                if (book != null) {
                    ReaderScreen(
                        book = book,
                        anchor = current.anchor,
                        pageLabel = current.pageLabel,
                        onBack = { screen = readerReturn }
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
            onClose = { settingsOpen = false }
        )
    }
}
