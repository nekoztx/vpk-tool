package vpktool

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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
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
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.LinearProgressIndicator
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextField
import java.awt.Desktop
import java.io.File
import javax.swing.JFileChooser

// ============ 通用操作（文件对话框/系统打开） ============

fun pickVpkFile(): String? {
    val fc = JFileChooser().apply { dialogTitle = "选择 VPK 文件（多分卷请选 _dir.vpk）" }
    return if (fc.showOpenDialog(null) == JFileChooser.APPROVE_OPTION) fc.selectedFile.absolutePath else null
}

fun pickFolder(title: String): String? {
    val fc = JFileChooser().apply {
        dialogTitle = title
        fileSelectionMode = JFileChooser.DIRECTORIES_ONLY
    }
    return if (fc.showOpenDialog(null) == JFileChooser.APPROVE_OPTION) fc.selectedFile.absolutePath else null
}

fun pickSaveFile(defaultName: String): String? {
    val fc = JFileChooser().apply { selectedFile = File(defaultName) }
    return if (fc.showSaveDialog(null) == JFileChooser.APPROVE_OPTION) fc.selectedFile.absolutePath else null
}

fun openWithSystem(path: String) {
    try { Desktop.getDesktop().open(File(path)) } catch (_: Exception) { }
}

// ============ 解包页 ============

