package vpktool

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.Checkbox
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.SmallTopAppBar
import top.yukonga.miuix.kmp.basic.SnackbarHost
import top.yukonga.miuix.kmp.basic.Surface
import top.yukonga.miuix.kmp.basic.TabRowWithContour
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.extended.Backup
import top.yukonga.miuix.kmp.icon.extended.Info
import top.yukonga.miuix.kmp.icon.extended.Ok
import top.yukonga.miuix.kmp.icon.extended.Report
import top.yukonga.miuix.kmp.icon.extended.Theme
import top.yukonga.miuix.kmp.icon.extended.UploadCloud
import top.yukonga.miuix.kmp.overlay.OverlayDialog
import top.yukonga.miuix.kmp.theme.ColorSchemeMode
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.theme.ThemeController
import java.io.File

@Composable
fun rememberAppThemeController(themeMode: ThemeMode): ThemeController {
    val mode = when (themeMode) {
        ThemeMode.SYSTEM -> ColorSchemeMode.System
        ThemeMode.LIGHT -> ColorSchemeMode.Light
        ThemeMode.DARK -> ColorSchemeMode.Dark
    }
    return remember(mode) {
        ThemeController(
            colorSchemeMode = mode,
            keyColor = Accent.Blue,
        )
    }
}

@Composable
fun App(state: AppState) {
    val controller = rememberAppThemeController(state.themeMode)
    val scope = rememberCoroutineScope()

    MiuixTheme(controller = controller) {
        val pkg = state.pkg
        val topSubtitle = if (pkg != null && state.vpkPath.isNotEmpty()) {
            "${File(state.vpkPath).name} · VPK v${pkg.version} · ${pkg.entries.size} 个文件 · ${formatSize(pkg.totalDataSize())}"
        } else {
            "Valve VPK 封包 / 解包 / 预览编辑 · v$APP_VERSION"
        }

        Scaffold(
            topBar = {
                Column(modifier = Modifier.background(C.background)) {
                    SmallTopAppBar(
                        title = "VPK 合并工具",
                        subtitle = topSubtitle,
                        actions = {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(2.dp),
                            ) {
                                StatusPill(
                                    text = state.themeMode.label,
                                    tint = C.textSub,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(6.dp))
                                        .clickable {
                                            state.themeMode = state.themeMode.next()
                                            state.saveSettings()
                                            scope.launch {
                                                state.snackbarHostState.showSnackbar("外观主题: ${state.themeMode.label}")
                                            }
                                        },
                                )
                                IconButton(
                                    onClick = {
                                        state.themeMode = state.themeMode.next()
                                        state.saveSettings()
                                        scope.launch {
                                            state.snackbarHostState.showSnackbar("外观主题: ${state.themeMode.label}")
                                        }
                                    },
                                ) {
                                    Icon(MiuixIcons.Theme, contentDescription = "切换主题", tint = C.textMain)
                                }
                                IconButton(onClick = { state.showAbout = true }) {
                                    Icon(MiuixIcons.Info, contentDescription = "关于与快捷键", tint = C.textMain)
                                }
                            }
                        },
                    )
                    Box(modifier = Modifier.padding(horizontal = 14.dp, vertical = 4.dp)) {
                        TabRowWithContour(
                            tabs = listOf("解包 · 预览编辑", "封包 · 文件夹转 VPK"),
                            selectedTabIndex = state.page,
                            onTabSelected = { state.page = it },
                        )
                    }
                }
            },
            snackbarHost = {
                SnackbarHost(state.snackbarHostState)
            },
        ) { padding ->
            Box(Modifier.fillMaxSize().padding(padding)) {
                when (state.page) {
                    0 -> ExtractPage(state)
                    else -> PackPage(state)
                }

                // 拖放提示遮罩
                AnimatedVisibility(
                    visible = state.isDraggingOver,
                    enter = fadeIn(),
                    exit = fadeOut(),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(C.background.copy(alpha = 0.86f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Surface(
                            shape = RoundedCornerShape(22.dp),
                            color = C.card,
                            border = BorderStroke(2.dp, C.primary),
                        ) {
                            Column(
                                modifier = Modifier.padding(horizontal = 40.dp, vertical = 30.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                IconBadge(
                                    icon = MiuixIcons.UploadCloud,
                                    tint = C.primary,
                                    size = 56.dp,
                                    iconSize = 28.dp,
                                    cornerRadius = 16.dp,
                                )
                                Text(
                                    text = "松开鼠标导入到 VPK 工具",
                                    fontSize = 17.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = C.textMain,
                                )
                                Text(
                                    text = "拖入 .vpk 文件自动解包预览 · 拖入文件夹自动设为封包源",
                                    fontSize = 13.sp,
                                    color = C.textSub,
                                )
                            }
                        }
                    }
                }

                // ====== 对话框（位于 Scaffold 内以使用 MiuixPopupHost） ======
                SyncConfirmOverlay(state)
                DeleteEntryOverlay(state)
                CrcReportOverlay(state)
                AboutOverlay(state)
            }
        }

        // 独立预览/编辑窗口
        PreviewWindowHost(state)
    }
}

