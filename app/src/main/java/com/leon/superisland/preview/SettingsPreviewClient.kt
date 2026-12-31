package com.leon.superisland.preview

import android.app.BroadcastOptions
import android.content.Context
import android.content.Intent
import android.os.*
import android.view.MotionEvent
import android.view.SurfaceControlViewHost
import android.view.SurfaceView
import java.util.concurrent.atomic.AtomicLong

/** 通过带发送方身份的显式广播请求原生预览，画面以系统 Surface 承载。 */
class SettingsPreviewClient(private val context: Context, private val view: SurfaceView,
                            private val status: (String) -> Unit, private val phase: (String, String) -> Unit = { _, _ -> },
                            private val onReady: () -> Unit = {}, private val onFailure: (String) -> Unit = {}) {
    private var requestId = 0L
    private var revision = 0L
    private var closed = false
    private var active = false
    private var attached = false
    private var hostToken: IBinder? = null
    private var surfaceWidth = 0
    private var surfaceHeight = 0
    private var sessionWallpaper: ByteArray? = null
    private var desired: PreviewConfiguration? = null
    private var desiredReplay = 0
    private var sent: PreviewConfiguration? = null
    private var sentReplay = -1
    private var updateScheduled = false
    private var waitAttachAttempts = 0
    private var readyDelivered = false
    private var readyFallback: Runnable? = null
    private var pendingConfig: PreviewConfiguration? = null
    private var pendingWallpaper: ByteArray? = null
    private var pendingReplay = 0
    private val retryAttach = Runnable {
        val config = pendingConfig
        val wallpaper = pendingWallpaper
        if (closed || config == null || wallpaper == null) return@Runnable
        show(config, wallpaper, pendingReplay)
    }
    private val touchRouter = PreviewTouchRouter()
    private var touchActive = false
    private var lastTouchX = 0f
    private var lastTouchY = 0f
    private var lastTouchDownTime = 0L
    private val main = Handler(Looper.getMainLooper())
    private val updateFrame = Runnable {
        updateScheduled = false
        if (!closed) sendUpdateIfNeeded()
    }
    private val messenger = Messenger(Handler(Looper.getMainLooper()) { message ->
        val data = message.data
        val surface = data.getParcelable("surface", SurfaceControlViewHost.SurfacePackage::class.java)
        if (closed || !active || data.getLong("request") != requestId) { surface?.release(); return@Handler true }
        if (data.getBoolean("closed")) {
            surface?.release()
            if (data.getLong("revision") != revision) return@Handler true
            resetSession()
            val reason = data.getString("status") ?: "预览连接已结束，请重播重试"
            status(reason); onFailure(reason)
            return@Handler true
        }
        if (surface != null) {
            // SurfaceView 接管此副本，后续由它释放。
            try {
                view.setChildSurfacePackage(surface)
                view.alpha = 1f
            } catch (error: RuntimeException) {
                surface.release()
                send(SettingsPreviewProtocol.CLOSE)
                resetSession()
                status("预览画面连接失败，请重播重试"); onFailure("预览画面连接失败，请重播重试")
                return@Handler true
            }
            attached = true
            val openingRequest = requestId
            readyDelivered = false
            readyFallback?.let { main.removeCallbacks(it) }
            // 给客户端 Surface 的挂接事务留出合成时间，再启动整个抽屉。
            view.postOnAnimation { view.postOnAnimation { deliverReady(openingRequest) } }
            val fallback = Runnable { deliverReady(openingRequest) }
            readyFallback = fallback
            main.postDelayed(fallback, 120)
            sendUpdateIfNeeded()
        }
        if (data.getLong("revision") == revision) {
            if (data.containsKey("touchEnabled")) {
                val enabled = data.getBoolean("touchEnabled")
                val left = data.getFloat("touchLeft"); val top = data.getFloat("touchTop")
                val right = data.getFloat("touchRight"); val bottom = data.getFloat("touchBottom")
                if (!touchRouter.matches(enabled, left, top, right, bottom)) {
                    if (touchActive) cancelTouch()
                    touchRouter.configure(enabled, left, top, right, bottom)
                }
            }
            data.getString("status")?.let {
                if (attached) main.removeCallbacks(timeout)
                status(it)
            }
            if (sent == desired && sentReplay == desiredReplay) {
                data.getString("phase")?.let { phase(it, data.getString("phaseLabel") ?: it) }
            }
        }
        true
    })
    private val timeout = Runnable {
        if (!closed && active) {
            send(SettingsPreviewProtocol.CLOSE)
            resetSession()
            status("SystemUI 预览未响应，请重启相关进程后重试")
            onFailure("SystemUI 预览未响应，请重启相关进程后重试")
        }
    }
    private val keepAlive = object : Runnable {
        override fun run() {
            if (closed || !active) return
            send(SettingsPreviewProtocol.KEEP)
            main.postDelayed(this, 1500)
        }
    }

    /** 同一 Surface 内更新候选，首次连接期间只保留最后一次选择。 */
    fun show(configuration: PreviewConfiguration, wallpaper: ByteArray, replay: Int = 0) {
        if (closed) return
        if (Build.VERSION.SDK_INT < 34) {
            onFailure("当前系统版本不支持原生预览")
            return
        }
        if (view.hostToken == null || view.width == 0 || view.height == 0) {
            pendingConfig = configuration
            pendingWallpaper = wallpaper
            pendingReplay = replay
            if (waitAttachAttempts == 0) status("正在准备预览视图…")
            if (waitAttachAttempts < 20) {
                waitAttachAttempts++
                main.removeCallbacks(retryAttach)
                main.postDelayed(retryAttach, 100)
            } else {
                pendingConfig = null
                pendingWallpaper = null
                waitAttachAttempts = 0
                status("预览视图尚未就绪，请重试")
                onFailure("预览视图尚未就绪，请重试")
            }
            return
        }
        pendingConfig = null
        pendingWallpaper = null
        waitAttachAttempts = 0
        main.removeCallbacks(retryAttach)
        desired = configuration
        desiredReplay = replay
        if (active && hostToken == view.hostToken && surfaceWidth == view.width && surfaceHeight == view.height
            && sessionWallpaper === wallpaper) {
            if (attached && !updateScheduled) {
                updateScheduled = true
                view.postOnAnimation(updateFrame)
            }
            return
        }
        if (active) send(SettingsPreviewProtocol.CLOSE)
        resetSession()
        requestId = sequence.incrementAndGet()
        revision = 1L
        active = true
        hostToken = view.hostToken
        surfaceWidth = view.width
        surfaceHeight = view.height
        sessionWallpaper = wallpaper
        sent = configuration
        sentReplay = replay
        val data = parameters(configuration).apply {
            putBinder("hostToken", hostToken)
            putParcelable("callback", messenger)
            putByteArray("wallpaper", wallpaper)
            putInt("width", view.width); putInt("height", view.height)
        }
        status("正在连接原生预览…")
        send(SettingsPreviewProtocol.OPEN, data)
        scheduleTimeout()
        main.postDelayed(keepAlive, 1500)
    }

    /** 连接故障时重新建立当前预览会话。 */
    fun retry(configuration: PreviewConfiguration, wallpaper: ByteArray, replay: Int) {
        if (active) send(SettingsPreviewProtocol.CLOSE)
        resetSession()
        show(configuration, wallpaper, replay)
    }

    /** 更新和重播沿用会话，只发送候选配置，不重建 Surface 或重传壁纸。 */
    private fun sendUpdateIfNeeded() {
        val configuration = desired ?: return
        if (!active || !attached || (sent == configuration && sentReplay == desiredReplay)) return
        cancelTouch()
        touchRouter.configure(false, 0f, 0f, 0f, 0f)
        revision++
        sent = configuration
        sentReplay = desiredReplay
        send(SettingsPreviewProtocol.UPDATE, parameters(configuration).apply { putParcelable("callback", messenger) })
        scheduleTimeout()
    }

    /** 只转发从当前原生挖孔热区开始的手势，其他触摸留给父级滚动。 */
    fun dispatchTouch(event: MotionEvent): Boolean {
        if (closed || !active || !attached || !touchRouter.accept(event.actionMasked, event.x, event.y)) return false
        if (event.actionMasked == MotionEvent.ACTION_DOWN) {
            touchActive = true
            view.parent?.requestDisallowInterceptTouchEvent(true)
        }
        lastTouchX = event.x; lastTouchY = event.y; lastTouchDownTime = event.downTime
        sendTouch(event.actionMasked, event.x, event.y, event.pointerCount, event.downTime, event.eventTime)
        if (event.actionMasked == MotionEvent.ACTION_UP || event.actionMasked == MotionEvent.ACTION_CANCEL) {
            touchActive = false
            view.parent?.requestDisallowInterceptTouchEvent(false)
        }
        return true
    }

    private fun sendTouch(action: Int, x: Float, y: Float, pointers: Int, downTime: Long, eventTime: Long) {
        send(SettingsPreviewProtocol.TOUCH, Bundle().apply {
            putInt("touchAction", action); putFloat("touchX", x); putFloat("touchY", y)
            putInt("touchPointerCount", pointers); putLong("touchDownTime", downTime); putLong("touchEventTime", eventTime)
        })
    }

    private fun cancelTouch() {
        if (touchActive && active) sendTouch(MotionEvent.ACTION_CANCEL, lastTouchX, lastTouchY, 1,
            lastTouchDownTime, SystemClock.uptimeMillis())
        touchActive = false
        touchRouter.configure(false, 0f, 0f, 0f, 0f)
        view.parent?.requestDisallowInterceptTouchEvent(false)
    }

    private fun parameters(configuration: PreviewConfiguration) = configuration.toBundle().apply {
        putInt("replay", desiredReplay)
        val metrics = context.resources.displayMetrics
        putInt("screenWidth", metrics.widthPixels); putInt("screenHeight", metrics.heightPixels)
        putInt("rotation", view.display?.rotation ?: 0)
        val cutout = view.rootWindowInsets?.displayCutout?.boundingRects
            ?.firstOrNull { !it.isEmpty && (it.top == 0 || it.top < metrics.heightPixels / 4) }
        putBoolean("hasCutout", cutout != null)
        cutout?.let {
            putInt("cameraCenterY", it.centerY())
            putInt("cutoutLeft", it.left); putInt("cutoutTop", it.top)
            putInt("cutoutRight", it.right); putInt("cutoutBottom", it.bottom)
        }
        putBoolean("reduceMotion", android.provider.Settings.Global.getFloat(context.contentResolver,
            android.provider.Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f)
    }

    private fun deliverReady(openingRequest: Long) {
        if (readyDelivered) return
        readyDelivered = true
        readyFallback?.let { main.removeCallbacks(it) }
        readyFallback = null
        if (!closed && active && attached && requestId == openingRequest) onReady()
    }

    private fun scheduleTimeout() {
        main.removeCallbacks(timeout)
        main.postDelayed(timeout, 5000)
    }

    private fun resetSession() {
        cancelTouch()
        view.alpha = 0f
        view.removeCallbacks(updateFrame)
        updateScheduled = false
        active = false
        attached = false
        sent = null
        sentReplay = -1
        sessionWallpaper = null
        readyFallback?.let { main.removeCallbacks(it) }
        readyFallback = null
        readyDelivered = false
        main.removeCallbacks(retryAttach)
        pendingConfig = null
        pendingWallpaper = null
        waitAttachAttempts = 0
        main.removeCallbacks(timeout)
        main.removeCallbacks(keepAlive)
    }

    /** 面板退出动画结束或实际 Surface 销毁后关闭当前会话。 */
    fun close() {
        if (closed) return
        cancelTouch()
        if (active) send(SettingsPreviewProtocol.CLOSE)
        closed = true
        readyFallback = null
        readyDelivered = false
        pendingConfig = null
        pendingWallpaper = null
        waitAttachAttempts = 0
        view.removeCallbacks(updateFrame)
        updateScheduled = false
        main.removeCallbacksAndMessages(null)
    }

    private fun send(operation: Int, data: Bundle = Bundle()) {
        if (Build.VERSION.SDK_INT < 34) return
        data.putLong("request", requestId)
        data.putLong("revision", revision)
        data.putInt("operation", operation)
        val intent = Intent(SettingsPreviewProtocol.ACTION).setPackage("com.android.systemui").putExtras(data)
        runCatching { context.sendBroadcast(intent, null, BroadcastOptions.makeBasic().setShareIdentityEnabled(true).toBundle()) }
            .onFailure { status("预览通信失败，${it.message}"); onFailure("预览通信失败，${it.message}") }
    }

    companion object { private val sequence = AtomicLong(System.currentTimeMillis()) }
}
