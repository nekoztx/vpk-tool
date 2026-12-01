package vpktool

import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.awt.Dimension
import java.awt.datatransfer.DataFlavor
import java.awt.dnd.DnDConstants
import java.awt.dnd.DropTarget
import java.awt.dnd.DropTargetAdapter
import java.awt.dnd.DropTargetDragEvent
import java.awt.dnd.DropTargetDropEvent
import java.awt.dnd.DropTargetEvent
import java.io.File

const val APP_VERSION = "5.6.0"

fun main() = application {
    val state = remember { AppState() }
    val scope = rememberCoroutineScope()
    val appIcon = remember { createAppIconPainter() }

    Window(
        onCloseRequest = {
            state.saveSettings()
            exitApplication()
        },
        title = "VPK 合并工具 v$APP_VERSION",
        icon = appIcon,
        state = rememberWindowState(width = 1140.dp, height = 780.dp),
    ) {
        LaunchedEffect(window) {
            window.minimumSize = Dimension(920, 640)
            DropTarget(
                window,
                DnDConstants.ACTION_COPY,
                object : DropTargetAdapter() {
                    override fun dragEnter(dtde: DropTargetDragEvent) {
                        if (dtde.isDataFlavorSupported(DataFlavor.javaFileListFlavor)) {
                            dtde.acceptDrag(DnDConstants.ACTION_COPY)
                            scope.launch(Dispatchers.Main) { state.isDraggingOver = true }
                        } else {
                            dtde.rejectDrag()
                        }
                    }

                    override fun dragExit(dte: DropTargetEvent) {
                        scope.launch(Dispatchers.Main) { state.isDraggingOver = false }
                    }

                    override fun drop(dtde: DropTargetDropEvent) {
                        scope.launch(Dispatchers.Main) { state.isDraggingOver = false }
                        if (!dtde.isDataFlavorSupported(DataFlavor.javaFileListFlavor)) {
                            dtde.rejectDrop()
                            return
                        }
                        dtde.acceptDrop(DnDConstants.ACTION_COPY)
                        try {
                            @Suppress("UNCHECKED_CAST")
                            val files = dtde.transferable.getTransferData(DataFlavor.javaFileListFlavor) as? List<File>
                            val first = files?.firstOrNull()
                            dtde.dropComplete(first != null)
                            if (first != null) {
                                scope.launch(Dispatchers.Main) {
                                    handleDroppedFile(state, scope, first)
                                }
                            }
                        } catch (_: Exception) {
                            dtde.dropComplete(false)
                        }
                    }
                },
                true,
            )
        }

        App(state)
    }
}

private fun handleDroppedFile(state: AppState, scope: kotlinx.coroutines.CoroutineScope, file: File) {
    when {
        file.isFile && file.name.lowercase().endsWith(".vpk") -> {
            state.page = 0
            openVpk(state, scope, file.absolutePath)
        }
        file.isDirectory -> {
            state.page = 1
            state.srcDir = file.absolutePath
            if (state.outVpk.isBlank()) {
                state.outVpk = File(file.parentFile ?: file, "${file.name}.vpk").absolutePath
            }
            state.saveSettings()
            scope.launch {
                state.snackbarHostState.showSnackbar("已载入封包源文件夹: ${file.name}")
            }
        }
        else -> {
            scope.launch {
                state.snackbarHostState.showSnackbar("请拖入 .vpk 文件或文件夹")
            }
        }
    }
}
