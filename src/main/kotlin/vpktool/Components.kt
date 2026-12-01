package vpktool

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.toPainter
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.HorizontalDivider
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.SmallTitle
import top.yukonga.miuix.kmp.basic.Surface
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.extended.Backup
import top.yukonga.miuix.kmp.icon.extended.File
import top.yukonga.miuix.kmp.icon.extended.FolderFill
import top.yukonga.miuix.kmp.icon.extended.Image
import top.yukonga.miuix.kmp.icon.extended.Layers
import top.yukonga.miuix.kmp.icon.extended.Music
import top.yukonga.miuix.kmp.icon.extended.Notes
import top.yukonga.miuix.kmp.overlay.OverlayDialog
import top.yukonga.miuix.kmp.theme.MiuixTheme
import java.awt.BasicStroke
import java.awt.Font
import java.awt.GradientPaint
import java.awt.RenderingHints
import java.awt.geom.RoundRectangle2D
import java.awt.image.BufferedImage

/** Miuix 主题色引用（自适应浅色 / 深色模式）。 */
object C {
    val primary: Color @Composable get() = MiuixTheme.colorScheme.primary
    val onPrimary: Color @Composable get() = MiuixTheme.colorScheme.onPrimary
    val primaryContainer: Color @Composable get() = MiuixTheme.colorScheme.primaryContainer
    val onPrimaryContainer: Color @Composable get() = MiuixTheme.colorScheme.onPrimaryContainer
    val background: Color @Composable get() = MiuixTheme.colorScheme.background
    val surface: Color @Composable get() = MiuixTheme.colorScheme.surface
    val card: Color @Composable get() = MiuixTheme.colorScheme.surfaceContainer
    val cardHigh: Color @Composable get() = MiuixTheme.colorScheme.surfaceContainerHigh
    val textMain: Color @Composable get() = MiuixTheme.colorScheme.onSurface
    val textSub: Color @Composable get() = MiuixTheme.colorScheme.onSurfaceVariantSummary
    val divider: Color @Composable get() = MiuixTheme.colorScheme.dividerLine
    val outline: Color @Composable get() = MiuixTheme.colorScheme.outline
    val error: Color @Composable get() = MiuixTheme.colorScheme.error
    val errorContainer: Color @Composable get() = MiuixTheme.colorScheme.errorContainer
    val onErrorContainer: Color @Composable get() = MiuixTheme.colorScheme.onErrorContainer
}

/** 语义色常量。 */
object Accent {
    val Blue = Color(0xFF3482FF)
    val Emerald = Color(0xFF10B981)
    val Amber = Color(0xFFF59E0B)
    val Violet = Color(0xFF8B5CF6)
    val Cyan = Color(0xFF06B6D4)
    val Slate = Color(0xFF64748B)
    val Rose = Color(0xFFEF4444)
}

private val TEXT_EXTS = setOf(
    "txt", "vmt", "cfg", "res", "vdf", "kv", "nut", "lua", "ini",
    "json", "xml", "md", "qc", "smd", "log", "lst", "scr", "gam",
    "rad", "bat", "cmd", "sh", "yml", "yaml", "toml", "csv",
)
private val PREVIEW_IMAGE_EXTS = setOf("png", "jpg", "jpeg", "bmp", "gif", "webp")
private val ALL_IMAGE_EXTS = PREVIEW_IMAGE_EXTS + setOf("vtf", "tga", "dds", "ico")
private val AUDIO_EXTS = setOf("wav", "mp3", "ogg", "flac", "aac", "wma")
private val MODEL_EXTS = setOf("mdl", "vtx", "vvd", "phy", "bsp", "nav", "ani", "pcf")

fun extOfPath(path: String): String {
    val name = path.substringAfterLast('/')
    val idx = name.lastIndexOf('.')
    return if (idx > 0 && idx < name.length - 1) name.substring(idx + 1).lowercase() else ""
}

fun isPreviewableImageExt(path: String): Boolean = extOfPath(path) in PREVIEW_IMAGE_EXTS
fun isTextCategoryExt(path: String): Boolean = extOfPath(path) in TEXT_EXTS
fun isImageCategoryExt(path: String): Boolean = extOfPath(path) in ALL_IMAGE_EXTS
fun isAudioCategoryExt(path: String): Boolean = extOfPath(path) in AUDIO_EXTS
fun isModelCategoryExt(path: String): Boolean = extOfPath(path) in MODEL_EXTS

data class FileVisual(val icon: ImageVector, val tint: Color, val typeLabel: String)

fun fileVisualFor(relPath: String): FileVisual {
    val ext = extOfPath(relPath)
    return when {
        ext in TEXT_EXTS -> FileVisual(MiuixIcons.Notes, Accent.Emerald, if (ext.isEmpty()) "文本" else ext.uppercase())
        ext in ALL_IMAGE_EXTS -> FileVisual(MiuixIcons.Image, Accent.Violet, ext.uppercase())
        ext in AUDIO_EXTS -> FileVisual(MiuixIcons.Music, Accent.Amber, ext.uppercase())
        ext in MODEL_EXTS -> FileVisual(MiuixIcons.Layers, Accent.Cyan, ext.uppercase())
        ext == "vpk" -> FileVisual(MiuixIcons.Backup, Accent.Blue, "VPK")
        else -> FileVisual(MiuixIcons.File, Accent.Slate, if (ext.isEmpty()) "文件" else ext.uppercase())
    }
}

