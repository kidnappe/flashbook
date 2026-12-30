package com.flashcard.app.ui

import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.flashcard.app.R
import com.flashcard.app.core.AppKernel
import com.flashcard.app.core.sync.LanDiscovery
import com.flashcard.app.core.sync.SyncLog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** 数据同步页：局域网直连（配对码）+ 内容包导入 */
@Composable
fun SyncScreen(visible: Boolean, kernel: AppKernel, onClose: () -> Unit) {
    val context = LocalContext.current
    val coordinator = kernel.syncCoordinator
    val engine = kernel.sync
    val scope = rememberCoroutineScope()

    var serverOn by remember { mutableStateOf(false) }
    var peerCodes by remember { mutableStateOf<Map<String, String>>(emptyMap()) }
    var peers by remember { mutableStateOf<List<LanDiscovery.Peer>>(emptyList()) }
    var discovering by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("") }
    var driveMessage by remember { mutableStateOf("") }
    var reviewLogCount by remember { mutableStateOf<Int?>(null) }
    var lastPeer by remember { mutableStateOf(coordinator.lastPeerName()) }
    var lastPeerHost by remember { mutableStateOf(coordinator.lastPeerHost()) }
    var lastSyncAt by remember { mutableStateOf(coordinator.lastSyncAt()) }
    var logExpanded by remember { mutableStateOf(false) }
    val syncLogs by SyncLog.lines.collectAsState()
    val syncVersion by coordinator.syncVersion.collectAsState()
    val auth = kernel.oneDriveAuth
    val drive = kernel.oneDrive
    var clientIdInput by remember { mutableStateOf(auth.clientId()) }
    var configured by remember { mutableStateOf(auth.isConfigured()) }
    var loggedIn by remember { mutableStateOf(auth.isLoggedIn()) }
    var deviceCodeHint by remember { mutableStateOf("") }
    var oneDriveBusy by remember { mutableStateOf(false) }

    LaunchedEffect(visible) {
        if (visible) {
            // 自动同步可能已在后台开启接收服务，进入页面时按真实状态展示
            serverOn = coordinator.isServerRunning()
            lastPeer = coordinator.lastPeerName()
            lastPeerHost = coordinator.lastPeerHost()
            lastSyncAt = coordinator.lastSyncAt()
        } else {
            coordinator.stopDiscovery()
            peers = emptyList()
            peerCodes = emptyMap()
            discovering = false
            serverOn = false
            message = ""
            driveMessage = ""
        }
    }
    LaunchedEffect(visible, syncVersion) {
        if (visible && syncVersion > 0) {
            lastPeer = coordinator.lastPeerName()
            lastPeerHost = coordinator.lastPeerHost()
            lastSyncAt = coordinator.lastSyncAt()
        }
    }
    // 复习记录条数涉及整表读取，放到 IO 线程计算，避免每次重组卡主线程
    LaunchedEffect(visible, message, driveMessage) {
        if (visible) {
            reviewLogCount = withContext(Dispatchers.IO) {
                runCatching { synchronized(engine) { engine.buildLocalSnapshot().reviewLogs.size } }.getOrNull()
            }
        }
    }
    // 发现窗口到时自动结束，恢复按钮可再次扫描
    LaunchedEffect(discovering) {
        if (discovering) {
            delay(6_000)
            if (discovering) {
                coordinator.stopDiscovery()
                discovering = false
                if (peers.isEmpty()) {
                    message = "未发现设备：请确认对方已开启「开启本机接收」并连接同一 Wi-Fi/热点"
                }
            }
        }
    }
    BackHandler(enabled = visible) { onClose() }

    AnimatedVisibility(
        visible = visible,
        enter = pageEnterFromRight(),
        exit = pageExitToRight()
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .skinBackdrop(LocalCardSkin.current)
                .statusBarsPadding()
        ) {
            SyncHeader(onBack = {
                coordinator.stopAll()
                onClose()
            })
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
                SyncSectionLabel("本机状态")
                SyncGroupCard {
                    SyncInfoRow("设备编号", kernel.deviceId.take(8))
                    SyncDivider()
                    SyncInfoRow("配对码", coordinator.pairCode())
                    SyncDivider()
                    SyncInfoRow("复习记录", reviewLogCount?.let { "$it 条" } ?: "读取中…")
                    SyncDivider()
                    SyncInfoRow(
                        "连接状态",
                        lastPeer?.let { peer ->
                            if (lastPeerHost.isNullOrEmpty()) "已配对 $peer" else "已配对 $peer · $lastPeerHost"
                        } ?: "未连接"
                    )
                    SyncDivider()
                    SyncInfoRow("最近同步", formatSyncTime(lastSyncAt))
                    SyncDivider()
                    SyncInfoRow("自动同步", if (coordinator.autoSyncEnabled()) "已开启" else "已关闭")
                }

                SyncSectionLabel("局域网直连")
                SyncGroupCard {
                    SyncToggleRow(
                        title = "开启本机接收",
                        checked = serverOn,
                        onCheckedChange = { next ->
                            if (!busy) {
                                if (next) {
                                    scope.launch {
                                        val err = withContext(Dispatchers.IO) {
                                            runCatching { coordinator.startServer() }.exceptionOrNull()?.message
                                        }
                                        if (err == null) {
                                            serverOn = true
                                        } else {
                                            serverOn = false
                                            message = "开启失败：$err"
                                        }
                                    }
                                } else {
                                    coordinator.stopServer()
                                    serverOn = false
                                }
                            }
                        }
                    )
                    SyncDivider()
                    SyncClickRow(
                        title = if (discovering) "正在查找附近设备…" else "发现附近设备",
                        enabled = !discovering && !busy,
                        onClick = {
                            peers = emptyList()
                            peerCodes = emptyMap()
                            discovering = true
                            message = ""
                            coordinator.startDiscovery { peer ->
                                scope.launch {
                                    // 同一设备同一地址重复发现时更新端口，避免服务重启后仍连旧端口
                                    peers = peers.filterNot { it.name == peer.name && it.host == peer.host } + peer
                                }
                            }
                        }
                    )
                    if (peers.isNotEmpty()) {
                        peers.forEach { peer ->
                            val key = "${peer.host}:${peer.port}"
                            val code = peerCodes[key].orEmpty()
                            SyncDivider()
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 12.dp)
                            ) {
                                BasicText(
                                    text = peer.name,
                                    style = TextStyle(
                                        fontFamily = AppFont,
                                        fontSize = 14.5.sp,
                                        fontWeight = FontWeight.Medium,
                                        color = Ink
                                    )
                                )
                                BasicText(
                                    text = key,
                                    style = TextStyle(fontFamily = AppFont, fontSize = 12.sp, color = Muted)
                                )
                                Spacer(Modifier.height(8.dp))
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(38.dp)
                                            .clip(RoundedCornerShape(9.dp))
                                            .background(Color.White)
                                            .border(1.dp, Line, RoundedCornerShape(9.dp))
                                            .padding(horizontal = 12.dp),
                                        contentAlignment = Alignment.CenterStart
                                    ) {
                                        BasicTextField(
                                            value = code,
                                            onValueChange = { value ->
                                                peerCodes = peerCodes + (key to normalizePairCode(value))
                                            },
                                            singleLine = true,
                                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                            cursorBrush = SolidColor(Blue),
                                            textStyle = TextStyle(
                                                fontFamily = AppFont,
                                                fontSize = 14.5.sp,
                                                color = Ink,
                                                fontFeatureSettings = "tnum"
                                            ),
                                            modifier = Modifier.fillMaxWidth(),
                                            decorationBox = { inner ->
                                                if (code.isEmpty()) {
                                                    BasicText(
                                                        text = "6 位配对码",
                                                        style = TextStyle(fontFamily = AppFont, fontSize = 13.sp, color = Muted)
                                                    )
                                                }
                                                inner()
                                            }
                                        )
                                    }
                                    Spacer(Modifier.width(8.dp))
                                    SyncPillButton(
                                        label = "连接",
                                        enabled = !busy && code.length == 6,
                                        onClick = {
                                            busy = true
                                            message = ""
                                            scope.launch {
                                                val text = withContext(Dispatchers.IO) {
                                                    runCatching {
                                                        val r = coordinator.syncWith(peer.host, peer.port, code)
                                                        buildString {
                                                            append("同步完成：新增 ${r.addedLogs} 条复习记录")
                                                            if (r.progressUpdated > 0) append("，更新 ${r.progressUpdated} 项阅读进度")
                                                            if (r.bookmarksUpdated > 0) append("，收藏变化 ${r.bookmarksUpdated}")
                                                            if (r.destroyedUpdated > 0) append("，销毁变化 ${r.destroyedUpdated}")
                                                            if (r.seenUpdated > 0) append("，眼睛计数变化 ${r.seenUpdated}")
                                                            if (r.contentApplied) append("，已更新内容包")
                                                        }
                                                    }.getOrElse { "同步失败：${it.message}" }
                                                }
                                                if (!text.startsWith("同步失败")) {
                                                    lastPeer = peer.name
                                                    lastPeerHost = peer.host
                                                    lastSyncAt = coordinator.lastSyncAt()
                                                }
                                                message = text
                                                busy = false
                                            }
                                        }
                                    )
                                }
                            }
                        }
                    }
                    if (message.isNotEmpty()) {
                        SyncDivider()
                        BasicText(
                            text = message,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                            style = TextStyle(fontFamily = AppFont, fontSize = 13.sp, color = Ink2)
                        )
                    }
                }

                SyncSectionLabel("OneDrive")
                SyncGroupCard {
                    if (!configured) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(40.dp)
                                    .clip(RoundedCornerShape(9.dp))
                                    .background(Color.White)
                                    .border(1.dp, Line, RoundedCornerShape(9.dp))
                                    .padding(horizontal = 12.dp),
                                contentAlignment = Alignment.CenterStart
                            ) {
                                BasicTextField(
                                    value = clientIdInput,
                                    onValueChange = { clientIdInput = it.trim() },
                                    singleLine = true,
                                    cursorBrush = SolidColor(Blue),
                                    textStyle = TextStyle(fontFamily = AppFont, fontSize = 14.sp, color = Ink),
                                    modifier = Modifier.fillMaxWidth(),
                                    decorationBox = { inner ->
                                        if (clientIdInput.isEmpty()) {
                                            BasicText(
                                                text = "Client ID",
                                                style = TextStyle(fontFamily = AppFont, fontSize = 13.sp, color = Muted)
                                            )
                                        }
                                        inner()
                                    }
                                )
                            }
                            Spacer(Modifier.width(8.dp))
                            SyncPillButton(
                                label = "保存",
                                enabled = clientIdInput.length >= 8,
                                onClick = {
                                    auth.setClientId(clientIdInput)
                                    configured = auth.isConfigured()
                                }
                            )
                        }
                    } else {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            BasicText(
                                text = "微软账号",
                                modifier = Modifier.weight(1f),
                                style = TextStyle(fontFamily = AppFont, fontSize = 14.5.sp, fontWeight = FontWeight.Medium, color = Ink)
                            )
                            BasicText(
                                text = if (loggedIn) "已登录" else "未登录",
                                style = TextStyle(fontFamily = AppFont, fontSize = 13.sp, color = Muted)
                            )
                            Spacer(Modifier.width(10.dp))
                            SyncPillButton(
                                label = if (loggedIn) "退出" else "登录",
                                enabled = !oneDriveBusy,
                                onClick = {
                                    if (loggedIn) {
                                        auth.logout()
                                        loggedIn = false
                                        deviceCodeHint = ""
                                    } else {
                                        oneDriveBusy = true
                                        driveMessage = ""
                                        scope.launch {
                                            val err = withContext(Dispatchers.IO) {
                                                runCatching {
                                                    val dc = auth.requestDeviceCode()
                                                    withContext(Dispatchers.Main) {
                                                        deviceCodeHint = "请在浏览器打开 ${dc.verificationUri}，输入代码 ${dc.userCode}"
                                                    }
                                                    auth.pollForToken(dc)
                                                }.exceptionOrNull()?.message
                                            }
                                            oneDriveBusy = false
                                            if (err == null) {
                                                loggedIn = true
                                                deviceCodeHint = ""
                                            } else {
                                                driveMessage = "OneDrive 登录失败：$err"
                                            }
                                        }
                                    }
                                }
                            )
                        }
                        if (deviceCodeHint.isNotEmpty()) {
                            SyncDivider()
                            BasicText(
                                text = deviceCodeHint,
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                                style = TextStyle(fontFamily = AppFont, fontSize = 13.5.sp, lineHeight = 20.sp, color = BlueDeep)
                            )
                        }
                        SyncDivider()
                        SyncClickRow(
                            title = if (oneDriveBusy) "正在同步…" else "云端同步",
                            enabled = loggedIn && !oneDriveBusy,
                            onClick = {
                                oneDriveBusy = true
                                driveMessage = ""
                                scope.launch {
                                    val text = withContext(Dispatchers.IO) {
                                        runCatching {
                                            val r = drive.sync(engine, kernel.deviceId)
                                            buildString {
                                                if (r.peerCount == 0) append("云端暂无对端快照，已上传本端快照")
                                                else {
                                                    append("云端同步完成：合并 ${r.peerCount} 端快照，新增 ${r.addedLogs} 条复习记录")
                                                    if (r.progressUpdated > 0) append("，更新 ${r.progressUpdated} 项阅读进度")
                                                    if (r.contentApplied) append("，已更新内容包")
                                                }
                                            }
                                        }.getOrElse { "云端同步失败：${it.message}" }
                                    }
                                    driveMessage = text
                                    oneDriveBusy = false
                                }
                            }
                        )
                    }
                    if (driveMessage.isNotEmpty()) {
                        SyncDivider()
                        BasicText(
                            text = driveMessage,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                            style = TextStyle(fontFamily = AppFont, fontSize = 13.sp, color = Ink2)
                        )
                    }
                }

                SyncSectionLabel("同步日志")
                SyncGroupCard {
                    SyncClickRow(
                        title = if (logExpanded) "收起详细日志" else "展开详细日志",
                        value = "${syncLogs.size} 条",
                        onClick = { logExpanded = !logExpanded }
                    )
                    if (logExpanded) {
                        SyncDivider()
                        if (syncLogs.isEmpty()) {
                            BasicText(
                                text = "暂无同步日志",
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                                style = TextStyle(fontFamily = AppFont, fontSize = 13.sp, color = Muted)
                            )
                        } else {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 12.dp)
                            ) {
                                syncLogs.takeLast(120).asReversed().forEach { entry ->
                                    val color = when (entry.level) {
                                        com.flashcard.app.core.sync.SyncLogLevel.SUCCESS -> Color(0xFF2E7D32)
                                        com.flashcard.app.core.sync.SyncLogLevel.ERROR -> Color(0xFFC62828)
                                        com.flashcard.app.core.sync.SyncLogLevel.DISCOVERY -> Blue
                                        com.flashcard.app.core.sync.SyncLogLevel.DATA -> Color(0xFF6A3FB5)
                                        com.flashcard.app.core.sync.SyncLogLevel.INFO -> Ink2
                                    }
                                    BasicText(
                                        text = entry.text,
                                        style = TextStyle(
                                            fontFamily = AppFont,
                                            fontSize = 12.sp,
                                            lineHeight = 18.sp,
                                            color = color,
                                            fontFeatureSettings = "tnum"
                                        )
                                    )
                                    Spacer(Modifier.height(3.dp))
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun formatSyncTime(timestamp: Long): String {
    if (timestamp <= 0L) return "无"
    return SimpleDateFormat("MM-dd HH:mm", Locale.getDefault()).format(Date(timestamp))
}

@Composable
private fun SyncHeader(onBack: () -> Unit) {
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
        BasicText(text = "数据同步", style = TextPageTitle)
    }
}

@Composable
private fun SyncSectionLabel(title: String) {
    BasicText(
        text = title,
        modifier = Modifier.padding(start = 8.dp, top = 20.dp, bottom = 8.dp),
        style = TextOverline
    )
}

@Composable
private fun SyncGroupCard(content: @Composable () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(Color.White)
            .border(1.dp, Line, RoundedCornerShape(16.dp)),
        content = { content() }
    )
}

@Composable
private fun SyncDivider() {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 16.dp)
            .height(1.dp)
            .background(LineSoft)
    )
}

