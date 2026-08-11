package vpktool

import java.io.EOFException
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.RandomAccessFile
import java.nio.charset.Charset
import java.util.zip.CRC32

/** VPK 中的一个文件条目。 */
class VpkEntry(
    var extension: String = "",
    var directory: String = "",
    var fileName: String = "",
    var crc32: Long = 0,
    var preloadBytes: Int = 0,
    var archiveIndex: Int = VpkPackage.ARCHIVE_EMBEDDED,
    var offset: Long = 0,
    var length: Long = 0,
    var preloadDataOffset: Long = -1,
    var sourcePath: String = "",
    var pendingData: ByteArray? = null,
) {
    /** VPK 内完整逻辑路径，如 materials/test/hello.txt */
    val fullName: String
        get() {
            val dir = if (directory == " " || directory.isEmpty()) "" else directory.replace('\\', '/').trim('/')
            val ext = if (extension == " " || extension.isEmpty()) "" else extension
            val name = if (dir.isNotEmpty()) "$dir/$fileName" else fileName
            return if (ext.isNotEmpty()) "$name.$ext" else name
        }

    val isEmbedded: Boolean get() = archiveIndex == VpkPackage.ARCHIVE_EMBEDDED
    val totalLength: Long get() = preloadBytes.toLong() + length
}

/** Valve VPK 包读取/写入/重建。支持版本 1/2 读取（含多分卷），版本 1 写入。 */
class VpkPackage {
    var version: Long = 1
    var treeSize: Long = 0
    var filePath: String = ""
    val entries = mutableListOf<VpkEntry>()
    val chunkFiles = mutableMapOf<Int, String>()
    private var headerSize = 12
    var isDirVpk: Boolean = false

    companion object {
        const val SIGNATURE: UInt = 0x55AA1234u
        const val ARCHIVE_EMBEDDED = 0x7FFF
        const val MAX_FILE_SIZE = 0xFFFFFFFFL

        fun crc32(data: ByteArray): Long {
            val c = CRC32()
            c.update(data)
            return c.value
        }

        fun crc32File(path: String): Long {
            val c = CRC32()
            FileInputStream(path).use { input ->
                val buf = ByteArray(1 shl 20)
                while (true) {
                    val n = input.read(buf)
                    if (n < 0) break
                    c.update(buf, 0, n)
                }
            }
            return c.value
        }

        /** 检测文本编码：BOM → 严格 UTF-8 → GBK → Latin1。中文不乱码。 */
        fun detectEncoding(data: ByteArray): Charset {
            if (data.size >= 3 && data[0] == 0xEF.toByte() && data[1] == 0xBB.toByte() && data[2] == 0xBF.toByte())
                return Charsets.UTF_8
            if (data.size >= 2 && data[0] == 0xFF.toByte() && data[1] == 0xFE.toByte())
                return Charsets.UTF_16LE
            if (data.size >= 2 && data[0] == 0xFE.toByte() && data[1] == 0xFF.toByte())
                return Charsets.UTF_16BE
            // 严格 UTF-8
            try {
                val decoder = Charsets.UTF_8.newDecoder()
                    .onMalformedInput(java.nio.charset.CodingErrorAction.REPORT)
                    .onUnmappableCharacter(java.nio.charset.CodingErrorAction.REPORT)
                decoder.decode(java.nio.ByteBuffer.wrap(data))
                return Charsets.UTF_8
            } catch (_: java.nio.charset.CharacterCodingException) {
            }
            return try {
                Charset.forName("GBK")
            } catch (_: Exception) {
                Charsets.ISO_8859_1
            }
        }

        /** 粗略判断是否为二进制。 */
        fun looksBinary(data: ByteArray): Boolean {
            val sample = minOf(data.size, 4096)
            var bad = 0
            for (i in 0 until sample) {
                val b = data[i].toInt() and 0xFF
                if (b == 0) return true
                if (b < 9 || (b > 13 && b < 32)) bad++
            }
            return bad > sample / 10
        }
    }

    // ================= 读取 =================

