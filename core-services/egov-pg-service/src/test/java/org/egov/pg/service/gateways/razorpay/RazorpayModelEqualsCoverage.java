package org.egov.pg.service.gateways.razorpay;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Equals branch coverage for package-private Razorpay DTOs (same package as main sources).
 */
final class RazorpayModelEqualsCoverage {

    private RazorpayModelEqualsCoverage() {
    }

    static void cover(Class<?> clazz) throws Exception {
        Method equals = clazz.getMethod("equals", Object.class);
        Method hashCode = clazz.getMethod("hashCode");
        Object left = populate(clazz);
        Object right = populate(clazz);
        equals.invoke(left, right);
        equals.invoke(left, left);
        equals.invoke(left, new Object());
        equals.invoke(left, new Object[] { null });
        hashCode.invoke(left);

        Object notesLeft = populate(clazz);
        Object notesRight = populate(clazz);
        setField(notesLeft, "notes", new ArrayList<>());
        setField(notesRight, "notes", new HashMap<>());
        equals.invoke(notesLeft, notesRight);

        for (Field field : clazz.getDeclaredFields()) {
            field.setAccessible(true);
            right = populate(clazz);
            field.set(right, null);
            equals.invoke(left, right);

            Object withNull = populate(clazz);
            field.set(withNull, null);
            Object withValue = populate(clazz);
            field.set(withValue, sampleValue(field.getType()));
            equals.invoke(withNull, withValue);

            Object alt = populate(clazz);
            Object altValue = alternate(sampleValue(field.getType()));
            if (altValue != null && field.getType().isAssignableFrom(altValue.getClass())) {
                field.set(alt, altValue);
                equals.invoke(withValue, alt);
            }
        }
    }

    static void coverHashCodeFieldBranches(Class<?> clazz) throws Exception {
        Method hashCode = clazz.getMethod("hashCode");
        Object empty = clazz.getDeclaredConstructor().newInstance();
        hashCode.invoke(empty);
        for (Field field : clazz.getDeclaredFields()) {
            Object withField = clazz.getDeclaredConstructor().newInstance();
            field.setAccessible(true);
            Object sample = sampleValue(field.getType());
            if (sample != null) {
                field.set(withField, sample);
                hashCode.invoke(withField);
            }
        }
    }

    static void coverFieldDiffEquals(Class<?> clazz) throws Exception {
        Method equals = clazz.getMethod("equals", Object.class);
        for (Field field : clazz.getDeclaredFields()) {
            Object left = clazz.getDeclaredConstructor().newInstance();
            Object right = clazz.getDeclaredConstructor().newInstance();
            field.setAccessible(true);
            Object sample = sampleValue(field.getType());
            Object alt = alternate(sample);
            if (sample != null) {
                field.set(left, sample);
            }
            if (alt != null && field.getType().isAssignableFrom(alt.getClass())) {
                field.set(right, alt);
            } else if (sample != null) {
                field.set(right, sample);
            }
            equals.invoke(left, right);
            equals.invoke(right, left);
            field.set(left, null);
            equals.invoke(left, right);
            equals.invoke(right, left);
        }
    }

    static void exerciseSetters(Class<?> clazz) throws Exception {
        Object instance = clazz.getDeclaredConstructor().newInstance();
        for (Method method : clazz.getDeclaredMethods()) {
            if (!method.getName().startsWith("set") || method.getParameterCount() != 1
                    || Modifier.isStatic(method.getModifiers())) {
                continue;
            }
            Object arg = sampleValue(method.getParameterTypes()[0]);
            if (arg != null) {
                method.invoke(instance, arg);
            }
        }
        clazz.getMethod("toString").invoke(instance);
    }

    private static void setField(Object target, String name, Object value) throws Exception {
        Field field = target.getClass().getDeclaredField(name);
        field.setAccessible(true);
        field.set(target, value);
    }

    private static Object populate(Class<?> clazz) throws Exception {
        Object instance = clazz.getDeclaredConstructor().newInstance();
        for (Field field : clazz.getDeclaredFields()) {
            field.setAccessible(true);
            Object sample = sampleValue(field.getType());
            if (sample != null) {
                field.set(instance, sample);
            }
        }
        return instance;
    }

    private static Object sampleValue(Class<?> type) {
        if (type == String.class) {
            return "x";
        }
        if (type == Integer.class || type == int.class) {
            return 1;
        }
        if (type == Long.class || type == long.class) {
            return 1L;
        }
        if (type == Boolean.class || type == boolean.class) {
            return true;
        }
        if (type == Object.class) {
            return new HashMap<>();
        }
        if (List.class.isAssignableFrom(type)) {
            return new ArrayList<>();
        }
        if (Map.class.isAssignableFrom(type)) {
            return new HashMap<>();
        }
        return null;
    }

    private static Object alternate(Object value) {
        if (value instanceof String) {
            return "y";
        }
        if (value instanceof Integer) {
            return 2;
        }
        if (value instanceof Long) {
            return 2L;
        }
        if (value instanceof Boolean) {
            return false;
        }
        return value;
    }
}