@Composable
private fun SyncInfoRow(title: String, value: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(48.dp)
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        BasicText(
            text = title,
            modifier = Modifier.weight(1f),
            style = TextStyle(fontFamily = AppFont, fontSize = 14.5.sp, fontWeight = FontWeight.Medium, color = Ink)
        )
        BasicText(
            text = value,
            style = TextStyle(fontFamily = AppFont, fontSize = 13.5.sp, color = Muted, fontFeatureSettings = "tnum")
        )
    }
}

private fun normalizePairCode(value: String): String = buildString {
    for (c in value) {
        val half = if (c in '０'..'９') '0' + (c - '０') else c
        if (half in '0'..'9') {
            append(half)
            if (length == 6) break
        }
    }
}

@Composable
private fun SyncClickRow(
    title: String,
    value: String = "",
    enabled: Boolean = true,
    onClick: () -> Unit
) {
    val haptics = rememberHaptics()
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(52.dp)
            .clickable(enabled = enabled) {
                haptics.tap()
                onClick()
            }
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        BasicText(
            text = title,
            modifier = Modifier.weight(1f),
            style = TextStyle(
                fontFamily = AppFont,
                fontSize = 14.5.sp,
                fontWeight = FontWeight.Medium,
                color = if (enabled) Ink else Muted
            )
        )
        if (value.isNotEmpty()) {
            BasicText(
                text = value,
                style = TextStyle(
                    fontFamily = AppFont,
                    fontSize = 13.5.sp,
                    color = Muted,
                    fontFeatureSettings = "tnum"
                ),
                maxLines = 1
            )
        }
        Spacer(Modifier.width(5.dp))
        Icon(
            painter = painterResource(R.drawable.ic_ip_arrow_right),
            contentDescription = null,
            tint = Muted,
            modifier = Modifier.size(13.dp)
        )
    }
}

