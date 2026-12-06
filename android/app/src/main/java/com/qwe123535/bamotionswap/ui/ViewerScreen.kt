package com.qwe123535.bamotionswap.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.List
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.ui.viewinterop.AndroidView
import com.qwe123535.bamotionswap.render.ViewerGlView
import kotlinx.coroutines.delay

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ViewerScreen(vm: ViewerViewModel) {
    var showList by remember { mutableStateOf(false) }
    var showSettings by remember { mutableStateOf(false) }
    var showClips by remember { mutableStateOf(false) }
    var showMenu by remember { mutableStateOf(false) }
    var showExport by remember { mutableStateOf(false) }
    var showSlots by remember { mutableStateOf(false) }
    var showBones by remember { mutableStateOf(false) }
    var timeFraction by remember { mutableStateOf(0f) }
    var isPlaying by remember { mutableStateOf(vm.playing) }
    var currentTime by remember { mutableStateOf(0f) }
    var duration by remember { mutableStateOf(0f) }
    var glView by remember { mutableStateOf<ViewerGlView?>(null) }
    val configuration = androidx.compose.ui.platform.LocalConfiguration.current
    val isLandscape = configuration.screenWidthDp > configuration.screenHeightDp
    val panoramaPicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) vm.importPanorama(uri)
    }
    var importAsMotion by remember { mutableStateOf(false) }
    val filePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (uris.isNotEmpty()) vm.importUris(uris, importAsMotion)
    }
    var showUrlDialog by remember { mutableStateOf(false) }
    var urlText by remember { mutableStateOf("") }
    var groupName by remember { mutableStateOf("") }
    var urlAsMotion by remember { mutableStateOf(false) }

    LaunchedEffect(glView) {
        while (true) {
            delay(120)
            val view = glView ?: continue
            val renderer = view.rendererRef
            val stageDur = renderer.stageDuration()
            if (vm.stageMode && stageDur > 0f) {
                duration = stageDur
                currentTime = renderer.stageTime()
                timeFraction = (currentTime / duration).coerceIn(0f, 1f)
                isPlaying = true
            } else {
                val p = view.state.player
                duration = p.duration
                currentTime = p.time
                if (duration > 0f) timeFraction = (p.time / duration).coerceIn(0f, 1f)
                isPlaying = p.playing
            }
        }
    }

    LaunchedEffect(
        vm.shaderToon, vm.outlines, vm.haloMode, vm.headgearMode,
        vm.propsMode, vm.mouthEnabled, vm.background, vm.speed, vm.loop, vm.motionSwap, vm.motionModel
    ) {
        vm.applySettings()
    }

    Box(modifier = Modifier.fillMaxSize().background(Color(vm.background))) {
        AndroidView(
            factory = { ctx ->
                ViewerGlView(ctx).also {
                    vm.glView = it
                    glView = it
                    vm.applySettings()
                    vm.currentModel?.let { m -> it.submitModel(m) }
                }
            },
            modifier = Modifier.fillMaxSize(),
        )

        // top bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 34.dp, start = 10.dp, end = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(14.dp))
                    .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.82f))
                    .padding(horizontal = 12.dp, vertical = 8.dp),
            ) {
                Column {
                    Text(
                        text = vm.current?.name ?: "碧蓝档案 模型查看器",
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 15.sp,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    val subtitle = buildString {
                        if (vm.motionSwap && vm.motion != null) append("动作来自 ${vm.motion?.name} · ")
                        append(vm.currentClip?.name ?: "无动画")
                    }
                    Text(text = subtitle, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        TextButton(
                            onClick = {
                                vm.tab = 1
                                showList = true
                            },
                            contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 0.dp, vertical = 0.dp),
                        ) {
                            Text(
                                if (vm.motion != null) "换动作来源" else "选择动作来源",
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                        if (vm.motion != null) {
                            TextButton(
                                onClick = { vm.clearMotion() },
                                contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                            ) {
                                Text("取消", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.width(6.dp))
            IconButton(onClick = { showList = true }) {
                Icon(Icons.Default.List, contentDescription = "列表", tint = MaterialTheme.colorScheme.primary)
            }
            IconButton(onClick = { showSettings = true }) {
                Icon(Icons.Default.Settings, contentDescription = "设置", tint = MaterialTheme.colorScheme.primary)
            }
            Box {
                IconButton(onClick = { showMenu = true }) {
                    Icon(Icons.Default.MoreVert, contentDescription = "更多", tint = MaterialTheme.colorScheme.primary)
                }
                DropdownMenu(expanded = showMenu, onDismissRequest = { showMenu = false }) {
                    DropdownMenuItem(text = { Text("导出…") }, onClick = {
                        showMenu = false
                        showExport = true
                    })
                    DropdownMenuItem(text = { Text("骨骼微调…") }, onClick = {
                        showMenu = false
                        showBones = true
                    })
                    DropdownMenuItem(text = { Text("重置相机") }, onClick = {
                        showMenu = false
                        vm.resetCamera()
                    })
                    DropdownMenuItem(text = { Text("随机模型") }, onClick = {
                        showMenu = false
                        vm.randomModel()
                    })
                    DropdownMenuItem(text = { Text("模型 ⇄ 动作 互换") }, onClick = {
                        showMenu = false
                        if (vm.motion == null) {
                            vm.tab = 1
                            showList = true
                        } else {
                            vm.swapModelAndMotion()
                        }
                    })
                    DropdownMenuItem(text = { Text("复制分享链接") }, onClick = {
                        showMenu = false
                        vm.copyShareLink()
                    })
                    DropdownMenuItem(text = { Text("清除本模型下载") }, onClick = {
                        showMenu = false
                        vm.current?.let { vm.deleteDownload(it) }
                    })
                }
            }
        }

        // on-screen camera controls
        Column(
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .padding(end = 8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            CameraButton("↺") { glView?.state?.camera?.rotateBy(-0.25f) }
            CameraButton("↻") { glView?.state?.camera?.rotateBy(0.25f) }
            CameraButton("＋") { glView?.state?.camera?.zoom(0.82f) }
            CameraButton("－") { glView?.state?.camera?.zoom(1.22f) }
            CameraButton("⤢") { vm.resetCamera() }
        }

        if (vm.stageMode) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 130.dp, end = 12.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.9f))
                    .clickable { showSlots = true }
                    .padding(horizontal = 10.dp, vertical = 6.dp),
            ) {
                Text("替换参与者", fontSize = 12.sp, color = MaterialTheme.colorScheme.primary)
            }
            if (showSlots) {
                androidx.compose.material3.AlertDialog(
                    onDismissRequest = { showSlots = false },
                    title = { Text("选择要替换的参与者") },
                    text = {
                        Column {
                            vm.stageSlotLabels.forEachIndexed { index, label ->
                                TextButton(onClick = {
                                    vm.replacingSlot = index
                                    vm.tab = 0
                                    showSlots = false
                                    showList = true
                                }) { Text(label, fontSize = 13.sp) }
                            }
                        }
                    },
                    confirmButton = {
                        TextButton(onClick = { showSlots = false }) { Text("关闭") }
                    },
                )
            }
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 90.dp, end = 12.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.primaryContainer)
                    .clickable { vm.exitStage() }
                    .padding(horizontal = 10.dp, vertical = 6.dp),
            ) {
                Text("退出互动", fontSize = 12.sp, color = MaterialTheme.colorScheme.onPrimaryContainer)
            }
        }

        // bottom controls
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(10.dp)
                .clip(RoundedCornerShape(18.dp))
                .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.9f))
                .padding(horizontal = 12.dp, vertical = 10.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { vm.togglePlay() }) {
                    Icon(
                        if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                        contentDescription = if (isPlaying) "暂停" else "播放",
                    )
                }
                Slider(
                    value = timeFraction,
                    onValueChange = {
                        timeFraction = it
                        if (vm.stageMode) vm.seekStage(it) else vm.seekTo(it)
                    },
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = "${String.format("%.1f", currentTime)}/${String.format("%.1f", duration)}s",
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                TextButton(onClick = { vm.stepFrame(-1) }) { Text("◀", fontSize = 13.sp) }
                TextButton(onClick = { vm.stepFrame(1) }) { Text("▶", fontSize = 13.sp) }
                TextButton(onClick = { showClips = true }) {
                    Text(vm.currentClip?.name ?: "动画", fontSize = 12.sp, maxLines = 1)
                }
                Spacer(Modifier.weight(1f))
                TextButton(onClick = { vm.speed = if (vm.speed >= 1.5f) 0.5f else vm.speed + 0.5f }) {
                    Text("${vm.speed}×", fontSize = 12.sp)
                }
                TextButton(onClick = { vm.loop = !vm.loop }) {
                    Text(if (vm.loop) "循环开" else "循环关", fontSize = 12.sp)
                }
            }
        }

        if (vm.loading) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0x99000000)),
                contentAlignment = Alignment.Center,
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    CircularProgressIndicator()
                    Spacer(Modifier.height(12.dp))
                    Text(vm.loadingText ?: "加载中…", color = Color.White, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                    if (vm.progress > 0f && vm.progress < 1f) {
                        Spacer(Modifier.height(8.dp))
                        Box(modifier = Modifier.width(220.dp)) {
                            LinearProgressIndicator(progress = { vm.progress }, modifier = Modifier.fillMaxWidth())
                        }
                        Spacer(Modifier.height(6.dp))
                        Text("${(vm.progress * 100).toInt()}%", color = Color.White, fontSize = 12.sp)
                    }
                    Spacer(Modifier.height(14.dp))
                    androidx.compose.material3.OutlinedButton(onClick = { vm.cancelLoading() }) {
                        Text("取消", color = Color.White)
                    }
                }
            }
        }

        vm.error?.let { msg ->
            AlertDialog(
                onDismissRequest = { },
                title = { Text("出错了") },
                text = { Text(msg) },
                confirmButton = {
                    TextButton(onClick = { vm.clearError() }) { Text("知道了") }
                },
            )
        }
    }

    val listPane: @Composable () -> Unit = {
        androidx.compose.material3.Surface(color = MaterialTheme.colorScheme.surface) {
            Column(modifier = Modifier.fillMaxWidth().fillMaxHeight()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    androidx.compose.material3.FilterChip(
                        selected = vm.tab == 0,
                        onClick = { vm.tab = 0 },
                        label = { Text("模型") },
                    )
                    androidx.compose.material3.FilterChip(
                        selected = vm.tab == 1,
                        onClick = { vm.tab = 1 },
                        label = { Text("动作来源") },
                    )
                    androidx.compose.material3.FilterChip(
                        selected = vm.tab == 2,
                        onClick = { vm.tab = 2 },
                        label = { Text("互动") },
                    )
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    androidx.compose.material3.AssistChip(
                        onClick = {
                            importAsMotion = false
                            filePicker.launch(arrayOf("*/*"))
                        },
                        label = { Text("导入模型", fontSize = 11.sp) },
                    )
                    androidx.compose.material3.AssistChip(
                        onClick = {
                            importAsMotion = true
                            filePicker.launch(arrayOf("*/*"))
                        },
                        label = { Text("导入动作", fontSize = 11.sp) },
                    )
                    androidx.compose.material3.AssistChip(
                        onClick = {
                            urlText = ""
                            showUrlDialog = true
                        },
                        label = { Text("从链接导入", fontSize = 11.sp) },
                    )
                }
                if (vm.localModels.isNotEmpty() || vm.localMotions.isNotEmpty()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        vm.localModels.takeLast(3).forEach { asset ->
                            androidx.compose.material3.AssistChip(
                                onClick = { vm.selectLocalModel(asset); showList = false },
                                label = { Text("模型 " + asset.name.take(12), fontSize = 10.sp) },
                            )
                        }
                        vm.localMotions.takeLast(3).forEach { asset ->
                            androidx.compose.material3.AssistChip(
                                onClick = { vm.selectLocalMotion(asset); showList = false },
                                label = { Text("动作 " + asset.name.take(12), fontSize = 10.sp) },
                            )
                        }
                    }
                }
                if (vm.tab == 3) {
                    LinkGroupPane(vm = vm, onCreateGroup = {
                        urlText = ""
                        groupName = ""
                        showUrlDialog = true
                    })
                } else if (vm.tab == 2) {
                    InteractionListPane(
                        vm = vm,
                        onPickCafe = { interaction ->
                            vm.loadInteraction(interaction)
                            showList = false
                        },
                        onPickVictory = { group ->
                            vm.loadVictory(group)
                            showList = false
                        },
                    )
                } else {
                    ModelListPane(vm = vm) { entry ->
                        val slot = vm.replacingSlot
                        if (slot != null) {
                            vm.replaceParticipant(slot, entry)
                            vm.replacingSlot = null
                        } else if (vm.tab == 0) {
                            vm.selectModel(entry)
                        } else {
                            vm.selectMotion(entry)
                        }
                        showList = false
                    }
                }
            }

        }
    }

    if (showList) {
        if (isLandscape) {
            androidx.compose.ui.window.Dialog(onDismissRequest = { showList = false }) {
                Row(modifier = Modifier.fillMaxSize()) {
                    androidx.compose.material3.Surface(modifier = Modifier.width(430.dp).fillMaxHeight()) {
                        listPane()
                    }
                    androidx.compose.foundation.layout.Spacer(
                        modifier = Modifier.weight(1f).fillMaxHeight().clickable { showList = false },
                    )
                }
            }
        } else {
            ModalBottomSheet(onDismissRequest = { showList = false }) { listPane() }
        }
    }

    if (showSettings) {
        androidx.compose.ui.window.Dialog(onDismissRequest = { showSettings = false }) {
            androidx.compose.material3.Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 4.dp,
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 560.dp)
                        .verticalScroll(rememberScrollState())
                        .padding(vertical = 12.dp),
                ) {
                    SettingsSheet(vm, panoramaPicker)
                }
            }
        }
    }

    if (showClips) {
        ModalBottomSheet(onDismissRequest = { showClips = false }) {
            LazyColumn(modifier = Modifier.fillMaxWidth().height(480.dp)) {
                items(vm.clips.size) { i ->
                    val clip = vm.clips[i]
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                    ) {
                        TextButton(onClick = {
                            vm.selectClip(i)
                            showClips = false
                        }) {
                            Text(
                                clip.name,
                                fontWeight = if (i == vm.clipIndex) FontWeight.Bold else FontWeight.Normal,
                            )
                        }
                        Spacer(Modifier.weight(1f))
                        Text(
                            String.format("%.2fs", clip.duration),
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }

    if (showUrlDialog) {
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { showUrlDialog = false },
            title = { Text("新建链接分组") },
            text = {
                Column {
                    OutlinedTextField(
                        value = groupName,
                        onValueChange = { groupName = it },
                        singleLine = true,
                        label = { Text("分组名称") },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    androidx.compose.foundation.layout.Spacer(Modifier.height(8.dp))
                    Text("每行一个 .glb 直链，先存成分组，勾选后再下载", fontSize = 11.sp)
                    OutlinedTextField(
                        value = urlText,
                        onValueChange = { urlText = it },
                        minLines = 4,
                        maxLines = 8,
                        label = { Text("链接（每行一个）") },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("作为动作导入", fontSize = 12.sp, modifier = Modifier.weight(1f))
                        Switch(checked = urlAsMotion, onCheckedChange = { urlAsMotion = it })
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val group = vm.createLinkGroup(groupName, urlText, urlAsMotion)
                    showUrlDialog = false
                    if (group != null) vm.tab = 3
                }) { Text("创建分组") }
            },
            dismissButton = {
                TextButton(onClick = { showUrlDialog = false }) { Text("取消") }
            },
        )
    }

    if (showBones) {
        BoneEditorDialog(vm = vm, onDismiss = { showBones = false })
    }

    if (showExport) {
        ExportDialog(vm = vm, glView = glView, onDismiss = { showExport = false })
    }

    DisposableEffect(Unit) {
        onDispose { vm.glView = null }
    }
}

@Composable
private fun CameraButton(label: String, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .size(42.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.85f))
            .clickable { onClick() },
        contentAlignment = Alignment.Center,
    ) {
        Text(label, fontSize = 17.sp, color = MaterialTheme.colorScheme.primary)
    }
}

@Composable
private fun SettingsSheet(vm: ViewerViewModel, panoramaPicker: androidx.activity.result.ActivityResultLauncher<String>) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .padding(bottom = 24.dp),
    ) {
        Text("显示设置", fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
        Spacer(Modifier.height(8.dp))
        Text("主题", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf("dark" to "深色", "light" to "浅色", "system" to "跟随系统").forEach { (value, label) ->
                TextButton(onClick = { vm.changeTheme(value) }) {
                    Text(
                        label,
                        fontSize = 12.sp,
                        fontWeight = if (vm.theme == value) FontWeight.Bold else FontWeight.Normal,
                    )
                }
            }
        }
        Spacer(Modifier.height(4.dp))
        SettingSwitch("卡通着色（Toon）", vm.shaderToon) { vm.shaderToon = it }
        SettingSwitch("描边", vm.outlines) { vm.outlines = it }
        SettingSwitch("嘴型动画", vm.mouthEnabled) { vm.mouthEnabled = it }
        SettingSwitch("切换模型时保持相机", vm.keepCamera) { vm.keepCamera = it }
        Spacer(Modifier.height(8.dp))
        Text("光环", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        ModeRow(listOf("跟随模型", "跟随动作", "隐藏"), vm.haloMode) { vm.haloMode = it }
        Text("头饰", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        ModeRow(listOf("跟随模型", "跟随动作", "隐藏"), vm.headgearMode) { vm.headgearMode = it }
        Text("道具", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        ModeRow(listOf("全部", "无饰品", "全部隐藏"), vm.propsMode) { vm.propsMode = it }
        Spacer(Modifier.height(8.dp))
        Text("背景色", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(
                0xFF0E1420.toInt(),
                0xFF1B2430.toInt(),
                0xFF2E3A4C.toInt(),
                0xFF3B2B3A.toInt(),
                0xFFF2F5F9.toInt(),
            ).forEach { c ->
                Box(
                    modifier = Modifier
                        .size(32.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(Color(c))
                        .then(if (vm.background == c) Modifier.padding(0.dp) else Modifier),
                ) {
                    if (vm.background == c) {
                        Text("✓", color = Color.White, modifier = Modifier.align(Alignment.Center))
                    }
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        Text(
            "模型资源来自 kotonbu/BlueArchiveModels（固定 commit），下载后缓存在本机。",
            fontSize = 11.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = { vm.clearAllDownloads() }) { Text("清空所有下载") }
            Button(onClick = { vm.clearMotion() }) { Text("取消动作来源") }
        }
        Spacer(Modifier.height(8.dp))
        Text("360° 场景背景", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = { panoramaPicker.launch("image/*") }) { Text("导入全景图") }
            Button(onClick = { vm.clearPanorama() }) { Text("清除背景") }
        }
        Spacer(Modifier.height(8.dp))
        Button(onClick = { vm.exportDiagnostics() }) { Text("导出诊断日志到「下载」") }
    }
}

@Composable
private fun SettingSwitch(label: String, value: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, fontSize = 14.sp, modifier = Modifier.weight(1f))
        Switch(checked = value, onCheckedChange = onChange)
    }
}

@Composable
private fun ModeRow(labels: List<String>, selected: Int, onSelect: (Int) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(vertical = 4.dp)) {
        labels.forEachIndexed { i, label ->
            TextButton(onClick = { onSelect(i) }) {
                Text(
                    label,
                    fontSize = 12.sp,
                    fontWeight = if (i == selected) FontWeight.Bold else FontWeight.Normal,
                )
            }
        }
    }
}
