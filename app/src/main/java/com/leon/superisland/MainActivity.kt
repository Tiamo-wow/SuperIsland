package com.leon.superisland

import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.View
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.toArgb
import com.leon.superisland.diagnostics.DiagnosticLogExporter
import com.leon.superisland.diagnostics.DiagnosticLogStore
import com.leon.superisland.settings.AppThemeMode
import com.leon.superisland.settings.SettingsStore
import com.leon.superisland.ui.SettingsUiState
import com.leon.superisland.ui.SuperIslandApp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.theme.darkColorScheme
import top.yukonga.miuix.kmp.theme.lightColorScheme

/** 设置入口，统一应用主题、系统栏及前台预览租约。 */
class MainActivity : ComponentActivity() {
    private val settingsStore by lazy { SettingsStore(applicationContext) }
    private val previewHandler = Handler(Looper.getMainLooper())
    private var activityStarted = false
    private val previewHeartbeat = object : Runnable {
        override fun run() {
            if (!activityStarted) return
            settingsStore.refreshDebugPreviewLease()
            previewHandler.postDelayed(this, SettingsStore.DEBUG_PREVIEW_HEARTBEAT_MS)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val logStore = DiagnosticLogStore(applicationContext)
        if (settingsStore.isDiagnosticEnabled()) logStore.append("应用启动", details = listOf("当前版本：${BuildConfig.VERSION_NAME}"))
        val exporter = DiagnosticLogExporter(applicationContext)
        setContent {
            val state = remember { SettingsUiState(settingsStore, logStore) }
            val dark = when (state.values.theme) {
                AppThemeMode.SYSTEM -> isSystemInDarkTheme()
                AppThemeMode.DARK -> true
                AppThemeMode.LIGHT -> false
            }
            val colors = if (dark) darkColorScheme() else lightColorScheme()
            SideEffect { applySystemBars(dark, colors.surface.toArgb()) }
            MiuixTheme(colors = colors) {
                SuperIslandApp(state, logStore, onExit = { finish() }, onExportLogs = { includeApks, onProgress ->
                    withContext(Dispatchers.IO) { exporter.export(logStore, includeApks, onProgress) }
                })
            }
        }
    }

    private fun applySystemBars(dark: Boolean, backgroundColor: Int) {
        var flags = window.decorView.systemUiVisibility
        flags = if (dark) flags and View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR.inv() else flags or View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR
        if (Build.VERSION.SDK_INT >= 26) flags = if (dark) flags and View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR.inv() else flags or View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR
        window.decorView.systemUiVisibility = flags
        window.decorView.setBackgroundColor(backgroundColor)
    }

    override fun onStart() {
        super.onStart()
        activityStarted = true
        previewHandler.post(previewHeartbeat)
    }

    override fun onStop() {
        activityStarted = false
        previewHandler.removeCallbacks(previewHeartbeat)
        settingsStore.clearDebugPreviewLease()
        super.onStop()
    }
}
