package com.flashcard.app.ui

import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.flashcard.app.R
import com.flashcard.app.core.content.ContentStore
import com.flashcard.app.model.BooksRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class ExamDoc(val id: String, val title: String, val asset: String)

/** 考试相关文档跟随内容包中实际存在的书目，删除书籍后对应文档同步消失。 */
object ExamDocsRepository {
    private var cached: List<ExamDoc>? = null
    private var cachedRevision: Int = -1

    fun load(context: Context): List<ExamDoc> {
        val store = ContentStore.get(context)
        store.ensureSeeded()
        if (cached != null && cachedRevision == store.revision.value) return cached!!
        val docs = BooksRepository.load(context).mapNotNull { book ->
            val asset = "books/${book.id}/exam_doc.md"
            val raw = store.readTextOrNull(asset) ?: return@mapNotNull null
            val heading = raw.lineSequence().firstOrNull { it.startsWith("# ") }
            val title = heading
                ?.removePrefix("# ")
                ?.substringBefore(" · ")
                ?.trim()
                ?.takeIf { it.isNotEmpty() }
                ?: book.title
            ExamDoc(book.id, title, asset)
        }
        cached = docs
        cachedRevision = store.revision.value
        return docs
    }
}

private sealed interface ExamBlock {
    data class Label(val text: String) : ExamBlock
    data class Bullet(val marker: String, val text: String, val indent: Int) : ExamBlock
    data class Quote(val text: String) : ExamBlock
    data class Para(val text: String) : ExamBlock
}

private data class ExamSubSection(
    val title: String,
    val blocks: List<ExamBlock>
)

private data class ExamSection(
    val title: String,
    val intro: List<ExamBlock>,
    val subsections: List<ExamSubSection>
)

private data class ExamDocContent(
    val notice: List<ExamBlock>,
    val sections: List<ExamSection>
)

private fun parseExamMarkdown(raw: String): ExamDocContent {
    val notice = mutableListOf<ExamBlock>()
    val sections = mutableListOf<ExamSection>()
    var sectionTitle: String? = null
    var intro = mutableListOf<ExamBlock>()
    val subsections = mutableListOf<ExamSubSection>()
    var subTitle: String? = null
    var subBlocks = mutableListOf<ExamBlock>()
    val para = StringBuilder()

    fun flushPara() {
        if (para.isNotEmpty()) {
            val text = para.toString().trim()
            para.clear()
            if (text.isNotEmpty()) {
                val target = when {
                    subTitle != null -> subBlocks
                    sectionTitle != null -> intro
                    else -> notice
                }
                target.add(ExamBlock.Para(text))
            }
        }
    }

    fun addBlock(block: ExamBlock) {
        flushPara()
        when {
            subTitle != null -> subBlocks.add(block)
            sectionTitle != null -> intro.add(block)
            else -> notice.add(block)
        }
    }

    fun finishSub() {
        if (subTitle != null) {
            subsections.add(ExamSubSection(subTitle!!, subBlocks.toList()))
            subTitle = null
            subBlocks = mutableListOf()
        }
    }

    fun finishSection() {
        finishSub()
        if (sectionTitle != null) {
            sections.add(ExamSection(sectionTitle!!, intro.toList(), subsections.toList()))
        } else if (intro.isNotEmpty()) {
            notice.addAll(intro)
        }
        sectionTitle = null
        intro = mutableListOf()
        subsections.clear()
    }

    for (lineRaw in raw.lines()) {
        val line = lineRaw.trim()
        if (line.isEmpty() || line == "---") {
            flushPara()
            continue
        }
        if (line.startsWith("# ")) {
            flushPara()
            continue
        }
        if (line.startsWith("## ")) {
            flushPara()
            finishSection()
            sectionTitle = line.removePrefix("## ").trim()
            continue
        }
        if (line.startsWith("### ")) {
            flushPara()
            finishSub()
            subTitle = line.removePrefix("### ").trim()
            continue
        }
        if (line.startsWith("> ")) {
            addBlock(ExamBlock.Quote(line.removePrefix("> ").trim()))
            continue
        }
        if (line.startsWith("- ") || line.startsWith("* ")) {
            val indent = if (lineRaw.startsWith("  ") || lineRaw.startsWith("\t")) 1 else 0
            addBlock(ExamBlock.Bullet("•", line.drop(2).trim(), indent))
            continue
        }
        val numbered = Regex("^(\\d+)\\.\\s+(.*)").matchEntire(line)
        if (numbered != null) {
            addBlock(ExamBlock.Bullet("${numbered.groupValues[1]}.", numbered.groupValues[2].trim(), 0))
            continue
        }
        val bold = Regex("^\\*\\*(.+)\\*\\*$").matchEntire(line)
        if (bold != null) {
            addBlock(ExamBlock.Label(bold.groupValues[1].trim()))
            continue
        }
        if (para.isNotEmpty()) para.append("\n")
        para.append(line)
    }
    flushPara()
    finishSection()
    return ExamDocContent(notice.toList(), sections.toList())
}