    fun read(path: String) {
        val f = File(path)
        require(f.exists()) { "找不到文件: $path" }
        filePath = f.absolutePath
        isDirVpk = f.name.lowercase().endsWith("_dir.vpk")

        RandomAccessFile(f, "r").use { raf ->
            require(raf.length() >= 12) { "文件太小，不是有效的 VPK" }
            val sig = raf.readUInt32LE()
            require(sig == SIGNATURE.toLong()) { "不是有效的 VPK 文件（签名错误）" }
            version = raf.readUInt32LE()
            treeSize = raf.readUInt32LE()
            if (version == 2L) {
                headerSize = 28
                raf.readUInt32LE() // fileDataSectionSize
                raf.readUInt32LE() // archiveMD5SectionSize
                raf.readUInt32LE() // otherMD5SectionSize
                raf.readUInt32LE() // signatureSectionSize
            } else if (version == 1L) {
                headerSize = 12
            } else {
                throw IllegalArgumentException("不支持的 VPK 版本: $version（仅支持 1 和 2）")
            }

            val treeEnd = raf.filePointer + treeSize
            while (raf.filePointer < treeEnd) {
                val ext = readNullTerminated(raf)
                if (ext.isEmpty()) break
                while (raf.filePointer < treeEnd) {
                    val dir = readNullTerminated(raf)
                    if (dir.isEmpty()) break
                    while (raf.filePointer < treeEnd) {
                        val filename = readNullTerminated(raf)
                        if (filename.isEmpty()) break
                        val e = VpkEntry(extension = ext, directory = dir, fileName = filename)
                        e.crc32 = raf.readUInt32LE()
                        e.preloadBytes = raf.readUInt16LE()
                        e.archiveIndex = raf.readUInt16LE()
                        e.offset = raf.readUInt32LE()
                        e.length = raf.readUInt32LE()
                        val term = raf.readUInt16LE()
                        require(term == 0xFFFF) { "目录条目终止符异常: 0x${term.toString(16)}" }
                        if (e.preloadBytes > 0) {
                            e.preloadDataOffset = raf.filePointer
                            raf.skipBytes(e.preloadBytes)
                        }
                        entries.add(e)
                    }
                }
            }
        }
        resolveChunks()
    }

    private fun resolveChunks() {
        val name = File(filePath).name
        val baseName = if (name.lowercase().endsWith("_dir.vpk")) name.removeSuffix("_dir.vpk")
        else name.substringBeforeLast('.', name)
        val dir = File(filePath).parentFile ?: return
        entries.forEach { e ->
            if (e.isEmbedded) return@forEach
            if (chunkFiles.containsKey(e.archiveIndex)) return@forEach
            val chunk = File(dir, baseName + "_" + e.archiveIndex.toString().padStart(3, '0') + ".vpk")
            if (chunk.exists()) chunkFiles[e.archiveIndex] = chunk.absolutePath
        }
    }

    /** 读取某条目完整内容（preload + 分卷/嵌入数据），可选 CRC 校验。 */
    fun readEntryData(e: VpkEntry, verifyCrc: Boolean = true): ByteArray {
        return readEntryDataAt(e, e.archiveIndex, e.offset, verifyCrc)
    }

    private fun readEntryDataAt(e: VpkEntry, archiveIndex: Int, offset: Long, verifyCrc: Boolean): ByteArray {
        val pre = ByteArray(e.preloadBytes)
        if (e.preloadBytes > 0) {
            RandomAccessFile(filePath, "r").use { raf ->
                raf.seek(e.preloadDataOffset)
                raf.readFully(pre)
            }
        }
        val main = ByteArray(e.length.toInt())
        if (e.length > 0) {
            if (archiveIndex == ARCHIVE_EMBEDDED) {
                RandomAccessFile(filePath, "r").use { raf ->
                    raf.seek(headerSize.toLong() + treeSize + offset)
                    raf.readFully(main)
                }
            } else {
                val chunkPath = chunkFiles[archiveIndex]
                    ?: throw java.io.FileNotFoundException("缺少分卷文件 ${archiveIndex.toString().padStart(3, '0')}.vpk")
                RandomAccessFile(chunkPath, "r").use { raf ->
                    raf.seek(offset)
                    raf.readFully(main)
                }
            }
        }
        val result = ByteArray(pre.size + main.size)
        pre.copyInto(result, 0)
        main.copyInto(result, pre.size)
        if (verifyCrc) {
            val c = crc32(result)
            require(c == e.crc32) { "CRC32 校验失败: ${e.fullName}（期望 0x${e.crc32.toString(16)}，实际 0x${c.toString(16)}）" }
        }
        return result
    }

