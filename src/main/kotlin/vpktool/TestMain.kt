package vpktool

import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.nio.charset.Charset
import java.security.MessageDigest

/** 核心库回环测试：封包 → 读取 → 解压 → 修改 → 增删 → preload → GBK路径 → 写回 → 验证。 */
fun main() {
    val base = File("build/testdata")
    if (base.exists()) base.deleteRecursively()
    base.mkdirs()
    val src = File(base, "src")
    val vpk = File(base, "out.vpk")
    val extract = File(base, "extract")
    var fail = 0

    // 准备测试数据
    File(src, "materials/test").mkdirs()
    File(src, "scripts/nested/deep").mkdirs()
    File(src, "media").mkdirs()
    File(src, ".git").mkdirs()
    File(src, ".git/config").writeText("ignored", Charsets.UTF_8)
    File(src, "Thumbs.db").writeBytes(byteArrayOf(1, 2, 3))
    File(src, ".gitignore").writeText("*.tmp", Charsets.UTF_8)
    File(src, "readme.txt").writeText("Hello VPK 合并工具!\n这是根目录文本。", Charsets.UTF_8)
    File(src, "materials/test/hello.txt").writeText("materials/test/hello.txt 内容 abc123", Charsets.UTF_8)
    File(src, "materials/test/data.bin").writeBytes(byteArrayOf(0, 1, 2, 3, 4, 5, 0xFE.toByte(), 0xFF.toByte(), 0, 10, 13, 32, 65))
    File(src, "scripts/game.txt").writeText("game data 123 456 789", Charsets.UTF_8)
    File(src, "scripts/nested/deep/leaf.txt").writeText("deep nested file", Charsets.UTF_8)
    File(src, "noext").writeText("文件没有扩展名", Charsets.UTF_8)
    File(src, "音频对应武器列表.txt").writeText("中文文件名测试", Charsets.UTF_8)
    val big = ByteArray(1024 * 1024)
    java.util.Random(12345).nextBytes(big)
    File(src, "media/big.bin").writeBytes(big)

    // 1) 封包（自动过滤垃圾文件 + 支持点文件和中文路径）
    println("== 封包 ==")
    val pkg = VpkPackage()
    pkg.pack(src.absolutePath, vpk.absolutePath, ignoreJunk = true)
    println("VPK 大小: ${vpk.length()} bytes")

    // 2) 读取 + CRC 校验
    println("== 读取 & CRC校验 ==")
    val pkg2 = VpkPackage().apply { read(vpk.absolutePath) }
    println("条目数=${pkg2.entries.size}（期望 9）")
    if (pkg2.entries.size != 9) fail++
    if (pkg2.entries.none { it.fullName == "音频对应武器列表.txt" }) {
        println("  [失败] 中文文件名未正确保留")
        fail++
    }
    if (pkg2.entries.none { it.fullName == ".gitignore" }) {
        println("  [失败] 点文件 .gitignore 未保留")
        fail++
    }
    if (pkg2.entries.any { it.fileName == "Thumbs" || it.directory.contains(".git") }) {
        println("  [失败] 垃圾文件未过滤")
        fail++
    }
    val crcResult = pkg2.verifyAllCrc()
    if (!crcResult.isAllPassed) {
        println("  [失败] 全包 CRC 校验未通过: ${crcResult.failed}")
        fail++
    }

    // 3) 解压 + 内容比对
    println("== 解压比对 ==")
    pkg2.extractAll(extract.absolutePath, verifyCrc = true)
    fun md5(f: File): String = MessageDigest.getInstance("MD5").digest(f.readBytes()).joinToString("") { "%02x".format(it) }
    val originals = src.walkTopDown().filter { it.isFile && !VpkPackage.isJunkFile(src, it) }.toList()
    var matched = 0
    for (f in originals) {
        val rel = src.toPath().relativize(f.toPath()).toString()
        val out = File(extract, rel)
        if (!out.exists()) { println("  [缺失] $rel"); fail++; continue }
        if (md5(f) == md5(out)) matched++ else { println("  [不匹配] $rel"); fail++ }
    }
    println("匹配 $matched/${originals.size}")
    if (matched != originals.size) fail++

    // 4) 缓存差异 + 修改/新增/删除 + 写回
    println("== 缓存差异 & 增删改写回 ==")
    val diffEmpty = pkg2.diffCache(extract)
    if (diffEmpty.modifiedEntries.isNotEmpty() || diffEmpty.addedFiles.isNotEmpty()) {
        println("  [失败] 未修改的缓存检测到差异: $diffEmpty")
        fail++
    }
    val newContent = "修改后的配置\nconvar 2 = true\n新加中文行"
    File(extract, "scripts/game.txt").writeText(newContent, Charsets.UTF_8)
    File(extract, "extra/new_file.txt").apply {
        parentFile.mkdirs()
        writeText("newly added file", Charsets.UTF_8)
    }
    val diff1 = pkg2.diffCache(extract)
    if (diff1.modifiedEntries.map { it.fullName } != listOf("scripts/game.txt") ||
        diff1.addedFiles.map { it.first } != listOf("extra/new_file.txt")
    ) {
        println("  [失败] 缓存差异检测结果异常: $diff1")
        fail++
    }

    pkg2.replaceEntryData(diff1.modifiedEntries.first(), newContent.toByteArray(Charsets.UTF_8))
    pkg2.addOrReplaceEntry("extra/new_file.txt", "newly added file".toByteArray(Charsets.UTF_8))
    pkg2.removeEntry(".gitignore")
    pkg2.saveTo(vpk.absolutePath)

    val pkg3 = VpkPackage().apply { read(vpk.absolutePath) }
    val crc3 = pkg3.verifyAllCrc()
    if (!crc3.isAllPassed) {
        println("  [失败] 写回后 CRC 校验失败: ${crc3.failed}")
        fail++
    }
    if (pkg3.entries.any { it.fullName == ".gitignore" }) {
        println("  [失败] 删除的条目仍存在")
        fail++
    }
    if (pkg3.entries.none { it.fullName == "extra/new_file.txt" }) {
        println("  [失败] 新增的条目未写入")
        fail++
    }
    val gameText = String(pkg3.readEntryData(pkg3.entries.find { it.fullName == "scripts/game.txt" }!!), Charsets.UTF_8)
    if (gameText != newContent) {
        println("  [失败] 修改内容不匹配")
        fail++
    }

    // 5) GBK 路径编码 VPK 解析 + 回写测试
    println("== GBK 路径 VPK 解析测试 ==")
    val gbkVpk = File(base, "gbk.vpk")
    val gbkNameBytes = "音频对应武器列表".toByteArray(Charset.forName("GBK"))
    val gbkContent = "gbk file body".toByteArray(Charsets.UTF_8)
    val gbkPreload = "PRE_".toByteArray(Charsets.US_ASCII)
    val gbkFull = gbkPreload + gbkContent
    writeSyntheticPreloadVpk(gbkVpk, gbkNameBytes, gbkPreload, gbkContent, VpkPackage.crc32(gbkFull))

    val pkgGbk = VpkPackage().apply { read(gbkVpk.absolutePath) }
    val gbkEntry = pkgGbk.entries.firstOrNull()
    println("GBK 解码条目名: ${gbkEntry?.fullName} (preload=${gbkEntry?.preloadBytes})")
    if (gbkEntry?.fullName != "音频对应武器列表.txt") {
        println("  [失败] GBK 中文文件名解码错误: ${gbkEntry?.fullName}")
        fail++
    }
    if (!pkgGbk.readEntryData(gbkEntry!!, verifyCrc = true).contentEquals(gbkFull)) {
        println("  [失败] preload 条目读取内容不匹配")
        fail++
    }
    // 测试包含 preloadBytes 的未修改条目在 saveTo() 后是否仍然完好（修复旧版 tree 损坏 bug）
    pkgGbk.addOrReplaceEntry("added.txt", "123".toByteArray())
    pkgGbk.saveTo(gbkVpk.absolutePath)
    val pkgGbkAfter = VpkPackage().apply { read(gbkVpk.absolutePath) }
    val afterEntry = pkgGbkAfter.entries.find { it.fullName == "音频对应武器列表.txt" }
    if (afterEntry == null || !pkgGbkAfter.readEntryData(afterEntry, verifyCrc = true).contentEquals(gbkFull)) {
        println("  [失败] preload 条目经过 saveTo 后损坏")
        fail++
    }

    // 6) 路径穿越防护
    println("== 路径穿越防护测试 ==")
    val traversalBlocked = try {
        VpkPackage.resolveSafeOutFile(extract, "../../evil.txt")
        false
    } catch (_: IllegalArgumentException) {
        true
    }
    if (!traversalBlocked) {
        println("  [失败] 未拦截路径穿越")
        fail++
    }

    // 7) 编码检测
    println("== 编码检测 ==")
    val gbk = "中文测试".toByteArray(Charset.forName("GBK"))
    val enc1 = VpkPackage.detectEncoding(gbk)
    println("GBK -> ${enc1.name()}")
    if (!enc1.name().equals("GBK", true) && !enc1.name().equals("gb2312", true)) fail++
    val enc2 = VpkPackage.detectEncoding("中文".toByteArray(Charsets.UTF_8))
    println("UTF-8 -> ${enc2.name()}")
    if (enc2.name() != "UTF-8") fail++

    println(if (fail == 0) "=== Kotlin 核心库测试全部通过 ===" else "=== 失败 $fail 项 ===")
    kotlin.system.exitProcess(if (fail == 0) 0 else 1)
}

