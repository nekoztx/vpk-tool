package vpktool

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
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
import java.io.File

/** 封包页：文件夹 → VPK。 */
@Composable
fun PackPage(state: AppState) {
    val scope = rememberCoroutineScope()
    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 8.dp),
    ) {
        // ===== 输入卡片 =====
        Card(modifier = Modifier.fillMaxWidth()) {
            PreferenceRow(
                icon = "📦",
                title = "源文件夹",
                summary = "要打包的整个文件夹（递归）",
                right = {
                    TextField(
                        value = state.srcDir,
                        onValueChange = { state.srcDir = it },
                        label = "选择要封包的文件夹...",
                        modifier = Modifier.width(340.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                    Button(onClick = {
                        pickFolder("选择要封包的文件夹")?.let { state.srcDir = it }
                    }) { Text("浏览") }
                },
            )
            PreferenceDivider()
            PreferenceRow(
                icon = "🗜️",
                title = "输出 VPK",
                summary = "生成的 .vpk 文件路径",
                right = {
                    TextField(
                        value = state.outVpk,
                        onValueChange = { state.outVpk = it },
                        label = "如 test.vpk",
                        modifier = Modifier.width(340.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                    Button(onClick = {
                        val base = if (state.srcDir.isNotEmpty()) File(state.srcDir).name + ".vpk" else "package.vpk"
                        pickSaveFile(base)?.let { state.outVpk = it }
                    }) { Text("浏览") }
                },
            )
        }

        // ===== 内容预览 =====
        SectionTitle("内容预览")
        Card(modifier = Modifier.fillMaxWidth().height(320.dp)) {
            val summary = remember(state.srcDir) { packSummary(state.srcDir) }
            Column(Modifier.fillMaxSize().padding(14.dp)) {
                Text(summary, fontSize = 13.sp, color = C.textSub)
            }
        }

        // ===== 操作 =====
        Card(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(state.status, fontSize = 12.sp, color = C.textSub, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                Button(
                    onClick = { startPack(state, scope) },
                    enabled = state.srcDir.isNotEmpty() && state.outVpk.isNotEmpty() && !state.busy,
                ) { Text("开始封包") }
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

private fun packSummary(srcDir: String): String {
    val dir = File(srcDir)
    if (!dir.isDirectory()) return "（尚未选择源文件夹）"
    val files = dir.walkTopDown().filter { it.isFile }.toList()
    val total = files.sumOf { it.length() }
    val sb = StringBuilder("${files.size} 个文件，合计 ${formatSize(total)}\n")
    files.take(12).forEach { sb.append("  · ").append(dir.toPath().relativize(it.toPath()).toString().replace('\\', '/')).append('\n') }
    if (files.size > 12) sb.append("  · ...\n")
    return sb.toString()
}

fun startPack(state: AppState, scope: CoroutineScope) {
    val src = state.srcDir
    var out = state.outVpk
    if (!File(src).isDirectory) { state.status = "源文件夹不存在"; return }
    if (out.isEmpty()) { state.status = "请填写输出 VPK 路径"; return }
    if (!out.lowercase().endsWith(".vpk")) out += ".vpk"
    state.busy = true
    state.status = "正在封包..."
    state.progress = 0f
    state.progressTotal = 0
    scope.launch {
        try {
            withContext(Dispatchers.IO) {
                val p = VpkPackage()
                p.pack(src, out) { c, t, _ -> state.progress = c.toFloat(); state.progressTotal = t }
            }
            state.status = "封包完成 → $out（${formatSize(File(out).length())}）"
        } catch (e: Exception) {
            state.status = "封包失败: ${e.message}"
        } finally {
            state.busy = false
        }
    }
}
