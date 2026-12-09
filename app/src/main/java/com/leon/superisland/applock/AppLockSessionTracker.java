package com.leon.superisland.applock;

import android.app.Activity;
import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.os.Process;
import android.os.SystemClock;
import android.view.Display;
import com.leon.superisland.module.RuntimeSettings;
import java.lang.ref.WeakReference;
import java.util.UUID;
import java.util.WeakHashMap;
import java.util.EnumSet;

/** 在安全中心关联原生页面、认证尝试、显示租约和真实重试。 */
final class AppLockSessionTracker {
    private final Handler main = new Handler(Looper.getMainLooper());
    private final String sourceEpoch = UUID.randomUUID().toString();
    private final WeakHashMap<Activity, WeakReference<Object>> controllers = new WeakHashMap<>();
    private final AppLockTarget target;
    private final AppLockNativeFaceVisibility nativeFace;
    private final EnumSet<AppLockScene> supportedScenes = EnumSet.noneOf(AppLockScene.class);
    private WeakReference<Activity> page = new WeakReference<>(null);
    private WeakReference<Object> controller = new WeakReference<>(null);
    private AppLockEventTransport transport;
    private boolean registered, resumed, live, remoteSupported, releaseStarted;
    private long session, startedAt, attempt, sequence, commandSequence, leaseId, leaseUntil, retryUntil;
    private long acceptedAt = -1, releasedAt = -1, hiddenAt = -1;
    private String rendererEpoch = "", status = "OPEN", kind = "NONE";
    private AppLockScene scene;
    private final Runnable heartbeat = new Runnable() {
        @Override public void run() {
            if (!live) return;
            runSafely(() -> {
                if (!enabled() || page.get() == null) {
                    leaseUntil = 0;
                    nativeFace.restoreLocal();
                    close();
                    return;
                }
                hideNativeFace(controller.get());
                emit();
                main.postDelayed(this, AppLockEventProtocol.HEARTBEAT_MS);
            });
        }
    };

    AppLockSessionTracker(AppLockTarget target) {
        this.target = target;
        nativeFace = new AppLockNativeFaceVisibility(target);
    }

    void registered() { registered = true; }
    void enableScene(AppLockScene value) { supportedScenes.add(value); }

