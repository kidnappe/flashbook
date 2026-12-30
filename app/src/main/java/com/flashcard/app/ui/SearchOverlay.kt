package com.flashcard.app.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.flashcard.app.R
import com.flashcard.app.model.Book
import com.flashcard.app.model.Card
import com.flashcard.app.model.ReadingStore
import kotlin.math.roundToInt

private data class CardSearchHit(
    val card: Card,
    val fieldLabel: String,
    val snippet: String
)

private fun matchCard(card: Card, query: String): CardSearchHit? {
    fun find(text: String): Int = text.indexOf(query, ignoreCase = true)
    val fields = listOf(
        "正面" to card.prompt,
        "背面" to card.content,
        "解析" to card.analysis,
        "章节" to card.chapter
    )
    for ((label, text) in fields) {
        val idx = find(text)
        if (idx >= 0 && text.isNotBlank()) {
            val start = (idx - 16).coerceAtLeast(0)
            val end = (idx + query.length + 42).coerceAtMost(text.length)
            val snippet = buildString {
                if (start > 0) append("…")
                append(text.substring(start, end).replace('\n', ' ').trim())
                if (end < text.length) append("…")
            }
            return CardSearchHit(card, label, snippet)
        }
    }
    if (find(card.title) >= 0) {
        val snippet = card.prompt.ifBlank { card.content }.replace('\n', ' ').take(52)
        return CardSearchHit(card, "标题", snippet)
    }
    return null
}

@Composable
fun AppSearchOverlay(
    visible: Boolean,
    books: List<Book>,
    cards: List<Card>,
    onOpenBook: (Book) -> Unit,
    onOpenCard: (Card, String) -> Unit,
    onDismiss: () -> Unit
) {
    // 查询词提升到覆盖层外，跳卡片返回搜索时保留原搜索内容
    var query by remember { mutableStateOf("") }
    AnimatedVisibility(
        visible = visible,
        enter = pageEnterFromRight(),
        exit = pageExitToRight(),
        modifier = Modifier.fillMaxSize()
    ) {
        SearchPage(
            books = books,
            cards = cards,
            query = query,
            onQueryChange = { query = it },
            onOpenBook = onOpenBook,
            onOpenCard = onOpenCard,
            onDismiss = onDismiss
        )
    }
}

@Composable
private fun SearchPage(
    books: List<Book>,
    cards: List<Card>,
    query: String,
    onQueryChange: (String) -> Unit,
    onOpenBook: (Book) -> Unit,
    onOpenCard: (Card, String) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val haptics = rememberHaptics()
    val focusRequester = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    val progressMap = remember { ReadingStore.loadAll(context) }
    val bookTitles = remember(books) { books.associate { it.id to it.title } }
    val q = query.trim()
    val bookResults = remember(books, q) {
        if (q.isEmpty()) emptyList() else books.filter {
            it.title.contains(q, ignoreCase = true) ||
                it.author.contains(q, ignoreCase = true) ||
                it.subtitle.contains(q, ignoreCase = true)
        }
    }
    val cardResults = remember(cards, q) {
        if (q.isEmpty()) emptyList() else {
            cards.asSequence()
                .mapNotNull { card -> matchCard(card, q) }
                .take(60)
                .toList()
        }
    }

    LaunchedEffect(Unit) {
        runCatching { focusRequester.requestFocus() }
        keyboard?.show()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .skinBackdrop(LocalCardSkin.current)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = {}
            )
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .imePadding()
        ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 16.dp, end = 12.dp, top = 8.dp, bottom = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .height(44.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(Color.White)
                            .border(1.dp, Line, RoundedCornerShape(14.dp))
                            .padding(horizontal = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_ip_search),
                            contentDescription = null,
                            tint = Muted,
                            modifier = Modifier.size(17.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        BasicTextField(
                            value = query,
                            onValueChange = onQueryChange,
                            singleLine = true,
                            textStyle = TextStyle(fontFamily = AppFont, fontSize = 15.sp, color = Ink),
                            cursorBrush = SolidColor(Blue),
                            modifier = Modifier
                                .weight(1f)
                                .focusRequester(focusRequester),
                            decorationBox = { inner ->
                                Box(contentAlignment = Alignment.CenterStart) {
                                    if (query.isEmpty()) {
                                        BasicText(
                                            text = "搜索书籍、卡片标题与卡片内容",
                                            style = TextStyle(
                                                fontFamily = AppFont,
                                                fontSize = 14.5.sp,
                                                color = Muted
                                            )
                                        )
                                    }
                                    inner()
                                }
                            }
                        )
                        if (query.isNotEmpty()) {
                            Box(
                                modifier = Modifier
                                    .size(28.dp)
                                    .clip(RoundedCornerShape(99.dp))
                                    .clickable(
                                        interactionSource = remember { MutableInteractionSource() },
                                        indication = null,
                                        onClick = {
                                            haptics.tap()
                                            onQueryChange("")
                                        }
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    painter = painterResource(R.drawable.ic_ip_close),
                                    contentDescription = "清空",
                                    tint = Muted,
                                    modifier = Modifier.size(13.dp)
                                )
                            }
                        }
                    }
                    Spacer(Modifier.width(8.dp))
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                                onClick = {
                                    haptics.tap()
                                    onDismiss()
                                }
                            )
                            .padding(horizontal = 8.dp, vertical = 10.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        BasicText(
                            text = "取消",
                            style = TextStyle(
                                fontFamily = AppFont,
                                fontSize = 14.5.sp,
                                fontWeight = FontWeight.Medium,
                                color = BlueDeep
                            )
                        )
                    }
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 18.dp)
                ) {
                    if (q.isEmpty()) {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(top = 56.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            BasicText(
                                text = "输入关键字开始搜索",
                                style = TextBody.copy(color = Muted)
                            )
                            Spacer(Modifier.height(6.dp))
                            BasicText(
                                text = "可检索书籍、卡片标题、正面、背面与解析字段",
                                style = TextCaption
                            )
                        }
                    } else if (bookResults.isEmpty() && cardResults.isEmpty()) {
                        Box(
                            modifier = Modifier.fillMaxWidth().padding(top = 64.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            BasicText(
                                text = "没有找到与“$q”匹配的书籍或卡片",
                                style = TextBody.copy(color = Muted)
                            )
                        }
                    } else {
                        if (bookResults.isNotEmpty()) {
                            Spacer(Modifier.height(4.dp))
                            SectionHeader("书籍", bookResults.size)
                            bookResults.forEach { book ->
                                val percent = progressMap[book.id]?.let {
                                    (it.percent * 100f).roundToInt().coerceIn(1, 100)
                                }
                                BookResultRow(
                                    book = book,
                                    percent = percent,
                                    onClick = {
                                        haptics.tap()
                                        onOpenBook(book)
                                    }
                                )
                            }
                        }
                        if (cardResults.isNotEmpty()) {
                            Spacer(Modifier.height(10.dp))
                            SectionHeader("卡片", cardResults.size)
                            cardResults.forEach { hit ->
                                CardResultRow(
                                    hit = hit,
                                    bookTitle = bookTitles[hit.card.bookId].orEmpty(),
                                    query = q,
                                    onClick = {
                                        haptics.tap()
                                        onOpenCard(hit.card, hit.fieldLabel)
                                    }
                                )
                            }
                        }
                        Spacer(Modifier.height(20.dp))
                    }
                }
            }
        }
}