@Composable
fun ExamDocsScreen(
    visible: Boolean,
    initialDocId: String?,
    onClose: () -> Unit
) {
    val context = LocalContext.current
    val haptics = rememberHaptics()
    val docs = ExamDocsRepository.load(context)
    var selectedId by remember { mutableStateOf(initialDocId ?: docs.firstOrNull()?.id.orEmpty()) }
    LaunchedEffect(initialDocId, docs) {
        val target = initialDocId?.takeIf { id -> docs.any { it.id == id } }
            ?: selectedId.takeIf { id -> docs.any { it.id == id } }
            ?: docs.firstOrNull()?.id.orEmpty()
        if (target != selectedId) selectedId = target
    }
    var content by remember { mutableStateOf(ExamDocContent(emptyList(), emptyList())) }
    var loading by remember { mutableStateOf(true) }
    LaunchedEffect(selectedId, docs) {
        loading = true
        content = withContext(Dispatchers.IO) {
            val doc = docs.firstOrNull { it.id == selectedId } ?: return@withContext ExamDocContent(emptyList(), emptyList())
            val raw = ContentStore.get(context).readTextOrNull(doc.asset).orEmpty()
            parseExamMarkdown(raw)
        }
        loading = false
    }
    BackHandler(enabled = visible) { onClose() }

    AnimatedVisibility(
        visible = visible,
        enter = pageEnterFromRight(),
        exit = pageExitToRight(),
        modifier = Modifier.fillMaxSize()
    ) {
        val screenWidth = LocalConfiguration.current.screenWidthDp.dp
        val contentPad = ((screenWidth - 760.dp) / 2).coerceAtLeast(16.dp)
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0xFFF8F5EF))
        ) {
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
                    BasicText(
                        text = "考试相关",
                        style = TextStyle(
                            fontFamily = AppFont,
                            fontSize = 20.sp,
                            lineHeight = 24.sp,
                            fontWeight = FontWeight.Bold,
                            color = Ink
                        )
                    )
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = contentPad)
                        .padding(bottom = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    docs.forEach { doc ->
                        val selected = doc.id == selectedId
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(12.dp))
                                .background(if (selected) Blue else Color.White)
                                .border(
                                    1.dp,
                                    if (selected) Blue else Color(0xFFE9E1D5),
                                    RoundedCornerShape(12.dp)
                                )
                                .clickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = null,
                                    onClick = {
                                        if (!selected) {
                                            haptics.tap()
                                            selectedId = doc.id
                                        }
                                    }
                                )
                                .padding(vertical = 10.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            BasicText(
                                text = doc.title,
                                style = TextStyle(
                                    fontFamily = AppFont,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (selected) Color.White else Ink2
                                )
                            )
                        }
                    }
                }
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                ) {
                    if (loading) {
                        CircularProgressIndicator(
                            modifier = Modifier
                                .align(Alignment.Center)
                                .size(24.dp),
                            color = Blue,
                            strokeWidth = 2.dp
                        )
                    } else {
                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(
                                start = contentPad,
                                end = contentPad,
                                top = 4.dp,
                                bottom = 48.dp
                            ),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            if (content.notice.isNotEmpty()) {
                                item(key = "notice") {
                                    NoticeCard(content.notice)
                                }
                            }
                            items(content.sections, key = { it.title }) { section ->
                                SectionCard(section)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun NoticeCard(blocks: List<ExamBlock>) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(Color(0xFFFFF6E3))
            .border(1.dp, Color(0xFFF0DFB8), RoundedCornerShape(14.dp))
            .padding(horizontal = 15.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        blocks.forEach { block ->
            when (block) {
                is ExamBlock.Quote -> BasicText(
                    text = inlineMarkdown(block.text),
                    style = TextStyle(
                        fontFamily = AppFont,
                        fontSize = 13.5.sp,
                        lineHeight = 21.sp,
                        fontWeight = FontWeight.Medium,
                        color = Color(0xFF7A5316)
                    )
                )
                is ExamBlock.Para -> BasicText(
                    text = inlineMarkdown(block.text),
                    style = TextStyle(
                        fontFamily = AppFont,
                        fontSize = 13.5.sp,
                        lineHeight = 21.sp,
                        color = Color(0xFF7A5316)
                    )
                )
                else -> Unit
            }
        }
    }
}

@Composable
private fun SectionCard(section: ExamSection) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(Color.White)
            .border(1.dp, Color(0xFFEDE5D8), RoundedCornerShape(16.dp))
            .padding(horizontal = 16.dp, vertical = 14.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .width(4.dp)
                    .height(18.dp)
                    .clip(RoundedCornerShape(99.dp))
                    .background(Blue)
            )
            Spacer(Modifier.width(9.dp))
            BasicText(
                text = inlineMarkdown(section.title),
                style = TextStyle(
                    fontFamily = AppFont,
                    fontSize = 16.5.sp,
                    lineHeight = 22.sp,
                    fontWeight = FontWeight.Bold,
                    color = Ink
                )
            )
        }
        if (section.intro.isNotEmpty()) {
            Spacer(Modifier.height(8.dp))
            Column(verticalArrangement = Arrangement.spacedBy(0.dp)) {
                section.intro.forEach { block -> BlockView(block) }
            }
        }
        section.subsections.forEach { sub ->
            Spacer(Modifier.height(12.dp))
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color(0xFFF9F6EF))
                    .padding(horizontal = 12.dp, vertical = 11.dp)
            ) {
                BasicText(
                    text = inlineMarkdown(sub.title),
                    style = TextStyle(
                        fontFamily = AppFont,
                        fontSize = 14.sp,
                        lineHeight = 20.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = BlueDeep
                    )
                )
                Spacer(Modifier.height(6.dp))
                Column(verticalArrangement = Arrangement.spacedBy(0.dp)) {
                    sub.blocks.forEach { block -> BlockView(block) }
                }
            }
        }
    }
}