    void runSafely(Runnable action) {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            main.post(() -> runSafely(action));
            return;
        }
        try {
            action.run();
        } catch (Throwable error) {
            leaseUntil = 0;
            if (!enabled()) nativeFace.restoreLocal();
            AppLockRuntimeTrace.error("SOURCE_EVENT_FAILED", error);
        }
    }

    private boolean enabled() {
        return registered && RuntimeSettings.moduleEnabled() && RuntimeSettings.appLockEnabled();
    }

    void remoteSupported() { remoteSupported = true; }

    /** 当前支持的应用锁页面直接使用模块样式，原生通知在发布前结束。 */
    boolean suppressNativeNotification(Context context) {
        return enabled() && context instanceof Activity && supported((Activity) context);
    }

    /** 原生动画开始绘制前隐藏本地人脸层，保留其正常播放与结束回调。 */
    void hideNativeFace(Object owner) {
        if (!owns(owner)) return;
        try {
            nativeFace.hide(owner);
        } catch (ReflectiveOperationException error) {
            AppLockRuntimeTrace.error("NATIVE_VISIBILITY_FAILED", error);
        }
    }

    void created(Activity activity) {
        if (!enabled() || !supported(activity)) return;
        close();
        if (transport == null) transport = new AppLockEventTransport(activity, true, null,
                command -> runSafely(() -> command(command)));
        page = new WeakReference<>(activity);
        scene = AppLockScene.resolve(activity.getClass().getName());
        WeakReference<Object> known = controllers.get(activity);
        controller = known == null ? new WeakReference<>(null) : known;
        session++;
        startedAt = Math.max(1, SystemClock.elapsedRealtime());
        attempt = sequence = commandSequence = leaseUntil = retryUntil = 0;
        leaseId++;
        rendererEpoch = "";
        status = "OPEN";
        kind = "NONE";
        acceptedAt = releasedAt = hiddenAt = -1;
        releaseStarted = false;
        live = true;
        resumed = false;
        nativeFace.cancelNotification(activity);
        hideNativeFace(controller.get());
        emit();
        main.postDelayed(heartbeat, AppLockEventProtocol.HEARTBEAT_MS);
    }

    void bound(Object value) {
        try {
            Activity activity = target.activity(value);
            if (activity != null) bound(activity, value);
        } catch (ReflectiveOperationException error) {
            AppLockRuntimeTrace.error("CONTROLLER_BIND_FAILED", error);
        }
    }

    void bound(Activity activity, Object value) {
        if (!isTarget(activity)) return;
        controllers.put(activity, new WeakReference<>(value));
        if (page.get() == activity && live) {
            controller = new WeakReference<>(value);
            hideNativeFace(value);
            emit();
        }
    }

    void resumed(Activity activity) {
        if (!isTarget(activity)) return;
        if (page.get() != activity || !live) created(activity);
        if (page.get() == activity && live) {
            resumed = true;
            emit();
        }
    }

    void focus(Activity activity) {
        if (page.get() == activity && live) emit();
    }

    /** 同一页面实例收到新认证请求时切换会话，旧结果和旧定时任务随之失效。 */
    void newRequest(Activity activity) {
        if (!enabled() || !supported(activity)) return;
        created(activity);
        resumed = activity.hasWindowFocus();
        emit();
    }

    void paused(Activity activity) {
        if (page.get() != activity || !live) return;
        resumed = false;
        if (releasedAt < 0) close();
        else {
            emit();
        }
    }

    void stopped(Activity activity) {
        if (page.get() != activity || !live) return;
        if (releasedAt < 0) {
            close();
            return;
        }
        if (hiddenAt >= 0) return;
        hiddenAt = SystemClock.elapsedRealtime();
        resumed = false;
        status = "CLOSED";
        main.removeCallbacks(heartbeat);
        emit();
        long expectedSession = session;
        main.postDelayed(() -> {
            if (live && session == expectedSession && "CLOSED".equals(status)) close();
        }, AppLockEventProtocol.LEASE_MS);
    }

    void destroyed(Activity activity) {
        controllers.remove(activity);
        stopped(activity);
    }

    void started(Object owner) {
        if (!owns(owner) || acceptedAt >= 0) return;
        try {
            if (!target.faceScanning(owner) || target.faceCancelled(owner)) return;
        } catch (ReflectiveOperationException error) {
            AppLockRuntimeTrace.error("START_STATE_UNAVAILABLE", error);
            return;
        }
        if ("SCANNING".equals(status)) return;
        attempt++;
        retryUntil = 0;
        status = "SCANNING";
        kind = "FACE";
        emit();
    }

    void failed(Object owner) {
        if (!owns(owner) || acceptedAt >= 0) return;
        try {
            if (target.faceCancelled(owner)) return;
            AppLockRetryPolicy.cancelAutomaticRetry(target, owner);
            AppLockRuntimeTrace.event("WAIT_FOR_RETRY_CLICK", session, attempt, "");
        } catch (ReflectiveOperationException error) {
            AppLockRuntimeTrace.error("RETRY_POLICY_UNAVAILABLE", error);
        }
        status = "FAILED";
        emit();
    }

    void stoppedFace(Object owner) {
        if (!owns(owner) || acceptedAt >= 0 || !"SCANNING".equals(status)) return;
        long expectedAttempt = attempt;
        // 原生超时先停止，再紧接着上报失败；给明确结果保留一次主线程调度余量。
        main.postDelayed(() -> runSafely(() -> {
            if (owns(owner) && acceptedAt < 0 && attempt == expectedAttempt && "SCANNING".equals(status)) {
                status = "STOPPED";
                emit();
            }
        }), 32L);
    }

    void accepted(Object owner, String authKind) {
        if (!owns(owner)) return;
        if (acceptedAt >= 0 && (releaseStarted || !"FACE".equals(kind)
                || !"FINGERPRINT".equals(authKind))) return;
        acceptedAt = SystemClock.elapsedRealtime();
        kind = authKind;
        status = "FACE".equals(authKind) ? "FACE_ACCEPTED" : "NON_FACE_ACCEPTED";
        emit();
    }

    void credential(Object owner) {
        if (!owns(owner) || acceptedAt >= 0) return;
        leaseUntil = 0;
        retryUntil = 0;
        kind = "CREDENTIAL";
        status = "CREDENTIAL";
        emit();
    }

    long beforeReleased(Activity activity) {
        if (page.get() != activity || !live) return -1L;
        // 原生放行调用期间也不能再改变已经登记的来源。
        releaseStarted = true;
        if (acceptedAt < 0) {
            acceptedAt = SystemClock.elapsedRealtime();
            kind = "CREDENTIAL";
            status = "NON_FACE_ACCEPTED";
            emit();
        }
        return session;
    }

    void released(Activity activity, long expectedSession) {
        if (page.get() != activity || !live || session != expectedSession || acceptedAt < 0 || releasedAt >= 0) return;
        releasedAt = SystemClock.elapsedRealtime();
        status = "RELEASED";
        emit();
    }

    void cancelled(Activity activity) {
        if (page.get() == activity && live && releasedAt < 0) close();
    }

    private boolean owns(Object owner) {
        return live && owner != null && controller.get() == owner && enabled();
    }

    private boolean isTarget(Activity activity) {
        return activity != null && supportedScenes.contains(AppLockScene.resolve(activity.getClass().getName()));
    }

    private boolean supported(Activity activity) {
        if (!isTarget(activity) || Process.myUid() / 100000 != 0) return false;
        Display display = activity.getDisplay();
        return display != null && display.getDisplayId() == Display.DEFAULT_DISPLAY;
    }

    private boolean foreground() {
        Activity activity = page.get();
        return live && resumed && activity != null && !activity.isFinishing()
                && !activity.isDestroyed() && activity.hasWindowFocus();
    }

    private boolean localFace() {
        Object owner = controller.get();
        try {
            return owner != null && target.localFace(owner);
        } catch (ReflectiveOperationException error) { return false; }
    }

    private boolean retryAllowed() {
        Object owner = controller.get();
        Activity activity = page.get();
        if (!foreground() || !(localFace() || remoteSupported) || owner == null || acceptedAt >= 0
                || !"FAILED".equals(status) || activity.isInMultiWindowMode()) return false;
        try {
            return AppLockRetryPolicy.canRetry(target, owner, activity);
        } catch (ReflectiveOperationException error) { return false; }
    }

    private void command(AppLockEventProtocol.Command command) {
        if (!live || !enabled() || command.sessionId != session
                || !sourceEpoch.equals(command.sourceEpoch) || command.attemptId != attempt) return;
        if ("HELLO".equals(command.action) && !rendererEpoch.equals(command.rendererEpoch)) {
            leaseUntil = 0;
            retryUntil = 0;
            rendererEpoch = command.rendererEpoch;
            commandSequence = 0;
            leaseId++;
            leaseUntil = 0;
        }
        if (!rendererEpoch.equals(command.rendererEpoch) || command.sequence <= commandSequence) return;
        commandSequence = command.sequence;
        if ("HELLO".equals(command.action)) {
            emit();
            return;
        }
        if (command.leaseId != leaseId) return;
        if ("RELEASE".equals(command.action)) {
            leaseUntil = 0;
            retryUntil = 0;
        } else if ("RETRY_READY".equals(command.action)) {
            retryUntil = retryAllowed() ? SystemClock.elapsedRealtime() + AppLockEventProtocol.LEASE_MS : 0;
        } else if ("READY".equals(command.action)
                && (foreground() || releasedAt >= 0)
                && (localFace() || remoteSupported) && !"CREDENTIAL".equals(status)) {
            try {
                boolean firstReady = leaseUntil <= SystemClock.elapsedRealtime();
                nativeFace.hide(controller.get());
                leaseUntil = SystemClock.elapsedRealtime() + AppLockEventProtocol.LEASE_MS;
                if (firstReady) {
                    AppLockRuntimeTrace.event("VISUAL_READY", session, attempt, "local=" + localFace());
                }
            } catch (ReflectiveOperationException error) {
                leaseUntil = 0;
                AppLockRuntimeTrace.error("NATIVE_VISIBILITY_FAILED", error);
            }
        } else if ("RETRY".equals(command.action)) {
            boolean allowed = (leaseUntil > SystemClock.elapsedRealtime()
                    || retryUntil > SystemClock.elapsedRealtime()) && retryAllowed();
            retryUntil = 0;
            AppLockRuntimeTrace.event("RETRY_ACK", session, attempt, "requested=" + allowed);
            if (allowed) {
                try { target.requestRetry(controller.get()); }
                catch (ReflectiveOperationException error) { AppLockRuntimeTrace.error("RETRY_FAILED", error); }
            }
            emit();
        }
    }

    private void emit() {
        if (!live || transport == null) return;
        AppLockEventProtocol.Event event = new AppLockEventProtocol.Event();
        event.sourceEpoch = sourceEpoch;
        event.rendererEpoch = rendererEpoch;
        event.sessionId = session;
        event.startedAtMs = startedAt;
        event.attemptId = attempt;
        event.sequence = ++sequence;
        event.occurredAtMs = SystemClock.elapsedRealtime();
        event.leaseId = leaseId;
        event.foreground = foreground();
        event.localFace = localFace();
        event.visualSupported = controller.get() != null && (event.localFace || remoteSupported);
        event.retryAllowed = retryAllowed();
        event.state = status;
        event.authKind = kind;
        event.acceptedAtMs = acceptedAt;
        event.releasedAtMs = releasedAt;
        event.hiddenAtMs = hiddenAt;
        transport.sendEvent(event);
        AppLockRuntimeTrace.event(status, session, attempt,
                "scene=" + scene + " seq=" + sequence + " foreground=" + event.foreground + " local=" + event.localFace);
    }

    private void close() {
        main.removeCallbacks(heartbeat);
        leaseUntil = 0;
        retryUntil = 0;
        nativeFace.clear();
        if (live) {
            resumed = false;
            status = "CLOSED";
            emit();
        }
        live = false;
        page.clear();
        controller.clear();
        scene = null;
    }
}
