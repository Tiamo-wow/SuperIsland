package com.leon.superisland.pinglass;

/** 保证高光观察发生异常时，系统触摸处理仍只执行一次。 */
final class PinGlassTouchDispatch {
    interface Original { Object call() throws Throwable; }
    interface Observer { void onAction(int action); }
    private PinGlassTouchDispatch() { }

    static Object dispatch(int action, Observer observer, Original original) throws Throwable {
        if (action == 0) observe(observer, action);
        Object result = original.call();
        if (action == 1 || action == 3) observe(observer, action);
        return result;
    }

    private static void observe(Observer observer, int action) {
        try { observer.onAction(action); }
        catch (Throwable ignored) { }
    }
}
