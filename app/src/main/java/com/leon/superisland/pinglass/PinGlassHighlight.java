package com.leon.superisland.pinglass;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.graphics.drawable.GradientDrawable;
import android.view.View;

/** 单个显示层的按压高光和可取消动画。 */
final class PinGlassHighlight {
    private final View overlay;
    private ValueAnimator animator;
    private Runnable fade;
    private GradientDrawable drawable;
    private boolean released;
    private int generation;

    PinGlassHighlight(View overlay) { this.overlay = overlay; }

    void press(GradientDrawable.Orientation orientation, boolean main) {
        int startingAlpha = drawable == null ? 0 : drawable.getAlpha();
        clear();
        int token = generation;
        drawable = new GradientDrawable();
        drawable.setOrientation(main ? GradientDrawable.Orientation.TOP_BOTTOM : orientation);
        if (main) drawable.setColors(new int[]{0xa0ffffff, 0x80ffffff, 0x58ffffff, 0x34ffffff},
                new float[]{0f, .2f, .68f, 1f});
        else drawable.setColors(new int[]{0x90ffffff, 0x66ffffff, 0x24ffffff, 0, 0},
                new float[]{0f, .08f, .22f, .45f, 1f});
        drawable.setShape(GradientDrawable.OVAL);
        drawable.setAlpha(startingAlpha);
        overlay.setForeground(drawable);
        animator = ValueAnimator.ofInt(startingAlpha, 255);
        animator.setDuration(200);
        animator.addUpdateListener(a -> drawable.setAlpha((Integer) a.getAnimatedValue()));
        animator.addListener(new AnimatorListenerAdapter() {
            @Override public void onAnimationEnd(Animator animation) {
                if (generation == token && released) scheduleFade(token);
            }
        });
        animator.start();
    }

    void release() {
        if (drawable == null) return;
        released = true;
        if (animator == null || !animator.isRunning()) scheduleFade(generation);
    }

    private void scheduleFade(int token) {
        if (fade != null) return;
        fade = () -> {
            fade = null;
            if (token != generation || drawable == null) return;
            GradientDrawable current = drawable;
            animator = ValueAnimator.ofInt(current.getAlpha(), 0);
            animator.setDuration(240);
            animator.addUpdateListener(a -> current.setAlpha((Integer) a.getAnimatedValue()));
            animator.addListener(new AnimatorListenerAdapter() {
                @Override public void onAnimationEnd(Animator animation) {
                    if (generation == token) {
                        overlay.setForeground(null);
                        drawable = null;
                        animator = null;
                    }
                }
            });
            animator.start();
        };
        overlay.postDelayed(fade, 33);
    }

    void clear() {
        generation++;
        if (fade != null) overlay.removeCallbacks(fade);
        fade = null;
        if (animator != null) animator.cancel();
        animator = null;
        overlay.setForeground(null);
        drawable = null;
        released = false;
    }
}
