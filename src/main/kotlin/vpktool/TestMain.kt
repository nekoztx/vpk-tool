package vpktool

import java.io.File
import java.nio.charset.Charset
import java.security.MessageDigest

/** 核心库回环测试：封包 → 读取 → 解压 → 修改 → 写回 → 验证。 */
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
    File(src, "readme.txt").writeText("Hello VPK 合并工具!\n这是根目录文本。", Charsets.UTF_8)
    File(src, "materials/test/hello.txt").writeText("materials/test/hello.txt 内容 abc123", Charsets.UTF_8)
    File(src, "materials/test/data.bin").writeBytes(byteArrayOf(0, 1, 2, 3, 4, 5, 0xFE.toByte(), 0xFF.toByte(), 0, 10, 13, 32, 65))
    File(src, "scripts/game.txt").writeText("game data 123 456 789", Charsets.UTF_8)
    File(src, "scripts/nested/deep/leaf.txt").writeText("deep nested file", Charsets.UTF_8)
    File(src, "noext").writeText("文件没有扩展名", Charsets.UTF_8)
    val big = ByteArray(1024 * 1024)
    java.util.Random(12345).nextBytes(big)
    File(src, "media/big.bin").writeBytes(big)

    // 1) 封包
    println("== 封包 ==")
    val pkg = VpkPackage()
    pkg.pack(src.absolutePath, vpk.absolutePath)
    println("VPK 大小: ${vpk.length()} bytes")

    // 2) 读取
    println("== 读取 ==")
    val pkg2 = VpkPackage().apply { read(vpk.absolutePath) }
    println("条目数=${pkg2.entries.size}（期望 7）")
    if (pkg2.entries.size != 7) fail++
    pkg2.entries.forEach { println("  ${it.fullName}  len=${it.totalLength}  crc=0x${it.crc32.toString(16)}") }

    // 3) 解压 + 内容比对
    println("== 解压比对 ==")
    pkg2.extractAll(extract.absolutePath, verifyCrc = true)
    fun md5(f: File): String = MessageDigest.getInstance("MD5").digest(f.readBytes()).joinToString("") { "%02x".format(it) }
    val originals = src.walkTopDown().filter { it.isFile }.toList()
    var matched = 0
    for (f in originals) {
        val rel = src.toPath().relativize(f.toPath()).toString()
        val out = File(extract, rel)
        if (!out.exists()) { println("  [缺失] $rel"); fail++; continue }
        if (md5(f) == md5(out)) matched++ else { println("  [不匹配] $rel"); fail++ }
    }
    println("匹配 $matched/${originals.size}")
    if (matched != originals.size) fail++

    // 4) 修改 + 写回
    println("== 修改写回 ==")
    val target = pkg2.entries.find { it.fullName == "scripts/game.txt" }!!
    val newContent = "修改后的配置\nconvar 2 = true\n新加中文行"
    pkg2.replaceEntryData(target, newContent.toByteArray(Charsets.UTF_8))
    pkg2.saveTo(vpk.absolutePath)
    val pkg3 = VpkPackage().apply { read(vpk.absolutePath) }
    pkg3.entries.forEach { e ->
        val data = pkg3.readEntryData(e, verifyCrc = true) // 开启 CRC 校验
        val s = String(data, Charsets.UTF_8)
        println("  ${e.fullName}: [${s.take(30)}]")
        when (e.fullName) {
            "scripts/game.txt" -> if (s != newContent) fail++
            "readme.txt" -> if (!s.startsWith("Hello VPK")) fail++
            "media/big.bin" -> if (data.size != big.size) fail++
        }
    }

    // 5) 编码检测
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