/** 构造一个带 GBK 文件名和 inline preloadBytes 的 VPK v1 用于回归测试。 */
private fun writeSyntheticPreloadVpk(
    out: File,
    fileNameBytes: ByteArray,
    preloadBytes: ByteArray,
    mainBytes: ByteArray,
    crc: Long,
) {
    fun le32(v: Long): ByteArray = byteArrayOf(
        (v and 0xFF).toByte(),
        ((v ushr 8) and 0xFF).toByte(),
        ((v ushr 16) and 0xFF).toByte(),
        ((v ushr 24) and 0xFF).toByte(),
    )
    fun le16(v: Int): ByteArray = byteArrayOf((v and 0xFF).toByte(), ((v ushr 8) and 0xFF).toByte())

    val tree = ByteArrayOutputStream().apply {
        write("txt".toByteArray(Charsets.US_ASCII)); write(0)
        write(" ".toByteArray(Charsets.US_ASCII)); write(0)
        write(fileNameBytes); write(0)
        write(le32(crc))
        write(le16(preloadBytes.size))
        write(le16(VpkPackage.ARCHIVE_EMBEDDED))
        write(le32(0L))
        write(le32(mainBytes.size.toLong()))
        write(le16(0xFFFF))
        write(preloadBytes)
        write(0) // end files
        write(0) // end dirs
        write(0) // end exts
    }.toByteArray()

    FileOutputStream(out).use { fos ->
        fos.write(le32(VpkPackage.SIGNATURE.toLong()))
        fos.write(le32(1L))
        fos.write(le32(tree.size.toLong()))
        fos.write(tree)
        fos.write(mainBytes)
    }
}
