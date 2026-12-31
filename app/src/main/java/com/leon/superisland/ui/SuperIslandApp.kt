package com.leon.superisland.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.updateTransition
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.leon.superisland.diagnostics.*
import com.leon.superisland.settings.*
import com.leon.superisland.system.LauncherIconController
import com.leon.superisland.system.RootController
import com.leon.superisland.system.RootShell
import com.leon.superisland.ui.licenses.OpenSourceComponent
import com.leon.superisland.ui.navigation.AppDestination
import com.leon.superisland.ui.navigation.SketchTopBar
import com.leon.superisland.ui.navigation.SketchDock
import com.leon.superisland.ui.navigation.PageContent
import com.leon.superisland.ui.navigation.PageEntry
import com.leon.superisland.ui.components.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import top.yukonga.miuix.kmp.basic.*
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.extended.*
import top.yukonga.miuix.kmp.icon.extended.Download
import top.yukonga.miuix.kmp.icon.extended.More
import top.yukonga.miuix.kmp.icon.extended.Refresh

/** 应用外壳负责导航、可用状态和操作反馈，各功能页面分别实现。 */
@Composable
fun SuperIslandApp(state: SettingsUiState, diagnosticLogStore: DiagnosticLogStore, onExit: () -> Unit,
                   onExportLogs: suspend (Boolean, (String) -> Unit) -> LogExportResult) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val checker = remember { EnvironmentChecker(context) }
    val connected by RemoteSettingsBridge.connected.collectAsState()
    var connecting by remember { mutableStateOf(true) }
    var environment by remember { mutableStateOf<EnvironmentSnapshot?>(null) }
    var refreshVersion by remember { mutableIntStateOf(0) }
    var destinationName by rememberSaveable { mutableStateOf(AppDestination.OVERVIEW.name) }
    var selectedTabName by rememberSaveable { mutableStateOf(AppDestination.OVERVIEW.name) }
    var history by rememberSaveable { mutableStateOf(listOf<String>()) }
    var firstUse by remember { mutableStateOf(!state.store.hasAcceptedDisclaimer()) }
    var restartConfirm by remember { mutableStateOf(false) }
    var restarting by remember { mutableStateOf(false) }
    var clearConfirm by remember { mutableStateOf(false) }
    var logMenu by remember { mutableStateOf(false) }
    var exportOptions by remember { mutableStateOf(false) }
    var exporting by remember { mutableStateOf(false) }
    var exportStage by remember { mutableStateOf("正在收集模块日志…") }
    var refreshingLogs by remember { mutableStateOf(false) }
    var entries by remember { mutableStateOf(emptyList<DiagnosticLogEntry>()) }
    var logError by remember { mutableStateOf<String?>(null) }
    var moduleHint by remember { mutableStateOf<String?>(null) }
    var rootAvailable by remember { mutableStateOf<Boolean?>(null) }
    var rootPrompt by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    var componentName by rememberSaveable { mutableStateOf("Miuix") }
    val holder = rememberSaveableStateHolder()
    val destination = AppDestination.valueOf(destinationName)
    val requestedPage = PageEntry(destination, history.size)
    var transitionPage by remember { mutableStateOf(requestedPage) }
    val pageTransition = updateTransition(transitionPage, label = "页面导航")
    val availability = ModuleAvailability.from(environment, connected, connecting)

    fun canNavigate() = !pageTransition.isRunning && pageTransition.targetState.destination.name == destinationName

    fun navigate(target: AppDestination) {
        if (!canNavigate() || target.name == destinationName) return
        history = history + destinationName
        destinationName = target.name
    }

    fun back() {
        if (!canNavigate()) return
        destinationName = history.lastOrNull() ?: selectedTabName
        history = history.dropLast(1)
    }

    /** 检查 su 是否可用；结果缓存到本次页面会话。 */
    suspend fun checkRoot(): Boolean {
        val result = withContext(Dispatchers.IO) {
            runCatching { RootShell.execute("id -u", 5) }.getOrNull()
        }
        val granted = result != null && result.success &&
            result.output.lineSequence().any { it.trim() == "0" }
        rootAvailable = granted
        return granted
    }

    fun refreshLogs() {
        if (refreshingLogs) return
        scope.launch {
            refreshingLogs = true
            try {
                val result = withContext(Dispatchers.IO) { diagnosticLogStore.readResult() }
                val appEntries = result.getOrNull()?.let(DiagnosticLogParser::parse).orEmpty()
                val granted = rootAvailable ?: checkRoot()
                val moduleResult = if (granted) withContext(Dispatchers.IO) {
                    runCatching { RootModuleLogReader().read(2000) }
                } else null
                moduleHint = when {
                    !granted ->
                        "未获得 Root 授权，仅显示应用日志；模块日志需要用 Root 读取。"
                    moduleResult?.exceptionOrNull() != null ->
                        "模块日志未读取：${moduleResult.exceptionOrNull()?.message ?: "未知原因"}"
                    else -> null
                }
                entries = (appEntries + (moduleResult?.getOrDefault(emptyList()) ?: emptyList()))
                    .sortedByDescending { it.timestamp }
                logError = result.exceptionOrNull()?.message
            } finally { refreshingLogs = false }
        }
    }

    fun exportLogs(includeApks: Boolean) {
        if (exporting) return
        exporting = true
        exportStage = "正在收集模块日志…"
        scope.launch {
            try {
                val result = onExportLogs(includeApks) { stage ->
                    scope.launch(Dispatchers.Main.immediate) { if (exporting) exportStage = stage }
                }
                message = if (result.success) "诊断包已保存到 ${result.displayPath}" +
                    (result.warningMessage?.let { "\n$it" } ?: "")
                else {
                    diagnosticLogStore.appendError("导出诊断包失败", null, details = listOf(result.errorMessage ?: "请重试"))
                    "导出失败，${result.errorMessage ?: "请重试"}"
                }
            } catch (error: Exception) {
                diagnosticLogStore.appendError("导出诊断包失败", error)
                message = "导出失败，${error.message ?: "请重试"}"
            }
            finally { exporting = false }
        }
    }

    LaunchedEffect(Unit) {
        delay(1500)
        connecting = false
    }
    LaunchedEffect(refreshVersion) {
        environment = withContext(Dispatchers.IO) { checker.check() }
        if (state.values.logs) environment?.let { snapshot ->
            diagnosticLogStore.append("系统状态已读取", details = listOf("HyperOS：${snapshot.hyperOsVersion}",
                "SystemUI：${snapshot.systemUiVersion}", "系统界面组件：${snapshot.systemInterfaceVersion}",
                "LSPosed 连接：$connected"))
        }
    }
    DisposableEffect(lifecycle) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) { state.reload(); refreshVersion++ }
            if (event == Lifecycle.Event.ON_STOP && state.values.preview) state.update { setDebugPreviewEnabled(false) }
        }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }
    LaunchedEffect(destination, state.values.logs) {
        if (destination == AppDestination.LOGS && state.values.logs) refreshLogs()
    }
    LaunchedEffect(availability.canConfigure, state.values.enabled) {
        if ((!availability.canConfigure || !state.values.enabled) && destination in listOf(AppDestination.LOCKSCREEN, AppDestination.APP_LOCK, AppDestination.APPEARANCE, AppDestination.BORDER_GLOW, AppDestination.PIN_LAYOUT)) {
            destinationName = AppDestination.OVERVIEW.name
            history = emptyList()
        }
    }
    // 返回一级页的动画尚未结束时，继续拦截第二次返回，避免误退出应用。
    BackHandler(!destination.isTopLevel || !canNavigate()) { back() }

    if (firstUse) {
        FirstUseScreen(onAgree = {
            state.update { acceptDisclaimer() }
            firstUse = false
        }, onDecline = onExit)
        return
    }

    Scaffold(contentWindowInsets = WindowInsets(0, 0, 0, 0)) { _ ->
        Box(Modifier.fillMaxSize()) {
            pageTransition.PageContent(requestedPage, { transitionPage = it },
                availability.canConfigure && state.values.enabled) { page, active ->
                holder.SaveableStateProvider(page.name) {
                    Scaffold(topBar = {
                        SketchTopBar(page, ::back) {
                            if (page == AppDestination.OVERVIEW) SketchIconButton(MiuixIcons.Refresh, "重启相关进程") {
                                if (!restarting) restartConfirm = true
                            }
                            if (page == AppDestination.LOGS) {
                                SketchIconButton(MiuixIcons.Download, if (exporting) "正在导出" else "导出日志", onClick = {
                                    if (!exporting) exportOptions = true
                                })
                                SketchIconButton(MiuixIcons.More, "日志操作") { logMenu = true }
                            }
                        }
                    }, bottomBar = {
                        if (page.isTopLevel) SketchDock(selectedTabName) { target ->
                            if (!canNavigate()) return@SketchDock
                            selectedTabName = target.name; destinationName = target.name; history = emptyList()
                            transitionPage = PageEntry(target, 0)
                        }
                    }) { padding ->
                        Box(Modifier.fillMaxSize().padding(padding)) {
                            when (page) {
                                AppDestination.OVERVIEW -> OverviewScreen(state, availability, ::navigate,
                                    onCheck = { refreshVersion++ }, onHelp = { message = "在 LSPosed 中启用模块，并勾选系统界面、系统界面组件及安全中心。首次启用后重启相关进程。当前仅支持 HyperOS 4。" })
                                AppDestination.LOCKSCREEN -> LockscreenScreen(state, active,
                                    onAppearance = { navigate(AppDestination.APPEARANCE) },
                                    onPinLayout = { navigate(AppDestination.PIN_LAYOUT) })
                                AppDestination.PIN_LAYOUT -> PinLayoutScreen(state, active)
                                AppDestination.APP_LOCK -> AppLockScreen(state) { navigate(AppDestination.APPEARANCE) }
                                AppDestination.APPEARANCE -> AnimationAppearanceScreen(state, active, onBorderGlow = { navigate(AppDestination.BORDER_GLOW) })
                                AppDestination.BORDER_GLOW -> BorderGlowScreen(state, active)
                                AppDestination.SETTINGS -> SettingsScreen(state, onLauncherChanged = { hidden ->
                                    if (LauncherIconController.setHidden(context, hidden)) state.update { setLauncherIconHidden(hidden) }
                                    else message = "桌面图标设置失败"
                                }, onLicenses = { navigate(AppDestination.LICENSES) })
                                AppDestination.LOGS -> LogScreen(state.values.logs, entries, logError, refreshingLogs, moduleHint,
                                    onEnabledChanged = { enabled ->
                                        if (!enabled && state.values.logs) diagnosticLogStore.append("日志模式已关闭")
                                        state.update { setDiagnosticEnabled(enabled) }
                                        if (enabled) {
                                            diagnosticLogStore.append("日志模式已开启")
                                            scope.launch {
                                                if (!checkRoot()) rootPrompt = true
                                                refreshLogs()
                                            }
                                        }
                                    }, onRefresh = ::refreshLogs)
                                AppDestination.LICENSES -> OpenSourceLicensesScreen {
                                    if (canNavigate()) {
                                        componentName = it.name
                                        navigate(AppDestination.LICENSE_DETAIL)
                                    }
                                }
                                AppDestination.LICENSE_DETAIL -> OpenSourceComponentScreen(OpenSourceComponent.bundled.firstOrNull { it.name == componentName } ?: OpenSourceComponent.bundled.first())
                            }
                        }
                    }
                }
            }
            LogExportDialog(show = exportOptions, onDismiss = { exportOptions = false }, onConfirm = ::exportLogs)
            SketchDialog(show = exporting, title = "导出诊断包", summary = exportStage, onDismiss = {}) {}
            SketchDialog(show = logMenu, title = "日志操作", onDismiss = { logMenu = false }) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    SketchMenuRow("刷新记录", resource = MiuixIcons.Refresh, onClick = { logMenu = false; refreshLogs() })
                    SketchMenuRow("清除本机应用日志", danger = true, resource = MiuixIcons.Delete, onClick = { logMenu = false; clearConfirm = true })
                }
                SketchButton("取消", Modifier.fillMaxWidth().padding(top = 17.dp)) { logMenu = false }
            }
            RestartConfirmDialog(visible = restartConfirm, includeSecurityCenter = state.values.appLock,
                onDismiss = { restartConfirm = false }, onConfirm = { targets ->
                    restartConfirm = false
                    if (!restarting) scope.launch {
                        restarting = true
                        try {
                            val result = withContext(Dispatchers.IO) { RootController.restart(targets, android.os.Process.myUid() / 100000) }
                            message = result.message
                            if (state.values.logs || !result.success) diagnosticLogStore.append("重启相关进程", if (result.success) "INFO" else "ERROR", "Root", result.details)
                        } finally { restarting = false }
                    }
                })
            SketchDialog(show = rootPrompt, title = "需要 Root 授权",
                summary = "模块运行日志保存在 LSPosed 日志目录，需要 Root 才能读取。请在 KernelSU 或 Magisk 中为本应用授予 Root 权限后重新检测；未授权时页面只显示应用日志。",
                onDismiss = { rootPrompt = false }) {
                SketchButton("重新检测", Modifier.fillMaxWidth(), primary = true, onClick = {
                    scope.launch { if (checkRoot()) { rootPrompt = false; refreshLogs() } }
                })
                Spacer(Modifier.height(17.dp))
                SketchButton("暂不授权", Modifier.fillMaxWidth(), onClick = { rootPrompt = false })
            }
            SketchDialog(show = clearConfirm, title = "清除日志？", summary = "清除本机保存的应用日志。模块日志由 LSPosed 记录，无法在此清除，可到 LSPosed 管理器中清理。", onDismiss = { clearConfirm = false }) {
                Row(horizontalArrangement = Arrangement.spacedBy(11.dp)) {
                    SketchButton(text = "取消", modifier = Modifier.weight(1f), onClick = { clearConfirm = false })
                    SketchButton(text = "清除", modifier = Modifier.weight(1f), danger = true, onClick = {
                        clearConfirm = false
                        scope.launch {
                            if (withContext(Dispatchers.IO) { diagnosticLogStore.clear() }) {
                                message = "应用日志已清除，模块日志仍保留在 LSPosed 日志中。"
                                refreshLogs()
                            } else message = "日志清除失败，请重试。"
                        }
                    })
                }
            }
            SketchDialog(show = message != null, title = "SuperIsland", summary = message ?: "", onDismiss = { message = null }) {
                SketchButton(text = "知道了", modifier = Modifier.fillMaxWidth(), onClick = { message = null })
            }
        }
    }
}
