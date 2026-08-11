package vpktool

import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState

const val APP_VERSION = "5.5.0"

fun main() = application {
    Window(
        onCloseRequest = ::exitApplication,
        title = "VPK 合并工具 v$APP_VERSION",
        state = rememberWindowState(width = 1050.dp, height = 720.dp),
    ) {
        App()
    }
}