    /** 整包解压到目标目录。返回文件数。 */
    fun extractAll(destDir: String, verifyCrc: Boolean = false, progress: ((Int, Int, String) -> Unit)? = null): Int {
        val total = entries.size
        entries.forEachIndexed { i, e ->
            progress?.invoke(i + 1, total, e.fullName)
            val data = readEntryData(e, verifyCrc)
            val out = File(destDir, e.fullName.replace('/', File.separatorChar))
            out.parentFile?.mkdirs()
            FileOutputStream(out).use { it.write(data) }
        }
        return total
    }

    // ================= 写入（封包）=================

    fun pack(sourceDir: String, outputPath: String, progress: ((Int, Int, String) -> Unit)? = null) {
        val src = File(sourceDir)
        require(src.isDirectory) { "源文件夹不存在: $sourceDir" }
        val outFile = File(outputPath)

        // 第一遍：收集文件、算 CRC
        val collected = mutableListOf<VpkEntry>()
        val allFiles = src.walkTopDown().filter { it.isFile }.toList()
        allFiles.forEachIndexed { i, f ->
            val rel = src.toPath().relativize(f.toPath()).toString().replace('\\', '/')
            progress?.invoke(i + 1, allFiles.size, rel)
            require(f.length() <= MAX_FILE_SIZE) { "文件超过 4GB，无法封包: $rel" }
            val e = makeEntry(rel)
            e.sourcePath = f.absolutePath
            e.length = f.length()
            e.crc32 = crc32File(f.absolutePath)
            collected.add(e)
        }

        // 排序
        val sorted = collected.sortedWith(
            compareBy({ it.extension }, { it.directory }, { it.fileName })
        )

        // 分配偏移
        var totalData = 0L
        for (e in sorted) {
            e.offset = totalData
            totalData += e.length
        }

        val tree = buildTree(sorted)
        outFile.parentFile?.mkdirs()
        FileOutputStream(outFile).use { fos ->
            writeUInt32(fos, SIGNATURE)
            writeUInt32(fos, 1u)          // version 1
            writeUInt32(fos, tree.size.toUInt())
            fos.write(tree)
            sorted.forEachIndexed { i, e ->
                progress?.invoke(i + 1, sorted.size, e.fullName)
                FileInputStream(e.sourcePath).use { input -> input.copyTo(fos) }
            }
        }
        filePath = outFile.absolutePath
        treeSize = tree.size.toLong()
        version = 1
        headerSize = 12
        chunkFiles.clear()
        entries.clear()
        entries.addAll(sorted)
    }

    private fun makeEntry(rel: String): VpkEntry {
        val dirPart = rel.substringBeforeLast('/', "")
        val fileName = rel.substringAfterLast('/')
        val extPart = fileName.substringAfterLast('.', "")
        val basePart = if (extPart.isNotEmpty() && extPart.length < fileName.length)
            fileName.substring(0, fileName.length - extPart.length - 1) else fileName
        require(basePart.isNotEmpty()) { "VPK 无法表示以 . 开头的文件名（基名为空）: $rel" }
        return VpkEntry(
            extension = if (extPart.isEmpty()) " " else extPart,
            directory = if (dirPart.isEmpty()) " " else dirPart,
            fileName = basePart,
        )
    }

    private fun buildTree(sorted: List<VpkEntry>): ByteArray {
        val bos = java.io.ByteArrayOutputStream()
        var i = 0
        val n = sorted.size
        while (i < n) {
            val ext = sorted[i].extension
            writeNullString(bos, ext)
            while (i < n && sorted[i].extension == ext) {
                val dir = sorted[i].directory
                writeNullString(bos, dir)
                while (i < n && sorted[i].extension == ext && sorted[i].directory == dir) {
                    val e = sorted[i]
                    writeNullString(bos, e.fileName)
                    writeUInt32(bos, e.crc32.toUInt())
                    writeUInt16(bos, e.preloadBytes.toUShort())
                    writeUInt16(bos, e.archiveIndex.toUShort())
                    writeUInt32(bos, e.offset.toUInt())
                    writeUInt32(bos, e.length.toUInt())
                    writeUInt16(bos, 0xFFFFu)
                    i++
                }
                writeNullString(bos, "")
            }
            writeNullString(bos, "")
        }
        writeNullString(bos, "")
        return bos.toByteArray()
    }