@Composable
fun ExtractPage(state: AppState) {
    val scope = rememberCoroutineScope()
    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 8.dp),
    ) {
        // ===== 文件操作卡片 =====
        Card(modifier = Modifier.fillMaxWidth()) {
            PreferenceRow(
                icon = "📁",
                title = "VPK 文件",
                summary = if (state.vpkPath.isEmpty()) "拖入或选择 .vpk（多分卷请选 _dir.vpk）" else File(state.vpkPath).name,
                right = {
                    TextField(
                        value = state.vpkPath,
                        onValueChange = { },
                        label = "选择 VPK 文件...",
                        readOnly = true,
                        modifier = Modifier.width(340.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                    Button(onClick = { pickVpkFile()?.let { openVpk(state, scope, it) } }) { Text("浏览") }
                },
            )
            PreferenceDivider()
            PreferenceRow(
                icon = "📂",
                title = "解压到",
                summary = "导出副本的目标文件夹",
                right = {
                    TextField(
                        value = state.destDir,
                        onValueChange = { state.destDir = it },
                        label = "选择解压目标文件夹...",
                        modifier = Modifier.width(340.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                    Button(onClick = { pickFolder("选择解压到的文件夹")?.let { state.destDir = it } }) { Text("浏览") }
                },
            )
            PreferenceDivider()
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("解压包内文件到目标文件夹", fontSize = 13.sp, color = C.textSub, modifier = Modifier.weight(1f))
                Button(
                    onClick = { extractFiles(state, scope, selectedOnly = false) },
                    enabled = state.pkg != null && !state.busy,
                ) { Text("解压全部") }
                Spacer(Modifier.width(10.dp))
                Button(
                    onClick = { extractFiles(state, scope, selectedOnly = true) },
                    enabled = state.pkg != null && !state.busy && state.selectedRel != null,
                ) { Text("解压选中") }
            }
        }

        // ===== 浏览区 =====
        SectionTitle("包内文件")
        Card(modifier = Modifier.fillMaxWidth().height(430.dp)) {
            Column(Modifier.fillMaxSize()) {
                // 导航行
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Button(
                        onClick = {
                            val dir = state.currentDir
                            if (dir.isNotEmpty()) state.currentDir = dir.substringBeforeLast('/', "")
                        },
                        enabled = state.currentDir.isNotEmpty(),
                    ) { Text("↑ 上级目录") }
                    Spacer(Modifier.width(10.dp))
                    Text(
                        text = if (state.currentDir.isEmpty()) "/" else "/${state.currentDir}",
                        fontSize = 13.sp,
                        color = C.textSub,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                }
                // 树 + 列表
                Row(Modifier.fillMaxSize()) {
                    DirTree(state, Modifier.weight(0.42f).fillMaxSize())
                    Box(Modifier.width(1.dp).fillMaxSize().background(C.divider))
                    FileList(state, Modifier.weight(0.58f).fillMaxSize())
                }
                // 信息栏
                Box(
                    Modifier.fillMaxWidth().height(40.dp)
                        .background(C.surface)
                        .padding(horizontal = 12.dp),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    Text(state.fileInfo, fontSize = 12.sp, color = C.textSub, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
            }
        }

        // ===== 操作卡片 =====
        SectionTitle("操作")
        Card(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Button(
                    onClick = { syncBack(state, scope) },
                    enabled = state.cacheReady && !state.busy,
                ) { Text("同步修改回 VPK") }
                Spacer(Modifier.width(10.dp))
                Button(
                    onClick = { state.cacheDir?.let { openWithSystem(it.absolutePath) } },
                    enabled = state.cacheDir != null,
                ) { Text("打开缓存目录") }
                Spacer(Modifier.width(12.dp))
                Text(state.status, fontSize = 12.sp, color = C.textSub, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            }
        }

        // ===== 进度 =====
        Spacer(Modifier.height(10.dp))
        LinearProgressIndicator(
            progress = if (state.progressTotal <= 0) 0f else state.progress / state.progressTotal,
            modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)),
        )
        Text(state.status, fontSize = 12.sp, color = C.textSub, modifier = Modifier.padding(top = 4.dp, bottom = 10.dp))
    }
}

// ============ 目录树（左） ============

@Composable
private fun DirTree(state: AppState, modifier: Modifier) {
    val pkg = state.pkg ?: return
    val rows = remember(pkg, state.expandedDirs) { buildDirRows(pkg, state.expandedDirs) }
    LazyColumn(modifier = modifier) {
        items(rows) { row ->
            val full = row.first
            val depth = row.second
            val expanded = full in state.expandedDirs
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable {
                        state.expandedDirs = if (expanded) state.expandedDirs - full else state.expandedDirs + full
                        state.currentDir = full
                    }
                    .padding(start = (10 + depth * 14).dp, end = 6.dp, top = 7.dp, bottom = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(if (expanded) "▾" else "▸", fontSize = 11.sp, color = C.textSub, modifier = Modifier.width(14.dp))
                Text("📁", fontSize = 13.sp)
                Spacer(Modifier.width(6.dp))
                Text(full.substringAfterLast('/'), fontSize = 13.sp, color = if (full == state.currentDir) C.primary else C.textMain, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

private fun buildDirRows(pkg: VpkPackage, expanded: Set<String>): List<Pair<String, Int>> {
    val out = mutableListOf<Pair<String, Int>>()
    fun walk(prefix: String, depth: Int) {
        val subs = pkg.entries.mapNotNull { e ->
            val d = e.directory
            if (d == " ") return@mapNotNull null
            if (prefix.isEmpty()) {
                if (!d.contains('/')) d else null
            } else {
                if (d.startsWith("$prefix/") && !d.removePrefix("$prefix/").contains('/')) d.removePrefix("$prefix/") else null
            }
        }.distinct().sorted()
        for (s in subs) {
            val full = if (prefix.isEmpty()) s else "$prefix/$s"
            out.add(full to depth)
            if (full in expanded) walk(full, depth + 1)
        }
    }
    walk("", 0)
    return out
}

// ============ 文件列表（右） ============

@Composable
private fun FileList(state: AppState, modifier: Modifier) {
    val pkg = state.pkg ?: return
    val prefix = if (state.currentDir.isEmpty()) "" else state.currentDir + "/"
    val subDirs = remember(pkg, state.currentDir) {
        pkg.entries.mapNotNull { e ->
            val d = e.directory
            if (d == " ") return@mapNotNull null
            if (prefix.isEmpty()) {
                if (!d.contains('/')) d else null
            } else {
                if (d.startsWith(prefix) && !d.removePrefix(prefix).contains('/')) d.removePrefix(prefix) else null
            }
        }.distinct().sorted()
    }
    val files = remember(pkg, state.currentDir) {
        pkg.entries.filter { e ->
            val rel = e.fullName
            if (prefix.isEmpty()) !rel.contains('/') else rel.startsWith(prefix) && !rel.removePrefix(prefix).contains('/')
        }.sortedBy { it.fullName }
    }
    LazyColumn(modifier = modifier) {
        items(subDirs) { d ->
            val full = prefix + d
            Row(
                modifier = Modifier.fillMaxWidth()
                    .clickable { state.currentDir = full }
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("📁", fontSize = 14.sp)
                Spacer(Modifier.width(8.dp))
                Text(d, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = C.primary, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                Text("文件夹", fontSize = 11.sp, color = C.textSub)
            }
        }
        items(files) { e ->
            val sel = state.selectedRel == e.fullName
            Row(
                modifier = Modifier.fillMaxWidth()
                    .background(if (sel) C.primaryLight else Color.Transparent)
                    .clickable {
                        state.selectedRel = e.fullName
                        state.fileInfo = "文件: ${e.fullName}  大小: ${formatSize(e.totalLength)}  CRC32: 0x${e.crc32.toString(16).uppercase()}"
                    }
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("📄", fontSize = 14.sp)
                Spacer(Modifier.width(8.dp))
                Text(e.fullName.substringAfterLast('/'), fontSize = 13.sp, color = C.textMain, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                Text(formatSize(e.totalLength), fontSize = 11.sp, color = C.textSub)
            }
        }
    }
}

fun formatSize(bytes: Long): String {
    if (bytes < 1024) return "$bytes B"
    var v = bytes.toDouble()
    val units = arrayOf("B", "KB", "MB", "GB", "TB")
    var u = 0
    while (v >= 1024 && u < units.size - 1) { v /= 1024; u++ }
    return String.format("%.1f %s", v, units[u])
}

// ============ 动作 ============

fun openVpk(state: AppState, scope: CoroutineScope, path: String) {
    if (state.busy) return
    state.busy = true
    state.status = "正在打开并解压到缓存..."
    scope.launch {
        val result = withContext(Dispatchers.IO) {
            try {
                val p = VpkPackage().apply { read(path) }
                val cache = state.cacheDirFor(path)
                val flag = File(cache, ".complete")
                val fresh = !(cache.exists() && flag.exists())
                if (fresh) {
                    if (cache.exists()) cache.deleteRecursively()
                    cache.mkdirs()
                    p.extractAll(cache.absolutePath, false) { _, _, _ -> }
                    flag.writeText(p.entries.size.toString())
                }
                Triple(p, cache, fresh)
            } catch (e: Exception) {
                null
            }
        }
        if (result == null) {
            state.status = "打开失败"
            state.busy = false
            return@launch
        }
        val (p, cache, fresh) = result
        state.pkg = p
        state.vpkPath = path
        state.cacheDir = cache
        state.cacheReady = true
        state.currentDir = ""
        state.selectedRel = null
        state.fileInfo = ""
        state.destDir = if (state.destDir.isEmpty()) File(cache, "_导出").absolutePath else state.destDir
        state.status = "已打开 ${File(path).name} · ${p.entries.size} 个文件 · ${if (fresh) "缓存已生成" else "缓存已存在"}"
        state.busy = false
    }
}

fun extractFiles(state: AppState, scope: CoroutineScope, selectedOnly: Boolean) {
    val pkg = state.pkg ?: return
    val dest = state.destDir
    if (dest.isEmpty()) { state.status = "请先选择解压目标文件夹"; return }
    val list = if (selectedOnly) {
        val sel = state.selectedRel ?: return
        pkg.entries.filter { it.fullName == sel }
    } else pkg.entries
    if (list.isEmpty()) return
    state.busy = true
    state.status = "正在解压 ${list.size} 个文件..."
    state.progress = 0f
    state.progressTotal = list.size
    scope.launch {
        try {
            withContext(Dispatchers.IO) {
                list.forEachIndexed { i, e ->
                    val data = pkg.readEntryData(e, false)
                    val out = File(dest, e.fullName.replace('/', File.separatorChar))
                    out.parentFile?.mkdirs()
                    out.writeBytes(data)
                    state.progress = (i + 1).toFloat()
                }
            }
            state.status = "解压完成 → $dest"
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
        val modified = withContext(Dispatchers.IO) {
            val list = mutableListOf<VpkEntry>()
            for (e in pkg.entries) {
                val f = File(cache, e.fullName.replace('/', File.separatorChar))
                if (f.exists()) {
                    if (f.length() == e.totalLength) {
                        val a = f.readBytes()
                        val b = pkg.readEntryData(e, false)
                        if (a.contentEquals(b)) continue
                    }
                    list.add(e)
                }
            }
            list
        }
        state.busy = false
        if (modified.isEmpty()) {
            state.status = "没有发现被修改的文件"
            return@launch
        }
        state.pendingSync = modified
        state.showSyncConfirm = true
    }
}

fun doSyncWrite(state: AppState, scope: CoroutineScope) {
    val modified = state.pendingSync ?: return
    val pkg = state.pkg ?: return
    val cache = state.cacheDir ?: return
    state.showSyncConfirm = false
    state.pendingSync = null
    state.busy = true
    state.status = "正在写回 VPK..."
    scope.launch {
        try {
            withContext(Dispatchers.IO) {
                for (e in modified) {
                    val f = File(cache, e.fullName.replace('/', File.separatorChar))
                    pkg.replaceEntryData(e, f.readBytes())
                }
                pkg.saveTo(pkg.filePath) { c, t, _ -> state.progress = c.toFloat(); state.progressTotal = t }
            }
            state.status = "已同步 ${modified.size} 个文件回 VPK ✓"
        } catch (e: Exception) {
            state.status = "同步失败: ${e.message}"
        } finally {
            state.busy = false
        }
    }
}
