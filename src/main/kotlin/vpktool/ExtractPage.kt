package vpktool

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import top.yukonga.miuix.kmp.basic.Button
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.DropdownImpl
import top.yukonga.miuix.kmp.basic.HorizontalDivider
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.LinearProgressIndicator
import top.yukonga.miuix.kmp.basic.ListPopupColumn
import top.yukonga.miuix.kmp.basic.PopupPositionProvider
import top.yukonga.miuix.kmp.basic.Surface
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextField
import top.yukonga.miuix.kmp.basic.VerticalDivider
import top.yukonga.miuix.kmp.basic.VerticalScrollBar
import top.yukonga.miuix.kmp.basic.rememberScrollBarAdapter
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.basic.Close
import top.yukonga.miuix.kmp.icon.basic.Search
import top.yukonga.miuix.kmp.icon.extended.Add
import top.yukonga.miuix.kmp.icon.extended.Backup
import top.yukonga.miuix.kmp.icon.extended.ChevronBackward
import top.yukonga.miuix.kmp.icon.extended.ChevronForward
import top.yukonga.miuix.kmp.icon.extended.Delete
import top.yukonga.miuix.kmp.icon.extended.Download
import top.yukonga.miuix.kmp.icon.extended.Edit
import top.yukonga.miuix.kmp.icon.extended.FileDownloads
import top.yukonga.miuix.kmp.icon.extended.Folder
import top.yukonga.miuix.kmp.icon.extended.FolderFill
import top.yukonga.miuix.kmp.icon.extended.Image
import top.yukonga.miuix.kmp.icon.extended.Ok
import top.yukonga.miuix.kmp.icon.extended.Recent
import top.yukonga.miuix.kmp.icon.extended.Refresh
import top.yukonga.miuix.kmp.icon.extended.Replace
import top.yukonga.miuix.kmp.icon.extended.Report
import top.yukonga.miuix.kmp.icon.extended.Share
import top.yukonga.miuix.kmp.overlay.OverlayListPopup
import java.awt.Desktop
import java.io.File
import java.util.Locale
import javax.swing.JFileChooser
import javax.swing.UIManager
import javax.swing.filechooser.FileNameExtensionFilter

// ============ 文件选择与系统调用 ============

private fun ensureSystemLaf() {
    runCatching { UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName()) }
}

private fun initialDirOf(path: String): File? {
    if (path.isBlank()) return null
    val f = File(path)
    return when {
        f.isDirectory -> f
        f.parentFile?.isDirectory == true -> f.parentFile
        else -> null
    }
}

fun pickVpkFile(currentPath: String = ""): String? {
    ensureSystemLaf()
    val fc = JFileChooser(initialDirOf(currentPath)).apply {
        dialogTitle = "选择 VPK 文件（多分卷请选 _dir.vpk）"
        fileFilter = FileNameExtensionFilter("Valve VPK 文件 (*.vpk)", "vpk")
    }
    return if (fc.showOpenDialog(null) == JFileChooser.APPROVE_OPTION) fc.selectedFile.absolutePath else null
}

fun pickFolder(title: String, currentPath: String = ""): String? {
    ensureSystemLaf()
    val fc = JFileChooser(initialDirOf(currentPath)).apply {
        dialogTitle = title
        fileSelectionMode = JFileChooser.DIRECTORIES_ONLY
    }
    return if (fc.showOpenDialog(null) == JFileChooser.APPROVE_OPTION) fc.selectedFile.absolutePath else null
}

fun pickSaveFile(defaultName: String, currentPath: String = ""): String? {
    ensureSystemLaf()
    val initDir = initialDirOf(currentPath)
    val fc = JFileChooser(initDir).apply {
        dialogTitle = "保存 VPK 文件"
        selectedFile = if (initDir != null) File(initDir, File(defaultName).name) else File(defaultName)
        fileFilter = FileNameExtensionFilter("Valve VPK 文件 (*.vpk)", "vpk")
    }
    return if (fc.showSaveDialog(null) == JFileChooser.APPROVE_OPTION) fc.selectedFile.absolutePath else null
}

fun pickLocalFileForReplace(title: String, initialName: String = ""): String? {
    ensureSystemLaf()
    val fc = JFileChooser().apply {
        dialogTitle = title
        if (initialName.isNotEmpty()) selectedFile = File(initialName)
    }
    return if (fc.showOpenDialog(null) == JFileChooser.APPROVE_OPTION) fc.selectedFile.absolutePath else null
}

fun pickLocalFilesToAdd(title: String): List<File> {
    ensureSystemLaf()
    val fc = JFileChooser().apply {
        dialogTitle = title
        isMultiSelectionEnabled = true
        fileSelectionMode = JFileChooser.FILES_ONLY
    }
    return if (fc.showOpenDialog(null) == JFileChooser.APPROVE_OPTION) {
        fc.selectedFiles.toList()
    } else emptyList()
}

fun openWithSystem(path: String) {
    try {
        Desktop.getDesktop().open(File(path))
    } catch (_: Exception) {
    }
}

// ============ 解包页主界面 ============

