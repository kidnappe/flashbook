package com.flashcard.app.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.flashcard.app.R
import com.flashcard.app.core.content.ContentImportResult
import com.flashcard.app.core.content.ContentStore
import com.flashcard.app.model.Card
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

private enum class SettingsSubPage { MODE, SKIN, RECYCLE, ABOUT, GUIDE }

@Composable
fun SettingsScreen(
    visible: Boolean,
    stats: StatsUi,
    currentMode: CarouselMode,
    onSelectMode: (CarouselMode) -> Unit,
    cardSizeLevel: CardSizeLevel,
    onSelectCardSize: (CardSizeLevel) -> Unit,
    skinId: String,
    acidPalette: CardSkin,
    cardSkin: CardSkin,
    onSelectSkin: (String) -> Unit,
    onSelectAcidPalette: (CardSkin) -> Unit,
    hapticLevel: HapticLevel,
    onSelectHapticLevel: (HapticLevel) -> Unit,
    dailyNewLimit: Int,
    onChangeDailyNewLimit: (Int) -> Unit,
    desiredRetention: Double,
    onChangeRetention: (Double) -> Unit,
    clozeDefaultVisible: Boolean,
    onToggleClozeDefault: (Boolean) -> Unit,
    layersDefaultCollapsed: Boolean,
    onToggleLayersDefaultCollapsed: (Boolean) -> Unit,
    showSyncIndicator: Boolean,
    onToggleSyncIndicator: (Boolean) -> Unit,
    penMode: Boolean,
    penModePref: Boolean,
    penModeAvailable: Boolean,
    onTogglePenMode: (Boolean) -> Unit,
    showInk: Boolean,
    onToggleShowInk: (Boolean) -> Unit,
    onOpenSync: () -> Unit,
    destroyedCards: List<Card>,
    onRestoreCard: (String) -> Unit,
    onClose: () -> Unit
) {
    val context = LocalContext.current
    val versionName = remember {
        runCatching {
            context.packageManager.getPackageInfo(context.packageName, 0).versionName
        }.getOrNull().orEmpty()
    }
    val scope = rememberCoroutineScope()
    var aboutTab by remember { mutableIntStateOf(0) }
    var releases by remember { mutableStateOf<List<ChangelogRelease>>(AppChangelog) }
    var releasesLoading by remember { mutableStateOf(false) }
    var releasesReloadTick by remember { mutableIntStateOf(0) }
    fun currentContentLabel(): String =
        runCatching { ContentStore.get(context).localManifest()?.let { "v${it.contentVersion}" } ?: "内置" }
            .getOrDefault("内置")
    var contentLabel by remember { mutableStateOf(currentContentLabel()) }
    LaunchedEffect(visible) {
        if (visible) contentLabel = currentContentLabel()
    }
    val contentPackPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val result = withContext(Dispatchers.IO) {
                    runCatching {
                        val stream = context.contentResolver.openInputStream(uri)
                            ?: return@runCatching ContentImportResult(false, "无法读取所选内容包文件")
                        stream.use { ContentStore.get(context).importZip(it) }
                    }.getOrElse { ContentImportResult(false, "导入失败：${it.message}") }
                }
                if (result.applied) contentLabel = currentContentLabel()
                Toast.makeText(context, result.message, Toast.LENGTH_LONG).show()
            }
        }
    }
    // 子页面用栈管理：每次返回只弹出栈顶一层
    var subStack by remember { mutableStateOf<List<SettingsSubPage>>(emptyList()) }
    LaunchedEffect(visible) {
        if (!visible) {
            subStack = emptyList()
            aboutTab = 0
        }
    }
    val currentSubPage = subStack.lastOrNull()
    val skin = LocalCardSkin.current
    // 更新日志优先从 GitHub Releases 拉取，失败或仓库暂未发布时使用内置日志
    LaunchedEffect(visible, currentSubPage, releasesReloadTick) {
        if (visible && currentSubPage == SettingsSubPage.ABOUT) {
            releasesLoading = true
            val remote = withContext(Dispatchers.IO) {
                runCatching { GitHubRepo.fetchReleases() }.getOrNull()
            }
            if (!remote.isNullOrEmpty()) {
                releases = remote
            } else {
                releases = AppChangelog
            }
            releasesLoading = false
        }
    }
    BackHandler(enabled = visible && subStack.isNotEmpty()) {
        subStack = subStack.dropLast(1)
    }
    fun goBack() {
        if (subStack.isNotEmpty()) {
            subStack = subStack.dropLast(1)
        } else {
            onClose()
        }
    }

    AnimatedVisibility(
        visible = visible,
        enter = pageEnterFromRight(),
        exit = pageExitToRight()
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .skinBackdrop(skin)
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
            ) {
                SettingsHeader(title = "设置", onBack = { goBack() })
                Column(
                    modifier = Modifier
                        .widthIn(max = 720.dp)
                        .fillMaxWidth()
                        .align(Alignment.CenterHorizontally)
                        .weight(1f)
                        .verticalScroll(rememberScrollState())
                        .padding(start = 16.dp, end = 16.dp, bottom = 28.dp)
                        .windowInsetsPadding(WindowInsets.navigationBars)
                ) {
                    SectionLabel("学习")
                    GroupCard {
                        StudyProgressContent(
                            stats = stats,
                            modifier = Modifier.padding(horizontal = 17.dp, vertical = 16.dp)
                        )
                    }

                    SectionLabel("复习")
                    GroupCard {
                        SettingsRow(
                            title = "轮转样式",
                            value = "${currentMode.no} ${currentMode.title}",
                            onClick = { subStack = subStack + SettingsSubPage.MODE }
                        )
                        RowDivider()
                        ToggleRow(
                            title = "挖空默认显示",
                            checked = clozeDefaultVisible,
                            onCheckedChange = onToggleClozeDefault
                        )
                        RowDivider()
                        ToggleRow(
                            title = "子项/孙项默认折叠",
                            checked = layersDefaultCollapsed,
                            onCheckedChange = onToggleLayersDefaultCollapsed
                        )
                        RowDivider()
                        CardSizeSelector(
                            current = cardSizeLevel,
                            onSelect = onSelectCardSize
                        )
                        RowDivider()
                        HapticLevelSelector(
                            current = hapticLevel,
                            onSelect = onSelectHapticLevel
                        )
                        RowDivider()
                        StepperRow(
                            title = "每日新卡上限",
                            value = "$dailyNewLimit 张",
                            canDecrease = dailyNewLimit > 5,
                            canIncrease = dailyNewLimit < 100,
                            onDecrease = {
                                onChangeDailyNewLimit((dailyNewLimit - 5).coerceAtLeast(5))
                            },
                            onIncrease = {
                                onChangeDailyNewLimit((dailyNewLimit + 5).coerceAtMost(100))
                            }
                        )
                        RowDivider()
                        val retentionPercent = (desiredRetention * 100).roundToInt()
                        StepperRow(
                            title = "目标保留率",
                            value = "$retentionPercent%",
                            canDecrease = retentionPercent > 70,
                            canIncrease = retentionPercent < 95,
                            onDecrease = {
                                onChangeRetention(
                                    ((retentionPercent - 5).coerceAtLeast(70)).coerceAtMost(95) / 100.0
                                )
                            },
                            onIncrease = {
                                onChangeRetention(
                                    ((retentionPercent + 5).coerceAtLeast(70)).coerceAtMost(95) / 100.0
                                )
                            }
                        )
                    }

                    SectionLabel("卡片")
                    GroupCard {
                        SettingsRow(
                            title = "皮肤",
                            value = if (skinId == AppSkin.HOLO_ID) "${AppSkin.acidHolo.name} · ${cardSkin.label}" else AppSkin.classic.name,
                            onClick = { subStack = subStack + SettingsSubPage.SKIN }
                        )
                        RowDivider()
                        SettingsRow(
                            title = "回收站",
                            value = if (destroyedCards.isEmpty()) "空" else "${destroyedCards.size} 张",
                            onClick = { subStack = subStack + SettingsSubPage.RECYCLE }
                        )
                    }

                    SectionLabel("内容包")
                    GroupCard {
                        SettingsRow(
                            title = "导入内容包",
                            value = contentLabel,
                            onClick = { contentPackPicker.launch(arrayOf("*/*")) }
                        )
                    }

                    SectionLabel("标注")
                    GroupCard {
                        ToggleRow(
                            title = "笔模式",
                            checked = penModePref,
                            enabled = penModeAvailable,
                            onCheckedChange = onTogglePenMode
                        )
                        RowDivider()
                        SettingsRow(
                            title = "文本标注",
                            value = if (penMode) "笔模式中暂停" else ""
                        )
                        if (!penModeAvailable) {
                            RowDivider()
                            ToggleRow(
                                title = "显示笔迹",
                                checked = showInk,
                                onCheckedChange = onToggleShowInk
                            )
                        }
                    }

                    SectionLabel("同步")
                    GroupCard {
                        ToggleRow(
                            title = "同步状态指示器",
                            checked = showSyncIndicator,
                            onCheckedChange = onToggleSyncIndicator
                        )
                        RowDivider()
                        SettingsRow(
                            title = "数据同步",
                            onClick = onOpenSync
                        )
                    }

                    SectionLabel("关于")
                    GroupCard {
                        SettingsRow(
                            title = "使用说明",
                            onClick = { subStack = subStack + SettingsSubPage.GUIDE }
                        )
                        RowDivider()
                        SettingsRow(
                            title = "关于纸牌书",
                            value = "v$versionName",
                            onClick = { subStack = subStack + SettingsSubPage.ABOUT }
                        )
                    }
                }
            }

            AnimatedVisibility(
                visible = currentSubPage == SettingsSubPage.MODE,
                enter = pageEnterFromRight(),
                exit = pageExitToRight()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .skinBackdrop(skin)
                        .statusBarsPadding()
                ) {
                    SettingsHeader(title = "轮转样式", onBack = { goBack() })
                    Column(
                        modifier = Modifier
                            .widthIn(max = 720.dp)
                            .fillMaxWidth()
                            .align(Alignment.CenterHorizontally)
                            .weight(1f)
                            .verticalScroll(rememberScrollState())
                            .padding(start = 16.dp, end = 16.dp, bottom = 28.dp)
                            .windowInsetsPadding(WindowInsets.navigationBars)
                    ) {
                        GroupCard {
                            CarouselMode.entries.forEachIndexed { index, mode ->
                                if (index > 0) RowDivider()
                                ModeRow(
                                    mode = mode,
                                    selected = mode == currentMode,
                                    onClick = {
                                        onSelectMode(mode)
                                        subStack = subStack.dropLast(1)
                                    }
                                )
                            }
                        }
                    }
                }
            }

            AnimatedVisibility(
                visible = currentSubPage == SettingsSubPage.SKIN,
                enter = pageEnterFromRight(),
                exit = pageExitToRight()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .skinBackdrop(skin)
                        .statusBarsPadding()
                ) {
                    SettingsHeader(title = "皮肤", onBack = { goBack() })
                    Column(
                        modifier = Modifier
                            .widthIn(max = 720.dp)
                            .fillMaxWidth()
                            .align(Alignment.CenterHorizontally)
                            .weight(1f)
                            .verticalScroll(rememberScrollState())
                            .padding(start = 16.dp, end = 16.dp, bottom = 28.dp)
                            .windowInsetsPadding(WindowInsets.navigationBars)
                    ) {
                        GroupCard {
                            SkinChoiceRow(
                                skin = AppSkin.classic,
                                preview = CardSkin.Classic,
                                selected = skinId == AppSkin.CLASSIC_ID,
                                onClick = { onSelectSkin(AppSkin.CLASSIC_ID) }
                            )
                            RowDivider()
                            SkinChoiceRow(
                                skin = AppSkin.acidHolo,
                                preview = acidPalette,
                                selected = skinId == AppSkin.HOLO_ID,
                                onClick = { onSelectSkin(AppSkin.HOLO_ID) }
                            )
                        }
                        if (skinId == AppSkin.HOLO_ID) {
                            SectionLabel("配色")
                            GroupCard {
                                AppSkin.acidHolo.palettes.forEachIndexed { index, palette ->
                                    if (index > 0) RowDivider()
                                    SkinOptionRow(
                                        skin = palette,
                                        selected = cardSkin.id == palette.id,
                                        onClick = { onSelectAcidPalette(palette) }
                                    )
                                }
                            }
                        }
                    }
                }
            }

            AnimatedVisibility(
                visible = currentSubPage == SettingsSubPage.RECYCLE,
                enter = pageEnterFromRight(),
                exit = pageExitToRight()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .skinBackdrop(skin)
                        .statusBarsPadding()
                ) {
                    SettingsHeader(title = "回收站", onBack = { goBack() })
                    Column(
                        modifier = Modifier
                            .widthIn(max = 720.dp)
                            .fillMaxWidth()
                            .align(Alignment.CenterHorizontally)
                            .weight(1f)
                            .verticalScroll(rememberScrollState())
                            .padding(start = 16.dp, end = 16.dp, bottom = 28.dp)
                            .windowInsetsPadding(WindowInsets.navigationBars)
                    ) {
                        if (destroyedCards.isEmpty()) {
                            BasicText(
                                text = "回收站为空",
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 48.dp),
                                style = TextStyle(
                                    fontFamily = AppFont,
                                    fontSize = 13.sp,
                                    color = Muted,
                                    textAlign = TextAlign.Center
                                )
                            )
                        } else {
                            GroupCard {
                                destroyedCards.forEachIndexed { index, card ->
                                    if (index > 0) RowDivider()
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 16.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(Modifier.weight(1f)) {
                                            BasicText(
                                                text = card.title,
                                                style = TextStyle(
                                                    fontFamily = AppFont,
                                                    fontSize = 14.5.sp,
                                                    fontWeight = FontWeight.Medium,
                                                    color = Ink
                                                ),
                                                maxLines = 2
                                            )
                                            if (card.chapter.isNotBlank()) {
                                                Spacer(Modifier.height(2.dp))
                                                BasicText(
                                                    text = card.chapter,
                                                    style = TextStyle(
                                                        fontFamily = AppFont,
                                                        fontSize = 11.5.sp,
                                                        color = Muted
                                                    ),
                                                    maxLines = 1
                                                )
                                            }
                                        }
                                        Spacer(Modifier.width(10.dp))
                                        RestorePillButton(onClick = { onRestoreCard(card.id) })
                                    }
                                }
                            }
                        }
                    }
                }
            }

            AnimatedVisibility(
                visible = currentSubPage == SettingsSubPage.ABOUT,
                enter = pageEnterFromRight(),
                exit = pageExitToRight()
            ) {
                val aboutHaptics = rememberHaptics()
                val infinite = rememberInfiniteTransition(label = "aboutRefresh")
                val spin by infinite.animateFloat(
                    initialValue = 0f,
                    targetValue = 360f,
                    animationSpec = infiniteRepeatable(tween(900, easing = LinearEasing)),
                    label = "aboutRefreshAngle"
                )
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .skinBackdrop(skin)
                        .statusBarsPadding()
                ) {
                    SettingsHeader(title = "", onBack = { goBack() }) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(CircleShape)
                                .clickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = null,
                                    onClick = {
                                        aboutHaptics.tap()
                                        releasesReloadTick++
                                    }
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.ic_ip_refresh),
                                contentDescription = "刷新更新记录",
                                tint = if (releasesLoading) Blue else Ink2,
                                modifier = Modifier
                                    .size(19.dp)
                                    .rotate(if (releasesLoading) spin else 0f)
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                    }
                    Column(
                        modifier = Modifier
                            .widthIn(max = 720.dp)
                            .fillMaxWidth()
                            .align(Alignment.CenterHorizontally)
                            .weight(1f)
                            .verticalScroll(rememberScrollState())
                            .padding(start = 16.dp, end = 16.dp, bottom = 28.dp)
                            .windowInsetsPadding(WindowInsets.navigationBars)
                    ) {
                        // 应用图标
                        Box(
                            modifier = Modifier
                                .align(Alignment.CenterHorizontally)
                                .padding(top = 6.dp)
                                .size(78.dp)
                                .clip(RoundedCornerShape(21.dp))
                                .background(
                                    Brush.linearGradient(
                                        listOf(Color(0xFF3E7CFF), Color(0xFF1B46C8))
                                    )
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Image(
                                painter = painterResource(R.drawable.ic_launcher_foreground),
                                contentDescription = null,
                                modifier = Modifier.fillMaxSize(),
                                contentScale = ContentScale.Crop
                            )
                        }
                        Spacer(Modifier.height(14.dp))
                        BasicText(
                            text = "纸牌书",
                            modifier = Modifier.fillMaxWidth(),
                            style = TextStyle(
                                fontFamily = AppFont,
                                fontSize = 27.sp,
                                fontWeight = FontWeight.Bold,
                                color = Ink,
                                textAlign = TextAlign.Center
                            )
                        )
                        Spacer(Modifier.height(14.dp))
                        Row(
                            modifier = Modifier.align(Alignment.CenterHorizontally),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            BasicText(
                                text = "当前版本",
                                style = TextStyle(
                                    fontFamily = AppFont,
                                    fontSize = 12.5.sp,
                                    color = Muted
                                )
                            )
                            Spacer(Modifier.width(8.dp))
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(99.dp))
                                    .background(Color(0xFFEDF1FF))
                                    .padding(horizontal = 11.dp, vertical = 4.dp)
                            ) {
                                BasicText(
                                    text = "v$versionName",
                                    style = TextStyle(
                                        fontFamily = AppFont,
                                        fontSize = 12.5.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = BlueDeep,
                                        fontFeatureSettings = "tnum"
                                    )
                                )
                            }
                            Spacer(Modifier.width(8.dp))
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(99.dp))
                                    .background(Color(0xFFEDF1FF))
                                    .clickable(
                                        interactionSource = remember { MutableInteractionSource() },
                                        indication = null,
                                        onClick = {
                                            aboutHaptics.tap()
                                            openUrl(context, GitHubRepo.URL)
                                        }
                                    )
                                    .padding(horizontal = 11.dp, vertical = 4.dp)
                            ) {
                                BasicText(
                                    text = "GitHub 仓库",
                                    style = TextStyle(
                                        fontFamily = AppFont,
                                        fontSize = 12.5.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = BlueDeep
                                    )
                                )
                            }
                        }
                        Spacer(Modifier.height(18.dp))
                        // 更新记录 / 版权与声明 分段切换
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(Color(0xFFE8EBF1))
                                .padding(3.dp)
                        ) {
                            AboutTabButton(
                                label = "更新记录",
                                selected = aboutTab == 0,
                                modifier = Modifier.weight(1f),
                                onClick = { aboutTab = 0 }
                            )
                            AboutTabButton(
                                label = "版权与声明",
                                selected = aboutTab == 1,
                                modifier = Modifier.weight(1f),
                                onClick = { aboutTab = 1 }
                            )
                        }
                        Spacer(Modifier.height(14.dp))
                        if (aboutTab == 0) {
                            releases.forEach { release ->
                                GroupCard {
                                    Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp)) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            BasicText(
                                                text = "v${release.version}",
                                                style = TextStyle(
                                                    fontFamily = AppFont,
                                                    fontSize = 13.5.sp,
                                                    fontWeight = FontWeight.SemiBold,
                                                    color = BlueDeep,
                                                    fontFeatureSettings = "tnum"
                                                )
                                            )
                                            Spacer(Modifier.weight(1f))
                                            BasicText(
                                                text = release.date,
                                                style = TextStyle(
                                                    fontFamily = AppFont,
                                                    fontSize = 12.sp,
                                                    color = Muted,
                                                    fontFeatureSettings = "tnum"
                                                )
                                            )
                                        }
                                        Spacer(Modifier.height(5.dp))
                                        BasicText(
                                            text = release.title,
                                            style = TextStyle(
                                                fontFamily = AppFont,
                                                fontSize = 16.sp,
                                                lineHeight = 21.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = Ink
                                            )
                                        )
                                        release.sections.forEach { section ->
                                            Spacer(Modifier.height(10.dp))
                                            if (section.title != "更新内容") {
                                                BasicText(
                                                    text = section.title,
                                                    style = TextStyle(
                                                        fontFamily = AppFont,
                                                        fontSize = 12.sp,
                                                        fontWeight = FontWeight.SemiBold,
                                                        color = Muted
                                                    )
                                                )
                                                Spacer(Modifier.height(5.dp))
                                            }
                                            section.items.forEach { item ->
                                                Row(modifier = Modifier.padding(bottom = 6.dp)) {
                                                    Box(
                                                        modifier = Modifier
                                                            .padding(top = 7.dp)
                                                            .size(4.dp)
                                                            .clip(CircleShape)
                                                            .background(Blue)
                                                    )
                                                    Spacer(Modifier.width(8.dp))
                                                    BasicText(
                                                        text = item,
                                                        modifier = Modifier.weight(1f),
                                                        style = TextStyle(
                                                            fontFamily = AppFont,
                                                            fontSize = 13.5.sp,
                                                            lineHeight = 21.sp,
                                                            color = Ink2
                                                        )
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                                Spacer(Modifier.height(12.dp))
                            }
                        } else {
                            GroupCard {
                                Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 16.dp)) {
                                    BasicText(
                                        text = "© 2026 zhouxuan",
                                        style = TextStyle(
                                            fontFamily = AppFont,
                                            fontSize = 13.5.sp,
                                            lineHeight = 21.sp,
                                            color = Ink2
                                        )
                                    )
                                    Spacer(Modifier.height(14.dp))
                                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                        AboutLinkPill("GitHub 仓库") {
                                            openUrl(context, GitHubRepo.URL)
                                        }
                                        AboutLinkPill("问题反馈") {
                                            openUrl(context, GitHubRepo.ISSUES_URL)
                                        }
                                    }
                                    Spacer(Modifier.height(16.dp))
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(1.dp)
                                            .background(LineSoft)
                                    )
                                    Spacer(Modifier.height(14.dp))
                                    BasicText(
                                        text = "第三方组件",
                                        style = TextStyle(
                                            fontFamily = AppFont,
                                            fontSize = 12.sp,
                                            color = Muted
                                        )
                                    )
                                    Spacer(Modifier.height(10.dp))
                                    ThirdPartyRow("Kotlin / AndroidX", "Compose · Material3")
                                    ThirdPartyRow("FSRS", "FSRS-6")
                                    ThirdPartyRow("IconPark", "Apache-2.0")
                                    ThirdPartyRow("隶书字体", "系统字体子集")
                                }
                            }
                        }
                        Spacer(Modifier.height(16.dp))
                    }
                }
            }

            AnimatedVisibility(
                visible = currentSubPage == SettingsSubPage.GUIDE,
                enter = pageEnterFromRight(),
                exit = pageExitToRight()
            ) {
                UsageGuideScreen(onBack = { goBack() })
            }
        }
    }
}

