package com.leon.superisland.applock;

import android.content.Context;
import android.os.Handler;

/** 首次识别后等待用户点击，重试资格继续依据安全中心的当前状态。 */
final class AppLockRetryPolicy {
    private static final int AUTOMATIC_RETRY_MESSAGE = 2;

    private AppLockRetryPolicy() { }

    /** 原生失败处理结束后取消自动重试，其他认证消息继续执行。 */
    static void cancelAutomaticRetry(AppLockTarget target, Object owner) throws ReflectiveOperationException {
        Handler handler = target.handler(owner);
        handler.removeMessages(AUTOMATIC_RETRY_MESSAGE);
    }

    /** 仅在原生次数、正在识别和凭据限制均允许时接受一次点击请求。 */
    static boolean canRetry(AppLockTarget target, Object owner, Context context)
            throws ReflectiveOperationException {
        Handler handler = target.handler(owner);
        int failures = target.faceFailures(context);
        return failures < 3 && !handler.hasMessages(AUTOMATIC_RETRY_MESSAGE)
                && target.faceEnabled(owner) && !target.faceScanning(owner)
                && !target.faceRestricted(owner) && !target.authenticationAccepted(owner)
                && !target.blockedByLockscreen(owner);
    }
}
