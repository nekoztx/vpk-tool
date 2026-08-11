package vpktool

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.io.File

/** 预览请求目标。 */
data class PreviewTarget(val relPath: String, val cachePath: String)

/** 全局应用状态（Compose 状态驱动）。 */
class AppState {
    var page by mutableIntStateOf(0)

    // 解包
    var pkg: VpkPackage? by mutableStateOf(null)
    var vpkPath by mutableStateOf("")
    var currentDir by mutableStateOf("")
    var expandedDirs by mutableStateOf<Set<String>>(emptySet())
    var cacheDir by mutableStateOf<File?>(null)
    var cacheReady by mutableStateOf(false)
    var selectedRel by mutableStateOf<String?>(null)
    var fileInfo by mutableStateOf("")
    var destDir by mutableStateOf("")

    // 封包
    var srcDir by mutableStateOf("")
    var outVpk by mutableStateOf("")

    // 通用
    var status by mutableStateOf("就绪")
    var busy by mutableStateOf(false)
    var progress by mutableFloatStateOf(0f)
    var progressTotal by mutableIntStateOf(0)
    var previewTarget by mutableStateOf<PreviewTarget?>(null)
    var showAbout by mutableStateOf(false)

    // 同步确认
    var pendingSync by mutableStateOf<List<VpkEntry>?>(null)
    var showSyncConfirm by mutableStateOf(false)

    val isDirVpk: Boolean get() = pkg?.isDirVpk == true

    /** 缓存目录：%LOCALAPPDATA%/VPKTool/cache/&lt;名&gt;_&lt;哈希&gt; */
    fun cacheDirFor(vpkPath: String): File {
        val appData = System.getenv("LOCALAPPDATA")
            ?: File(System.getProperty("user.home"), "AppData/Local").absolutePath
        val root = File(appData, "VPKTool/cache")
        val base = File(vpkPath).name
        val name = base.substringBeforeLast('.', base).replace(Regex("[\\\\/:*?\"<>|]"), "_")
        var h = 2166136261L
        vpkPath.lowercase().forEach { c -> h = (h xor c.code.toLong()) * 16777619L }
        val hex = (h and 0xFFFFFFFFL).toString(16).uppercase().padStart(8, '0')
        return File(root, name + "_" + hex)
    }
}