private fun openUrl(context: Context, url: String) {
    runCatching {
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
    }.onFailure {
        Toast.makeText(context, "无法打开链接", Toast.LENGTH_SHORT).show()
    }
}

@Composable
private fun AboutTabButton(
    label: String,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val haptics = rememberHaptics()
    Box(
        modifier = modifier
            .height(38.dp)
            .clip(RoundedCornerShape(11.dp))
            .background(if (selected) Color.White else Color.Transparent)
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
        BasicText(
            text = label,
            style = TextStyle(
                fontFamily = AppFont,
                fontSize = 13.5.sp,
                fontWeight = FontWeight.SemiBold,
                color = if (selected) Ink else Muted
            )
        )
    }
}

@Composable
private fun AboutLinkPill(label: String, onClick: () -> Unit) {
    val haptics = rememberHaptics()
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .background(Color(0xFFEDF1FF))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = {
                    haptics.tap()
                    onClick()
                }
            )
            .padding(horizontal = 12.dp, vertical = 8.dp)
    ) {
        BasicText(
            text = label,
            style = TextStyle(
                fontFamily = AppFont,
                fontSize = 12.5.sp,
                fontWeight = FontWeight.SemiBold,
                color = BlueDeep
            )
        )
    }
}

@Composable
private fun ThirdPartyRow(name: String, value: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        BasicText(
            text = name,
            modifier = Modifier.weight(1f),
            style = TextStyle(
                fontFamily = AppFont,
                fontSize = 13.5.sp,
                fontWeight = FontWeight.Medium,
                color = Ink
            )
        )
        BasicText(
            text = value,
            style = TextStyle(
                fontFamily = AppFont,
                fontSize = 12.5.sp,
                color = Muted
            )
        )
    }
}

