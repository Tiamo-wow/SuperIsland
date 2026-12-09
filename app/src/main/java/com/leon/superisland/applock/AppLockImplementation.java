package com.leon.superisland.applock;

import java.util.Map;

import static com.leon.superisland.applock.AppLockTarget.MethodRole.*;

/** 保存已逐条核对调用语义的两套实现；不按安全中心版本号选择。 */
enum AppLockImplementation {
    LEGACY("face-controller-q", "com.miui.auth.q", "d6.c", "L", "g0", "D", "U", Map.of(
            FACE_START, "l0", FACE_FAILED, "j0", FACE_STOP, "O0",
            FACE_ACCEPTED, "b0", FINGERPRINT_ACCEPTED, "h0", CREDENTIAL, "Q0",
            REQUEST_RETRY, "J0", REGISTER_FACE, "E0", LOCAL_FACE, "Y0", SCREEN_BLOCKED, "t0")),
    CURRENT("face-controller-t", "com.miui.auth.t", "c6.c", "O", "j0", "H", "X", Map.of(
            FACE_START, "o0", FACE_FAILED, "m0", FACE_STOP, "T0",
            FACE_ACCEPTED, "e0", FINGERPRINT_ACCEPTED, "k0", CREDENTIAL, "V0",
            REQUEST_RETRY, "O0", REGISTER_FACE, "J0", LOCAL_FACE, "d1", SCREEN_BLOCKED, "w0"));

    final String implementationId;
    final String controllerClassName;
    final String notificationPublisherClassName;
    final String handlerFieldName;
    final String faceRestrictedFieldName;
    final String releaseMethodName;
    final String cancelMethodName;
    final Map<AppLockTarget.MethodRole, String> controllerMethods;

    AppLockImplementation(String implementationId, String controllerClassName,
            String notificationPublisherClassName, String handlerFieldName,
            String faceRestrictedFieldName, String releaseMethodName, String cancelMethodName,
            Map<AppLockTarget.MethodRole, String> controllerMethods) {
        this.implementationId = implementationId;
        this.controllerClassName = controllerClassName;
        this.notificationPublisherClassName = notificationPublisherClassName;
        this.handlerFieldName = handlerFieldName;
        this.faceRestrictedFieldName = faceRestrictedFieldName;
        this.releaseMethodName = releaseMethodName;
        this.cancelMethodName = cancelMethodName;
        this.controllerMethods = controllerMethods;
    }
}
