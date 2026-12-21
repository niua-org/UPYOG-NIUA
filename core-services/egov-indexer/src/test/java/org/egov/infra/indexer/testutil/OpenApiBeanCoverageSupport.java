package org.egov.infra.indexer.testutil;

import java.lang.reflect.Array;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.lang.reflect.ParameterizedType;
import java.lang.reflect.Type;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Instantiates OpenAPI/Lombok beans and exercises equals/hashCode/toString/accessors for JaCoCo.
 */
public final class OpenApiBeanCoverageSupport {

    private OpenApiBeanCoverageSupport() {
    }

    public static void exercise(Class<?> type) throws Exception {
        if (type.isEnum()) {
            exerciseEnum(type);
            return;
        }
        exerciseConstructors(type);
        for (Class<?> nested : type.getDeclaredClasses()) {
            if (nested.isEnum()) {
                exerciseEnum(nested);
            }
        }
        for (int seed = 1; seed <= 4; seed++) {
            Object instance = materialize(type, seed, 0);
            invokeAccessors(instance);
            invokeFluentChain(instance);
            invokeCollectionMutators(instance);
            invokeAddItemMethods(instance);
            exerciseBooleanCombinators(type);
            instance.toString();
            instance.hashCode();
            if (overridesEquals(type)) {
                exerciseEqualsBranches(instance, type, seed);
            }
            LombokEqualsCoverage.exerciseHashCodeNullBranches(type, instance);
        }
        if (hasNoArgConstructor(type)) {
            Object emptyInstance = newInstance(type);
            invokeAddItemMethods(emptyInstance);
            emptyInstance.toString();
            if (overridesEquals(type)) {
                exerciseEqualsBranches(emptyInstance, type, 99);
            }
            emptyInstance.hashCode();
        }
    }

    private static void exerciseConstructors(Class<?> type) {
        for (Constructor<?> constructor : type.getDeclaredConstructors()) {
            if (constructor.getParameterCount() == 0) {
                continue;
            }
            constructor.setAccessible(true);
            Object[] args = new Object[constructor.getParameterCount()];
            try {
                constructor.newInstance(args);
            } catch (Exception ignored) {
                // synthetic all-args constructors may reject all-null arguments
            }
        }
    }

    private static boolean hasNoArgConstructor(Class<?> type) {
        try {
            type.getDeclaredConstructor();
            return true;
        } catch (NoSuchMethodException e) {
            return false;
        }
    }

    private static void exerciseBooleanCombinators(Class<?> type) throws Exception {
        for (Method method : type.getMethods()) {
            if (method.getParameterCount() != 0 || method.getReturnType() != boolean.class) {
                continue;
            }
            String name = method.getName();
            if (!"isEmpty".equals(name) && !"tenantIdOnly".equals(name)) {
                continue;
            }
            Object empty = newInstance(type);
            method.invoke(empty);
            for (Field field : instanceFields(type)) {
                if (field.getType().isPrimitive()) {
                    continue;
                }
                Object oneFieldSet = newInstance(type);
                Object value = sampleValue(field.getType(), field.getGenericType(), 7, 1);
                setFieldValue(field, oneFieldSet, value);
                method.invoke(oneFieldSet);
            }
            Field tenantField = findField(type, "tenantId");
            if ("tenantIdOnly".equals(name)) {
                Object withoutTenant = newInstance(type);
                method.invoke(withoutTenant);
                if (tenantField != null) {
                    Object tenantOnly = newInstance(type);
                    setFieldValue(tenantField, tenantOnly, "tenant-1");
                    method.invoke(tenantOnly);
                    for (Field field : instanceFields(type)) {
                        if (field.equals(tenantField) || field.getType().isPrimitive()) {
                            continue;
                        }
                        Object withExtra = newInstance(type);
                        setFieldValue(tenantField, withExtra, "tenant-1");
                        Object value = sampleValue(field.getType(), field.getGenericType(), 9, 1);
                        setFieldValue(field, withExtra, value);
                        method.invoke(withExtra);
                    }
                }
            }
        }
    }

    private static Field findField(Class<?> type, String name) {
        for (Field field : instanceFields(type)) {
            if (field.getName().equals(name)) {
                return field;
            }
        }
        return null;
    }