@Composable
private fun SectionHeader(title: String, count: Int) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 6.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        BasicText(
            text = title,
            style = TextOverline.copy(color = BlueDeep)
        )
        Spacer(Modifier.width(6.dp))
        BasicText(
            text = "$count",
            style = TextOverline.copy(color = Muted)
        )
    }
}

@Composable
private fun BookResultRow(
    book: Book,
    percent: Int?,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick
            )
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        BookCover(
            book = book,
            modifier = Modifier
                .width(38.dp)
                .height(54.dp),
            compact = true
        )
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            BasicText(
                text = book.title,
                style = TextStyle(
                    fontFamily = AppFont,
                    fontSize = 14.5.sp,
                    lineHeight = 19.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Ink
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(2.dp))
            BasicText(
                text = listOf(book.author, book.subtitle).filter { it.isNotBlank() }.joinToString(" · "),
                style = TextStyle(fontFamily = AppFont, fontSize = 12.sp, color = Muted),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (percent != null) {
                Spacer(Modifier.height(1.dp))
                BasicText(
                    text = "已读 $percent%",
                    style = TextStyle(fontFamily = AppFont, fontSize = 11.5.sp, color = Muted)
                )
            }
        }
    }
}

@Composable
private fun CardResultRow(
    hit: CardSearchHit,
    bookTitle: String,
    query: String,
    onClick: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick
            )
            .padding(vertical = 10.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            BasicText(
                text = hit.card.title,
                modifier = Modifier.weight(1f),
                style = TextStyle(
                    fontFamily = AppFont,
                    fontSize = 14.5.sp,
                    lineHeight = 19.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Ink
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Spacer(Modifier.height(2.dp))
        BasicText(
            text = listOf(bookTitle, hit.card.chapter)
                .filter { it.isNotBlank() }
                .joinToString(" · "),
            style = TextStyle(fontFamily = AppFont, fontSize = 11.5.sp, color = Muted),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        if (hit.snippet.isNotBlank()) {
            Spacer(Modifier.height(4.dp))
            BasicText(
                text = highlightedSnippet("${hit.fieldLabel}  ", hit.snippet, query),
                style = TextStyle(
                    fontFamily = AppFont,
                    fontSize = 13.sp,
                    lineHeight = 18.sp,
                    color = Ink2
                ),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
        Spacer(Modifier.height(8.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(LineSoft)
        )
    }
}

private fun highlightedSnippet(prefix: String, text: String, query: String): AnnotatedString =
    buildAnnotatedString {
        withStyle(SpanStyle(color = Muted, fontWeight = FontWeight.Medium)) {
            append(prefix)
        }
        val idx = if (query.isEmpty()) -1 else text.indexOf(query, ignoreCase = true)
        if (idx >= 0) {
            append(text.substring(0, idx))
            withStyle(SpanStyle(color = BlueDeep, fontWeight = FontWeight.SemiBold)) {
                append(text.substring(idx, idx + query.length))
            }
            append(text.substring(idx + query.length))
        } else {
            append(text)
        }
    }
