package com.leon.superisland.ui.components

import androidx.compose.ui.graphics.vector.ImageVector
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.extended.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.overlay.OverlayDialog
import top.yukonga.miuix.kmp.theme.MiuixTheme

/** 普通确认与提示沿用 Miuix 弹层默认外观，只替换内部内容布局。 */
@Composable
fun SketchDialog(show: Boolean, title: String, summary: String? = null, onDismiss: () -> Unit,
                 content: @Composable ColumnScope.() -> Unit) {
    OverlayDialog(show = show, onDismissRequest = onDismiss, largeScreen = true,
        backgroundColor = MiuixTheme.colorScheme.surfaceContainer) {
        Column(Modifier.fillMaxWidth()) {
            Text(title, style = MiuixTheme.textStyles.title4, modifier = Modifier.padding(bottom = 8.dp))
            if (summary != null) Text(summary, style = MiuixTheme.textStyles.subtitle,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary, modifier = Modifier.padding(bottom = 18.dp))
            content()
        }
    }
}

/** 弹窗选项使用整行浅底选中态，避免默认按钮堆叠。 */
@Composable
fun SketchMenuRow(title: String, selected: Boolean = false, resource: ImageVector? = null,
                  danger: Boolean = false, onClick: () -> Unit) {
    val color = when {
        danger -> MiuixTheme.colorScheme.error
        selected -> MiuixTheme.colorScheme.onPrimaryContainer
        else -> MiuixTheme.colorScheme.onSurface
    }
    val rowBackground = if (selected) MiuixTheme.colorScheme.primaryContainer else ButtonDefaults.textButtonColors().color
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
        .background(rowBackground)
        .clickable(onClick = onClick).heightIn(min = 58.dp).padding(13.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Text(title, Modifier.weight(1f), color = color, style = MiuixTheme.textStyles.main)
        val image = resource ?: if (selected) MiuixIcons.Ok else null
        if (image != null) Icon(image, null, Modifier.size(19.dp), tint = color)
    }
}
