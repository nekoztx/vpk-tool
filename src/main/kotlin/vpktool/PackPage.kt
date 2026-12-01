package vpktool

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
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
import top.yukonga.miuix.kmp.basic.HorizontalDivider
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.LinearProgressIndicator
import top.yukonga.miuix.kmp.basic.Switch
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextField
import top.yukonga.miuix.kmp.basic.VerticalScrollBar
import top.yukonga.miuix.kmp.basic.rememberScrollBarAdapter
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.basic.Close
import top.yukonga.miuix.kmp.icon.basic.Search
import top.yukonga.miuix.kmp.icon.extended.AddFolder
import top.yukonga.miuix.kmp.icon.extended.Backup
import top.yukonga.miuix.kmp.icon.extended.Folder
import top.yukonga.miuix.kmp.icon.extended.Tune
import java.io.File

/** 封包页：文件夹 → VPK（异步扫描 + 可搜索文件列表 + 封包选项）。 */
@Composable
fun PackPage(state: AppState) {
    val scope = rememberCoroutineScope()

    LaunchedEffect(state.srcDir, state.packIgnoreJunk) {
        val dirPath = state.srcDir
        if (dirPath.isBlank()) {
            state.packPreviewItems = emptyList()
            state.packTotalBytes = 0L
            state.packExtStats = emptyList()
            state.packScanError = null
            state.packScanning = false
            return@LaunchedEffect
        }
        val dir = File(dirPath)
        if (!dir.isDirectory) {
            state.packPreviewItems = emptyList()
            state.packTotalBytes = 0L
            state.packExtStats = emptyList()
            state.packScanError = "目录不存在：$dirPath"
            state.packScanning = false
            return@LaunchedEffect
        }

        state.packScanning = true
        state.packScanError = null
        val ignoreJunk = state.packIgnoreJunk
        val scanResult = withContext(Dispatchers.IO) {
            try {
                val items = mutableListOf<PackPreviewItem>()
                val extCounts = HashMap<String, Int>()
                var total = 0L
                dir.walkTopDown().forEach { f ->
                    if (!f.isFile) return@forEach
                    if (ignoreJunk && VpkPackage.isJunkFile(dir, f)) return@forEach
                    val rel = dir.toPath().relativize(f.toPath()).toString().replace('\\', '/')
                    val ext = extOfPath(rel).ifEmpty { "(无扩展名)" }
                    val size = f.length()
                    items.add(PackPreviewItem(relPath = rel, size = size, ext = ext))
                    total += size
                    extCounts[ext] = (extCounts[ext] ?: 0) + 1
                }
                val sortedItems = items.sortedBy { it.relPath.lowercase() }
                val topExts = extCounts.entries
                    .sortedByDescending { it.value }
                    .take(5)
                    .map { it.key to it.value }
                Triple(sortedItems, total, topExts) to null
            } catch (ex: Exception) {
                Triple(emptyList<PackPreviewItem>(), 0L, emptyList<Pair<String, Int>>()) to (ex.message ?: "扫描失败")
            }
        }
        val (data, err) = scanResult
        state.packPreviewItems = data.first
        state.packTotalBytes = data.second
        state.packExtStats = data.third
        state.packScanError = err
        state.packScanning = false
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        // ===== 输入与输出路径卡片 =====
        Card(modifier = Modifier.fillMaxWidth()) {
            PathConfigRow(
                icon = MiuixIcons.AddFolder,
                iconTint = Accent.Blue,
                title = "源文件夹",
                summary = "递归打包此目录下全部文件",
            ) {
                TextField(
                    value = state.srcDir,
                    onValueChange = {
                        state.srcDir = it
                        state.saveSettings()
                    },
                    label = "拖入或选择要封包的文件夹...",
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                )
                Button(
                    onClick = {
                        pickFolder("选择要封包的文件夹", state.srcDir)?.let { picked ->
                            state.srcDir = picked
                            if (state.outVpk.isBlank()) {
                                val f = File(picked)
                                state.outVpk = File(f.parentFile ?: f, "${f.name}.vpk").absolutePath
                            }
                            state.saveSettings()
                        }
                    },
                    enabled = !state.busy,
                ) {
                    Text("浏览")
                }
                Button(
                    onClick = { openWithSystem(state.srcDir) },
                    enabled = state.srcDir.isNotBlank() && File(state.srcDir).isDirectory,
                ) {
                    Icon(MiuixIcons.Folder, contentDescription = "打开文件夹", modifier = Modifier.size(16.dp))
                }
            }

            PreferenceDivider()

            PathConfigRow(
                icon = MiuixIcons.Backup,
                iconTint = Accent.Violet,
                title = "输出 VPK",
                summary = "生成 Valve VPK v1 单文件",
            ) {
                TextField(
                    value = state.outVpk,
                    onValueChange = {
                        state.outVpk = it
                        state.saveSettings()
                    },
                    label = "如 mod_pack.vpk",
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                )
                Button(
                    onClick = {
                        val base = if (state.srcDir.isNotEmpty()) File(state.srcDir).name + ".vpk" else "package.vpk"
                        pickSaveFile(base, state.outVpk)?.let {
                            state.outVpk = if (it.lowercase().endsWith(".vpk")) it else "$it.vpk"
                            state.saveSettings()
                        }
                    },
                    enabled = !state.busy,
                ) {
                    Text("浏览")
                }
            }
        }

        // ===== 封包选项卡片 =====
        Card(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                IconBadge(icon = MiuixIcons.Tune, tint = Accent.Cyan, size = 34.dp, iconSize = 17.dp)

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable {
                            state.packIgnoreJunk = !state.packIgnoreJunk
                            state.saveSettings()
                        }
                        .padding(horizontal = 4.dp, vertical = 2.dp),
                ) {
                    Switch(
                        checked = state.packIgnoreJunk,
                        onCheckedChange = {
                            state.packIgnoreJunk = it
                            state.saveSettings()
                        },
                    )
                    Text("过滤 Thumbs.db / .DS_Store / .git", fontSize = 12.sp, color = C.textMain)
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable {
                            state.packAutoOpen = !state.packAutoOpen
                            state.saveSettings()
                        }
                        .padding(horizontal = 4.dp, vertical = 2.dp),
                ) {
                    Switch(
                        checked = state.packAutoOpen,
                        onCheckedChange = {
                            state.packAutoOpen = it
                            state.saveSettings()
                        },
                    )
                    Text("完成后打开预览", fontSize = 12.sp, color = C.textMain)
                }

                Spacer(Modifier.weight(1f))

                Text("路径编码:", fontSize = 12.sp, color = C.textSub)
                FilterChip(
                    label = "UTF-8",
                    selected = !state.packUseGbk,
                    onClick = {
                        state.packUseGbk = false
                        state.saveSettings()
                    },
                )
                FilterChip(
                    label = "GBK",
                    selected = state.packUseGbk,
                    onClick = {
                        state.packUseGbk = true
                        state.saveSettings()
                    },
                )
            }
        }

        // ===== 待封包文件预览卡片 =====
        Card(modifier = Modifier.weight(1f).fillMaxWidth()) {
            if (state.srcDir.isBlank() || state.packScanError != null) {
                Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        IconBadge(icon = MiuixIcons.AddFolder, tint = Accent.Blue, size = 56.dp, iconSize = 26.dp, cornerRadius = 16.dp)
                        Text(
                            text = state.packScanError ?: "拖入或选择要封包的源文件夹",
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Medium,
                            color = if (state.packScanError != null) C.error else C.textMain,
                        )
                        Text(
                            text = "将按 Valve 官方目录树排序规则打包为标准 VPK v1 格式",
                            fontSize = 12.sp,
                            color = C.textSub,
                        )
                    }
                }
            } else {
                val filteredItems = remember(state.packPreviewItems, state.packSearchQuery) {
                    val q = state.packSearchQuery.trim()
                    if (q.isEmpty()) state.packPreviewItems
                    else state.packPreviewItems.filter { it.relPath.contains(q, ignoreCase = true) }
                }
                val listState = rememberLazyListState()

                Column(Modifier.fillMaxSize()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = if (state.packScanning) {
                                "正在扫描文件夹..."
                            } else {
                                "共 ${state.packPreviewItems.size} 个文件 · 合计 ${formatSize(state.packTotalBytes)}"
                            },
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = C.textMain,
                        )
                        state.packExtStats.forEach { (ext, cnt) ->
                            StatusPill("$ext × $cnt", C.textSub)
                        }
                        Spacer(Modifier.weight(1f))
                        TextField(
                            value = state.packSearchQuery,
                            onValueChange = { state.packSearchQuery = it },
                            label = "过滤预览列表...",
                            singleLine = true,
                            modifier = Modifier.width(230.dp),
                            leadingIcon = {
                                Icon(
                                    MiuixIcons.Basic.Search,
                                    contentDescription = null,
                                    tint = C.textSub,
                                    modifier = Modifier.padding(start = 12.dp, end = 6.dp).size(15.dp),
                                )
                            },
                            trailingIcon = if (state.packSearchQuery.isNotEmpty()) {
                                {
                                    IconButton(onClick = { state.packSearchQuery = "" }, modifier = Modifier.size(28.dp)) {
                                        Icon(MiuixIcons.Basic.Close, contentDescription = "清空", tint = C.textSub, modifier = Modifier.size(14.dp))
                                    }
                                }
                            } else null,
                        )
                    }

                    HorizontalDivider(thickness = 0.75.dp, color = C.divider)

                    Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                        if (filteredItems.isEmpty() && !state.packScanning) {
                            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                Text(
                                    text = if (state.packPreviewItems.isEmpty()) "该文件夹内没有可封包的文件" else "没有匹配过滤条件的文件",
                                    fontSize = 13.sp,
                                    color = C.textSub,
                                )
                            }
                        } else {
                            LazyColumn(state = listState, modifier = Modifier.fillMaxSize()) {
                                items(filteredItems, key = { it.relPath }) { item ->
                                    val vis = fileVisualFor(item.relPath)
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 14.dp, vertical = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        IconBadge(icon = vis.icon, tint = vis.tint, size = 28.dp, iconSize = 15.dp, cornerRadius = 7.dp)
                                        Spacer(Modifier.width(10.dp))
                                        Text(
                                            text = item.relPath,
                                            fontSize = 13.sp,
                                            color = C.textMain,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f),
                                        )
                                        Text(
                                            text = formatSize(item.size),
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
            }
        }

        // ===== 底部开始封包 + 统一进度栏 =====
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    val overLimit = state.packTotalBytes > VpkPackage.MAX_FILE_SIZE
                    Text(
                        text = if (overLimit) {
                            "总数据超过 4GB 单文件上限，请精简文件后再封包"
                        } else {
                            "提示：输出为标准 VPK v1（数据内嵌），兼容 Left 4 Dead 2 / Source 引擎与 GCFScape"
                        },
                        fontSize = 12.sp,
                        color = if (overLimit) C.error else C.textSub,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    Button(
                        onClick = { startPack(state, scope) },
                        enabled = state.srcDir.isNotBlank() &&
                            state.outVpk.isNotBlank() &&
                            state.packPreviewItems.isNotEmpty() &&
                            !overLimit &&
                            !state.busy &&
                            !state.packScanning,
                        colors = ButtonDefaults.buttonColorsPrimary(),
                    ) {
                        Text("开始封包 (${state.packPreviewItems.size})")
                    }
                }

                Spacer(Modifier.height(8.dp))
                val progressFraction = if (state.progressTotal > 0) (state.progress / state.progressTotal).coerceIn(0f, 1f) else 0f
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
                Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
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
                        Text("${state.progress.toInt()} / ${state.progressTotal} ($pct%)", fontSize = 11.sp, color = C.textSub)
                    }
                }
            }
        }
    }
}

