package com.leon.superisland.applock;

import java.lang.reflect.Field;
import java.lang.reflect.Method;

/** 访问已核对的安全中心成员，查找失败交给调用方结束本次接管。 */
final class AppLockReflection {
    private AppLockReflection() { }

    static Field field(Class<?> type, String name) throws ReflectiveOperationException {
        for (Class<?> current = type; current != null; current = current.getSuperclass()) {
            try {
                Field field = current.getDeclaredField(name);
                field.setAccessible(true);
                return field;
            } catch (NoSuchFieldException ignored) { }
        }
        throw new NoSuchFieldException(type.getName() + "#" + name);
    }

    static Object get(Object owner, String name) throws ReflectiveOperationException {
        return field(owner.getClass(), name).get(owner);
    }

    static boolean flag(Object owner, String name) throws ReflectiveOperationException {
        return Boolean.TRUE.equals(get(owner, name));
    }

    static Method method(Class<?> type, String name, Class<?>... parameters)
            throws ReflectiveOperationException {
        Method method = type.getDeclaredMethod(name, parameters);
        method.setAccessible(true);
        return method;
    }

    static Object call(Object owner, String name) throws ReflectiveOperationException {
        return method(owner.getClass(), name).invoke(owner);
    }
}