@Composable
private fun SettingsHeader(
    title: String,
    onBack: () -> Unit,
    trailing: (@Composable () -> Unit)? = null
) {
    val haptics = rememberHaptics()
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
                        onBack()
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
            text = title,
            style = TextPageTitle
        )
        if (trailing != null) {
            Spacer(Modifier.weight(1f))
            trailing()
        }
    }
}

@Composable
private fun SectionLabel(title: String) {
    BasicText(
        text = title,
        modifier = Modifier.padding(start = 8.dp, top = 20.dp, bottom = 8.dp),
        style = TextOverline
    )
}

@Composable
private fun GroupCard(content: @Composable ColumnScope.() -> Unit) {
    val skin = LocalCardSkin.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .shellPanelSurface(skin, RoundedCornerShape(16.dp)),
        content = content
    )
}

@Composable
private fun RowDivider() {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 16.dp)
            .height(1.dp)
            .background(LineSoft)
    )
}

@Composable
private fun SettingsRow(
    title: String,
    value: String = "",
    subtitle: String? = null,
    onClick: (() -> Unit)? = null
) {
    val interaction = remember { MutableInteractionSource() }
    val haptics = rememberHaptics()
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(if (subtitle == null) 52.dp else 62.dp)
            .then(
                if (onClick != null) {
                    Modifier.clickable(
                        interactionSource = interaction,
                        indication = null,
                        onClick = {
                            haptics.tap()
                            onClick()
                        }
                    )
                } else {
                    Modifier
                }
            )
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            BasicText(
                text = title,
                style = TextStyle(
                    fontFamily = AppFont,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Medium,
                    color = Ink
                )
            )
            if (subtitle != null) {
                Spacer(Modifier.height(2.dp))
                BasicText(
                    text = subtitle,
                    style = TextStyle(
                        fontFamily = AppFont,
                        fontSize = 11.5.sp,
                        color = Muted
                    ),
                    maxLines = 1
                )
            }
        }
        if (value.isNotEmpty()) {
            BasicText(
                text = value,
                style = TextStyle(
                    fontFamily = AppFont,
                    fontSize = 13.5.sp,
                    color = Muted
                ),
                maxLines = 1
            )
        }
        if (onClick != null) {
            Spacer(Modifier.width(5.dp))
            Icon(
                painter = painterResource(R.drawable.ic_ip_arrow_right),
                contentDescription = null,
                tint = Muted,
                modifier = Modifier.size(13.dp)
            )
        }
    }
}