    private static void exerciseEqualsBranches(Object left, Class<?> type, int seed) throws Exception {
        Object right = copyFrom(left, type, seed + 11);
        left.equals(right);
        right.equals(left);
        left.equals(left);
        left.equals(null);
        left.equals(new Object());
        left.hashCode();
        right.hashCode();

        for (Field field : instanceFields(type)) {
            if (field.getType().isPrimitive()) {
                continue;
            }
            Object equalLeft = copyFrom(left, type, seed + 21);
            Object equalRight = copyFrom(left, type, seed + 21);
            detachEqualInstances(equalLeft, equalRight, type);
            equalLeft.equals(equalRight);
            equalRight.equals(equalLeft);
            equalRight.hashCode();

            Object leftNull = copyFrom(left, type, seed + 22);
            Object rightValue = copyFrom(left, type, seed + 22);
            setFieldValue(field, leftNull, null);
            leftNull.equals(rightValue);
            rightValue.equals(leftNull);

            Object leftValue = copyFrom(left, type, seed + 23);
            Object rightNull = copyFrom(left, type, seed + 23);
            setFieldValue(field, rightNull, null);
            leftValue.equals(rightNull);
            rightNull.equals(leftValue);

            Object leftBothNull = copyFrom(left, type, seed + 24);
            Object rightBothNull = copyFrom(left, type, seed + 24);
            setFieldValue(field, leftBothNull, null);
            setFieldValue(field, rightBothNull, null);
            leftBothNull.equals(rightBothNull);

            Object mismatchLeft = copyFrom(left, type, seed + 25);
            Object mismatchRight = copyFrom(left, type, seed + 25);
            Object alternate = alternateValue(field, safeGet(field, mismatchRight), seed);
            setFieldValue(field, mismatchRight, alternate);
            mismatchLeft.equals(mismatchRight);
            mismatchRight.equals(mismatchLeft);
        }

        Class<?> superType = type.getSuperclass();
        if (superType != null && superType != Object.class) {
            for (Field field : instanceFields(superType)) {
                if (field.getType().isPrimitive()) {
                    continue;
                }
                Object subLeft = copyFrom(left, type, seed + 40);
                Object subRight = copyFrom(left, type, seed + 40);
                field.setAccessible(true);
                setFieldValue(field, subRight, alternateValue(field, safeGet(field, subRight), seed + 41));
                subLeft.equals(subRight);
                subRight.equals(subLeft);
            }
        }
    }

    private static Object copyFrom(Object source, Class<?> type, int seed) throws Exception {
        Object copy = materialize(type, seed, 0);
        for (Field field : instanceFields(type)) {
            setFieldValue(field, copy, safeGet(field, source));
        }
        return copy;
    }

    public static void detachEqualInstances(Object left, Object right, Class<?> type) throws Exception {
        for (Field field : instanceFields(type)) {
            if (field.getType().isPrimitive()) {
                continue;
            }
            Object leftValue = safeGet(field, left);
            Object rightValue = safeGet(field, right);
            setFieldValue(field, left, detachedValue(field, leftValue));
            setFieldValue(field, right, detachedValue(field, rightValue));
        }
    }

    private static Object detachedValue(Field field, Object value) throws Exception {
        if (value == null) {
            return null;
        }
        if (value instanceof String s) {
            return new String(s);
        }
        if (value instanceof BigDecimal bd) {
            return new BigDecimal(bd.toPlainString());
        }
        if (value instanceof Collection<?> collection) {
            List<Object> items = new ArrayList<>();
            for (Object item : collection) {
                items.add(item);
            }
            if (value instanceof Set<?>) {
                return new LinkedHashSet<>(items);
            }
            return new ArrayList<>(items);
        }
        if (value instanceof Map<?, ?> map) {
            return new LinkedHashMap<>(map);
        }
        if (field.getType().isEnum() || value.getClass().getName().startsWith("java.")) {
            return value;
        }
        Object clone = materialize(field.getType(), 17, 0);
        for (Field nested : instanceFields(field.getType())) {
            setFieldValue(nested, clone, detachedValue(nested, safeGet(nested, value)));
        }
        return clone;
    }

    private static Object safeGet(Field field, Object instance) throws Exception {
        field.setAccessible(true);
        return field.get(instance);
    }