@Composable
private fun SyncToggleRow(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    val haptics = rememberHaptics()
    val thumbOffset by animateDpAsState(
        targetValue = if (checked) 20.dp else 2.dp,
        animationSpec = tween(180),
        label = "syncToggleThumb"
    )
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable {
                haptics.tap()
                onCheckedChange(!checked)
            }
            .padding(horizontal = 16.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        BasicText(
            text = title,
            modifier = Modifier.weight(1f),
            style = TextStyle(
                fontFamily = AppFont,
                fontSize = 14.5.sp,
                fontWeight = FontWeight.Medium,
                color = Ink
            )
        )
        Spacer(Modifier.width(12.dp))
        Box(
            modifier = Modifier
                .width(44.dp)
                .height(26.dp)
                .clip(RoundedCornerShape(13.dp))
                .background(if (checked) Blue else Color(0xFFD5DBE6)),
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
private fun SyncPillButton(label: String, enabled: Boolean, onClick: () -> Unit) {
    val haptics = rememberHaptics()
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(9.dp))
            .background(if (enabled) Blue else Color(0xFFF1F3F7))
            .clickable(enabled = enabled) {
                haptics.tap()
                onClick()
            }
            .padding(horizontal = 14.dp, vertical = 7.dp),
        contentAlignment = Alignment.Center
    ) {
        BasicText(
            text = label,
            style = TextStyle(
                fontFamily = AppFont,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                color = if (enabled) Color.White else Muted
            )
        )
    }
}