@Composable
fun ExtractPage(state: AppState) {
    val scope = rememberCoroutineScope()
    val pkg = state.pkg
    var showRecentPopup by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        // ===== 顶部文件与导出配置卡片 =====
        Card(modifier = Modifier.fillMaxWidth()) {
            PathConfigRow(
                icon = MiuixIcons.Backup,
                iconTint = Accent.Blue,
                title = "VPK 文件",
                summary = if (pkg == null) {
                    "拖入或选择 .vpk / _dir.vpk"
                } else {
                    "VPK v${pkg.version} · ${pkg.treeCharset.name()} · " +
                        if (pkg.isDirVpk) "多分卷 (${pkg.chunkFiles.size} 卷)" else "单文件"
                },
            ) {
                TextField(
                    value = state.vpkPath,
                    onValueChange = { },
                    label = "尚未打开 VPK 文件...",
                    readOnly = true,
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                )
                Box {
                    Button(
                        onClick = { showRecentPopup = true },
                        enabled = state.recentVpks.isNotEmpty() && !state.busy,
                    ) {
                        Icon(MiuixIcons.Recent, contentDescription = "最近打开", modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("最近")
                    }
                    OverlayListPopup(
                        show = showRecentPopup,
                        alignment = PopupPositionProvider.Align.TopEnd,
                        onDismissRequest = { showRecentPopup = false },
                    ) {
                        ListPopupColumn {
                            val items = state.recentVpks
                            items.forEachIndexed { idx, p ->
                                val f = File(p)
                                DropdownImpl(
                                    text = if (f.exists()) f.name else "${f.name}（不存在）",
                                    optionSize = items.size + 1,
                                    isSelected = p.equals(state.vpkPath, ignoreCase = true),
                                    index = idx,
                                    enabled = f.exists(),
                                    onSelectedIndexChange = {
                                        showRecentPopup = false
                                        openVpk(state, scope, p)
                                    },
                                )
                            }
                            DropdownImpl(
                                text = "清空最近记录",
                                optionSize = items.size + 1,
                                isSelected = false,
                                index = items.size,
                                onSelectedIndexChange = {
                                    showRecentPopup = false
                                    state.recentVpks = emptyList()
                                    state.saveSettings()
                                },
                            )
                        }
                    }
                }
                Button(
                    onClick = { pickVpkFile(state.vpkPath)?.let { openVpk(state, scope, it) } },
                    enabled = !state.busy,
                    colors = ButtonDefaults.buttonColorsPrimary(),
                ) {
                    Text("选择 VPK")
                }
            }

            PreferenceDivider()

            PathConfigRow(
                icon = MiuixIcons.FileDownloads,
                iconTint = Accent.Emerald,
                title = "解压目标",
                summary = "导出全部或选中文件/目录",
            ) {
                TextField(
                    value = state.destDir,
                    onValueChange = {
                        state.destDir = it
                        state.saveSettings()
                    },
                    label = "选择解压目标文件夹...",
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                )
                Button(
                    onClick = {
                        pickFolder("选择解压到的文件夹", state.destDir)?.let {
                            state.destDir = it
                            state.saveSettings()
                        }
                    },
                    enabled = !state.busy,
                ) {
                    Text("浏览")
                }
                Button(
                    onClick = { extractFiles(state, scope, selectedOnly = false) },
                    enabled = pkg != null && !state.busy,
                ) {
                    Text("解压全部")
                }
                val canExtractSelected = state.selectedRel != null ||
                    state.selectedSubDir != null ||
                    state.currentDir.isNotEmpty()
                val extractLabel = when {
                    state.selectedRel != null -> "解压文件"
                    state.selectedSubDir != null || state.currentDir.isNotEmpty() -> "解压目录"
                    else -> "解压选中"
                }
                Button(
                    onClick = { extractFiles(state, scope, selectedOnly = true) },
                    enabled = pkg != null && !state.busy && canExtractSelected,
                ) {
                    Text(extractLabel)
                }
            }
        }

        // ===== 缺失分卷提示条 =====
        if (pkg != null && pkg.missingChunks.isNotEmpty()) {
            val missingText = pkg.missingChunkNames().take(4).joinToString("、")
            val suffix = if (pkg.missingChunks.size > 4) " 等 ${pkg.missingChunks.size} 个分卷" else ""
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = Accent.Amber.copy(alpha = 0.14f),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(MiuixIcons.Report, contentDescription = null, tint = Accent.Amber, modifier = Modifier.size(18.dp))
                    Text(
                        text = "缺少关联分卷文件：$missingText$suffix（读取或解压对应分卷条目会失败，请将分卷放在同目录下）",
                        fontSize = 12.sp,
                        color = C.textMain,
                    )
                }
            }
        }

        // ===== 包内文件浏览器（弹性填满中间空间） =====
        Card(modifier = Modifier.weight(1f).fillMaxWidth()) {
            if (pkg == null) {
                ExtractEmptyState(state, scope)
            } else {
                Column(Modifier.fillMaxSize()) {
                    ExplorerToolbar(state, scope, pkg)
                    HorizontalDivider(thickness = 0.75.dp, color = C.divider)
                    Row(Modifier.weight(1f).fillMaxWidth()) {
                        DirTree(state, pkg, Modifier.weight(0.30f).fillMaxHeight())
                        VerticalDivider(thickness = 0.75.dp, color = C.divider)
                        FileList(state, scope, pkg, Modifier.weight(0.70f).fillMaxHeight())
                    }
                    HorizontalDivider(thickness = 0.75.dp, color = C.divider)
                    SelectionActionFooter(state, scope, pkg)
                }
            }
        }

        // ===== 底部包操作 + 进度状态卡片 =====
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    val changeCount = state.pendingChangeCount
                    Button(
                        onClick = { syncBack(state, scope) },
                        enabled = state.cacheReady && !state.busy && pkg != null,
                        colors = if (changeCount > 0) ButtonDefaults.buttonColorsPrimary() else ButtonDefaults.buttonColors(),
                    ) {
                        Icon(MiuixIcons.Ok, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(5.dp))
                        Text(if (changeCount > 0) "同步修改回 VPK ($changeCount)" else "同步修改回 VPK")
                    }
                    Button(
                        onClick = { saveAsNewVpk(state, scope) },
                        enabled = pkg != null && !state.busy,
                    ) {
                        Text("另存为 VPK")
                    }
                    Button(
                        onClick = { addFilesToPackage(state, scope) },
                        enabled = pkg != null && !state.busy,
                    ) {
                        Icon(MiuixIcons.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("添加文件")
                    }
                    Button(
                        onClick = { verifyPackageCrc(state, scope) },
                        enabled = pkg != null && !state.busy,
                    ) {
                        Text("校验 CRC32")
                    }
                    Spacer(Modifier.weight(1f))
                    Button(
                        onClick = { state.cacheDir?.let { openWithSystem(it.absolutePath) } },
                        enabled = state.cacheDir != null,
                    ) {
                        Icon(MiuixIcons.Folder, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("打开缓存目录")
                    }
                }

                Spacer(Modifier.height(8.dp))
                val progressFraction = when {
                    state.progressTotal > 0 -> (state.progress / state.progressTotal).coerceIn(0f, 1f)
                    else -> 0f
                }
                if (state.busy || state.progressTotal > 0) {
                    LinearProgressIndicator(
                        progress = progressFraction,
                        modifier = Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(3.dp)),
                    )
                    Spacer(Modifier.height(5.dp))
                } else {
                    HorizontalDivider(thickness = 0.75.dp, color = C.divider)
                    Spacer(Modifier.height(6.dp))
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = state.status,
                        fontSize = 12.sp,
                        color = C.textSub,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    if (state.progressTotal > 0) {
                        val pct = ((progressFraction * 100).toInt()).coerceIn(0, 100)
                        Text(
                            text = "${state.progress.toInt()} / ${state.progressTotal} ($pct%)",
                            fontSize = 11.sp,
                            color = C.textSub,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ExtractEmptyState(state: AppState, scope: CoroutineScope) {
    Box(modifier = Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            IconBadge(
                icon = MiuixIcons.Backup,
                tint = C.primary,
                size = 64.dp,
                iconSize = 30.dp,
                cornerRadius = 18.dp,
            )
            Text(
                text = "拖入或选择 .vpk 文件开始浏览",
                fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold,
                color = C.textMain,
            )
            Text(
                text = "支持 VPK v1 / v2、多分卷 _dir.vpk · 双击文本或图片直接预览编辑",
                fontSize = 12.sp,
                color = C.textSub,
            )
            Spacer(Modifier.height(4.dp))
            Button(
                onClick = { pickVpkFile(state.vpkPath)?.let { openVpk(state, scope, it) } },
                colors = ButtonDefaults.buttonColorsPrimary(),
            ) {
                Text("选择 VPK 文件")
            }

            val existingRecent = state.recentVpks.filter { File(it).exists() }.take(4)
            if (existingRecent.isNotEmpty()) {
                Spacer(Modifier.height(8.dp))
                Text("最近打开", fontSize = 12.sp, fontWeight = FontWeight.Medium, color = C.textSub)
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.padding(top = 2.dp),
                ) {
                    existingRecent.forEach { p ->
                        val f = File(p)
                        Surface(
                            onClick = { openVpk(state, scope, p) },
                            shape = RoundedCornerShape(10.dp),
                            color = C.cardHigh,
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Icon(MiuixIcons.Backup, contentDescription = null, tint = C.primary, modifier = Modifier.size(14.dp))
                                Text(
                                    text = f.name,
                                    fontSize = 12.sp,
                                    color = C.textMain,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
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
private fun ExplorerToolbar(state: AppState, scope: CoroutineScope, pkg: VpkPackage) {
    Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp)) {
        // 第一行：上级按钮 + 面包屑导航 + 搜索框
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Button(
                onClick = {
                    if (state.searchQuery.isNotEmpty()) {
                        state.searchQuery = ""
                    } else if (state.currentDir.isNotEmpty()) {
                        state.currentDir = state.currentDir.substringBeforeLast('/', "")
                        state.selectedRel = null
                        state.selectedSubDir = null
                    }
                },
                enabled = state.currentDir.isNotEmpty() || state.searchQuery.isNotEmpty(),
                insideMargin = PaddingValues(horizontal = 12.dp, vertical = 7.dp),
            ) {
                Icon(MiuixIcons.ChevronBackward, contentDescription = "上级", modifier = Modifier.size(15.dp))
                Spacer(Modifier.width(2.dp))
                Text(if (state.searchQuery.isNotEmpty()) "退出搜索" else "上级")
            }

            // 可点击面包屑路径栏
            Row(
                modifier = Modifier
                    .weight(1f)
                    .horizontalScroll(rememberScrollState())
                    .clip(RoundedCornerShape(8.dp))
                    .background(C.cardHigh)
                    .padding(horizontal = 8.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                BreadcrumbPart(
                    label = "根目录",
                    active = state.currentDir.isEmpty() && state.searchQuery.isEmpty(),
                    onClick = {
                        state.currentDir = ""
                        state.searchQuery = ""
                        state.selectedRel = null
                        state.selectedSubDir = null
                    },
                )
                if (state.currentDir.isNotEmpty()) {
                    val segs = state.currentDir.split('/')
                    var acc = ""
                    segs.forEachIndexed { i, seg ->
                        acc = if (acc.isEmpty()) seg else "$acc/$seg"
                        val target = acc
                        Text(" / ", fontSize = 12.sp, color = C.textSub)
                        BreadcrumbPart(
                            label = seg,
                            active = i == segs.lastIndex && state.searchQuery.isEmpty(),
                            onClick = {
                                state.currentDir = target
                                state.searchQuery = ""
                                state.selectedRel = null
                                state.selectedSubDir = null
                            },
                        )
                    }
                }
            }

            TextField(
                value = state.searchQuery,
                onValueChange = { state.searchQuery = it },
                label = "搜索文件名或路径...",
                singleLine = true,
                modifier = Modifier.width(250.dp),
                leadingIcon = {
                    Icon(
                        MiuixIcons.Basic.Search,
                        contentDescription = "搜索",
                        tint = C.textSub,
                        modifier = Modifier.padding(start = 12.dp, end = 6.dp).size(16.dp),
                    )
                },
                trailingIcon = if (state.searchQuery.isNotEmpty()) {
                    {
                        IconButton(onClick = { state.searchQuery = "" }, modifier = Modifier.size(28.dp)) {
                            Icon(MiuixIcons.Basic.Close, contentDescription = "清空", tint = C.textSub, modifier = Modifier.size(14.dp))
                        }
                    }
                } else null,
            )
        }

        Spacer(Modifier.height(7.dp))

        // 第二行：类型过滤胶囊（可横向滚动） + 右侧排序 + 刷新差异
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.weight(1f).horizontalScroll(rememberScrollState()),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                FileCategory.entries.forEach { cat ->
                    val badge = if (cat == FileCategory.MODIFIED && state.pendingChangeCount > 0) {
                        state.pendingChangeCount.toString()
                    } else null
                    FilterChip(
                        label = cat.label,
                        selected = state.filterCategory == cat,
                        badge = badge,
                        onClick = { state.filterCategory = cat },
                    )
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                SortField.entries.forEach { sf ->
                val active = state.sortField == sf
                val arrow = if (active) (if (state.sortAsc) " ↑" else " ↓") else ""
                FilterChip(
                    label = "${sf.label}$arrow",
                    selected = active,
                    onClick = {
                        if (active) state.sortAsc = !state.sortAsc
                        else {
                            state.sortField = sf
                            state.sortAsc = true
                        }
                    },
                )
            }

                IconButton(
                    onClick = { refreshCacheDiff(state, scope) },
                    enabled = state.cacheReady && !state.busy,
                    modifier = Modifier.size(30.dp),
                ) {
                    Icon(MiuixIcons.Refresh, contentDescription = "刷新缓存差异", tint = C.textSub, modifier = Modifier.size(17.dp))
                }
            }
        }
    }
}

@Composable
private fun BreadcrumbPart(label: String, active: Boolean, onClick: () -> Unit) {
    Text(
        text = label,
        fontSize = 12.sp,
        fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
        color = if (active) C.primary else C.textSub,
        modifier = Modifier
            .clip(RoundedCornerShape(5.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 5.dp, vertical = 2.dp),
    )
}

// ============ 目录树（左） ============

@Composable
private fun DirTree(state: AppState, pkg: VpkPackage, modifier: Modifier) {
    val rows = remember(pkg, state.treeVersion, state.expandedDirs) {
        buildDirRows(pkg, state.expandedDirs)
    }
    val listState = rememberLazyListState()

    Box(modifier = modifier) {
        LazyColumn(state = listState, modifier = Modifier.fillMaxSize().padding(vertical = 4.dp)) {
            item(key = "__root__") {
                val isRoot = state.currentDir.isEmpty()
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(if (isRoot) C.primary.copy(alpha = 0.12f) else Color.Transparent)
                        .clickable {
                            state.currentDir = ""
                            state.selectedRel = null
                            state.selectedSubDir = null
                            state.searchQuery = ""
                        }
                        .padding(horizontal = 10.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(MiuixIcons.FolderFill, contentDescription = null, tint = C.primary, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(7.dp))
                    Text(
                        text = "根目录 (${pkg.entries.size})",
                        fontSize = 13.sp,
                        fontWeight = if (isRoot) FontWeight.SemiBold else FontWeight.Medium,
                        color = if (isRoot) C.primary else C.textMain,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            items(rows, key = { it.fullPath }) { row ->
                val expanded = row.fullPath in state.expandedDirs
                val selected = row.fullPath == state.currentDir
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(if (selected) C.primary.copy(alpha = 0.12f) else Color.Transparent)
                        .clickable {
                            if (row.hasChildren) {
                                state.expandedDirs = if (expanded) {
                                    state.expandedDirs - row.fullPath
                                } else {
                                    state.expandedDirs + row.fullPath
                                }
                            }
                            state.currentDir = row.fullPath
                            state.selectedRel = null
                            state.selectedSubDir = null
                            state.searchQuery = ""
                        }
                        .padding(start = (10 + row.depth * 14).dp, end = 8.dp, top = 6.dp, bottom = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (row.hasChildren) {
                        val chevronRotation by animateFloatAsState(if (expanded) 90f else 0f)
                        Icon(
                            imageVector = MiuixIcons.ChevronForward,
                            contentDescription = null,
                            tint = C.textSub,
                            modifier = Modifier.size(14.dp).rotate(chevronRotation),
                        )
                    } else {
                        Spacer(Modifier.width(14.dp))
                    }
                    Spacer(Modifier.width(4.dp))
                    Icon(
                        imageVector = if (selected) MiuixIcons.FolderFill else MiuixIcons.Folder,
                        contentDescription = null,
                        tint = if (selected) C.primary else Accent.Blue,
                        modifier = Modifier.size(15.dp),
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = row.name,
                        fontSize = 13.sp,
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                        color = if (selected) C.primary else C.textMain,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
        VerticalScrollBar(
            adapter = rememberScrollBarAdapter(listState),
            modifier = Modifier.align(Alignment.CenterEnd).fillMaxHeight(),
        )
    }
}

private data class DirTreeRow(val fullPath: String, val name: String, val depth: Int, val hasChildren: Boolean)

private fun buildDirRows(pkg: VpkPackage, expanded: Set<String>): List<DirTreeRow> {
    val childrenMap = HashMap<String, MutableSet<String>>()
    for (e in pkg.entries) {
        val dir = e.directory
        if (dir == " " || dir.isEmpty()) continue
        val parts = dir.replace('\\', '/').trim('/').split('/').filter { it.isNotEmpty() }
        var parent = ""
        for (part in parts) {
            val full = if (parent.isEmpty()) part else "$parent/$part"
            childrenMap.getOrPut(parent) { sortedSetOf(String.CASE_INSENSITIVE_ORDER) }.add(full)
            parent = full
        }
    }

    val out = mutableListOf<DirTreeRow>()
    fun walk(parent: String, depth: Int) {
        val children = childrenMap[parent] ?: return
        for (full in children) {
            val hasChildren = !childrenMap[full].isNullOrEmpty()
            out.add(DirTreeRow(fullPath = full, name = full.substringAfterLast('/'), depth = depth, hasChildren = hasChildren))
            if (hasChildren && full in expanded) {
                walk(full, depth + 1)
            }
        }
    }
    walk("", 0)
    return out
}

// ============ 文件列表（右） ============

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun FileList(state: AppState, scope: CoroutineScope, pkg: VpkPackage, modifier: Modifier) {
    val globalSearchMode = state.searchQuery.isNotBlank() || state.filterCategory != FileCategory.ALL
    val prefix = if (state.currentDir.isEmpty()) "" else state.currentDir + "/"

    val subDirs = remember(pkg, state.treeVersion, state.currentDir, globalSearchMode) {
        if (globalSearchMode) emptyList()
        else {
            pkg.entries.mapNotNull { e ->
                val d = e.directory
                if (d == " " || d.isEmpty()) return@mapNotNull null
                val norm = d.replace('\\', '/').trim('/')
                if (prefix.isEmpty()) {
                    norm.substringBefore('/')
                } else if (norm == state.currentDir) {
                    null
                } else if (norm.startsWith(prefix)) {
                    norm.removePrefix(prefix).substringBefore('/')
                } else null
            }.distinct().sortedWith(String.CASE_INSENSITIVE_ORDER)
        }
    }

    val files = remember(
        pkg,
        state.treeVersion,
        state.currentDir,
        state.searchQuery,
        state.filterCategory,
        state.sortField,
        state.sortAsc,
        state.modifiedPaths,
    ) {
        val q = state.searchQuery.trim()
        val base = pkg.entries.filter { e ->
            val rel = e.fullName
            val inScope = if (globalSearchMode) {
                true
            } else {
                if (prefix.isEmpty()) !rel.contains('/') else rel.startsWith(prefix) && !rel.removePrefix(prefix).contains('/')
            }
            if (!inScope) return@filter false
            if (q.isNotEmpty() && !rel.contains(q, ignoreCase = true)) return@filter false
            when (state.filterCategory) {
                FileCategory.ALL -> true
                FileCategory.TEXT -> isTextCategoryExt(rel)
                FileCategory.AUDIO -> isAudioCategoryExt(rel)
                FileCategory.IMAGE -> isImageCategoryExt(rel)
                FileCategory.MODEL -> isModelCategoryExt(rel)
                FileCategory.MODIFIED -> (rel in state.modifiedPaths) || e.pendingData != null
            }
        }

        val comparator = when (state.sortField) {
            SortField.NAME -> compareBy<VpkEntry> { it.fullName.substringAfterLast('/').lowercase() }.thenBy { it.fullName.lowercase() }
            SortField.SIZE -> compareBy<VpkEntry> { it.totalLength }.thenBy { it.fullName.lowercase() }
            SortField.TYPE -> compareBy<VpkEntry> { extOfPath(it.fullName) }.thenBy { it.fullName.lowercase() }
        }
        if (state.sortAsc) base.sortedWith(comparator) else base.sortedWith(comparator.reversed())
    }

    val listState = rememberLazyListState()

    Box(modifier = modifier) {
        if (subDirs.isEmpty() && files.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(
                    text = if (globalSearchMode) "没有匹配筛选条件的文件" else "当前文件夹为空",
                    fontSize = 13.sp,
                    color = C.textSub,
                )
            }
        } else {
            LazyColumn(state = listState, modifier = Modifier.fillMaxSize()) {
                if (globalSearchMode) {
                    item(key = "__filter_hint__") {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(C.surface)
                                .padding(horizontal = 12.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "全包筛选结果：共 ${files.size} 个文件（双击文件可直接预览或打开）",
                                fontSize = 11.sp,
                                color = C.textSub,
                            )
                        }
                    }
                }

                items(subDirs, key = { "dir:$prefix$it" }) { d ->
                    val full = prefix + d
                    val sel = state.selectedSubDir == full
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(if (sel) C.primary.copy(alpha = 0.12f) else Color.Transparent)
                            .combinedClickable(
                                onClick = {
                                    state.selectedSubDir = full
                                    state.selectedRel = null
                                    val count = pkg.entries.count {
                                        val norm = it.fullName
                                        norm.startsWith("$full/")
                                    }
                                    state.fileInfo = "文件夹: /$full  包含 $count 个文件（双击进入）"
                                },
                                onDoubleClick = {
                                    enterDirectory(state, full)
                                },
                            )
                            .padding(horizontal = 12.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        IconBadge(icon = MiuixIcons.FolderFill, tint = Accent.Blue, size = 30.dp, iconSize = 16.dp, cornerRadius = 8.dp)
                        Spacer(Modifier.width(10.dp))
                        Text(
                            text = d,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = C.primary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        InlineIconChip(icon = MiuixIcons.ChevronForward, label = "进入", tint = C.primary) {
                            enterDirectory(state, full)
                        }
                    }
                }

                items(files, key = { "file:${it.fullName}" }) { e ->
                    val sel = state.selectedRel == e.fullName
                    val vis = fileVisualFor(e.fullName)
                    val isModified = (e.fullName in state.modifiedPaths) || e.pendingData != null
                    val canBuiltInPreview = isPreviewableImageExt(e.fullName) || isTextCategoryExt(e.fullName) || !e.isEmbedded || e.totalLength <= 2 * 1024 * 1024

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(if (sel) C.primary.copy(alpha = 0.12f) else Color.Transparent)
                            .combinedClickable(
                                onClick = {
                                    selectFileEntry(state, e)
                                },
                                onDoubleClick = {
                                    selectFileEntry(state, e)
                                    openEntryPreview(state, scope, e)
                                },
                            )
                            .padding(horizontal = 12.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        IconBadge(icon = vis.icon, tint = vis.tint, size = 30.dp, iconSize = 16.dp, cornerRadius = 8.dp)
                        Spacer(Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Text(
                                    text = e.fullName.substringAfterLast('/'),
                                    fontSize = 13.sp,
                                    fontWeight = if (sel) FontWeight.SemiBold else FontWeight.Normal,
                                    color = C.textMain,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                if (isModified) {
                                    StatusPill("已修改", Accent.Amber)
                                }
                            }
                            if (globalSearchMode) {
                                val parent = e.fullName.substringBeforeLast('/', "")
                                if (parent.isNotEmpty()) {
                                    Text(
                                        text = "/$parent",
                                        fontSize = 11.sp,
                                        color = C.textSub,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }

                        if (sel && canBuiltInPreview) {
                            InlineIconChip(
                                icon = if (isPreviewableImageExt(e.fullName)) MiuixIcons.Image else MiuixIcons.Edit,
                                label = if (isPreviewableImageExt(e.fullName)) "预览" else "编辑/预览",
                                tint = C.primary,
                            ) {
                                openEntryPreview(state, scope, e)
                            }
                            Spacer(Modifier.width(4.dp))
                        }
                        if (sel) {
                            InlineIconChip(icon = MiuixIcons.Share, label = "系统打开", tint = C.textSub) {
                                openEntryWithSystem(state, scope, e)
                            }
                            Spacer(Modifier.width(6.dp))
                        }

                        Text(
                            text = formatSize(e.totalLength),
                            fontSize = 11.sp,
                            color = C.textSub,
                        )
                    }
                }
            }
        }
        VerticalScrollBar(
            adapter = rememberScrollBarAdapter(listState),
            modifier = Modifier.align(Alignment.CenterEnd).fillMaxHeight(),
        )
    }
}

@Composable
private fun SelectionActionFooter(state: AppState, scope: CoroutineScope, pkg: VpkPackage) {
    val selectedEntry = state.selectedRel?.let { rel -> pkg.entries.find { it.fullName == rel } }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(C.surface)
            .padding(horizontal = 12.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = state.fileInfo.ifEmpty {
                "提示：双击文件可预览文本/图片（二进制文件将用系统默认程序打开），双击文件夹可进入"
            },
            fontSize = 12.sp,
            color = C.textSub,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        if (selectedEntry != null) {
            InlineIconChip(
                icon = if (isPreviewableImageExt(selectedEntry.fullName)) MiuixIcons.Image else MiuixIcons.Edit,
                label = if (isPreviewableImageExt(selectedEntry.fullName)) "预览图片" else "预览/编辑",
                tint = C.primary,
            ) {
                openEntryPreview(state, scope, selectedEntry)
            }
            InlineIconChip(icon = MiuixIcons.Share, label = "系统打开", tint = C.textMain) {
                openEntryWithSystem(state, scope, selectedEntry)
            }
            InlineIconChip(icon = MiuixIcons.Replace, label = "替换", tint = Accent.Amber) {
                replaceSelectedFromDisk(state, scope, selectedEntry)
            }
            InlineIconChip(icon = MiuixIcons.Delete, label = "移除", tint = C.error) {
                state.pendingDeleteRel = selectedEntry.fullName
            }
        }
    }
}

private fun enterDirectory(state: AppState, full: String) {
    val parts = full.split('/')
    var acc = ""
    val expand = state.expandedDirs.toMutableSet()
    for (p in parts) {
        acc = if (acc.isEmpty()) p else "$acc/$p"
        expand.add(acc)
    }
    state.expandedDirs = expand
    state.currentDir = full
    state.selectedRel = null
    state.selectedSubDir = null
}

private fun selectFileEntry(state: AppState, e: VpkEntry) {
    state.selectedRel = e.fullName
    state.selectedSubDir = null
    val loc = if (e.isEmbedded) "内嵌" else "分卷 _${e.archiveIndex.toString().padStart(3, '0')}.vpk"
    val pre = if (e.preloadBytes > 0) " · 预载 ${e.preloadBytes}B" else ""
    state.fileInfo = "${e.fullName} · ${formatSize(e.totalLength)} (${e.totalLength} B) · CRC32: 0x${e.crc32.toString(16).uppercase(Locale.ROOT)} · $loc$pre"
}

fun formatSize(bytes: Long): String {
    if (bytes < 1024) return "$bytes B"
    var v = bytes.toDouble()
    val units = arrayOf("B", "KB", "MB", "GB", "TB")
    var u = 0
    while (v >= 1024 && u < units.size - 1) {
        v /= 1024
        u++
    }
    return String.format(Locale.US, "%.1f %s", v, units[u])
}

// ============ 动作 ============

private fun cacheMarkerText(pkg: VpkPackage): String =
    "v2:${pkg.entries.size}:${pkg.treeCharset.name()}"

fun openVpk(state: AppState, scope: CoroutineScope, path: String) {
    if (state.busy) return
    state.busy = true
    state.status = "正在读取 VPK 并准备缓存..."
    state.progress = 0f
    state.progressTotal = 0
    scope.launch {
        val result = withContext(Dispatchers.IO) {
            try {
                val p = VpkPackage().apply { read(path) }
                val cache = state.cacheDirFor(path)
                val flag = File(cache, ".complete")
                val expectedMarker = cacheMarkerText(p)
                val fresh = !(cache.exists() && flag.exists() && flag.readText().trim() == expectedMarker)
                if (fresh) {
                    if (cache.exists()) cache.deleteRecursively()
                    cache.mkdirs()
                    p.extractAll(cache.absolutePath, false) { c, t, _ ->
                        state.progress = c.toFloat()
                        state.progressTotal = t
                    }
                    flag.writeText(expectedMarker)
                }
                val diff = p.diffCache(cache)
                Result.success(Triple(p, cache, fresh to diff))
            } catch (e: Exception) {
                Result.failure(e)
            }
        }
        result.onFailure { ex ->
            state.status = "打开失败: ${ex.message}"
            state.progressTotal = 0
            state.busy = false
        }.onSuccess { (p, cache, extra) ->
            val (fresh, diff) = extra
            state.pkg = p
            state.vpkPath = path
            state.cacheDir = cache
            state.cacheReady = true
            state.currentDir = ""
            state.expandedDirs = emptySet()
            state.selectedRel = null
            state.selectedSubDir = null
            state.searchQuery = ""
            state.filterCategory = FileCategory.ALL
            state.fileInfo = ""
            state.modifiedPaths = diff.modifiedEntries.map { it.fullName }.toSet()
            state.addedCacheFiles = diff.addedFiles
            if (state.destDir.isEmpty()) {
                state.destDir = File(cache, "_导出").absolutePath
            }
            state.treeVersion++
            state.recordRecentVpk(path)
            val cacheMsg = if (fresh) "已生成新缓存" else "已复用缓存"
            val modMsg = if (state.pendingChangeCount > 0) " · 发现 ${state.pendingChangeCount} 处待同步修改" else ""
            state.status = "已打开 ${File(path).name} · ${p.entries.size} 个文件 · $cacheMsg$modMsg"
            state.progressTotal = 0
            state.busy = false
        }
    }
}

fun refreshCacheDiff(state: AppState, scope: CoroutineScope) {
    val pkg = state.pkg ?: return
    val cache = state.cacheDir ?: return
    scope.launch {
        val diff = withContext(Dispatchers.IO) { pkg.diffCache(cache) }
        state.modifiedPaths = diff.modifiedEntries.map { it.fullName }.toSet()
        state.addedCacheFiles = diff.addedFiles
        state.snackbarHostState.showSnackbar(
            if (diff.modifiedEntries.isEmpty() && diff.addedFiles.isEmpty()) {
                "缓存与 VPK 一致，没有未同步的修改"
            } else {
                "检测到 ${diff.modifiedEntries.size} 个修改，${diff.addedFiles.size} 个新增文件"
            }
        )
    }
}

fun openEntryPreview(state: AppState, scope: CoroutineScope, e: VpkEntry) {
    val cache = state.cacheDir ?: return
    val rel = e.fullName
    scope.launch {
        val cacheFile = withContext(Dispatchers.IO) {
            val f = VpkPackage.resolveSafeOutFile(cache, rel)
            if (!f.exists()) {
                val data = state.pkg?.readEntryData(e, verifyCrc = false) ?: return@withContext null
                f.parentFile?.mkdirs()
                f.writeBytes(data)
            }
            f
        } ?: return@launch

        if (isPreviewableImageExt(rel)) {
            state.previewTarget = PreviewTarget(relPath = rel, cachePath = cacheFile.absolutePath, isImage = true)
            return@launch
        }

        val looksBin = withContext(Dispatchers.IO) {
            val bytes = cacheFile.readBytes()
            VpkPackage.looksBinary(bytes)
        }
        if (looksBin && !isTextCategoryExt(rel)) {
            openWithSystem(cacheFile.absolutePath)
            state.status = "已用系统默认程序打开: $rel"
        } else {
            state.previewTarget = PreviewTarget(relPath = rel, cachePath = cacheFile.absolutePath, isImage = false)
        }
    }
}

fun openEntryWithSystem(state: AppState, scope: CoroutineScope, e: VpkEntry) {
    val cache = state.cacheDir ?: return
    scope.launch {
        val cacheFile = withContext(Dispatchers.IO) {
            val f = VpkPackage.resolveSafeOutFile(cache, e.fullName)
            if (!f.exists()) {
                val data = state.pkg?.readEntryData(e, verifyCrc = false) ?: return@withContext null
                f.parentFile?.mkdirs()
                f.writeBytes(data)
            }
            f
        } ?: return@launch
        openWithSystem(cacheFile.absolutePath)
    }
}

fun replaceSelectedFromDisk(state: AppState, scope: CoroutineScope, e: VpkEntry) {
    val localPath = pickLocalFileForReplace("选择用于替换 ${e.fullName} 的文件", e.fullName.substringAfterLast('/')) ?: return
    val cache = state.cacheDir ?: return
    val pkg = state.pkg ?: return
    scope.launch {
        try {
            withContext(Dispatchers.IO) {
                val bytes = File(localPath).readBytes()
                val f = VpkPackage.resolveSafeOutFile(cache, e.fullName)
                f.parentFile?.mkdirs()
                f.writeBytes(bytes)
                pkg.replaceEntryData(e, bytes)
            }
            state.treeVersion++
            refreshCacheDiff(state, scope)
            selectFileEntry(state, e)
            state.status = "已替换暂存: ${e.fullName}（请点击「同步修改回 VPK」落盘）"
        } catch (ex: Exception) {
            state.status = "替换失败: ${ex.message}"
        }
    }
}

fun addFilesToPackage(state: AppState, scope: CoroutineScope) {
    val pkg = state.pkg ?: return
    val cache = state.cacheDir ?: return
    val picked = pickLocalFilesToAdd("选择要添加到 /${state.currentDir} 的文件")
    if (picked.isEmpty()) return
    scope.launch {
        try {
            withContext(Dispatchers.IO) {
                val prefix = if (state.currentDir.isEmpty()) "" else "${state.currentDir}/"
                for (srcFile in picked) {
                    val rel = prefix + srcFile.name
                    val bytes = srcFile.readBytes()
                    pkg.addOrReplaceEntry(rel, bytes)
                    val cacheFile = VpkPackage.resolveSafeOutFile(cache, rel)
                    cacheFile.parentFile?.mkdirs()
                    cacheFile.writeBytes(bytes)
                }
            }
            state.treeVersion++
            refreshCacheDiff(state, scope)
            state.status = "已加入 ${picked.size} 个文件到暂存（请点击「同步修改回 VPK」或「另存为」）"
        } catch (ex: Exception) {
            state.status = "添加文件失败: ${ex.message}"
        }
    }
}

fun removeEntryFromPackage(state: AppState, scope: CoroutineScope, rel: String) {
    val pkg = state.pkg ?: return
    val cache = state.cacheDir
    scope.launch {
        withContext(Dispatchers.IO) {
            pkg.removeEntry(rel)
            if (cache != null) {
                runCatching { VpkPackage.resolveSafeOutFile(cache, rel).delete() }
            }
        }
        if (state.selectedRel == rel) {
            state.selectedRel = null
            state.fileInfo = ""
        }
        state.treeVersion++
        state.status = "已从列表移除: $rel（请点击「同步修改回 VPK」或「另存为」生效）"
    }
}

fun extractFiles(state: AppState, scope: CoroutineScope, selectedOnly: Boolean) {
    val pkg = state.pkg ?: return
    val dest = state.destDir
    if (dest.isEmpty()) {
        state.status = "请先选择解压目标文件夹"
        return
    }
    val list = if (selectedOnly) {
        when {
            state.selectedRel != null -> pkg.entries.filter { it.fullName == state.selectedRel }
            state.selectedSubDir != null -> {
                val p = "${state.selectedSubDir}/"
                pkg.entries.filter { it.fullName.startsWith(p) }
            }
            state.currentDir.isNotEmpty() -> {
                val p = "${state.currentDir}/"
                pkg.entries.filter { it.fullName.startsWith(p) }
            }
            else -> emptyList()
        }
    } else pkg.entries

    if (list.isEmpty()) {
        state.status = "没有可解压的文件"
        return
    }
    state.busy = true
    state.status = "正在解压 ${list.size} 个文件..."
    state.progress = 0f
    state.progressTotal = list.size
    scope.launch {
        try {
            val destRoot = File(dest)
            withContext(Dispatchers.IO) {
                destRoot.mkdirs()
                list.forEachIndexed { i, e ->
                    val data = pkg.readEntryData(e, false)
                    val out = VpkPackage.resolveSafeOutFile(destRoot, e.fullName)
                    out.parentFile?.mkdirs()
                    out.writeBytes(data)
                    state.progress = (i + 1).toFloat()
                }
            }
            state.status = "解压完成（${list.size} 个文件）→ $dest"
            state.snackbarHostState.showSnackbar("已解压 ${list.size} 个文件到目标目录")
        } catch (e: Exception) {
            state.status = "解压失败: ${e.message}"
        } finally {
            state.busy = false
        }
    }
}

fun syncBack(state: AppState, scope: CoroutineScope) {
    val pkg = state.pkg ?: return
    val cache = state.cacheDir ?: return
    if (state.busy) return
    state.busy = true
    state.status = "正在比对缓存与包内内容..."
    scope.launch {
        val diff = withContext(Dispatchers.IO) { pkg.diffCache(cache) }
        state.modifiedPaths = diff.modifiedEntries.map { it.fullName }.toSet()
        state.addedCacheFiles = diff.addedFiles
        state.busy = false
        val hasMemoryChanges = pkg.hasStructuralChanges || pkg.entries.any { it.pendingData != null }
        if (diff.modifiedEntries.isEmpty() && diff.addedFiles.isEmpty() && !hasMemoryChanges) {
            state.status = "没有发现被修改或新增的文件"
            state.snackbarHostState.showSnackbar("缓存与 VPK 一致，无需同步")
            return@launch
        }
        state.pendingSyncDiff = diff
        state.includeAddedInSync = diff.addedFiles.isNotEmpty()
        state.showSyncConfirm = true
    }
}

fun doSyncWrite(state: AppState, scope: CoroutineScope, targetPath: String?) {
    val diff = state.pendingSyncDiff ?: return
    val pkg = state.pkg ?: return
    val cache = state.cacheDir ?: return
    state.showSyncConfirm = false
    state.pendingSyncDiff = null
    state.busy = true
    state.status = "正在写回 VPK..."
    state.progress = 0f
    state.progressTotal = pkg.entries.size

    scope.launch {
        try {
            val outPath = targetPath ?: pkg.filePath
            val appliedCount = withContext(Dispatchers.IO) {
                var count = 0
                for (e in diff.modifiedEntries) {
                    val f = VpkPackage.resolveSafeOutFile(cache, e.fullName)
                    if (f.exists()) {
                        pkg.replaceEntryData(e, f.readBytes())
                        count++
                    }
                }
                if (state.includeAddedInSync) {
                    for ((rel, f) in diff.addedFiles) {
                        if (f.exists()) {
                            pkg.addOrReplaceEntry(rel, f.readBytes())
                            count++
                        }
                    }
                }
                pkg.saveTo(outPath) { c, t, _ ->
                    state.progress = c.toFloat()
                    state.progressTotal = t
                }
                File(cache, ".complete").writeText(cacheMarkerText(pkg))
                count
            }
            state.vpkPath = outPath
            state.modifiedPaths = emptySet()
            state.addedCacheFiles = emptyList()
            state.treeVersion++
            state.recordRecentVpk(outPath)
            state.status = "已写回 VPK ✓（共处理 $appliedCount 处变更）→ ${File(outPath).name}"
            state.snackbarHostState.showSnackbar("VPK 保存成功")
        } catch (e: Exception) {
            state.status = "同步失败: ${e.message}"
        } finally {
            state.busy = false
        }
    }
}

fun saveAsNewVpk(state: AppState, scope: CoroutineScope) {
    val pkg = state.pkg ?: return
    val cache = state.cacheDir ?: return
    if (state.busy) return
    val baseName = File(state.vpkPath).name.ifEmpty { "output.vpk" }
    val picked = pickSaveFile(baseName, state.vpkPath) ?: return
    val outPath = if (picked.lowercase().endsWith(".vpk")) picked else "$picked.vpk"

    state.busy = true
    state.status = "正在重建并另存为 VPK..."
    state.progress = 0f
    state.progressTotal = pkg.entries.size
    scope.launch {
        try {
            withContext(Dispatchers.IO) {
                val diff = pkg.diffCache(cache)
                for (e in diff.modifiedEntries) {
                    val f = VpkPackage.resolveSafeOutFile(cache, e.fullName)
                    if (f.exists()) pkg.replaceEntryData(e, f.readBytes())
                }
                pkg.saveTo(outPath) { c, t, _ ->
                    state.progress = c.toFloat()
                    state.progressTotal = t
                }
            }
            state.vpkPath = outPath
            state.modifiedPaths = emptySet()
            state.treeVersion++
            state.recordRecentVpk(outPath)
            state.status = "已另存为 → $outPath"
            state.snackbarHostState.showSnackbar("已另存为 ${File(outPath).name}")
        } catch (e: Exception) {
            state.status = "另存为失败: ${e.message}"
        } finally {
            state.busy = false
        }
    }
}

fun verifyPackageCrc(state: AppState, scope: CoroutineScope) {
    val pkg = state.pkg ?: return
    if (state.busy) return
    state.busy = true
    state.status = "正在校验全包 CRC32..."
    state.progress = 0f
    state.progressTotal = pkg.entries.size
    scope.launch {
        try {
            val result = withContext(Dispatchers.IO) {
                pkg.verifyAllCrc { c, t, _ ->
                    state.progress = c.toFloat()
                    state.progressTotal = t
                }
            }
            state.crcReport = result
            state.status = if (result.isAllPassed) {
                "CRC32 校验通过（${result.passed}/${result.total}）✓"
            } else {
                "CRC32 校验发现 ${result.failed.size} 个异常文件"
            }
        } catch (e: Exception) {
            state.status = "校验失败: ${e.message}"
        } finally {
            state.busy = false
        }
    }
}