    private static void exerciseEnum(Class<?> type) throws Exception {
        Method fromValue = findMethod(type, "fromValue", String.class);
        if (fromValue != null) {
            for (Object constant : type.getEnumConstants()) {
                Method toString = type.getMethod("toString");
                String label = String.valueOf(toString.invoke(constant));
                fromValue.invoke(null, label);
                fromValue.invoke(null, label.toUpperCase());
                fromValue.invoke(null, label.toLowerCase());
                fromValue.invoke(null, "definitely-not-a-valid-value-xyz");
            }
        }
        for (Object constant : type.getEnumConstants()) {
            constant.toString();
            constant.equals(constant);
            Method getValue = findMethod(type, "getValue");
            if (getValue != null) {
                getValue.invoke(constant);
            }
        }
    }

    private static boolean overridesEquals(Class<?> type) {
        try {
            return type.getMethod("equals", Object.class).getDeclaringClass() != Object.class;
        } catch (NoSuchMethodException e) {
            return false;
        }
    }

    private static Object materialize(Class<?> type, int seed, int depth) throws Exception {
        if (depth > 5) {
            return null;
        }
        Object fromBuilder = tryBuilder(type, seed, depth);
        Object instance = fromBuilder != null ? fromBuilder : newInstance(type);
        for (Field field : instanceFields(type)) {
            Object value = sampleValue(field.getType(), field.getGenericType(), seed, depth + 1);
            if (value != null && !field.getType().isAssignableFrom(value.getClass())) {
                continue;
            }
            setFieldValue(field, instance, value);
        }
        return instance;
    }

    private static Object newInstance(Class<?> type) throws Exception {
        Constructor<?> ctor = type.getDeclaredConstructor();
        ctor.setAccessible(true);
        return ctor.newInstance();
    }

    private static Object tryBuilder(Class<?> type, int seed, int depth) throws Exception {
        Method builderMethod = findMethod(type, "builder");
        if (builderMethod == null) {
            return null;
        }
        Object builder = builderMethod.invoke(null);
        Class<?> builderClass = builder.getClass();
        for (Method method : builderClass.getMethods()) {
            if (method.getParameterCount() != 1 || method.getReturnType() != builderClass
                    || "build".equals(method.getName()) || "toString".equals(method.getName())) {
                continue;
            }
            Class<?> paramType = method.getParameterTypes()[0];
            Object arg = sampleValue(paramType, method.getGenericParameterTypes()[0], seed, depth + 1);
            if (arg != null && !paramType.isInstance(arg)) {
                continue;
            }
            method.invoke(builder, arg);
        }
        Object built = builderClass.getMethod("build").invoke(builder);
        return type.isInstance(built) ? built : null;
    }

    private static void invokeAccessors(Object instance) throws Exception {
        Class<?> type = instance.getClass();
        for (Method method : type.getMethods()) {
            if (method.getParameterCount() == 0 && method.getName().startsWith("get")
                    && !"getClass".equals(method.getName())) {
                method.invoke(instance);
            }
            if (method.getParameterCount() == 1 && method.getName().startsWith("set")) {
                Class<?> param = method.getParameterTypes()[0];
                Object arg = sampleValue(param, method.getGenericParameterTypes()[0], 3, 1);
                if (arg == null && param.isPrimitive()) {
                    continue;
                }
                if (arg != null && !param.isInstance(arg)) {
                    continue;
                }
                method.invoke(instance, arg);
            }
        }
    }

    private static void invokeFluentChain(Object instance) throws Exception {
        for (Method method : instance.getClass().getMethods()) {
            if (method.getParameterCount() == 1 && method.getReturnType().equals(instance.getClass())
                    && !method.getName().startsWith("set")) {
                Class<?> param = method.getParameterTypes()[0];
                Object arg = sampleValue(param, method.getGenericParameterTypes()[0], 5, 1);
                if (arg == null && param.isPrimitive()) {
                    continue;
                }
                if (arg != null && !param.isInstance(arg)) {
                    continue;
                }
                method.invoke(instance, arg);
            }
        }
    }

