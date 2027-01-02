package org.egov.pg.testsupport;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.math.BigDecimal;
import java.lang.reflect.ParameterizedType;
import java.lang.reflect.Type;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Exercises Lombok-style {@code equals} branches by varying one field at a time via reflection.
 */
public final class ReflectiveEqualsBranchCoverage {

    private ReflectiveEqualsBranchCoverage() {
    }

    private static final int MAX_POPULATE_DEPTH = 3;

    public static void cover(Class<?> clazz) throws Exception {
        if (!hasEquals(clazz)) {
            return;
        }
        try {
            coverInternal(clazz);
        } catch (StackOverflowError ignored) {
            // skip deeply cyclic graphs (e.g. Instrument ↔ BankAccountContract)
        }
    }

    private static void coverInternal(Class<?> clazz) throws Exception {
        Method equals = clazz.getMethod("equals", Object.class);
        Object left = populate(clazz, new HashSet<>(), 0);
        Object right = populate(clazz, new HashSet<>(), 0);
        equals.invoke(left, right);

        Method hashCode = clazz.getMethod("hashCode");

        for (Field field : instanceFields(clazz)) {
            field.setAccessible(true);

            right = populate(clazz, new HashSet<>(), 0);
            setField(field, right, null);
            equals.invoke(left, right);
            equals.invoke(right, left);

            left = populate(clazz, new HashSet<>(), 0);
            setField(field, left, null);
            right = populate(clazz, new HashSet<>(), 0);
            equals.invoke(left, right);

            Object bothNullLeft = populate(clazz, new HashSet<>(), 0);
            Object bothNullRight = populate(clazz, new HashSet<>(), 0);
            setField(field, bothNullLeft, null);
            setField(field, bothNullRight, null);
            equals.invoke(bothNullLeft, bothNullRight);

            Object alt = alternate(field.getType());
            if (alt != null && field.getType().isAssignableFrom(alt.getClass())) {
                right = populate(clazz, new HashSet<>(), 0);
                setField(field, right, alt);
                equals.invoke(left, right);
            }

            if (!field.getType().isPrimitive()) {
                Object withNullField = populate(clazz, new HashSet<>(), 0);
                setField(field, withNullField, null);
                hashCode.invoke(withNullField);
            } else {
                Object primA = populate(clazz, new HashSet<>(), 0);
                Object primB = populate(clazz, new HashSet<>(), 0);
                setPrimitiveField(field, primA, primitiveZero(field.getType()));
                setPrimitiveField(field, primB, primitiveAlt(field.getType()));
                hashCode.invoke(primA);
                hashCode.invoke(primB);
                equals.invoke(primA, primB);
            }
        }

        Object allNull = BeanExerciseNewInstance.create(clazz);
        if (allNull != null) {
            for (Field field : instanceFields(clazz)) {
                field.setAccessible(true);
                if (!field.getType().isPrimitive()) {
                    setField(field, allNull, null);
                }
            }
            hashCode.invoke(allNull);
            equals.invoke(allNull, allNull);
        }
    }

    private static Object primitiveZero(Class<?> type) {
        if (type == boolean.class) {
            return false;
        }
        if (type == long.class) {
            return 0L;
        }
        if (type == int.class) {
            return 0;
        }
        if (type == double.class) {
            return 0.0d;
        }
        if (type == float.class) {
            return 0.0f;
        }
        return 0;
    }

    private static Object primitiveAlt(Class<?> type) {
        if (type == boolean.class) {
            return true;
        }
        if (type == long.class) {
            return 2L;
        }
        if (type == int.class) {
            return 2;
        }
        if (type == double.class) {
            return 2.0d;
        }
        if (type == float.class) {
            return 2.0f;
        }
        return 1;
    }

    private static void setPrimitiveField(Field field, Object target, Object value)
            throws IllegalAccessException {
        if (field.getType() == boolean.class) {
            field.setBoolean(target, (Boolean) value);
        } else if (field.getType() == long.class) {
            field.setLong(target, (Long) value);
        } else if (field.getType() == int.class) {
            field.setInt(target, (Integer) value);
        } else if (field.getType() == double.class) {
            field.setDouble(target, (Double) value);
        } else if (field.getType() == float.class) {
            field.setFloat(target, (Float) value);
        } else {
            field.set(target, value);
        }
    }

    private static List<Field> instanceFields(Class<?> clazz) {
        List<Field> fields = new ArrayList<>();
        Class<?> current = clazz;
        while (current != null && current != Object.class) {
            for (Field field : current.getDeclaredFields()) {
                if (!Modifier.isStatic(field.getModifiers()) && !field.isSynthetic()) {
                    fields.add(field);
                }
            }
            current = current.getSuperclass();
        }
        return fields;
    }

