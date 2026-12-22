package com.flashcard.app.ui

import android.content.Context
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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.flashcard.app.model.Book
import com.flashcard.app.model.BooksRepository
import com.flashcard.app.model.Card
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
fun FlashcardApp(cards: List<Card>) {
    if (cards.isEmpty()) return
    val n = cards.size
    val context = LocalContext.current
    val books = remember { BooksRepository.load(context) }
    val methodologyBook = books.firstOrNull { it.id == "methodology" }
    var screen by remember { mutableStateOf<AppScreen>(AppScreen.Review) }
    var readerReturn by remember { mutableStateOf<AppScreen>(AppScreen.Review) }
    var reviewReturn by remember { mutableStateOf<AppScreen?>(null) }
    val reviewVisible = screen is AppScreen.Review
    val prefs = remember {
        context.getSharedPreferences("flashcard_prefs", Context.MODE_PRIVATE)
    }
    var shelfOpenMode by remember {
        mutableStateOf(ShelfOpenMode.fromId(prefs.getString("shelf_open_mode", null)))
    }

    var mode by remember {
        mutableStateOf(CarouselMode.fromId(prefs.getString("carousel_mode", null)))
    }
    val position = remember { Animatable(0f, Float.VectorConverter) }
    var dragSlides by remember { mutableFloatStateOf(0f) }
    var flippedIndex by remember { mutableStateOf<Int?>(null) }
    var mastered by remember {
        mutableStateOf(
            setOf(1, 3, 4, 6, 8, 11, 13, 15, 18, 20, 23, 26, 29).filter { it < n }.toSet()
        )
    }
    var autoOn by remember { mutableStateOf(true) }
    var settingsOpen by remember { mutableStateOf(false) }
    var todayReviews by remember { mutableIntStateOf(18) }
    val scope = rememberCoroutineScope()

    val displayPos = position.value + dragSlides
    val centerIndex = mod(displayPos.roundToInt(), n)

    fun snapTo(target: Int) {
        val start = position.value + dragSlides
        val spec = springFor(mode)
        dragSlides = 0f
        scope.launch {
            position.snapTo(start)
            position.animateTo(target.toFloat(), spec)
        }
    }

    fun stepCard(delta: Int) {
        flippedIndex = null
        snapTo(position.value.roundToInt() + delta)
    }

    fun goToCard(targetIndex: Int) {
        flippedIndex = null
        val base = position.value.roundToInt()
        val current = mod(base, n)
        var diff = mod(targetIndex, n) - current
        if (diff > n / 2) diff -= n
        if (diff < -n / 2) diff += n
        snapTo(base + diff)
    }

    LaunchedEffect(centerIndex) {
        if (flippedIndex != null && flippedIndex != centerIndex) {
            flippedIndex = null
        }
    }

    LaunchedEffect(autoOn, mode, n, reviewVisible) {
        if (autoOn && reviewVisible) {
            while (true) {
                delay(3000)
                val start = position.value + dragSlides
                val base = start.roundToInt()
                val spec = springFor(mode)
                flippedIndex = null
                dragSlides = 0f
                position.snapTo(start)
                position.animateTo((base + 1).toFloat(), spec)
            }
        }
    }

    fun openReader(book: Book?, anchor: String?, pageLabel: String?, from: AppScreen) {
        if (book == null) return
        autoOn = false
        readerReturn = from
        screen = AppScreen.Reader(book.id, anchor, pageLabel)
    }

    BackHandler(enabled = settingsOpen) { settingsOpen = false }
    BackHandler(enabled = screen !is AppScreen.Review || reviewReturn != null) {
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
                autoOn = autoOn,
                onToggleAuto = { autoOn = !autoOn },
                onOpenShelf = {
                    autoOn = false
                    reviewReturn = null
                    screen = AppScreen.Shelf
                },
                onOpenSettings = {
                    autoOn = false
                    settingsOpen = true
                }
            )
            Box(Modifier.fillMaxWidth().weight(1f)) {
                CarouselStage(
                    cards = cards,
                    position = position,
                    dragSlides = dragSlides,
                    mode = mode,
                    flippedIndex = flippedIndex,
                    mastered = mastered,
                    onDragSlides = { dragSlides = it },
                    onSnap = { target -> snapTo(target) },
                    onInteraction = { if (autoOn) autoOn = false },
                    onTapCard = { idx ->
                        if (autoOn) autoOn = false
                        val cur = mod((position.value + dragSlides).roundToInt(), n)
                        if (idx == cur) {
                            flippedIndex = if (flippedIndex == idx) null else idx
                        } else {
                            goToCard(idx)
                        }
                    },
                    onSourceTap = { idx ->
                        val card = cards.getOrNull(idx) ?: return@CarouselStage
                        val anchor = Regex("b\\d{5}").find(card.source)?.value
                        openReader(methodologyBook, anchor, card.page, AppScreen.Review)
                    },
                    modifier = Modifier.fillMaxSize().padding(bottom = 74.dp)
                )
            }
        }

        RatingBar(
            onKnow = {
                autoOn = false
                mastered = mastered + centerIndex
                todayReviews += 1
                stepCard(1)
            },
            onFuzzy = {
                autoOn = false
                todayReviews += 1
                stepCard(1)
            },
            onForgot = {
                autoOn = false
                mastered = mastered - centerIndex
                todayReviews += 1
                stepCard(1)
            },
            modifier = Modifier.align(Alignment.BottomCenter)
        )

        SettingsSheet(
            visible = settingsOpen,
            stats = StatsUi(mastered.size, n, todayReviews),
            currentMode = mode,
            onSelectMode = { newMode ->
                if (newMode != mode) {
                    mode = newMode
                    prefs.edit().putString("carousel_mode", newMode.id).apply()
                }
                settingsOpen = false
            },
            onClose = { settingsOpen = false }
        )

        when (val current = screen) {
            is AppScreen.Shelf -> {
                ShelfScreen(
                    books = books,
                    cardCount = cards.size,
                    openMode = shelfOpenMode,
                    onToggleOpenMode = {
                        val next = if (shelfOpenMode == ShelfOpenMode.READ) {
                            ShelfOpenMode.CARDS
                        } else {
                            ShelfOpenMode.READ
                        }
                        shelfOpenMode = next
                        prefs.edit().putString("shelf_open_mode", next.id).apply()
                    },
                    onOpenBook = { book ->
                        if (shelfOpenMode == ShelfOpenMode.CARDS) {
                            if (book.id == methodologyBook?.id && cards.isNotEmpty()) {
                                flippedIndex = null
                                autoOn = false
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
    }
}