@Composable
private fun SyncConfirmOverlay(state: AppState) {
    val scope = rememberCoroutineScope()
    val diff = state.pendingSyncDiff
    val pendingInMemoryCount = state.pkg?.entries?.count { it.pendingData != null } ?: 0
    val modList = diff?.modifiedEntries.orEmpty()
    val addList = diff?.addedFiles.orEmpty()

    OverlayDialog(
        show = state.showSyncConfirm && diff != null,
        title = "同步修改到 VPK",
        summary = "检测到 ${modList.size + pendingInMemoryCount} 处修改" +
            if (addList.isNotEmpty()) "、${addList.size} 个缓存新增文件" else "",
        onDismissRequest = {
            state.showSyncConfirm = false
            state.pendingSyncDiff = null
        },
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            if (state.isDirVpk) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = Accent.Amber.copy(alpha = 0.14f),
                    modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp),
                ) {
                    Row(
                        modifier = Modifier.padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(MiuixIcons.Report, contentDescription = null, tint = Accent.Amber, modifier = Modifier.size(18.dp))
                        Text(
                            text = "当前是多分卷 _dir.vpk，写回原文件将合并为单文件 VPK v1（建议先备份或使用「另存为」）。",
                            fontSize = 12.sp,
                            color = C.textMain,
                        )
                    }
                }
            }

            Card(modifier = Modifier.fillMaxWidth().heightIn(max = 200.dp)) {
                LazyColumn(modifier = Modifier.fillMaxWidth().padding(10.dp)) {
                    items(modList) { e ->
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            StatusPill("修改", Accent.Amber)
                            Text(
                                text = e.fullName,
                                fontSize = 12.sp,
                                color = C.textMain,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    items(addList) { (rel, _) ->
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            StatusPill("新增", Accent.Emerald)
                            Text(
                                text = rel,
                                fontSize = 12.sp,
                                color = C.textMain,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    if (modList.isEmpty() && addList.isEmpty() && pendingInMemoryCount > 0) {
                        item {
                            Text(
                                text = "共有 $pendingInMemoryCount 个包内结构/替换修改待写回。",
                                fontSize = 12.sp,
                                color = C.textSub,
                            )
                        }
                    }
                }
            }

            if (addList.isNotEmpty()) {
                Spacer(Modifier.height(10.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { state.includeAddedInSync = !state.includeAddedInSync }
                        .padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Checkbox(
                        state = if (state.includeAddedInSync) ToggleableState.On else ToggleableState.Off,
                        onClick = { state.includeAddedInSync = !state.includeAddedInSync },
                    )
                    Text("同时将缓存中新增的文件写入 VPK", fontSize = 13.sp, color = C.textMain)
                }
            }

            Spacer(Modifier.height(14.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                TextButton(
                    text = "取消",
                    onClick = {
                        state.showSyncConfirm = false
                        state.pendingSyncDiff = null
                    },
                    modifier = Modifier.weight(1f),
                )
                TextButton(
                    text = "另存为",
                    onClick = {
                        val defaultName = File(state.vpkPath).name.ifEmpty { "modified.vpk" }
                        pickSaveFile(defaultName)?.let { out ->
                            val finalOut = if (out.lowercase().endsWith(".vpk")) out else "$out.vpk"
                            doSyncWrite(state, scope, targetPath = finalOut)
                        }
                    },
                    modifier = Modifier.weight(1f),
                )
                TextButton(
                    text = "写回原文件",
                    onClick = { doSyncWrite(state, scope, targetPath = null) },
                    modifier = Modifier.weight(1.2f),
                    colors = ButtonDefaults.textButtonColorsPrimary(),
                )
            }
        }
    }
}

@Composable
private fun DeleteEntryOverlay(state: AppState) {
    val scope = rememberCoroutineScope()
    val rel = state.pendingDeleteRel
    MiuixConfirmDialog(
        show = rel != null,
        title = "移除包内条目",
        summary = "确认从当前 VPK 列表移除「${rel ?: ""}」吗？\n移除后需点击「同步修改回 VPK」或「另存为 VPK」才会写回磁盘文件。",
        confirmText = "移除",
        isDestructive = true,
        onConfirm = {
            if (rel != null) {
                removeEntryFromPackage(state, scope, rel)
            }
            state.pendingDeleteRel = null
        },
        onDismiss = { state.pendingDeleteRel = null },
    )
}

@Composable
private fun CrcReportOverlay(state: AppState) {
    val report = state.crcReport
    OverlayDialog(
        show = report != null,
        title = if (report?.isAllPassed == true) "CRC32 校验全部通过" else "CRC32 校验发现异常",
        summary = if (report != null) "共检查 ${report.total} 个条目，通过 ${report.passed} 个，异常 ${report.failed.size} 个" else null,
        onDismissRequest = { state.crcReport = null },
    ) {
        if (report != null) {
            Column(modifier = Modifier.fillMaxWidth()) {
                if (report.isAllPassed) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.padding(vertical = 6.dp),
                    ) {
                        IconBadge(icon = MiuixIcons.Ok, tint = Accent.Emerald, size = 36.dp)
                        Text("所有文件数据与头信息 CRC32 校验一致，包体完整无损。", fontSize = 13.sp, color = C.textMain)
                    }
                } else {
                    Card(modifier = Modifier.fillMaxWidth().heightIn(max = 220.dp)) {
                        LazyColumn(modifier = Modifier.fillMaxWidth().padding(10.dp)) {
                            items(report.failed) { (path, reason) ->
                                Column(modifier = Modifier.padding(vertical = 4.dp)) {
                                    Text(path, fontSize = 12.sp, fontWeight = FontWeight.Medium, color = C.error)
                                    Text(reason, fontSize = 11.sp, color = C.textSub)
                                }
                            }
                        }
                    }
                }
                Spacer(Modifier.height(14.dp))
                TextButton(
                    text = "确定",
                    onClick = { state.crcReport = null },
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.textButtonColorsPrimary(),
                )
            }
        }
    }
}

@Composable
private fun AboutOverlay(state: AppState) {
    OverlayDialog(
        show = state.showAbout,
        title = "关于 VPK 合并工具",
        summary = "版本 v$APP_VERSION · Kotlin + Compose + Miuix",
        onDismissRequest = { state.showAbout = false },
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            AboutItem(MiuixIcons.Backup, Accent.Blue, "VPK 格式完整支持", "支持 VPK v1 / v2 读取、多分卷 (_dir.vpk + _NNN.vpk) 关联及 v1 单文件封包")
            AboutItem(MiuixIcons.UploadCloud, Accent.Emerald, "拖拽即用与中文路径", "支持拖放 .vpk 或文件夹；自动识别 UTF-8 / GBK 路径与文本编码，告别乱码")
            AboutItem(MiuixIcons.Ok, Accent.Violet, "预览编辑与无损写回", "双击文件直接文本编辑或预览图片，支持查找、改编码及缓存差异精准写回")
            Spacer(Modifier.height(8.dp))
            TextButton(
                text = "知道了",
                onClick = { state.showAbout = false },
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.textButtonColorsPrimary(),
            )
        }
    }
}

@Composable
private fun AboutItem(icon: androidx.compose.ui.graphics.vector.ImageVector, tint: Color, title: String, desc: String) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        IconBadge(icon = icon, tint = tint, size = 34.dp, iconSize = 17.dp)
        Column(modifier = Modifier.weight(1f)) {
            Text(title, fontSize = 13.sp, fontWeight = FontWeight.Medium, color = C.textMain)
            Text(desc, fontSize = 11.sp, color = C.textSub)
        }
    }
}
