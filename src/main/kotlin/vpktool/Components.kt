package vpktool

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme

/** Miuix 主题色引用（Composable getter）。 */
object C {
    val primary: Color @Composable get() = MiuixTheme.colorScheme.primary
    val primaryLight: Color get() = Color(0xFFEAF2FF)
    val background: Color @Composable get() = MiuixTheme.colorScheme.background
    val surface: Color @Composable get() = MiuixTheme.colorScheme.surface
    val textMain: Color @Composable get() = MiuixTheme.colorScheme.onBackground
    val textSub: Color @Composable get() = MiuixTheme.colorScheme.onSurfaceVariantSummary
    val divider: Color @Composable get() = MiuixTheme.colorScheme.dividerLine
    val card: Color @Composable get() = MiuixTheme.colorScheme.surfaceContainer
}

/** Miuix 风格图标块：浅蓝圆角方块 + emoji。 */
@Composable
fun IconBlock(emoji: String, size: Int = 38) {
    Box(
        modifier = Modifier
            .size(size.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(C.primaryLight),
        contentAlignment = Alignment.Center,
    ) {
        Text(emoji, fontSize = (size / 2.5).sp)
    }
}

/** Miuix 风格设置行：图标块 + 标题/副标题 + 右侧内容。 */
@Composable
fun PreferenceRow(
    icon: String,
    title: String,
    summary: String? = null,
    right: (@Composable RowScope.() -> Unit)? = null,
    onClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(54.dp)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconBlock(icon)
        Column(
            modifier = Modifier.weight(1f).padding(horizontal = 10.dp),
            verticalArrangement = androidx.compose.foundation.layout.Arrangement.Center,
        ) {
            Text(
                title,
                fontSize = 14.sp,
                color = C.textMain,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (summary != null) {
                Text(
                    summary,
                    fontSize = 11.sp,
                    color = C.textSub,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        right?.invoke(this)
    }
}

/** Miuix 风格行间分割线（左侧缩进对齐图标块）。 */
@Composable
fun PreferenceDivider(modifier: Modifier = Modifier) {
    Box(
        modifier
            .fillMaxWidth()
            .height(1.dp)
            .padding(start = 58.dp, end = 8.dp)
            .background(C.divider)
    )
}

/** Miuix 风格小节标题。 */
@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        modifier = modifier.padding(start = 20.dp, top = 6.dp, bottom = 4.dp),
        fontSize = 15.sp,
        fontWeight = FontWeight.Bold,
        color = C.textMain,
    )
}

/** 确认对话框（普通居中弹窗）。 */
@Composable
fun ConfirmDialog(
    title: String,
    message: String,
    confirmText: String = "确定",
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    androidx.compose.ui.window.Dialog(onDismissRequest = onDismiss) {
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(16.dp))
                .background(Color.White)
                .padding(20.dp),
        ) {
            Column {
                Text(title, fontSize = 17.sp, fontWeight = FontWeight.Bold, color = Color(0xFF303030))
                Text(message, fontSize = 13.sp, color = Color(0xFF666666), modifier = Modifier.padding(top = 10.dp, bottom = 18.dp))
                Row(modifier = Modifier.fillMaxWidth()) {
                    Box(Modifier.weight(1f))
                    top.yukonga.miuix.kmp.basic.Button(onClick = onDismiss) { Text("取消") }
                    Box(Modifier.size(10.dp))
                    top.yukonga.miuix.kmp.basic.Button(onClick = onConfirm) { Text(confirmText) }
                }
            }
        }
    }
}
