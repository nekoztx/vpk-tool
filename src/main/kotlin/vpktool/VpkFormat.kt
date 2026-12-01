package vpktool

import java.io.ByteArrayOutputStream
import java.io.EOFException
import java.io.File
import java.io.FileInputStream
import java.io.FileNotFoundException
import java.io.FileOutputStream
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.charset.Charset
import java.nio.charset.CodingErrorAction
import java.nio.file.Files
import java.nio.file.StandardCopyOption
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
    val totalLength: Long get() = pendingData?.size?.toLong() ?: (preloadBytes.toLong() + length)
}

/** 缓存差异比对结果。 */
data class CacheDiff(
    val modifiedEntries: List<VpkEntry>,
    val addedFiles: List<Pair<String, File>>,
)

/** CRC32 校验结果。 */
data class CrcCheckResult(
    val total: Int,
    val passed: Int,
    val failed: List<Pair<String, String>>,
) {
    val isAllPassed: Boolean get() = failed.isEmpty()
}

/** Valve VPK 包读取/写入/重建。支持版本 1/2 读取（含多分卷），版本 1 写入。 */
class VpkPackage {
    var version: Long = 1
    var treeSize: Long = 0
    var filePath: String = ""
    val entries = mutableListOf<VpkEntry>()
    val chunkFiles = mutableMapOf<Int, String>()
    val missingChunks = mutableSetOf<Int>()
    var treeCharset: Charset = Charsets.UTF_8
    var hasStructuralChanges: Boolean = false
    private var headerSize = 12
    var isDirVpk: Boolean = false

    companion object {
        const val SIGNATURE: UInt = 0x55AA1234u
        const val ARCHIVE_EMBEDDED = 0x7FFF
        const val MAX_FILE_SIZE = 0xFFFFFFFFL

        private val JUNK_FILE_NAMES = setOf("thumbs.db", ".ds_store", "desktop.ini")
        private val JUNK_DIR_NAMES = setOf(".git", ".svn", ".hg", "__macosx")

        fun gbkOrLatin1(): Charset = try {
            Charset.forName("GBK")
        } catch (_: Exception) {
            Charsets.ISO_8859_1
        }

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
            if (isValidUtf8(data)) return Charsets.UTF_8
            return gbkOrLatin1()
        }