@Composable
private fun BlockView(block: ExamBlock) {
    when (block) {
        is ExamBlock.Label -> {
            Spacer(Modifier.height(10.dp))
            BasicText(
                text = inlineMarkdown(block.text),
                style = TextStyle(
                    fontFamily = AppFont,
                    fontSize = 13.5.sp,
                    lineHeight = 19.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = BlueDeep
                )
            )
            Spacer(Modifier.height(5.dp))
        }

        is ExamBlock.Bullet -> {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(
                        start = if (block.indent > 0) 14.dp else 0.dp,
                        bottom = 6.dp
                    )
            ) {
                BasicText(
                    text = block.marker,
                    modifier = Modifier.width(if (block.marker == "•") 15.dp else 23.dp),
                    style = TextStyle(
                        fontFamily = AppFont,
                        fontSize = 14.sp,
                        lineHeight = 22.sp,
                        fontWeight = if (block.marker == "•") FontWeight.Normal else FontWeight.SemiBold,
                        color = if (block.marker == "•") Muted else BlueDeep
                    )
                )
                BasicText(
                    text = inlineMarkdown(block.text),
                    modifier = Modifier.weight(1f),
                    style = TextStyle(
                        fontFamily = AppFont,
                        fontSize = 14.sp,
                        lineHeight = 22.5.sp,
                        color = Ink
                    )
                )
            }
        }

        is ExamBlock.Quote -> {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 7.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(Color(0xFFF4EFE6))
                    .padding(horizontal = 11.dp, vertical = 8.dp)
            ) {
                BasicText(
                    text = inlineMarkdown(block.text),
                    style = TextStyle(
                        fontFamily = AppFont,
                        fontSize = 13.5.sp,
                        lineHeight = 21.sp,
                        color = Ink2
                    )
                )
            }
        }

        is ExamBlock.Para -> {
            BasicText(
                text = inlineMarkdown(block.text),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 6.dp),
                style = TextStyle(
                    fontFamily = AppFont,
                    fontSize = 14.sp,
                    lineHeight = 23.sp,
                    color = Ink
                )
            )
        }
    }
}
