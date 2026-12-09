package com.leon.superisland.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.leon.superisland.R
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.Checkbox
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.theme.MiuixTheme

/** 首次使用欢迎页：说明可滚动，确认操作固定在底部。 */
@Composable
fun FirstUseScreen(onAgree: () -> Unit, onDecline: () -> Unit) {
    var agreed by rememberSaveable { mutableStateOf(false) }
    BackHandler(onBack = onDecline)
    Scaffold(
        containerColor = MiuixTheme.colorScheme.surface,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        bottomBar = {
            FirstUseActions(agreed = agreed, onAgreedChange = { agreed = it },
                onAgree = onAgree, onDecline = onDecline)
        },
    ) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding)
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 19.dp, vertical = 18.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            FirstUseBrand()
            FirstUseCard("启用方式") {
                Text("在 LSPosed 中启用模块，并勾选：", style = MiuixTheme.textStyles.body2,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary)
                Text("系统界面 · 系统界面组件", style = MiuixTheme.textStyles.body2)
                Text("安全中心（应用锁功能需要）", style = MiuixTheme.textStyles.body2)
            }
            FirstUseCard("使用须知") {
                Text("系统或组件更新后，部分功能可能需要重新适配。", style = MiuixTheme.textStyles.body2,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary)
                Text("出现异常时，可关闭模块并重启相关进程。", style = MiuixTheme.textStyles.body2,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary)
            }
        }
    }
}

/** 复用模块标识和系统字体，保持欢迎页与设置页的品牌一致。 */
@Composable
private fun FirstUseBrand() {
    Column(Modifier.fillMaxWidth().padding(top = 16.dp, bottom = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Image(painterResource(R.drawable.superisland_icon), contentDescription = null,
            modifier = Modifier.padding(bottom = 4.dp).size(72.dp))
        Text("SuperIsland", style = MiuixTheme.textStyles.title2)
        Text("HyperOS 4 锁屏与应用锁增强", style = MiuixTheme.textStyles.body2,
            color = MiuixTheme.colorScheme.onSurfaceVariantSummary, textAlign = TextAlign.Center)
    }
}

/** 使用现有 Miuix 卡片呈现一组必要说明。 */
@Composable
private fun FirstUseCard(title: String, content: @Composable ColumnScope.() -> Unit) {
    Card(modifier = Modifier.fillMaxWidth(), insideMargin = PaddingValues(20.dp)) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(title, style = MiuixTheme.textStyles.headline1)
            content()
        }
    }
}

/** 整行确认使用单一复选框语义，退出入口不使用大面积底色。 */
@Composable
private fun FirstUseActions(agreed: Boolean, onAgreedChange: (Boolean) -> Unit,
                            onAgree: () -> Unit, onDecline: () -> Unit) {
    Column(Modifier.fillMaxWidth().background(MiuixTheme.colorScheme.surface)
        .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal))
        .padding(horizontal = 19.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(Modifier.fillMaxWidth().heightIn(min = 48.dp)
            .toggleable(value = agreed, role = Role.Checkbox, onValueChange = onAgreedChange)
            .padding(horizontal = 6.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Checkbox(state = if (agreed) ToggleableState.On else ToggleableState.Off,
                onClick = null, modifier = Modifier.size(24.dp).clearAndSetSemantics { })
            Text("我已阅读并了解使用须知", modifier = Modifier.weight(1f), style = MiuixTheme.textStyles.body2)
        }
        TextButton("同意并进入", onClick = onAgree, enabled = agreed,
            modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp),
            colors = ButtonDefaults.textButtonColorsPrimary())
        TextButton("退出", onClick = onDecline, modifier = Modifier.align(Alignment.CenterHorizontally),
            colors = ButtonDefaults.textButtonColors(color = Color.Transparent,
                textColor = MiuixTheme.colorScheme.onSurfaceVariantSummary))
    }
}