@Composable
private fun ToggleRow(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    subtitle: String? = null,
    enabled: Boolean = true
) {
    val interaction = remember { MutableInteractionSource() }
    val haptics = rememberHaptics()
    val thumbOffset by animateDpAsState(
        targetValue = if (checked) 20.dp else 2.dp,
        animationSpec = tween(180),
        label = "toggleThumb"
    )
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(
                interactionSource = interaction,
                indication = null,
                enabled = enabled,
                onClick = {
                    haptics.tap()
                    onCheckedChange(!checked)
                }
            )
            .padding(horizontal = 16.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            BasicText(
                text = title,
                style = TextStyle(
                    fontFamily = AppFont,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Medium,
                    color = if (enabled) Ink else Muted
                )
            )
            if (!subtitle.isNullOrEmpty()) {
                Spacer(Modifier.height(2.dp))
                BasicText(
                    text = subtitle,
                    style = TextStyle(
                        fontFamily = AppFont,
                        fontSize = 12.sp,
                        lineHeight = 16.sp,
                        color = Muted
                    )
                )
            }
        }
        Spacer(Modifier.width(12.dp))
        Box(
            modifier = Modifier
                .width(44.dp)
                .height(26.dp)
                .clip(RoundedCornerShape(13.dp))
                .background(
                    when {
                        !enabled -> Color(0xFFE4E8EF)
                        checked -> Blue
                        else -> Color(0xFFD5DBE6)
                    }
                ),
            contentAlignment = Alignment.CenterStart
        ) {
            Box(
                modifier = Modifier
                    .padding(start = thumbOffset)
                    .size(20.dp)
                    .clip(CircleShape)
                    .background(Color.White)
            )
        }
    }
}

