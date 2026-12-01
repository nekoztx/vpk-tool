package vpktool

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.rememberWindowState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.jetbrains.skia.Image as SkiaImage
import top.yukonga.miuix.kmp.basic.Button
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.DropdownImpl
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.ListPopupColumn
import top.yukonga.miuix.kmp.basic.PopupPositionProvider
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.SmallTopAppBar
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.basic.TextField
import top.yukonga.miuix.kmp.basic.VerticalScrollBar
import top.yukonga.miuix.kmp.basic.rememberScrollBarAdapter
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.basic.Close
import top.yukonga.miuix.kmp.icon.basic.Search
import top.yukonga.miuix.kmp.icon.extended.ChevronBackward
import top.yukonga.miuix.kmp.icon.extended.ChevronForward
import top.yukonga.miuix.kmp.icon.extended.Ok
import top.yukonga.miuix.kmp.icon.extended.Share
import top.yukonga.miuix.kmp.overlay.OverlayDialog
import top.yukonga.miuix.kmp.overlay.OverlayListPopup
import top.yukonga.miuix.kmp.theme.MiuixTheme
import java.awt.Dimension
import java.io.File
import java.nio.ByteBuffer
import java.nio.charset.Charset

/** 预览/编辑窗口宿主：state.previewTarget 非空时显示独立窗口（支持文本编辑与图片预览）。 */
@Composable
fun PreviewWindowHost(state: AppState) {
    val target = state.previewTarget ?: return
    val controller = rememberAppThemeController(state.themeMode)
    val icon = remember { createAppIconPainter() }

    var dirty by remember(target) { mutableStateOf(false) }
    var showUnsavedDialog by remember(target) { mutableStateOf(false) }
    var requestSaveAndClose by remember(target) { mutableStateOf(false) }

    Window(
        onCloseRequest = {
            if (dirty) showUnsavedDialog = true else state.previewTarget = null
        },
        title = (if (dirty) "* " else "") + "预览 / 编辑: ${target.relPath}",
        icon = icon,
        state = rememberWindowState(width = 920.dp, height = 680.dp),
    ) {
        LaunchedEffect(window) {
            window.minimumSize = Dimension(680, 480)
        }

        MiuixTheme(controller = controller) {
            if (target.isImage) {
                ImagePreviewContent(state, target)
            } else {
                TextEditorContent(
                    state = state,
                    target = target,
                    dirty = dirty,
                    onDirtyChange = { dirty = it },
                    showUnsavedDialog = showUnsavedDialog,
                    onDismissUnsavedDialog = { showUnsavedDialog = false },
                    onDiscardAndClose = {
                        showUnsavedDialog = false
                        dirty = false
                        state.previewTarget = null
                    },
                    onTriggerSaveAndClose = {
                        showUnsavedDialog = false
                        requestSaveAndClose = true
                    },
                    requestSaveAndClose = requestSaveAndClose,
                    onSaveAndCloseDone = {
                        requestSaveAndClose = false
                        state.previewTarget = null
                    },
                )
            }
        }
    }
}

