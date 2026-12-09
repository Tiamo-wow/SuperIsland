package com.leon.superisland.ui

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import com.leon.superisland.ui.components.PreferenceGroup
import com.leon.superisland.ui.components.SettingsLink
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.extended.ContactsCircle

/** 展示开发者名称，并通过系统打开对应的酷安主页。 */
@Composable
fun DeveloperCard() {
    val context = LocalContext.current
    PreferenceGroup {
        SettingsLink("魚xXx卍", summary = "开发者 · 酷安主页", symbol = MiuixIcons.ContactsCircle) {
            runCatching {
                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://www.coolapk.com/u/770111")))
            }.onFailure {
                Toast.makeText(context, "无法打开酷安主页", Toast.LENGTH_SHORT).show()
            }
        }
    }
}