@Composable
private fun StepperRow(
    title: String,
    value: String,
    canDecrease: Boolean,
    canIncrease: Boolean,
    onDecrease: () -> Unit,
    onIncrease: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(52.dp)
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        BasicText(
            text = title,
            modifier = Modifier.weight(1f),
            style = TextStyle(
                fontFamily = AppFont,
                fontSize = 15.sp,
                fontWeight = FontWeight.Medium,
                color = Ink
            )
        )
        BasicText(
            text = value,
            modifier = Modifier.width(58.dp),
            style = TextStyle(
                fontFamily = AppFont,
                fontSize = 13.5.sp,
                fontWeight = FontWeight.Medium,
                color = Ink2,
                textAlign = TextAlign.End,
                fontFeatureSettings = "tnum"
            ),
            maxLines = 1
        )
        Spacer(Modifier.width(10.dp))
        StepperButton(label = "−", enabled = canDecrease, onClick = onDecrease)
        Spacer(Modifier.width(6.dp))
        StepperButton(label = "+", enabled = canIncrease, onClick = onIncrease)
    }
}

@Composable
private fun StepperButton(
    label: String,
    enabled: Boolean,
    onClick: () -> Unit
) {
    val interaction = remember { MutableInteractionSource() }
    val haptics = rememberHaptics()
    Box(
        modifier = Modifier
            .size(30.dp)
            .clip(CircleShape)
            .background(if (enabled) BlueSoft else Color(0xFFF1F3F7))
            .then(
                if (enabled) {
                    Modifier.clickable(
                        interactionSource = interaction,
                        indication = null,
                        onClick = {
                            haptics.tap()
                            onClick()
                        }
                    )
                } else {
                    Modifier
                }
            ),
        contentAlignment = Alignment.Center
    ) {
        BasicText(
            text = label,
            style = TextStyle(
                fontFamily = AppFont,
                fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold,
                color = if (enabled) BlueDeep else Muted.copy(alpha = 0.55f)
            )
        )
    }
}

