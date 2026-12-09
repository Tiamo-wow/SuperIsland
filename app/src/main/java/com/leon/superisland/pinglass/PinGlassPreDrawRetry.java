package com.leon.superisland.pinglass;

import android.view.View;
import android.view.ViewTreeObserver;

/** 在页面完成布局后有限次检查，退出页面时移除观察器。 */
final class PinGlassPreDrawRetry implements ViewTreeObserver.OnPreDrawListener,
        View.OnAttachStateChangeListener {
    interface Attempt { boolean run(); }
    private static final int MAX_ATTEMPTS = 3;
    private final View page;
    private final Attempt attempt;
    private final ViewTreeObserver observer;
    private int remaining = MAX_ATTEMPTS;
    private boolean active;

    PinGlassPreDrawRetry(View page, Attempt attempt) {
        this.page = page;
        this.attempt = attempt;
        observer = page.getViewTreeObserver();
    }

    void start() {
        if (active || !page.isAttachedToWindow() || !observer.isAlive()) return;
        active = true;
        try {
            page.addOnAttachStateChangeListener(this);
            observer.addOnPreDrawListener(this);
            page.postInvalidateOnAnimation();
        } catch (RuntimeException | Error error) {
            cancel();
            throw error;
        }
    }

    boolean isActive() { return active; }

    @Override public boolean onPreDraw() {
        if (!active) return true;
        if (!page.isAttachedToWindow()) { cancel(); return true; }
        boolean done = true;
        try { done = attempt.run(); }
        catch (Throwable error) {
            android.util.Log.w("SuperIsland", "PIN_GLASS 布局重试失败", error);
            com.leon.superisland.module.RuntimeSettings.persistError("SuperIsland", "PIN_GLASS 布局重试失败", error);
        }
        finally {
            remaining--;
            if (done || remaining == 0) cancel();
            else {
                try { page.postInvalidateOnAnimation(); }
                catch (Throwable error) { cancel(); }
            }
        }
        return true;
    }

    void cancel() {
        if (!active) return;
        active = false;
        try { if (observer.isAlive()) observer.removeOnPreDrawListener(this); }
        catch (Throwable error) {
            android.util.Log.w("SuperIsland", "PIN_GLASS 移除绘制观察器失败", error);
            com.leon.superisland.module.RuntimeSettings.persistError("SuperIsland", "PIN_GLASS 移除绘制观察器失败", error);
        }
        try { page.removeOnAttachStateChangeListener(this); }
        catch (Throwable error) {
            android.util.Log.w("SuperIsland", "PIN_GLASS 移除页面观察器失败", error);
            com.leon.superisland.module.RuntimeSettings.persistError("SuperIsland", "PIN_GLASS 移除页面观察器失败", error);
        }
    }

    @Override public void onViewAttachedToWindow(View view) { }
    @Override public void onViewDetachedFromWindow(View view) { cancel(); }
}
