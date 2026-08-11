package vpktool

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.TabRow
import top.yukonga.miuix.kmp.basic.TopAppBar
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.extended.More
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.theme.lightColorScheme

@Composable
fun App() {
    MiuixTheme(colors = lightColorScheme()) {
        val state = remember { AppState() }
        val scope = rememberCoroutineScope()
        var page by remember { mutableIntStateOf(0) }
        Scaffold(
            topBar = {
                Column {
                    TopAppBar(
                        title = "VPK 合并工具",
                        subtitle = "Valve VPK 封包 / 解包 / 预览编辑 · v$APP_VERSION",
                        actions = {
                            IconButton(onClick = { state.showAbout = true }) {
                                Icon(MiuixIcons.More, "更多")
                            }
                        }
                    )
                    TabRow(
                        tabs = listOf("解包 · 预览编辑", "封包 · 文件夹转 VPK"),
                        selectedTabIndex = page,
                        onTabSelected = { page = it },
                    )
                }
            }
        ) { padding ->
            Box(Modifier.fillMaxSize().padding(padding)) {
                when (page) {
                    0 -> ExtractPage(state)
                    else -> PackPage(state)
                }
            }
        }

        // 同步确认对话框
        if (state.showSyncConfirm) {
            val count = state.pendingSync?.size ?: 0
            ConfirmDialog(
                title = "同步修改回 VPK",
                message = "检测到 $count 个文件在缓存中被修改。\n\n" +
                    "确认把这些修改写回 VPK 吗？\n（会重建整个 VPK，建议先备份）",
                confirmText = "写回",
                onConfirm = { doSyncWrite(state, scope) },
                onDismiss = { state.showSyncConfirm = false; state.pendingSync = null },
            )
        }

        // 关于对话框
        if (state.showAbout) {
            ConfirmDialog(
                title = "关于 VPK 合并工具",
                message = "版本 v$APP_VERSION\n\n" +
                    "· 打开/拖入 .vpk 自动解压缓存，双击预览编辑\n" +
                    "· 自动识别文本编码（UTF-8 / GBK），中文不乱码\n" +
                    "· 修改后一键同步写回 VPK\n" +
                    "· 支持 VPK 版本 1 / 2，多分卷自动关联\n\n" +
                    "界面基于 Miuix（小米官方开源组件库）",
                confirmText = "知道了",
                onConfirm = { state.showAbout = false },
                onDismiss = { state.showAbout = false },
            )
        }

        // 预览/编辑窗口
        PreviewWindowHost(state)
    }
}