@Composable
private fun CardSizeSelector(
    current: CardSizeLevel,
    onSelect: (CardSizeLevel) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp)
    ) {
        BasicText(
            text = "卡片大小",
            style = TextStyle(
                fontFamily = AppFont,
                fontSize = 15.sp,
                fontWeight = FontWeight.Medium,
                color = Ink
            )
        )
        Spacer(Modifier.height(10.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            val haptics = rememberHaptics()
            CardSizeLevel.entries.forEach { level ->
                val selected = level == current
                val interaction = remember { MutableInteractionSource() }
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(9.dp))
                        .background(if (selected) Blue else ShellPanel)
                        .border(
                            1.dp,
                            if (selected) Blue else Line,
                            RoundedCornerShape(9.dp)
                        )
                        .clickable(
                            interactionSource = interaction,
                            indication = null,
                            onClick = {
                                haptics.tap()
                                onSelect(level)
                            }
                        )
                        .padding(vertical = 8.dp),
                    contentAlignment = Alignment.Center
                ) {
                    BasicText(
                        text = level.label,
                        style = TextStyle(
                            fontFamily = AppFont,
                            fontSize = 13.sp,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                            color = if (selected) Color.White else Ink2
                        ),
                        maxLines = 1
                    )
                }
            }
        }
    }
}

