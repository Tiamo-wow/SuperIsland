package com.android.systemui.faceisland;

import android.view.View;

/** 判断当前显示的锁屏大岛是否仍属于本模块。 */
final class KeyguardIslandOwnership {
    private KeyguardIslandOwnership() { }

    /** 临时大岛优先，只有可见且数据身份一致时才接管左侧避让。 */
    static boolean ownsCurrent(Object window, Object expectedData) {
        return ownsCurrent(window, expectedData, true);
    }

    /** 收回动画完成后条目仍附着，但其视图可以不可见。 */
    static boolean ownsCurrent(Object window, Object expectedData, boolean requireVisible) {
        return ownsCurrent(window, expectedData, requireVisible, false);
    }

    /** 首次发布启动窗口内允许条目尚未挂出或尚未达到可见 alpha，但已存在的其他数据绝不接管。 */
    static boolean ownsCurrent(Object window, Object expectedData, boolean requireVisible, boolean allowPendingEntry) {
        if (window == null || expectedData == null) return false;
        try {
            Object current = FaceIslandReflect.call(window, "getCurrentTempShowBigIslandState");
            if (current == null) current = FaceIslandReflect.call(window, "getCurrentBigIslandState");
            if (current == null) return allowPendingEntry;
            if (!(current instanceof View)) return false;
            View view = (View) current;
            if (FaceIslandReflect.call(current, "getCurrentIslandData") != expectedData) return false;
            if (!requireVisible) return view.isAttachedToWindow() || allowPendingEntry;
            return view.isAttachedToWindow() && view.isShown() && view.getAlpha() > 0.01f;
        } catch (Exception error) {
            FaceIslandErrorLog.error("判断锁屏岛归属失败", error);
            return false;
        }
    }
}