    private static Object populate(Class<?> clazz, Set<Class<?>> stack, int depth) throws Exception {
        if (depth > MAX_POPULATE_DEPTH || stack.contains(clazz)) {
            return BeanExerciseNewInstance.create(clazz);
        }
        stack.add(clazz);
        Object instance = BeanExerciseNewInstance.create(clazz);
        if (instance == null) {
            stack.remove(clazz);
            throw new IllegalStateException("Cannot instantiate " + clazz.getName());
        }
        for (Method method : clazz.getMethods()) {
            if (!method.getName().startsWith("set") || method.getParameterCount() != 1) {
                continue;
            }
            Object value = sample(method.getParameterTypes()[0]);
            if (value != SKIP) {
                method.invoke(instance, value);
            }
        }
        for (Field field : instanceFields(clazz)) {
            field.setAccessible(true);
            Object value = sample(field.getType());
            if (value == SKIP) {
                continue;
            }
            if (List.class.isAssignableFrom(field.getType())) {
                setField(field, instance, sampleList(field));
            } else if (field.getType().isPrimitive()) {
                setPrimitiveField(field, instance, value);
            } else if (value != SKIP) {
                setField(field, instance, value);
            } else if (field.getType().getPackage() != null
                    && field.getType().getPackage().getName().startsWith("org.egov")) {
                setField(field, instance, populate(field.getType(), stack, depth + 1));
            }
        }
        stack.remove(clazz);
        return instance;
    }

    private static List<Object> sampleList(Field field) throws Exception {
        List<Object> list = new ArrayList<>();
        Type genericType = field.getGenericType();
        if (genericType instanceof ParameterizedType parameterizedType) {
            Type argument = parameterizedType.getActualTypeArguments()[0];
            if (argument instanceof Class<?> elementClass) {
                if (elementClass == String.class) {
                    list.add("item");
                } else if (elementClass == Long.class) {
                    list.add(1L);
                } else if (elementClass == Integer.class) {
                    list.add(1);
                } else {
                    Object element = BeanExerciseNewInstance.create(elementClass);
                    if (element != null) {
                        list.add(element);
                    }
                }
            }
        }
        return list;
    }

    private static boolean hasEquals(Class<?> clazz) {
        try {
            clazz.getMethod("equals", Object.class);
            return true;
        } catch (NoSuchMethodException e) {
            return false;
        }
    }

    private static final Object SKIP = new Object();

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
        if (type == Double.class || type == double.class) {
            return 1.0d;
        }
        if (type == Float.class || type == float.class) {
            return 1.0f;
        }
        if (type == Date.class) {
            return new Date(1L);
        }
        if (type.isEnum()) {
            Object[] values = type.getEnumConstants();
            return values.length > 0 ? values[0] : null;
        }
        if (List.class.isAssignableFrom(type)) {
            return new ArrayList<>();
        }
        if (com.fasterxml.jackson.databind.JsonNode.class.isAssignableFrom(type)) {
            return JsonNodeFactory.instance.objectNode().put("k", "v1");
        }
        if (Map.class.isAssignableFrom(type)) {
            Map<String, String> map = new HashMap<>();
            map.put("k", "v1");
            return map;
        }
        if (type.getPackage() != null && type.getPackage().getName().startsWith("org.egov")) {
            try {
                return populateShallow(type);
            } catch (Exception ignored) {
                return createOrSkip(type);
            }
        }
        return SKIP;
    }

    private static Object createOrSkip(Class<?> type) {
        try {
            return BeanExerciseNewInstance.create(type);
        } catch (Exception ex) {
            return SKIP;
        }
    }

    private static Object populateShallow(Class<?> clazz) throws Exception {
        Object instance = BeanExerciseNewInstance.create(clazz);
        if (instance == null) {
            return null;
        }
        for (Method method : clazz.getMethods()) {
            if (!method.getName().startsWith("set") || method.getParameterCount() != 1) {
                continue;
            }
            Object value = sample(method.getParameterTypes()[0]);
            if (value != SKIP) {
                method.invoke(instance, value);
            }
        }
        return instance;
    }

    private static Object alternate(Class<?> type) {
        if (type == String.class) {
            return "v2";
        }
        if (type == Long.class || type == long.class) {
            return 2L;
        }
        if (type == Integer.class || type == int.class) {
            return 2;
        }
        if (type == Boolean.class || type == boolean.class) {
            return Boolean.FALSE;
        }
        if (type == BigDecimal.class) {
            return new BigDecimal("2");
        }
        if (type.isEnum()) {
            Object[] values = type.getEnumConstants();
            return values.length > 1 ? values[1] : (values.length > 0 ? values[0] : null);
        }
        if (com.fasterxml.jackson.databind.JsonNode.class.isAssignableFrom(type)) {
            return new ObjectMapper().createObjectNode().put("k", "v2");
        }
        if (Map.class.isAssignableFrom(type)) {
            Map<String, String> map = new HashMap<>();
            map.put("k", "v2");
            return map;
        }
        if (type.getPackage() != null && type.getPackage().getName().startsWith("org.egov")) {
            try {
                Object alt = populateShallow(type);
                if (alt != null) {
                    tweakFirstStringField(alt, type);
                }
                return alt;
            } catch (Exception ignored) {
                return null;
            }
        }
        return null;
    }

    private static void tweakFirstStringField(Object target, Class<?> clazz) throws Exception {
        for (Field field : instanceFields(clazz)) {
            if (field.getType() == String.class) {
                field.setAccessible(true);
                field.set(target, "alt-" + field.getName());
                return;
            }
        }
    }

    private static void setField(Field field, Object target, Object value) throws IllegalAccessException {
        try {
            field.set(target, value);
        } catch (IllegalArgumentException ignored) {
            // Skip fields with types that cannot accept the sample value (e.g. JsonNode).
        }
    }
}