@Composable
private fun HapticLevelSelector(
    current: HapticLevel,
    onSelect: (HapticLevel) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp)
    ) {
        BasicText(
            text = "震动反馈",
            style = TextStyle(
                fontFamily = AppFont,
                fontSize = 15.sp,
                fontWeight = FontWeight.Medium,
                color = Ink
            )
        )
        Spacer(Modifier.height(10.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            val haptics = rememberHaptics()
            HapticLevel.entries.forEach { level ->
                val selected = level == current
                val interaction = remember { MutableInteractionSource() }
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(9.dp))
                        .background(if (selected) Blue else ShellPanel)
                        .border(
                            1.dp,
                            if (selected) Blue else Line,
                            RoundedCornerShape(9.dp)
                        )
                        .clickable(
                            interactionSource = interaction,
                            indication = null,
                            onClick = {
                                haptics.tap()
                                onSelect(level)
                            }
                        )
                        .padding(vertical = 8.dp),
                    contentAlignment = Alignment.Center
                ) {
                    BasicText(
                        text = level.label,
                        style = TextStyle(
                            fontFamily = AppFont,
                            fontSize = 13.sp,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                            color = if (selected) Color.White else Ink2
                        ),
                        maxLines = 1
                    )
                }
            }
        }
    }
}

@Composable
private fun SkinChoiceRow(
    skin: SkinDef,
    preview: CardSkin,
    selected: Boolean,
    onClick: () -> Unit
) {
    val interaction = remember { MutableInteractionSource() }
    val haptics = rememberHaptics()
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(
                interactionSource = interaction,
                indication = null,
                onClick = {
                    haptics.tap()
                    onClick()
                }
            )
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        CardSkinPreview(
            skin = preview,
            modifier = Modifier.size(width = 72.dp, height = 52.dp)
        )
        Spacer(Modifier.width(12.dp))
        BasicText(
            text = skin.name,
            modifier = Modifier.weight(1f),
            style = TextStyle(
                fontFamily = AppFont,
                fontSize = 15.sp,
                lineHeight = 20.sp,
                fontWeight = if (selected) FontWeight.ExtraBold else FontWeight.SemiBold,
                color = Ink
            )
        )
        if (selected) {
            Icon(
                painter = painterResource(R.drawable.ic_ip_check),
                contentDescription = "已选中",
                tint = Blue,
                modifier = Modifier.size(16.dp)
            )
        }
    }
}

