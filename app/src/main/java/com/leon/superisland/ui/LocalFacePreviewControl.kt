package com.leon.superisland.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import top.yukonga.miuix.kmp.basic.Button
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme

/** 提供模块中岛图案的独立预览。 */
@Composable
fun LocalFacePreviewControl(
    onRequest: () -> Unit,
) {
    SuperIslandCard {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text("模块中岛图案预览", style = MiuixTheme.textStyles.headline1)
            Text(
                "不调用系统中岛控制器，直接用当前选中的图案档位展示一次完整播放。",
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            )
            Button(
                modifier = Modifier.fillMaxWidth(),
                onClick = onRequest,
            ) {
                Text("显示模块中岛图案")
            }
        }
    }
}
