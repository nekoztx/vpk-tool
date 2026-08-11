package vpktool

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.rememberWindowState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import top.yukonga.miuix.kmp.basic.Button
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextField
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.theme.lightColorScheme
import java.io.File
import java.nio.charset.Charset

/** 预览/编辑窗口宿主：state.previewTarget 非空时显示独立窗口。 */
@Composable
fun PreviewWindowHost(state: AppState) {
    val target = state.previewTarget ?: return
    Window(
        onCloseRequest = { state.previewTarget = null },
        title = "预览 / 编辑: ${target.relPath}",
        state = rememberWindowState(width = 840.dp, height = 640.dp),
    ) {
        MiuixTheme(colors = lightColorScheme()) {
            PreviewEditor(state, target)
        }
    }
}

@Composable
private fun PreviewEditor(state: AppState, target: PreviewTarget) {
    val scope = rememberCoroutineScope()
    var text by remember { mutableStateOf("") }
    var encoding by remember { mutableStateOf<Charset?>(null) }
    var status by remember { mutableStateOf("加载中...") }

    LaunchedEffect(target) {
        val result = withContext(Dispatchers.IO) {
            try {
                val f = File(target.cachePath)
                if (!f.exists()) null
                else {
                    val data = f.readBytes()
                    val enc = VpkPackage.detectEncoding(data)
                    enc.decode(java.nio.ByteBuffer.wrap(data)).toString() to enc
                }
            } catch (e: Exception) {
                null
            }
        }
        if (result == null) {
            status = "读取失败"
        } else {
            text = result.first
            encoding = result.second
            status = "编码: ${friendlyName(result.second)} · 可直接编辑"
        }
    }

    Column(Modifier.fillMaxSize().padding(12.dp)) {
        Card(Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(status, fontSize = 13.sp, color = C.textSub, modifier = Modifier.weight(1f))
                Button(onClick = { openWithSystem(target.cachePath) }) { Text("用系统程序打开") }
                Button(onClick = {
                    val enc = encoding ?: return@Button
                    File(target.cachePath).writeBytes(text.toByteArray(enc))
                    status = "已保存到缓存（${friendlyName(enc)}）"
                }) { Text("保存到缓存") }
                Button(onClick = {
                    val enc = encoding ?: return@Button
                    val data = text.toByteArray(enc)
                    File(target.cachePath).writeBytes(data)
                    status = "正在写回 VPK..."
                    scope.launch {
                        try {
                            withContext(Dispatchers.IO) {
                                val pkg = state.pkg ?: return@withContext
                                val e = pkg.entries.find { it.fullName == target.relPath } ?: return@withContext
                                pkg.replaceEntryData(e, data)
                                pkg.saveTo(pkg.filePath) { _, _, _ -> }
                            }
                            status = "已同步到 VPK ✓"
                        } catch (e: Exception) {
                            status = "同步失败: ${e.message}"
                        }
                    }
                }) { Text("保存并同步到 VPK") }
            }
        }
        Spacer(Modifier.width(0.dp))
        Card(Modifier.fillMaxSize().padding(top = 8.dp)) {
            TextField(
                value = text,
                onValueChange = {
                    text = it
                    status = "已修改，未保存（保持 ${encoding?.let { e -> friendlyName(e) } ?: ""} 编码）"
                },
                modifier = Modifier.fillMaxSize(),
                singleLine = false,
                maxLines = Int.MAX_VALUE,
                minLines = 10,
            )
        }
    }
}

private fun friendlyName(enc: Charset): String = when (enc.name().lowercase()) {
    "utf-8" -> "UTF-8"
    "utf-16le" -> "UTF-16 LE"
    "utf-16be" -> "UTF-16 BE"
    "gb2312" -> "GBK"
    "iso-8859-1" -> "Latin1"
    else -> enc.name()
}