fun startPack(state: AppState, scope: CoroutineScope) {
    val src = state.srcDir
    var out = state.outVpk.trim()
    if (!File(src).isDirectory) {
        state.status = "源文件夹不存在"
        return
    }
    if (out.isEmpty()) {
        state.status = "请填写输出 VPK 路径"
        return
    }
    if (!out.lowercase().endsWith(".vpk")) out += ".vpk"
    state.outVpk = out
    state.saveSettings()

    state.busy = true
    state.status = "正在扫描与封包..."
    state.progress = 0f
    state.progressTotal = 0
    val ignoreJunk = state.packIgnoreJunk
    val charset = if (state.packUseGbk) VpkPackage.gbkOrLatin1() else Charsets.UTF_8

    scope.launch {
        try {
            withContext(Dispatchers.IO) {
                val p = VpkPackage()
                p.pack(src, out, ignoreJunk = ignoreJunk, pathCharset = charset) { c, t, _ ->
                    state.progress = c.toFloat()
                    state.progressTotal = t
                }
            }
            val sizeText = formatSize(File(out).length())
            state.status = "封包完成 ✓ → $out（$sizeText）"
            state.snackbarHostState.showSnackbar("封包完成：${File(out).name} ($sizeText)")
            if (state.packAutoOpen) {
                state.busy = false
                state.page = 0
                openVpk(state, scope, out)
                return@launch
            }
        } catch (e: Exception) {
            state.status = "封包失败: ${e.message}"
        } finally {
            state.busy = false
        }
    }
}
