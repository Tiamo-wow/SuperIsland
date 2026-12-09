package com.leon.superisland.applock;

import android.view.View;
import android.app.NotificationManager;
import android.content.Context;
import java.lang.ref.WeakReference;

/** 在模块启用期间隐藏原生人脸层，原动画及放行回调继续运行。 */
final class AppLockNativeFaceVisibility {
    private final AppLockTarget target;
    private WeakReference<View> hidden = new WeakReference<>(null);
    private float originalAlpha;

    AppLockNativeFaceVisibility(AppLockTarget target) {
        this.target = target;
    }

    void hide(Object controller) throws ReflectiveOperationException {
        if (controller == null) return;
        View view = target.faceView(controller);
        if (view == null) return;
        if (hidden.get() != view) {
            restoreLocal();
            originalAlpha = view.getAlpha();
            hidden = new WeakReference<>(view);
        }
        view.setAlpha(0.0f);
    }

    /** 移除当前应用锁此前留下的原生通知，后续请求由入口直接拦截。 */
    void cancelNotification(Context context) {
        NotificationManager manager = context.getSystemService(NotificationManager.class);
        if (manager != null) manager.cancel(10000);
    }

    void restoreLocal() {
        View view = hidden.get();
        hidden.clear();
        if (view != null && view.getAlpha() == 0.0f) view.setAlpha(originalAlpha);
    }

    void clear() {
        restoreLocal();
    }
}