        fun isValidUtf8(data: ByteArray): Boolean {
            return try {
                val decoder = Charsets.UTF_8.newDecoder()
                    .onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT)
                decoder.decode(ByteBuffer.wrap(data))
                true
            } catch (_: CharacterCodingException) {
                false
            }
        }

        /** 检测目录树路径字节集合的整体编码。 */
        fun detectTreeCharset(rawStrings: List<ByteArray>): Charset {
            for (bytes in rawStrings) {
                if (!isValidUtf8(bytes)) return gbkOrLatin1()
            }
            return Charsets.UTF_8
        }

        fun decodeString(bytes: ByteArray, preferred: Charset): String {
            if (bytes.isEmpty()) return ""
            return if (preferred == Charsets.UTF_8 && !isValidUtf8(bytes)) {
                String(bytes, gbkOrLatin1())
            } else {
                String(bytes, preferred)
            }
        }

        /** 粗略判断是否为二进制。 */
        fun looksBinary(data: ByteArray): Boolean {
            if (data.isEmpty()) return false
            if (data.size >= 2 &&
                ((data[0] == 0xFF.toByte() && data[1] == 0xFE.toByte()) ||
                    (data[0] == 0xFE.toByte() && data[1] == 0xFF.toByte()))
            ) {
                return false
            }
            val sample = minOf(data.size, 4096)
            var bad = 0
            for (i in 0 until sample) {
                val b = data[i].toInt() and 0xFF
                if (b == 0) return true
                if (b < 9 || (b > 13 && b < 32)) bad++
            }
            return bad > sample / 10
        }

        /** 防止路径穿越，确保目标文件位于 destRoot 内部。 */
        fun resolveSafeOutFile(destRoot: File, relPath: String): File {
            val cleanSegments = relPath.replace('\\', '/').split('/').filter { it.isNotEmpty() && it != "." }
            require(cleanSegments.isNotEmpty()) { "非法空路径: $relPath" }
            require(cleanSegments.none { it == ".." }) { "检测到非法路径穿越: $relPath" }
            val rootPath = destRoot.toPath().toAbsolutePath().normalize()
            var targetPath = rootPath
            for (seg in cleanSegments) {
                targetPath = targetPath.resolve(seg)
            }
            val normalized = targetPath.normalize()
            require(normalized.startsWith(rootPath)) { "目标路径越界: $relPath" }
            return normalized.toFile()
        }

        /** 将相对路径拆分为 VPK 的 (extension, directory, fileName)。 */
        fun makeEntry(rel: String): VpkEntry {
            val normalized = rel.replace('\\', '/').trim('/')
            require(normalized.isNotEmpty()) { "相对路径不能为空" }
            val dirPart = normalized.substringBeforeLast('/', "")
            val fileName = normalized.substringAfterLast('/')
            val lastDot = fileName.lastIndexOf('.')
            val hasExt = lastDot > 0 && lastDot < fileName.length - 1
            val extPart = if (hasExt) fileName.substring(lastDot + 1) else ""
            val basePart = if (hasExt) fileName.substring(0, lastDot) else fileName
            require(basePart.isNotEmpty()) { "VPK 无法表示文件名为空的条目: $rel" }
            return VpkEntry(
                extension = if (extPart.isEmpty()) " " else extPart,
                directory = if (dirPart.isEmpty()) " " else dirPart,
                fileName = basePart,
            )
        }

        fun isJunkFile(rootDir: File, file: File): Boolean {
            if (file.name.lowercase() in JUNK_FILE_NAMES) return true
            val rel = rootDir.toPath().relativize(file.toPath()).toString().replace('\\', '/')
            val parts = rel.split('/')
            return parts.dropLast(1).any { it.lowercase() in JUNK_DIR_NAMES }
        }
    }

    private data class RawEntry(
        val extBytes: ByteArray,
        val dirBytes: ByteArray,
        val nameBytes: ByteArray,
        val crc32: Long,
        val preloadBytes: Int,
        val archiveIndex: Int,
        val offset: Long,
        val length: Long,
        val preloadDataOffset: Long,
    )

    // ================= 读取 =================

    fun read(path: String) {
        val f = File(path)
        require(f.exists()) { "找不到文件: $path" }
        entries.clear()
        chunkFiles.clear()
        missingChunks.clear()
        hasStructuralChanges = false
        filePath = f.absolutePath
        isDirVpk = f.name.lowercase().endsWith("_dir.vpk")

        val rawList = mutableListOf<RawEntry>()
        val rawStrings = mutableListOf<ByteArray>()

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
                val extBytes = readNullTerminatedBytes(raf)
                if (extBytes.isEmpty()) break
                rawStrings.add(extBytes)
                while (raf.filePointer < treeEnd) {
                    val dirBytes = readNullTerminatedBytes(raf)
                    if (dirBytes.isEmpty()) break
                    rawStrings.add(dirBytes)
                    while (raf.filePointer < treeEnd) {
                        val nameBytes = readNullTerminatedBytes(raf)
                        if (nameBytes.isEmpty()) break
                        rawStrings.add(nameBytes)
                        val crc = raf.readUInt32LE()
                        val preload = raf.readUInt16LE()
                        val archiveIdx = raf.readUInt16LE()
                        val off = raf.readUInt32LE()
                        val len = raf.readUInt32LE()
                        val term = raf.readUInt16LE()
                        require(term == 0xFFFF) { "目录条目终止符异常: 0x${term.toString(16)}" }
                        val preloadOff = if (preload > 0) {
                            val ptr = raf.filePointer
                            raf.seek(ptr + preload)
                            ptr
                        } else -1L
                        rawList.add(
                            RawEntry(
                                extBytes = extBytes,
                                dirBytes = dirBytes,
                                nameBytes = nameBytes,
                                crc32 = crc,
                                preloadBytes = preload,
                                archiveIndex = archiveIdx,
                                offset = off,
                                length = len,
                                preloadDataOffset = preloadOff,
                            )
                        )
                    }
                }
            }
        }

        treeCharset = detectTreeCharset(rawStrings)
        for (raw in rawList) {
            entries.add(
                VpkEntry(
                    extension = decodeString(raw.extBytes, treeCharset),
                    directory = decodeString(raw.dirBytes, treeCharset),
                    fileName = decodeString(raw.nameBytes, treeCharset),
                    crc32 = raw.crc32,
                    preloadBytes = raw.preloadBytes,
                    archiveIndex = raw.archiveIndex,
                    offset = raw.offset,
                    length = raw.length,
                    preloadDataOffset = raw.preloadDataOffset,
                )
            )
        }
        resolveChunks()
    }

    private fun chunkBaseName(): String {
        val name = File(filePath).name
        return if (name.lowercase().endsWith("_dir.vpk")) name.dropLast(8)
        else name.substringBeforeLast('.', name)
    }

    private fun resolveChunks() {
        val baseName = chunkBaseName()
        val dir = File(filePath).parentFile ?: return
        entries.forEach { e ->
            if (e.isEmbedded) return@forEach
            if (chunkFiles.containsKey(e.archiveIndex) || e.archiveIndex in missingChunks) return@forEach
            val chunk = File(dir, baseName + "_" + e.archiveIndex.toString().padStart(3, '0') + ".vpk")
            if (chunk.exists()) {
                chunkFiles[e.archiveIndex] = chunk.absolutePath
            } else {
                missingChunks.add(e.archiveIndex)
            }
        }
    }

    fun missingChunkNames(): List<String> {
        if (missingChunks.isEmpty()) return emptyList()
        val baseName = chunkBaseName()
        return missingChunks.sorted().map { idx ->
            "${baseName}_${idx.toString().padStart(3, '0')}.vpk"
        }
    }

    fun totalDataSize(): Long = entries.sumOf { it.totalLength }

    /** 读取某条目完整内容（pendingData / preload + 分卷/嵌入数据），可选 CRC 校验。 */
    fun readEntryData(e: VpkEntry, verifyCrc: Boolean = true): ByteArray {
        e.pendingData?.let { pd ->
            if (verifyCrc) {
                val c = crc32(pd)
                require(c == e.crc32) { "CRC32 校验失败: ${e.fullName}（期望 0x${e.crc32.toString(16)}，实际 0x${c.toString(16)}）" }
            }
            return pd
        }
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
                    ?: throw FileNotFoundException("缺少分卷文件 ${chunkBaseName()}_${archiveIndex.toString().padStart(3, '0')}.vpk")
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
        val destRoot = File(destDir)
        destRoot.mkdirs()
        val total = entries.size
        entries.forEachIndexed { i, e ->
            progress?.invoke(i + 1, total, e.fullName)
            val data = readEntryData(e, verifyCrc)
            val out = resolveSafeOutFile(destRoot, e.fullName)
            out.parentFile?.mkdirs()
            FileOutputStream(out).use { it.write(data) }
        }
        return total
    }

    /** 校验包内所有条目的 CRC32。 */
    fun verifyAllCrc(progress: ((Int, Int, String) -> Unit)? = null): CrcCheckResult {
        val total = entries.size
        var passed = 0
        val failed = mutableListOf<Pair<String, String>>()
        entries.forEachIndexed { i, e ->
            progress?.invoke(i + 1, total, e.fullName)
            try {
                readEntryData(e, verifyCrc = true)
                passed++
            } catch (ex: Exception) {
                failed.add(e.fullName to (ex.message ?: "校验失败"))
            }
        }
        return CrcCheckResult(total = total, passed = passed, failed = failed)
    }

    // ================= 写入（封包）=================

    fun pack(
        sourceDir: String,
        outputPath: String,
        ignoreJunk: Boolean = true,
        pathCharset: Charset = Charsets.UTF_8,
        progress: ((Int, Int, String) -> Unit)? = null,
    ) {
        val src = File(sourceDir)
        require(src.isDirectory) { "源文件夹不存在: $sourceDir" }
        val outFile = File(outputPath)

        // 第一遍：收集文件、算 CRC
        val collected = mutableListOf<VpkEntry>()
        val allFiles = src.walkTopDown()
            .filter { it.isFile && (!ignoreJunk || !isJunkFile(src, it)) }
            .toList()
        require(allFiles.isNotEmpty()) { "源文件夹内没有可封包的文件" }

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

        // 分配偏移并校验 4GB 限制
        var totalData = 0L
        for (e in sorted) {
            e.offset = totalData
            totalData += e.length
        }
        require(totalData <= MAX_FILE_SIZE) { "待封包总数据超过 VPK 单文件 4GB 上限" }

        val effectiveCharset = resolveWritableCharset(sorted, pathCharset)
        val tree = buildTree(sorted, effectiveCharset)
        outFile.parentFile?.mkdirs()
        val tmpFile = File(outFile.absolutePath + ".tmp")
        try {
            FileOutputStream(tmpFile).use { fos ->
                writeUInt32(fos, SIGNATURE)
                writeUInt32(fos, 1u) // version 1
                writeUInt32(fos, tree.size.toUInt())
                fos.write(tree)
                sorted.forEachIndexed { i, e ->
                    progress?.invoke(i + 1, sorted.size, e.fullName)
                    FileInputStream(e.sourcePath).use { input -> input.copyTo(fos) }
                }
            }
            moveReplace(tmpFile, outFile)
        } catch (ex: Exception) {
            tmpFile.delete()
            throw ex
        }

        filePath = outFile.absolutePath
        treeSize = tree.size.toLong()
        treeCharset = effectiveCharset
        version = 1
        headerSize = 12
        isDirVpk = false
        hasStructuralChanges = false
        chunkFiles.clear()
        missingChunks.clear()
        entries.clear()
        entries.addAll(sorted)
    }

    private fun resolveWritableCharset(list: List<VpkEntry>, preferred: Charset): Charset {
        if (preferred == Charsets.UTF_8) return Charsets.UTF_8
        val encoder = preferred.newEncoder()
        val allEncodable = list.all { e ->
            encoder.canEncode(e.extension) && encoder.canEncode(e.directory) && encoder.canEncode(e.fileName)
        }
        return if (allEncodable) preferred else Charsets.UTF_8
    }

    private fun buildTree(sorted: List<VpkEntry>, charset: Charset): ByteArray {
        val bos = ByteArrayOutputStream()
        var i = 0
        val n = sorted.size
        while (i < n) {
            val ext = sorted[i].extension
            writeNullString(bos, ext, charset)
            while (i < n && sorted[i].extension == ext) {
                val dir = sorted[i].directory
                writeNullString(bos, dir, charset)
                while (i < n && sorted[i].extension == ext && sorted[i].directory == dir) {
                    val e = sorted[i]
                    writeNullString(bos, e.fileName, charset)
                    writeUInt32(bos, e.crc32.toUInt())
                    writeUInt16(bos, e.preloadBytes.toUShort())
                    writeUInt16(bos, e.archiveIndex.toUShort())
                    writeUInt32(bos, e.offset.toUInt())
                    writeUInt32(bos, e.length.toUInt())
                    writeUInt16(bos, 0xFFFFu)
                    i++
                }
                writeNullString(bos, "", charset)
            }
            writeNullString(bos, "", charset)
        }
        writeNullString(bos, "", charset)
        return bos.toByteArray()
    }

    // ================= 修改、增删、比对并写回 =================

    fun replaceEntryData(e: VpkEntry, newData: ByteArray) {
        require(newData.size.toLong() <= MAX_FILE_SIZE) { "修改后的文件超过 4GB，无法写入 VPK。" }
        e.pendingData = newData
        e.crc32 = crc32(newData)
    }

    /** 新增或替换指定相对路径的条目（暂存到 pendingData，需 saveTo 落盘）。 */
    fun addOrReplaceEntry(relPath: String, data: ByteArray): VpkEntry {
        require(data.size.toLong() <= MAX_FILE_SIZE) { "文件超过 4GB，无法写入 VPK。" }
        val normalized = relPath.replace('\\', '/').trim('/')
        val existing = entries.find { it.fullName == normalized }
            ?: entries.find { it.fullName.equals(normalized, ignoreCase = true) }
        if (existing != null) {
            replaceEntryData(existing, data)
            return existing
        }
        val created = makeEntry(normalized).apply {
            pendingData = data
            length = data.size.toLong()
            crc32 = crc32(data)
        }
        entries.add(created)
        hasStructuralChanges = true
        return created
    }

    fun removeEntry(relPath: String): Boolean {
        val removed = entries.removeAll { it.fullName == relPath }
        if (removed) hasStructuralChanges = true
        return removed
    }

    /** 比对缓存目录与当前包内条目的差异（修改文件 + 缓存内新增文件）。 */
    fun diffCache(cacheDir: File): CacheDiff {
        val modified = mutableListOf<VpkEntry>()
        val existingPaths = HashSet<String>(entries.size * 2)
        for (e in entries) {
            existingPaths.add(e.fullName.lowercase())
            val f = runCatching { resolveSafeOutFile(cacheDir, e.fullName) }.getOrNull() ?: continue
            if (!f.exists() || !f.isFile) continue
            val isSame = if (e.pendingData != null) {
                val pd = e.pendingData!!
                f.length() == pd.size.toLong() && crc32File(f.absolutePath) == crc32(pd)
            } else if (f.length() != e.totalLength) {
                false
            } else if (e.crc32 != 0L || e.totalLength == 0L) {
                crc32File(f.absolutePath) == e.crc32
            } else {
                try {
                    f.readBytes().contentEquals(readEntryData(e, verifyCrc = false))
                } catch (_: Exception) {
                    false
                }
            }
            if (!isSame) modified.add(e)
        }

        val added = mutableListOf<Pair<String, File>>()
        if (cacheDir.isDirectory) {
            cacheDir.walkTopDown().forEach { f ->
                if (!f.isFile) return@forEach
                val rel = cacheDir.toPath().relativize(f.toPath()).toString().replace('\\', '/')
                if (rel == ".complete" || rel.startsWith("_导出/") || rel.startsWith("_export/")) return@forEach
                if (rel.lowercase() !in existingPaths) {
                    added.add(rel to f)
                }
            }
        }
        return CacheDiff(modifiedEntries = modified, addedFiles = added.sortedBy { it.first })
    }

    private data class EntryWritePlan(
        val entry: VpkEntry,
        val oldArchiveIndex: Int,
        val oldOffset: Long,
        val newLength: Long,
        val newOffset: Long,
        val newCrc32: Long,
    )

    /**
     * 重建保存当前包到 path（单文件 VPK v1，数据内嵌）。
     * 先计算写入计划并写临时文件，成功移动后再提交内存状态，保证失败不损坏原条目状态。
     */
    fun saveTo(path: String, progress: ((Int, Int, String) -> Unit)? = null) {
        val outFile = File(path)
        outFile.parentFile?.mkdirs()
        val sorted = entries.sortedWith(compareBy({ it.extension }, { it.directory }, { it.fileName }))

        val plans = ArrayList<EntryWritePlan>(sorted.size)
        val shadowEntries = ArrayList<VpkEntry>(sorted.size)
        var totalData = 0L

        for (e in sorted) {
            val pd = e.pendingData
            val len = pd?.size?.toLong() ?: e.totalLength
            val crc = if (pd != null) crc32(pd) else e.crc32
            val off = totalData
            totalData += len
            require(totalData <= MAX_FILE_SIZE) { "VPK 总数据量超过单文件 4GB 限制" }

            plans.add(
                EntryWritePlan(
                    entry = e,
                    oldArchiveIndex = e.archiveIndex,
                    oldOffset = e.offset,
                    newLength = len,
                    newOffset = off,
                    newCrc32 = crc,
                )
            )
            // shadowEntries 仅用于 buildTree：已折叠 preloadBytes，archiveIndex 固定为内嵌
            shadowEntries.add(
                VpkEntry(
                    extension = e.extension,
                    directory = e.directory,
                    fileName = e.fileName,
                    crc32 = crc,
                    preloadBytes = 0,
                    archiveIndex = ARCHIVE_EMBEDDED,
                    offset = off,
                    length = len,
                )
            )
        }

        val writeCharset = resolveWritableCharset(shadowEntries, treeCharset)
        val tree = buildTree(shadowEntries, writeCharset)
        val tmp = File(outFile.absolutePath + ".tmp")

        try {
            FileOutputStream(tmp).use { fos ->
                writeUInt32(fos, SIGNATURE)
                writeUInt32(fos, 1u)
                writeUInt32(fos, tree.size.toUInt())
                fos.write(tree)
                plans.forEachIndexed { i, plan ->
                    val e = plan.entry
                    val data = e.pendingData ?: readEntryDataAt(e, plan.oldArchiveIndex, plan.oldOffset, false)
                    fos.write(data)
                    progress?.invoke(i + 1, plans.size, e.fullName)
                }
            }
            moveReplace(tmp, outFile)
        } catch (ex: Exception) {
            tmp.delete()
            throw ex
        }

        // 仅在文件成功替换后提交内存元数据
        for (plan in plans) {
            val e = plan.entry
            e.length = plan.newLength
            e.preloadBytes = 0
            e.preloadDataOffset = -1
            e.crc32 = plan.newCrc32
            e.archiveIndex = ARCHIVE_EMBEDDED
            e.offset = plan.newOffset
            e.pendingData = null
        }

        entries.clear()
        entries.addAll(sorted)
        treeSize = tree.size.toLong()
        treeCharset = writeCharset
        version = 1
        headerSize = 12
        filePath = outFile.absolutePath
        chunkFiles.clear()
        missingChunks.clear()
        isDirVpk = false
        hasStructuralChanges = false
    }

    private fun moveReplace(tmp: File, dest: File) {
        try {
            Files.move(tmp.toPath(), dest.toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE)
        } catch (_: Exception) {
            Files.move(tmp.toPath(), dest.toPath(), StandardCopyOption.REPLACE_EXISTING)
        }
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

    private fun readNullTerminatedBytes(raf: RandomAccessFile): ByteArray {
        val bos = ByteArrayOutputStream()
        while (true) {
            if (raf.filePointer >= raf.length()) throw EOFException("文件意外结束")
            val b = raf.readUnsignedByte()
            if (b == 0) break
            bos.write(b)
        }
        return bos.toByteArray()
    }

    private fun writeNullString(bos: ByteArrayOutputStream, s: String, charset: Charset) {
        bos.write(s.toByteArray(charset))
        bos.write(0)
    }

    private fun writeUInt32(bos: ByteArrayOutputStream, v: UInt) {
        bos.write((v.toInt() ushr 0) and 0xFF)
        bos.write((v.toInt() ushr 8) and 0xFF)
        bos.write((v.toInt() ushr 16) and 0xFF)
        bos.write((v.toInt() ushr 24) and 0xFF)
    }

    private fun writeUInt16(bos: ByteArrayOutputStream, v: UShort) {
        bos.write(v.toInt() and 0xFF)
        bos.write((v.toInt() ushr 8) and 0xFF)
    }

    private fun writeUInt32(fos: FileOutputStream, v: UInt) {
        fos.write(
            byteArrayOf(
                ((v.toInt() ushr 0) and 0xFF).toByte(),
                ((v.toInt() ushr 8) and 0xFF).toByte(),
                ((v.toInt() ushr 16) and 0xFF).toByte(),
                ((v.toInt() ushr 24) and 0xFF).toByte(),
            )
        )
    }
}