@Composable
private fun SkinOptionRow(
    skin: CardSkin,
    selected: Boolean,
    onClick: () -> Unit
) {
    val interaction = remember { MutableInteractionSource() }
    val haptics = rememberHaptics()
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(
                interactionSource = interaction,
                indication = null,
                onClick = {
                    haptics.tap()
                    onClick()
                }
            )
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        CardSkinPreview(
            skin = skin,
            modifier = Modifier.size(width = 64.dp, height = 46.dp)
        )
        Spacer(Modifier.width(12.dp))
        BasicText(
            text = skin.label,
            modifier = Modifier.weight(1f),
            style = TextStyle(
                fontFamily = AppFont,
                fontSize = 15.sp,
                lineHeight = 20.sp,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                color = Ink
            )
        )
        if (selected) {
            Icon(
                painter = painterResource(R.drawable.ic_ip_check),
                contentDescription = "已选中",
                tint = Blue,
                modifier = Modifier.size(16.dp)
            )
        }
    }
}

@Composable
private fun ModeRow(
    mode: CarouselMode,
    selected: Boolean,
    onClick: () -> Unit
) {
    val interaction = remember { MutableInteractionSource() }
    val haptics = rememberHaptics()
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(
                interactionSource = interaction,
                indication = null,
                onClick = {
                    haptics.tap()
                    onClick()
                }
            )
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        BasicText(
            text = mode.no,
            modifier = Modifier.width(28.dp),
            style = TextStyle(
                fontFamily = AppFont,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.Bold,
                color = if (selected) BlueDeep else Muted
            )
        )
        Column(Modifier.weight(1f)) {
            BasicText(
                text = "${mode.short} · ${mode.title}",
                style = TextStyle(
                    fontFamily = AppFont,
                    fontSize = 15.sp,
                    lineHeight = 20.sp,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                    color = Ink
                )
            )
        }
        if (selected) {
            Icon(
                painter = painterResource(R.drawable.ic_ip_check),
                contentDescription = "已选中",
                tint = Blue,
                modifier = Modifier.size(16.dp)
            )
        }
    }
}

@Composable
private fun RestorePillButton(onClick: () -> Unit) {
    val haptics = rememberHaptics()
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(9.dp))
            .background(Blue)
            .clickable {
                haptics.tap()
                onClick()
            }
            .padding(horizontal = 12.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center
    ) {
        BasicText(
            text = "恢复",
            style = TextStyle(
                fontFamily = AppFont,
                fontSize = 12.5.sp,
                fontWeight = FontWeight.SemiBold,
                color = Color.White
            )
        )
    }
}


