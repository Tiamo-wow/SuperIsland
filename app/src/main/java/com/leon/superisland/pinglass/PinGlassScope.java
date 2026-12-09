package com.leon.superisland.pinglass;

/** 仅接受普通 PIN 页本身，排除派生页面。 */
final class PinGlassScope {
    private PinGlassScope() { }

    static boolean isExactPage(Object value, Class<?> pageClass) {
        return value != null && pageClass != null && value.getClass() == pageClass;
    }
}
