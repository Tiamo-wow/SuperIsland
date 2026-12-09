package com.leon.superisland.wallpaperblur;

/** 仅调整壁纸模糊比率，保留其他参数与系统返回结果。 */
final class WallpaperBlurPolicy {
    interface Original { Object call() throws Throwable; }
    interface OriginalWithArguments { Object call(Object[] replacement) throws Throwable; }
    private WallpaperBlurPolicy() { }

    static Object suppressFloatResult(Original original) throws Throwable {
        Object result = original.call();
        return result instanceof Float ? Float.valueOf(0f) : result;
    }

    static Object[] zeroFirstFloat(Object[] arguments, int expectedCount) {
        if (arguments == null || expectedCount <= 0 || arguments.length != expectedCount || !(arguments[0] instanceof Float)) return null;
        Object[] replacement = arguments.clone();
        replacement[0] = Float.valueOf(0f);
        return replacement;
    }

    static Object suppressFirstFloat(Object[] arguments, int expectedCount,
            OriginalWithArguments original) throws Throwable {
        return original.call(zeroFirstFloat(arguments, expectedCount));
    }
}
