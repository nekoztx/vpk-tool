package vpktool

import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.util.Properties

enum class ThemeMode(val label: String) {
    SYSTEM("跟随系统"),
    LIGHT("浅色模式"),
    DARK("深色模式");

    fun next(): ThemeMode = when (this) {
        SYSTEM -> LIGHT
        LIGHT -> DARK
        DARK -> SYSTEM
    }
}

/**
 * 轻量本地配置持久化（保存在 %LOCALAPPDATA%/VPKTool/settings.properties）。
 */
object SettingsStore {
    private const val MAX_RECENT = 8

    private fun configFile(): File {
        val appData = System.getenv("LOCALAPPDATA")
            ?: File(System.getProperty("user.home"), "AppData/Local").absolutePath
        return File(File(appData, "VPKTool"), "settings.properties")
    }

    data class Snapshot(
        val themeMode: ThemeMode = ThemeMode.SYSTEM,
        val recentVpks: List<String> = emptyList(),
        val lastDestDir: String = "",
        val lastSrcDir: String = "",
        val lastOutVpk: String = "",
        val packIgnoreJunk: Boolean = true,
        val packUseGbk: Boolean = false,
        val packAutoOpen: Boolean = false,
        val editorFontSize: Int = 14,
    )

    fun load(): Snapshot {
        val file = configFile()
        if (!file.exists()) return Snapshot()
        return try {
            val props = Properties()
            FileInputStream(file).use { fis ->
                InputStreamReader(fis, Charsets.UTF_8).use { props.load(it) }
            }
            val theme = props.getProperty("themeMode")
                ?.let { runCatching { ThemeMode.valueOf(it) }.getOrNull() }
                ?: ThemeMode.SYSTEM
            val recent = props.getProperty("recentVpks", "")
                .split('|')
                .map { it.trim() }
                .filter { it.isNotEmpty() }
                .distinct()
                .take(MAX_RECENT)
            Snapshot(
                themeMode = theme,
                recentVpks = recent,
                lastDestDir = props.getProperty("lastDestDir", ""),
                lastSrcDir = props.getProperty("lastSrcDir", ""),
                lastOutVpk = props.getProperty("lastOutVpk", ""),
                packIgnoreJunk = props.getProperty("packIgnoreJunk", "true").toBoolean(),
                packUseGbk = props.getProperty("packUseGbk", "false").toBoolean(),
                packAutoOpen = props.getProperty("packAutoOpen", "false").toBoolean(),
                editorFontSize = props.getProperty("editorFontSize", "14").toIntOrNull()?.coerceIn(11, 26) ?: 14,
            )
        } catch (_: Exception) {
            Snapshot()
        }
    }

    fun save(snapshot: Snapshot) {
        try {
            val file = configFile()
            file.parentFile?.mkdirs()
            val props = Properties().apply {
                setProperty("themeMode", snapshot.themeMode.name)
                setProperty("recentVpks", snapshot.recentVpks.take(MAX_RECENT).joinToString("|"))
                setProperty("lastDestDir", snapshot.lastDestDir)
                setProperty("lastSrcDir", snapshot.lastSrcDir)
                setProperty("lastOutVpk", snapshot.lastOutVpk)
                setProperty("packIgnoreJunk", snapshot.packIgnoreJunk.toString())
                setProperty("packUseGbk", snapshot.packUseGbk.toString())
                setProperty("packAutoOpen", snapshot.packAutoOpen.toString())
                setProperty("editorFontSize", snapshot.editorFontSize.toString())
            }
            FileOutputStream(file).use { fos ->
                OutputStreamWriter(fos, Charsets.UTF_8).use {
                    props.store(it, "VPK Tool Settings")
                }
            }
        } catch (_: Exception) {
            // 配置写入失败不影响主流程
        }
    }
}
