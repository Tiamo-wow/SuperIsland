package com.leon.superisland.ui

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.leon.superisland.ui.components.*
import com.leon.superisland.ui.licenses.OpenSourceComponent
import top.yukonga.miuix.kmp.basic.BasicComponent
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.extended.ChevronForward
import top.yukonga.miuix.kmp.preference.ArrowPreference
import top.yukonga.miuix.kmp.theme.MiuixTheme

/** 默认突出界面组件，其他开源组件可以在同页展开查看。 */
@Composable
fun OpenSourceLicensesScreen(onComponent: (OpenSourceComponent) -> Unit) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    val components = OpenSourceComponent.bundled
    SettingsPage {
        PreferenceGroup { ComponentRow(components.first(), onComponent) }
        LicenseSection("其他开源组件", "AndroidX、Kotlin、libxposed 等 ${components.size - 1} 项", expanded,
            onExpanded = { expanded = !expanded }) {
            components.drop(1).forEach { component ->
                SettingsDivider()
                ComponentRow(component, onComponent)
            }
        }
    }
}

/** 组件介绍、项目入口和许可信息优先展示，长文本默认收起。 */
@Composable
fun OpenSourceComponentScreen(component: OpenSourceComponent) {
    val context = LocalContext.current
    var licenseExpanded by rememberSaveable(component.name) { mutableStateOf(false) }
    var dependenciesExpanded by rememberSaveable(component.name) { mutableStateOf(false) }
    val license = remember(component.licenseAsset) {
        runCatching { context.assets.open(component.licenseAsset).bufferedReader().use { it.readText() } }
            .getOrElse { "许可证读取失败，请重新进入页面。" }
    }
    val dependencies = remember(component.name) {
        runCatching {
            context.assets.open("licenses/runtime-components.txt").bufferedReader().use { reader ->
                reader.readLines().filter { line -> component.groups.any(line::startsWith) }.joinToString("\n")
            }
        }.getOrDefault("依赖明细读取失败")
    }
    SettingsPage {
        Column(Modifier.fillMaxWidth().padding(top = 20.dp, bottom = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
            ComponentLogo(component, 56.dp)
            Text(component.name, style = MiuixTheme.textStyles.title3)
            Text(component.description, style = MiuixTheme.textStyles.body2,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary)
        }
        PreferenceGroup {
            BasicComponent(title = "版本", summary = component.version)
            SettingsDivider()
            SettingsLink("GitHub", summary = component.githubUrl) {
                runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(component.githubUrl))) }
                    .onFailure { Toast.makeText(context, "无法打开 GitHub 链接", Toast.LENGTH_SHORT).show() }
            }
            SettingsDivider()
            BasicComponent(title = "许可证", summary = component.licenseName)
        }
        PreferenceGroup {
            Column(Modifier.padding(20.dp)) {
                Text("版权声明", style = MiuixTheme.textStyles.main, modifier = Modifier.padding(bottom = 10.dp))
                SelectionContainer {
                    Text(component.copyrightNotice, style = MiuixTheme.textStyles.body2,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary)
                }
            }
        }
        LicenseSection("许可证全文", component.licenseId, licenseExpanded, onExpanded = { licenseExpanded = !licenseExpanded }) {
            SelectionContainer(Modifier.padding(20.dp)) { Text(license, style = MiuixTheme.textStyles.body2) }
        }
        LicenseSection("依赖明细", "查看包含的组件与版本", dependenciesExpanded,
            onExpanded = { dependenciesExpanded = !dependenciesExpanded }) {
            SelectionContainer(Modifier.padding(20.dp)) { Text(dependencies, style = MiuixTheme.textStyles.body2) }
        }
    }
}

/** 可展开区域使用 Miuix 分组与操作行，保持默认字体和主题。 */
@Composable
private fun LicenseSection(title: String, summary: String, expanded: Boolean, onExpanded: () -> Unit,
                           content: @Composable ColumnScope.() -> Unit) {
    PreferenceGroup {
        BasicComponent(title = title, summary = summary, onClick = onExpanded,
            endActions = { Icon(MiuixIcons.ChevronForward, null, Modifier.size(22.dp).rotate(if (expanded) -90f else 90f)) })
        if (expanded) content()
    }
}

/** 条目集中展示名称、用途、版本和许可类型。 */
@Composable
private fun ComponentRow(component: OpenSourceComponent, onComponent: (OpenSourceComponent) -> Unit) {
    ArrowPreference(title = component.name, summary = "${component.description}\n${component.version} · ${component.licenseId}",
        startAction = { Box(Modifier.padding(end = 12.dp)) { ComponentLogo(component) } },
        onClick = { onComponent(component) })
}

/** 优先使用随包官方图标，其余组件用统一字母标记。 */
@Composable
private fun ComponentLogo(component: OpenSourceComponent, size: Dp = 40.dp) {
    Box(Modifier.size(size).background(MiuixTheme.colorScheme.secondaryContainer, RoundedCornerShape(10.dp)),
        contentAlignment = Alignment.Center) {
        if (component.logo != null) Image(painterResource(component.logo), null, Modifier.size(size * .8f))
        else Text(component.monogram, style = MiuixTheme.textStyles.body2, color = MiuixTheme.colorScheme.onSecondaryContainer)
    }
}