    // ================= 修改并写回 =================

    fun replaceEntryData(e: VpkEntry, newData: ByteArray) {
        require(newData.size.toLong() <= MAX_FILE_SIZE) { "修改后的文件超过 4GB，无法写入 VPK。" }
        e.pendingData = newData
    }

    /** 重建保存当前包到 path（单文件 VPK v1，数据内嵌）。先写临时文件再替换。 */
    fun saveTo(path: String, progress: ((Int, Int, String) -> Unit)? = null) {
        val sorted = entries.sortedWith(compareBy({ it.extension }, { it.directory }, { it.fileName }))

        // 记录旧读取位置
        val oldArchive = IntArray(sorted.size)
        val oldOffset = LongArray(sorted.size)
        sorted.forEachIndexed { i, e ->
            oldArchive[i] = e.archiveIndex
            oldOffset[i] = e.offset
        }

        // 更新被修改条目的长度/CRC，分配新偏移
        var totalData = 0L
        sorted.forEachIndexed { i, e ->
            val pd = e.pendingData
            if (pd != null) {
                e.length = pd.size.toLong()
                e.preloadBytes = 0
                e.crc32 = crc32(pd)
            }
            e.archiveIndex = ARCHIVE_EMBEDDED
            e.offset = totalData
            totalData += e.length
        }

        val tree = buildTree(sorted)
        val tmp = File(path + ".tmp")
        FileOutputStream(tmp).use { fos ->
            writeUInt32(fos, SIGNATURE)
            writeUInt32(fos, 1u)
            writeUInt32(fos, tree.size.toUInt())
            fos.write(tree)
            sorted.forEachIndexed { i, e ->
                val data = e.pendingData ?: readEntryDataAt(e, oldArchive[i], oldOffset[i], false)
                fos.write(data)
                progress?.invoke(i + 1, sorted.size, e.fullName)
            }
        }
        File(path).delete()
        tmp.renameTo(File(path))
        treeSize = tree.size.toLong()
        version = 1
        headerSize = 12
        filePath = File(path).absolutePath
        chunkFiles.clear()
        isDirVpk = false
        entries.forEach { it.pendingData = null }
    }

    // ================= 底层 IO =================

    private fun RandomAccessFile.readUInt32LE(): Long {
        val b = ByteArray(4)
        readFully(b)
        return (b[0].toLong() and 0xFF) or ((b[1].toLong() and 0xFF) shl 8) or
            ((b[2].toLong() and 0xFF) shl 16) or ((b[3].toLong() and 0xFF) shl 24)
    }

    /** 小端读取 ushort（RandomAccessFile.readUnsignedShort 是大端，不能用）。 */
    private fun RandomAccessFile.readUInt16LE(): Int {
        val lo = readUnsignedByte()
        val hi = readUnsignedByte()
        return lo or (hi shl 8)
    }

    private fun readNullTerminated(raf: RandomAccessFile): String {
        val sb = StringBuilder()
        while (true) {
            val b = raf.readUnsignedByte()
            if (b == 0) break
            sb.append(b.toChar())
            if (raf.filePointer > raf.length()) throw EOFException("文件意外结束")
        }
        return sb.toString()
    }

    private fun writeNullString(bos: java.io.ByteArrayOutputStream, s: String) {
        bos.write(s.toByteArray(Charsets.US_ASCII))
        bos.write(0)
    }

    private fun writeUInt32(bos: java.io.ByteArrayOutputStream, v: UInt) {
        bos.write((v.toInt() ushr 0) and 0xFF)
        bos.write((v.toInt() ushr 8) and 0xFF)
        bos.write((v.toInt() ushr 16) and 0xFF)
        bos.write((v.toInt() ushr 24) and 0xFF)
    }

    private fun writeUInt16(bos: java.io.ByteArrayOutputStream, v: UShort) {
        bos.write(v.toInt() and 0xFF)
        bos.write((v.toInt() ushr 8) and 0xFF)
    }

    private fun writeUInt32(fos: FileOutputStream, v: UInt) {
        fos.write(intArrayOf((v.toInt() ushr 0) and 0xFF, (v.toInt() ushr 8) and 0xFF,
            (v.toInt() ushr 16) and 0xFF, (v.toInt() ushr 24) and 0xFF).map { it.toByte() }.toByteArray())
    }
}