/** MIUI 风格矢量图标方块：柔和彩色底 + 矢量图标。 */
@Composable
fun IconBadge(
    icon: ImageVector,
    tint: Color = C.primary,
    size: Dp = 36.dp,
    iconSize: Dp = 18.dp,
    cornerRadius: Dp = 10.dp,
    contentDescription: String? = null,
) {
    Box(
        modifier = Modifier
            .size(size)
            .clip(RoundedCornerShape(cornerRadius))
            .background(tint.copy(alpha = 0.14f)),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = tint,
            modifier = Modifier.size(iconSize),
        )
    }
}

/** 紧凑状态徽章。 */
@Composable
fun StatusPill(
    text: String,
    tint: Color = C.primary,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(6.dp))
            .background(tint.copy(alpha = 0.14f))
            .padding(horizontal = 7.dp, vertical = 2.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium,
            color = tint,
            maxLines = 1,
        )
    }
}

/** 可选过滤/标签胶囊芯片。 */
@Composable
fun FilterChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    badge: String? = null,
) {
    val bgColor = if (selected) C.primary.copy(alpha = 0.14f) else C.cardHigh
    val contentColor = if (selected) C.primary else C.textSub
    val border = if (selected) BorderStroke(1.dp, C.primary.copy(alpha = 0.35f)) else null

    Surface(
        onClick = onClick,
        modifier = modifier,
        shape = RoundedCornerShape(8.dp),
        color = bgColor,
        border = border,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                text = label,
                fontSize = 12.sp,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                color = contentColor,
                maxLines = 1,
            )
            if (badge != null) {
                Text(
                    text = badge,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (selected) C.primary else C.textSub,
                )
            }
        }
    }
}

/** 小节标题，使用 Miuix 原生 SmallTitle。 */
@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier) {
    SmallTitle(
        text = text,
        modifier = modifier,
        insideMargin = PaddingValues(start = 16.dp, top = 8.dp, bottom = 4.dp),
    )
}

/** Miuix 行间分割线（自动对齐图标块）。 */
@Composable
fun PreferenceDivider(modifier: Modifier = Modifier) {
    HorizontalDivider(
        modifier = modifier.padding(start = 60.dp, end = 14.dp),
        thickness = 0.75.dp,
        color = C.divider,
    )
}

/** 路径选择配置行（响应式，无裁切）。 */
@Composable
fun PathConfigRow(
    icon: ImageVector,
    iconTint: Color,
    title: String,
    summary: String,
    modifier: Modifier = Modifier,
    rightContent: @Composable RowScope.() -> Unit,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconBadge(icon = icon, tint = iconTint, size = 36.dp, iconSize = 19.dp)
        Column(
            modifier = Modifier.width(168.dp).padding(horizontal = 10.dp),
        ) {
            Text(
                text = title,
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium,
                color = C.textMain,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = summary,
                fontSize = 11.sp,
                color = C.textSub,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Row(
            modifier = Modifier.weight(1f),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            content = rightContent,
        )
    }
}

/** 原生 Miuix OverlayDialog 确认弹窗。 */
@Composable
fun MiuixConfirmDialog(
    show: Boolean,
    title: String,
    summary: String? = null,
    confirmText: String = "确定",
    dismissText: String = "取消",
    isDestructive: Boolean = false,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    body: (@Composable ColumnScope.() -> Unit)? = null,
) {
    OverlayDialog(
        show = show,
        title = title,
        summary = summary,
        onDismissRequest = onDismiss,
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            if (body != null) {
                body()
                Spacer(Modifier.height(14.dp))
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (dismissText.isNotEmpty()) {
                    TextButton(
                        text = dismissText,
                        onClick = onDismiss,
                        modifier = Modifier.weight(1f),
                    )
                }
                TextButton(
                    text = confirmText,
                    onClick = onConfirm,
                    modifier = Modifier.weight(1f),
                    colors = if (isDestructive) {
                        ButtonDefaults.textButtonColors(
                            color = C.error,
                            textColor = Color.White,
                        )
                    } else {
                        ButtonDefaults.textButtonColorsPrimary()
                    },
                )
            }
        }
    }
}

/** 轻量图标按钮行内操作（用于文件列表行快捷操作）。 */
@Composable
fun InlineIconChip(
    icon: ImageVector,
    label: String,
    tint: Color = C.textSub,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 6.dp, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        Icon(icon, contentDescription = label, tint = tint, modifier = Modifier.size(14.dp))
        Text(label, fontSize = 11.sp, color = tint)
    }
}

/** 生成 MIUI 风格圆角矩形 VPK 应用图标。 */
fun createAppIconPainter(): Painter {
    val size = 128
    val img = BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB)
    val g = img.createGraphics()
    try {
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON)

        // MIUI 蓝渐变圆角底
        g.paint = GradientPaint(0f, 0f, java.awt.Color(0x34, 0x82, 0xFF), size.toFloat(), size.toFloat(), java.awt.Color(0x1D, 0x5B, 0xD6))
        g.fill(RoundRectangle2D.Float(6f, 6f, (size - 12).toFloat(), (size - 12).toFloat(), 30f, 30f))

        // 内层立方体/包框线
        g.color = java.awt.Color(255, 255, 255, 235)
        g.stroke = BasicStroke(5f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND)
        g.draw(RoundRectangle2D.Float(28f, 26f, 72f, 52f, 14f, 14f))
        g.drawLine(28, 44, 100, 44)
        g.drawLine(58, 26, 70, 26)

        // VPK 字样
        g.font = Font("SansSerif", Font.BOLD, 24)
        val fm = g.fontMetrics
        val label = "VPK"
        val tx = (size - fm.stringWidth(label)) / 2
        g.drawString(label, tx, 104)
    } finally {
        g.dispose()
    }
    return img.toPainter()
}