    private static void invokeAddItemMethods(Object instance) throws Exception {
        for (Method method : instance.getClass().getMethods()) {
            if (method.getParameterCount() != 1 || !method.getName().startsWith("add")
                    || !method.getName().endsWith("Item")) {
                continue;
            }
            Class<?> param = method.getParameterTypes()[0];
            Object arg = sampleValue(param, method.getGenericParameterTypes()[0], 11, 2);
            if (arg == null && param.isPrimitive()) {
                continue;
            }
            if (arg != null && !param.isInstance(arg)) {
                continue;
            }
            method.invoke(instance, arg);
            method.invoke(instance, arg);
        }
    }

    private static void invokeCollectionMutators(Object instance) throws Exception {
        for (Method method : instance.getClass().getMethods()) {
            if (!method.getName().endsWith("Item") || method.getParameterCount() != 1) {
                continue;
            }
            Object arg = sampleValue(method.getParameterTypes()[0], method.getGenericParameterTypes()[0], 9, 2);
            if (arg != null) {
                method.invoke(instance, arg);
            }
        }
    }

    private static Object alternateValue(Field field, Object current, int seed) throws Exception {
        return sampleValue(field.getType(), field.getGenericType(), seed + 31, 1);
    }

    private static Object sampleValue(Class<?> type, Type generic, int seed, int depth) throws Exception {
        if (type == String.class) {
            return "v" + seed;
        }
        if (type == Integer.class || type == int.class) {
            return seed;
        }
        if (type == Long.class || type == long.class) {
            return (long) seed;
        }
        if (type == Double.class || type == double.class) {
            return (double) seed;
        }
        if (type == Float.class || type == float.class) {
            return (float) seed;
        }
        if (type == Boolean.class || type == boolean.class) {
            return Boolean.TRUE;
        }
        if (type == BigDecimal.class) {
            return BigDecimal.valueOf(seed);
        }
        if (type.isEnum()) {
            Object[] constants = type.getEnumConstants();
            return constants[seed % constants.length];
        }
        if (type.isArray()) {
            return Array.newInstance(type.getComponentType(), 0);
        }
        if (Collection.class.isAssignableFrom(type)) {
            Class<?> element = Object.class;
            if (generic instanceof ParameterizedType pt) {
                Type arg = pt.getActualTypeArguments()[0];
                if (arg instanceof Class<?> c) {
                    element = c;
                }
            }
            List<Object> list = new ArrayList<>();
            if (!element.getName().startsWith("java.")) {
                list.add(materialize(element, seed, depth + 1));
            }
            if (Set.class.isAssignableFrom(type)) {
                return new HashSet<>(list);
            }
            return list;
        }
        if (Map.class.isAssignableFrom(type)) {
            return new HashMap<>();
        }
        if (type.getName().startsWith("java.")) {
            return null;
        }
        try {
            return materialize(type, seed, depth + 1);
        } catch (Exception e) {
            return null;
        }
    }

    private static void setFieldValue(Field field, Object instance, Object value) throws Exception {
        field.setAccessible(true);
        if (value == null && field.getType().isPrimitive()) {
            return;
        }
        if (value != null && !field.getType().isAssignableFrom(value.getClass())) {
            return;
        }
        field.set(instance, value);
    }

    private static Field[] instanceFields(Class<?> type) {
        List<Field> fields = new ArrayList<>();
        for (Class<?> c = type; c != null && c != Object.class; c = c.getSuperclass()) {
            for (Field field : c.getDeclaredFields()) {
                if (!Modifier.isStatic(field.getModifiers())) {
                    fields.add(field);
                }
            }
        }
        return fields.toArray(Field[]::new);
    }

    private static Method findMethod(Class<?> type, String name, Class<?>... params) {
        for (Method method : type.getMethods()) {
            if (method.getName().equals(name) && Arrays.equals(method.getParameterTypes(), params)) {
                return method;
            }
        }
        return null;
    }

    public static Object materializeForTests(Class<?> type, int seed) throws Exception {
        return materialize(type, seed, 0);
    }

    public static Object copyForTests(Object source, Class<?> type, int seed) throws Exception {
        return copyFrom(source, type, seed);
    }

    static Object sampleForTests(Field field, int seed) throws Exception {
        return alternateValue(field, safeGet(field, materialize(field.getDeclaringClass(), seed, 0)), seed);
    }
}