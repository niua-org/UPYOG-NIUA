package org.egov.pg.testsupport;

import java.lang.reflect.Array;
import java.lang.reflect.Constructor;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;

final class BeanExerciseNewInstance {

    private BeanExerciseNewInstance() {
    }

    static Object create(Class<?> clazz) throws Exception {
        Object boxed = boxedInstance(clazz);
        if (boxed != null) {
            return boxed;
        }
        for (Constructor<?> ctor : clazz.getDeclaredConstructors()) {
            if (ctor.getParameterCount() == 0) {
                ctor.setAccessible(true);
                return ctor.newInstance();
            }
        }
        Method builder = null;
        for (Method method : clazz.getMethods()) {
            if (method.getName().equals("builder") && Modifier.isStatic(method.getModifiers())) {
                builder = method;
                break;
            }
        }
        if (builder != null) {
            Object builderInstance = builder.invoke(null);
            return builderInstance.getClass().getMethod("build").invoke(builderInstance);
        }
        for (Constructor<?> ctor : clazz.getDeclaredConstructors()) {
            ctor.setAccessible(true);
            Class<?>[] types = ctor.getParameterTypes();
            Object[] args = new Object[types.length];
            for (int i = 0; i < types.length; i++) {
                args[i] = sample(types[i]);
            }
            try {
                return ctor.newInstance(args);
            } catch (ReflectiveOperationException ignored) {
                // try next constructor
            }
        }
        return null;
    }

    private static Object boxedInstance(Class<?> clazz) {
        if (clazz == Long.class) {
            return 1L;
        }
        if (clazz == Integer.class) {
            return 1;
        }
        if (clazz == Boolean.class) {
            return Boolean.TRUE;
        }
        if (clazz == Double.class) {
            return 1.0d;
        }
        if (clazz == Float.class) {
            return 1.0f;
        }
        if (clazz == Character.class) {
            return 'a';
        }
        if (clazz == Byte.class) {
            return (byte) 1;
        }
        if (clazz == Short.class) {
            return (short) 1;
        }
        return null;
    }

    private static Object sample(Class<?> type) {
        if (type == String.class) {
            return "v1";
        }
        if (type == Long.class || type == long.class) {
            return 1L;
        }
        if (type == Integer.class || type == int.class) {
            return 1;
        }
        if (type == Boolean.class || type == boolean.class) {
            return Boolean.TRUE;
        }
        if (type == BigDecimal.class) {
            return BigDecimal.ONE;
        }
        if (type.isEnum()) {
            Object[] values = type.getEnumConstants();
            return values.length > 0 ? values[0] : null;
        }
        if (type.isArray()) {
            return Array.newInstance(type.getComponentType(), 0);
        }
        if (List.class.isAssignableFrom(type)) {
            return new ArrayList<>();
        }
        if (type == Date.class) {
            return new Date(1L);
        }
        return null;
    }
}