@Composable
private fun ImagePreviewContent(state: AppState, target: PreviewTarget) {
    var bitmap by remember(target) { mutableStateOf<ImageBitmap?>(null) }
    var fileSize by remember(target) { mutableStateOf(0L) }
    var zoom by remember(target) { mutableFloatStateOf(0f) } // 0 = 适应窗口
    var errorMsg by remember(target) { mutableStateOf<String?>(null) }

    LaunchedEffect(target) {
        val res = withContext(Dispatchers.IO) {
            try {
                val f = File(target.cachePath)
                val bytes = f.readBytes()
                val bmp = SkiaImage.makeFromEncoded(bytes).toComposeImageBitmap()
                Triple(bmp, bytes.size.toLong(), null)
            } catch (ex: Exception) {
                Triple(null, 0L, ex.message ?: "无法解码图片")
            }
        }
        bitmap = res.first
        fileSize = res.second
        errorMsg = res.third
    }

    Scaffold(
        topBar = {
            SmallTopAppBar(
                title = target.relPath.substringAfterLast('/'),
                subtitle = "/${target.relPath}" + if (bitmap != null) " · ${bitmap!!.width}×${bitmap!!.height} · ${formatSize(fileSize)}" else "",
                actions = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.padding(end = 8.dp),
                    ) {
                        FilterChip(label = "适应", selected = zoom == 0f, onClick = { zoom = 0f })
                        FilterChip(label = "50%", selected = zoom == 0.5f, onClick = { zoom = 0.5f })
                        FilterChip(label = "100%", selected = zoom == 1f, onClick = { zoom = 1f })
                        FilterChip(label = "200%", selected = zoom == 2f, onClick = { zoom = 2f })
                        Button(onClick = { openWithSystem(target.cachePath) }) {
                            Icon(MiuixIcons.Share, contentDescription = null, modifier = Modifier.size(15.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("系统打开")
                        }
                    }
                },
            )
        },
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(12.dp),
        ) {
            Card(modifier = Modifier.fillMaxSize()) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CheckerboardBackground(Modifier.fillMaxSize())
                    val bmp = bitmap
                    when {
                        errorMsg != null -> {
                            Text("图片加载失败：$errorMsg", fontSize = 13.sp, color = C.error)
                        }
                        bmp == null -> {
                            Text("正在加载图片...", fontSize = 13.sp, color = C.textSub)
                        }
                        zoom == 0f -> {
                            Image(
                                bitmap = bmp,
                                contentDescription = target.relPath,
                                contentScale = ContentScale.Fit,
                                modifier = Modifier.fillMaxSize().padding(16.dp),
                            )
                        }
                        else -> {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .horizontalScroll(rememberScrollState())
                                    .verticalScroll(rememberScrollState()),
                                contentAlignment = Alignment.Center,
                            ) {
                                Image(
                                    bitmap = bmp,
                                    contentDescription = target.relPath,
                                    modifier = Modifier.size(
                                        width = (bmp.width * zoom).dp,
                                        height = (bmp.height * zoom).dp,
                                    ),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CheckerboardBackground(modifier: Modifier = Modifier) {
    val c1 = C.card
    val c2 = C.cardHigh
    Canvas(modifier = modifier) {
        val step = 18.dp.toPx()
        val cols = (size.width / step).toInt() + 1
        val rows = (size.height / step).toInt() + 1
        for (r in 0 until rows) {
            for (c in 0 until cols) {
                drawRect(
                    color = if ((r + c) % 2 == 0) c1 else c2,
                    topLeft = Offset(c * step, r * step),
                    size = Size(step, step),
                )
            }
        }
    }
}

private val SUPPORTED_ENCODINGS: List<Pair<String, Charset>> by lazy {
    listOf(
        "UTF-8" to Charsets.UTF_8,
        "GBK" to VpkPackage.gbkOrLatin1(),
        "UTF-16 LE" to Charsets.UTF_16LE,
        "UTF-16 BE" to Charsets.UTF_16BE,
        "Latin1" to Charsets.ISO_8859_1,
    )
}

@Composable
private fun TextEditorContent(
    state: AppState,
    target: PreviewTarget,
    dirty: Boolean,
    onDirtyChange: (Boolean) -> Unit,
    showUnsavedDialog: Boolean,
    onDismissUnsavedDialog: () -> Unit,
    onDiscardAndClose: () -> Unit,
    onTriggerSaveAndClose: () -> Unit,
    requestSaveAndClose: Boolean,
    onSaveAndCloseDone: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    var rawBytes by remember(target) { mutableStateOf<ByteArray?>(null) }
    var hasUtf8Bom by remember(target) { mutableStateOf(false) }
    var textValue by remember(target) { mutableStateOf(TextFieldValue("")) }
    var encoding by remember(target) { mutableStateOf(Charsets.UTF_8) }
    var status by remember(target) { mutableStateOf("正在加载文件...") }
    var busy by remember(target) { mutableStateOf(false) }

    var showEncodingMenu by remember(target) { mutableStateOf(false) }
    var showFindBar by remember(target) { mutableStateOf(false) }
    var findQuery by remember(target) { mutableStateOf("") }
    var findMatchIndex by remember(target) { mutableIntStateOf(0) }

    val editorScroll = rememberScrollState()

    fun decodeWithCharset(bytes: ByteArray, enc: Charset): String {
        val raw = runCatching {
            enc.newDecoder()
                .onMalformedInput(java.nio.charset.CodingErrorAction.REPLACE)
                .onUnmappableCharacter(java.nio.charset.CodingErrorAction.REPLACE)
                .decode(ByteBuffer.wrap(bytes))
                .toString()
        }.getOrElse { String(bytes, enc) }
        return if (raw.startsWith("\uFEFF")) raw.substring(1) else raw
    }

    fun encodeText(content: String, enc: Charset): ByteArray {
        val body = content.toByteArray(enc)
        return if (enc == Charsets.UTF_8 && hasUtf8Bom) {
            byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte()) + body
        } else {
            body
        }
    }

    fun saveToCache(andSyncToVpk: Boolean, closeAfter: Boolean = false) {
        if (busy) return
        busy = true
        val enc = encoding
        val data = encodeText(textValue.text, enc)
        status = if (andSyncToVpk) "正在保存并写回 VPK..." else "正在保存到缓存..."
        scope.launch {
            try {
                withContext(Dispatchers.IO) {
                    val f = File(target.cachePath)
                    f.parentFile?.mkdirs()
                    f.writeBytes(data)
                    if (andSyncToVpk) {
                        val pkg = state.pkg ?: return@withContext
                        val entry = pkg.entries.find { it.fullName == target.relPath }
                        if (entry != null) {
                            pkg.replaceEntryData(entry, data)
                        } else {
                            pkg.addOrReplaceEntry(target.relPath, data)
                        }
                        pkg.saveTo(pkg.filePath) { _, _, _ -> }
                        state.cacheDir?.let { c ->
                            File(c, ".complete").writeText("v2:${pkg.entries.size}:${pkg.treeCharset.name()}")
                        }
                    }
                }
                rawBytes = data
                onDirtyChange(false)
                refreshCacheDiff(state, scope)
                state.treeVersion++
                status = if (andSyncToVpk) {
                    "已保存并写回 VPK ✓（${friendlyName(enc)}）"
                } else {
                    "已保存到缓存 ✓（${friendlyName(enc)}）"
                }
                if (closeAfter) onSaveAndCloseDone()
            } catch (ex: Exception) {
                status = "保存失败: ${ex.message}"
            } finally {
                busy = false
            }
        }
    }

    LaunchedEffect(target) {
        val res = withContext(Dispatchers.IO) {
            try {
                val f = File(target.cachePath)
                if (!f.exists()) null
                else {
                    val data = f.readBytes()
                    val enc = VpkPackage.detectEncoding(data)
                    val bom = data.size >= 3 &&
                        data[0] == 0xEF.toByte() &&
                        data[1] == 0xBB.toByte() &&
                        data[2] == 0xBF.toByte()
                    Triple(data, enc, bom)
                }
            } catch (_: Exception) {
                null
            }
        }
        if (res == null) {
            status = "读取文件失败"
        } else {
            val (bytes, enc, bom) = res
            rawBytes = bytes
            encoding = enc
            hasUtf8Bom = bom
            textValue = TextFieldValue(decodeWithCharset(bytes, enc))
            onDirtyChange(false)
            status = "编码: ${friendlyName(enc)}${if (bom) " (BOM)" else ""} · 可直接编辑"
        }
    }

    LaunchedEffect(requestSaveAndClose) {
        if (requestSaveAndClose) {
            saveToCache(andSyncToVpk = false, closeAfter = true)
        }
    }

    val findMatches = remember(textValue.text, findQuery) {
        val q = findQuery
        if (q.isEmpty()) emptyList()
        else {
            val hits = mutableListOf<IntRange>()
            var idx = textValue.text.indexOf(q, ignoreCase = true)
            while (idx >= 0) {
                hits.add(idx until (idx + q.length))
                idx = textValue.text.indexOf(q, startIndex = idx + maxOf(1, q.length), ignoreCase = true)
            }
            hits
        }
    }

    fun jumpToMatch(index: Int) {
        if (findMatches.isEmpty()) return
        val safeIdx = ((index % findMatches.size) + findMatches.size) % findMatches.size
        findMatchIndex = safeIdx
        val range = findMatches[safeIdx]
        textValue = textValue.copy(selection = TextRange(range.first, range.last + 1))
    }

    Scaffold(
        modifier = Modifier.onPreviewKeyEvent { ev ->
            if (ev.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
            when {
                ev.isCtrlPressed && ev.isShiftPressed && ev.key == Key.S -> {
                    saveToCache(andSyncToVpk = true)
                    true
                }
                ev.isCtrlPressed && ev.key == Key.S -> {
                    saveToCache(andSyncToVpk = false)
                    true
                }
                ev.isCtrlPressed && ev.key == Key.F -> {
                    showFindBar = !showFindBar
                    true
                }
                ev.key == Key.Escape && showFindBar -> {
                    showFindBar = false
                    true
                }
                else -> false
            }
        },
        topBar = {
            SmallTopAppBar(
                title = target.relPath.substringAfterLast('/'),
                subtitle = "/${target.relPath}",
                actions = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.padding(end = 10.dp),
                    ) {
                        Button(
                            onClick = { openWithSystem(target.cachePath) },
                            insideMargin = PaddingValues(horizontal = 10.dp, vertical = 7.dp),
                        ) {
                            Icon(MiuixIcons.Share, contentDescription = null, modifier = Modifier.size(15.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("系统打开")
                        }
                        Button(
                            onClick = { saveToCache(andSyncToVpk = false) },
                            enabled = !busy,
                            insideMargin = PaddingValues(horizontal = 11.dp, vertical = 7.dp),
                        ) {
                            Text("保存到缓存")
                        }
                        Button(
                            onClick = { saveToCache(andSyncToVpk = true) },
                            enabled = !busy && state.pkg != null,
                            colors = ButtonDefaults.buttonColorsPrimary(),
                            insideMargin = PaddingValues(horizontal = 12.dp, vertical = 7.dp),
                        ) {
                            Icon(MiuixIcons.Ok, contentDescription = null, modifier = Modifier.size(15.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("保存并同步")
                        }
                    }
                },
            )
        },
    ) { padding ->
        Box(modifier = Modifier.fillMaxSize().padding(padding)) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                // 编辑器工具条（查找 / 编码 / 字号）
                Card(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        FilterChip(
                            label = if (showFindBar) "隐藏查找 (Ctrl+F)" else "查找 (Ctrl+F)",
                            selected = showFindBar,
                            onClick = { showFindBar = !showFindBar },
                        )

                        Box {
                            FilterChip(
                                label = "编码: ${friendlyName(encoding)}",
                                selected = showEncodingMenu,
                                onClick = { showEncodingMenu = true },
                            )
                            OverlayListPopup(
                                show = showEncodingMenu,
                                alignment = PopupPositionProvider.Align.TopStart,
                                onDismissRequest = { showEncodingMenu = false },
                            ) {
                                ListPopupColumn {
                                    SUPPORTED_ENCODINGS.forEachIndexed { idx, (label, cs) ->
                                        DropdownImpl(
                                            text = if (!dirty && rawBytes != null) "$label（按此重新解码）" else "$label（保存编码）",
                                            optionSize = SUPPORTED_ENCODINGS.size,
                                            isSelected = friendlyName(encoding) == label,
                                            index = idx,
                                            onSelectedIndexChange = {
                                                showEncodingMenu = false
                                                encoding = cs
                                                val bytes = rawBytes
                                                if (!dirty && bytes != null) {
                                                    textValue = TextFieldValue(decodeWithCharset(bytes, cs))
                                                    status = "已按 ${friendlyName(cs)} 重新解码"
                                                } else {
                                                    status = "保存编码已切换为 ${friendlyName(cs)}"
                                                }
                                            },
                                        )
                                    }
                                }
                            }
                        }

                        Spacer(Modifier.weight(1f))

                        Text("字号:", fontSize = 12.sp, color = C.textSub)
                        FilterChip(
                            label = "A-",
                            selected = false,
                            onClick = {
                                if (state.editorFontSize > 11) {
                                    state.editorFontSize -= 1
                                    state.saveSettings()
                                }
                            },
                        )
                        Text("${state.editorFontSize}sp", fontSize = 12.sp, color = C.textMain)
                        FilterChip(
                            label = "A+",
                            selected = false,
                            onClick = {
                                if (state.editorFontSize < 26) {
                                    state.editorFontSize += 1
                                    state.saveSettings()
                                }
                            },
                        )
                    }
                }
                // 查找栏
                if (showFindBar) {
                    Card(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            TextField(
                                value = findQuery,
                                onValueChange = {
                                    findQuery = it
                                    findMatchIndex = 0
                                },
                                label = "查找文本...",
                                singleLine = true,
                                modifier = Modifier.weight(1f),
                                leadingIcon = {
                                    Icon(
                                        MiuixIcons.Basic.Search,
                                        contentDescription = null,
                                        tint = C.textSub,
                                        modifier = Modifier.padding(start = 12.dp, end = 6.dp).size(15.dp),
                                    )
                                },
                            )
                            Text(
                                text = if (findQuery.isEmpty()) "0 项"
                                else if (findMatches.isEmpty()) "无匹配"
                                else "${findMatchIndex + 1} / ${findMatches.size}",
                                fontSize = 12.sp,
                                color = C.textSub,
                            )
                            Button(
                                onClick = { jumpToMatch(findMatchIndex - 1) },
                                enabled = findMatches.isNotEmpty(),
                                insideMargin = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                            ) {
                                Icon(MiuixIcons.ChevronBackward, contentDescription = "上一个", modifier = Modifier.size(15.dp))
                            }
                            Button(
                                onClick = { jumpToMatch(findMatchIndex + 1) },
                                enabled = findMatches.isNotEmpty(),
                                insideMargin = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                            ) {
                                Icon(MiuixIcons.ChevronForward, contentDescription = "下一个", modifier = Modifier.size(15.dp))
                            }
                            IconButton(onClick = { showFindBar = false }, modifier = Modifier.size(30.dp)) {
                                Icon(MiuixIcons.Basic.Close, contentDescription = "关闭查找", tint = C.textSub, modifier = Modifier.size(16.dp))
                            }
                        }
                    }
                }

                // 编辑区卡片
                Card(modifier = Modifier.weight(1f).fillMaxWidth()) {
                    Box(modifier = Modifier.fillMaxSize()) {
                        BasicTextField(
                            value = textValue,
                            onValueChange = {
                                val textChanged = it.text != textValue.text
                                textValue = it
                                if (textChanged) {
                                    onDirtyChange(true)
                                    status = "已修改（未保存 · ${friendlyName(encoding)}）"
                                }
                            },
                            modifier = Modifier
                                .fillMaxSize()
                                .verticalScroll(editorScroll)
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            cursorBrush = SolidColor(C.primary),
                            textStyle = TextStyle(
                                fontFamily = FontFamily.Monospace,
                                fontSize = state.editorFontSize.sp,
                                lineHeight = (state.editorFontSize * 1.48f).sp,
                                color = C.textMain,
                            ),
                        )
                        VerticalScrollBar(
                            adapter = rememberScrollBarAdapter(editorScroll),
                            modifier = Modifier.align(Alignment.CenterEnd).fillMaxHeight(),
                        )
                    }
                }

                // 底部状态栏
                Card(modifier = Modifier.fillMaxWidth()) {
                    val lineCount = remember(textValue.text) {
                        if (textValue.text.isEmpty()) 1 else textValue.text.count { it == '\n' } + 1
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        if (dirty) StatusPill("未保存", Accent.Amber)
                        Text(
                            text = status,
                            fontSize = 12.sp,
                            color = C.textSub,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        Text(
                            text = "${lineCount} 行 · ${textValue.text.length} 字符 · 字号 ${state.editorFontSize}sp · Ctrl+S 保存 / Ctrl+F 查找",
                            fontSize = 11.sp,
                            color = C.textSub,
                        )
                    }
                }
            }

            // 未保存退出确认弹窗
            OverlayDialog(
                show = showUnsavedDialog,
                title = "有未保存的修改",
                summary = "文件「${target.relPath}」尚未保存到缓存，确定直接关闭吗？",
                onDismissRequest = onDismissUnsavedDialog,
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    TextButton(
                        text = "取消",
                        onClick = onDismissUnsavedDialog,
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(
                        text = "直接丢弃",
                        onClick = onDiscardAndClose,
                        modifier = Modifier.weight(1f),
                        colors = ButtonDefaults.textButtonColors(color = C.error, textColor = Color.White),
                    )
                    TextButton(
                        text = "保存并关闭",
                        onClick = onTriggerSaveAndClose,
                        modifier = Modifier.weight(1.2f),
                        colors = ButtonDefaults.textButtonColorsPrimary(),
                    )
                }
            }
        }
    }
}

private fun friendlyName(enc: Charset): String = when (enc.name().lowercase()) {
    "utf-8" -> "UTF-8"
    "utf-16le" -> "UTF-16 LE"
    "utf-16be" -> "UTF-16 BE"
    "gb2312", "gbk" -> "GBK"
    "iso-8859-1" -> "Latin1"
    else -> enc.name()
}
