package vpktool

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import top.yukonga.miuix.kmp.basic.SnackbarHostState
import java.io.File

enum class FileCategory(val label: String) {
    ALL("全部"),
    TEXT("文本"),
    AUDIO("音频"),
    IMAGE("图片"),
    MODEL("模型材质"),
    MODIFIED("已修改"),
}

enum class SortField(val label: String) {
    NAME("名称"),
    SIZE("大小"),
    TYPE("类型"),
}

/** 预览请求目标。 */
data class PreviewTarget(
    val relPath: String,
    val cachePath: String,
    val isImage: Boolean = false,
)

/** 封包预览文件条目。 */
data class PackPreviewItem(
    val relPath: String,
    val size: Long,
    val ext: String,
)

/** 全局应用状态（Compose 状态驱动 + 本地配置持久化）。 */
class AppState {
    private val initial = SettingsStore.load()

    var themeMode by mutableStateOf(initial.themeMode)
    var recentVpks by mutableStateOf(initial.recentVpks)
    var page by mutableIntStateOf(0)

    val snackbarHostState = SnackbarHostState()
    var isDraggingOver by mutableStateOf(false)

    // 解包与浏览
    var pkg: VpkPackage? by mutableStateOf(null)
    var vpkPath by mutableStateOf("")
    var currentDir by mutableStateOf("")
    var expandedDirs by mutableStateOf<Set<String>>(emptySet())
    var cacheDir by mutableStateOf<File?>(null)
    var cacheReady by mutableStateOf(false)
    var selectedRel by mutableStateOf<String?>(null)
    var selectedSubDir by mutableStateOf<String?>(null)
    var fileInfo by mutableStateOf("")
    var destDir by mutableStateOf(initial.lastDestDir)
    var searchQuery by mutableStateOf("")
    var filterCategory by mutableStateOf(FileCategory.ALL)
    var sortField by mutableStateOf(SortField.NAME)
    var sortAsc by mutableStateOf(true)
    var treeVersion by mutableIntStateOf(0)

    // 缓存变更追踪
    var modifiedPaths by mutableStateOf<Set<String>>(emptySet())
    var addedCacheFiles by mutableStateOf<List<Pair<String, File>>>(emptyList())

    // 封包
    var srcDir by mutableStateOf(initial.lastSrcDir)
    var outVpk by mutableStateOf(initial.lastOutVpk)
    var packIgnoreJunk by mutableStateOf(initial.packIgnoreJunk)
    var packUseGbk by mutableStateOf(initial.packUseGbk)
    var packAutoOpen by mutableStateOf(initial.packAutoOpen)
    var packPreviewItems by mutableStateOf<List<PackPreviewItem>>(emptyList())
    var packTotalBytes by mutableLongStateOf(0L)
    var packExtStats by mutableStateOf<List<Pair<String, Int>>>(emptyList())
    var packScanning by mutableStateOf(false)
    var packSearchQuery by mutableStateOf("")
    var packScanError by mutableStateOf<String?>(null)

    // 预览/编辑
    var editorFontSize by mutableIntStateOf(initial.editorFontSize)
    var previewTarget by mutableStateOf<PreviewTarget?>(null)

    // 通用与对话框
    var status by mutableStateOf("就绪 · 可直接拖入 .vpk 文件或待封包文件夹")
    var busy by mutableStateOf(false)
    var progress by mutableFloatStateOf(0f)
    var progressTotal by mutableIntStateOf(0)
    var showAbout by mutableStateOf(false)

    var pendingSyncDiff by mutableStateOf<CacheDiff?>(null)
    var includeAddedInSync by mutableStateOf(true)
    var showSyncConfirm by mutableStateOf(false)
    var crcReport by mutableStateOf<CrcCheckResult?>(null)
    var pendingDeleteRel by mutableStateOf<String?>(null)

    val isDirVpk: Boolean get() = pkg?.isDirVpk == true
    val pendingChangeCount: Int
        get() = modifiedPaths.size + addedCacheFiles.size +
            (pkg?.entries?.count { it.pendingData != null } ?: 0)

    fun saveSettings() {
        SettingsStore.save(
            SettingsStore.Snapshot(
                themeMode = themeMode,
                recentVpks = recentVpks,
                lastDestDir = destDir,
                lastSrcDir = srcDir,
                lastOutVpk = outVpk,
                packIgnoreJunk = packIgnoreJunk,
                packUseGbk = packUseGbk,
                packAutoOpen = packAutoOpen,
                editorFontSize = editorFontSize,
            )
        )
    }

    fun recordRecentVpk(path: String) {
        val abs = File(path).absolutePath
        recentVpks = (listOf(abs) + recentVpks.filterNot { it.equals(abs, ignoreCase = true) }).take(8)
        saveSettings()
    }

    fun removeRecentVpk(path: String) {
        recentVpks = recentVpks.filterNot { it.equals(path, ignoreCase = true) }
        saveSettings()
    }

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
