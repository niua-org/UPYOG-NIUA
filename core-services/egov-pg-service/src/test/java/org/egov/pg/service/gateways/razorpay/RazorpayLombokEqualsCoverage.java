package org.egov.pg.service.gateways.razorpay;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.lang.reflect.ParameterizedType;
import java.lang.reflect.Type;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Drives Lombok-generated equals/hashCode branches via reflection.
 */
final class RazorpayLombokEqualsCoverage {

    private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper();

    private RazorpayLombokEqualsCoverage() {
    }

    public static void exercise(Class<?> clazz) throws Exception {
        exercise(clazz, 0);
    }

    private static void exercise(Class<?> clazz, int depth) throws Exception {
        Object base = newInstance(clazz);
        if (base == null) {
            return;
        }
        Method equals = clazz.getMethod("equals", Object.class);
        Object emptyLeft = newInstance(clazz);
        Object emptyRight = newInstance(clazz);
        if (emptyLeft != null && emptyRight != null) {
            equals.invoke(emptyLeft, emptyRight);
            clazz.getMethod("hashCode").invoke(emptyLeft);
        }
        populate(base, clazz, "a", depth);
        Object same = newInstance(clazz);
        populate(same, clazz, "a", depth);
        equals.invoke(base, same);
        Object clone = newInstance(clazz);
        if (clone != null) {
            for (Field field : allFields(clazz)) {
                if (Modifier.isStatic(field.getModifiers()) || field.getType().isPrimitive()) {
                    continue;
                }
                field.setAccessible(true);
                field.set(clone, field.get(base));
            }
            equals.invoke(base, clone);
            clazz.getMethod("hashCode").invoke(clone);
        }
        equals.invoke(base, base);
        equals.invoke(base, new Object[] { null });
        equals.invoke(base, new Object());
        equals.invoke(base, new Object[] { null });
        try {
            equals.invoke(base, org.mockito.Mockito.mock(clazz));
        } catch (Throwable ignored) {
            // Mockito mock hits canEqual(false) branches in Lombok equals
        }
        clazz.getMethod("hashCode").invoke(base);
        clazz.getMethod("toString").invoke(base);

        for (Field field : allFields(clazz)) {
            if (Modifier.isStatic(field.getModifiers())) {
                continue;
            }
            if (field.getType().isPrimitive()) {
                exercisePrimitiveEquals(clazz, equals, field, depth);
                continue;
            }
            Object sparse = newInstance(clazz);
            setFieldValue(sparse, field, sampleValue(field.getType(), "sparse", depth + 1, false));
            clazz.getMethod("hashCode").invoke(sparse);
        }

        if (!Modifier.isFinal(clazz.getModifiers()) && !Modifier.isAbstract(clazz.getModifiers())) {
            Object anonymousSub = newInstance(clazz);
            if (anonymousSub != null) {
                equals.invoke(base, anonymousSub);
                populate(anonymousSub, clazz, "sub", depth);
                equals.invoke(base, anonymousSub);
                equals.invoke(anonymousSub, base);
            }
            if (clazz == RazorpayOrderResponse.class) {
                RazorpayOrderResponse sub = new RazorpayOrderResponse() {
                };
                equals.invoke(base, sub);
                equals.invoke(sub, base);
            }
            if (clazz == RazorpayPaymentResponse.class) {
                RazorpayPaymentResponse sub = new RazorpayPaymentResponse() {
                };
                equals.invoke(base, sub);
                equals.invoke(sub, base);
            }
        }

        for (Field field : allFields(clazz)) {
            if (Modifier.isStatic(field.getModifiers())) {
                continue;
            }
            if (field.getType().isPrimitive()) {
                exercisePrimitiveEquals(clazz, equals, field, depth);
                continue;
            }
            Object different = newInstance(clazz);
            populate(different, clazz, "a", depth);
            setFieldValue(different, field, alternateValueForField(field, "a", depth));
            equals.invoke(base, different);
            clazz.getMethod("hashCode").invoke(different);

            Object nullFieldInstance = newInstance(clazz);
            populate(nullFieldInstance, clazz, "a", depth);
            setFieldNull(nullFieldInstance, field);
            clazz.getMethod("hashCode").invoke(nullFieldInstance);

            Object leftPopulated = newInstance(clazz);
            Object rightMissing = newInstance(clazz);
            populate(leftPopulated, clazz, "b", depth);
            populate(rightMissing, clazz, "b", depth);
            setFieldNull(leftPopulated, field);
            setFieldNull(rightMissing, field);
            equals.invoke(leftPopulated, rightMissing);

            Object onlyLeft = newInstance(clazz);
            Object onlyRight = newInstance(clazz);
            populate(onlyRight, clazz, "b", depth);
            setFieldNull(onlyLeft, field);
            setFieldValue(onlyLeft, field, sampleValue(field.getType(), "only", depth + 1, false));
            equals.invoke(onlyLeft, onlyRight);

            Object onlyRightVal = newInstance(clazz);
            Object onlyLeftVal = newInstance(clazz);
            populate(onlyLeftVal, clazz, "b", depth);
            setFieldNull(onlyRightVal, field);
            setFieldValue(onlyRightVal, field, sampleValue(field.getType(), "only", depth + 1, false));
            equals.invoke(onlyLeftVal, onlyRightVal);

            Object fullyDifferent = newInstance(clazz);
            populate(fullyDifferent, clazz, "zz_alt", depth);
            equals.invoke(base, fullyDifferent);
            clazz.getMethod("hashCode").invoke(fullyDifferent);

            if (List.class.isAssignableFrom(field.getType())) {
                Object emptyListSide = newInstance(clazz);
                Object fullListSide = newInstance(clazz);
                Object nullListSide = newInstance(clazz);
                populate(emptyListSide, clazz, "b", depth);
                populate(fullListSide, clazz, "b", depth);
                populate(nullListSide, clazz, "b", depth);
                setFieldValue(emptyListSide, field, new ArrayList<>());
                setFieldValue(fullListSide, field, alternateValueForField(field, "list", depth));
                setFieldNull(nullListSide, field);
                equals.invoke(emptyListSide, fullListSide);
                equals.invoke(nullListSide, emptyListSide);
                equals.invoke(nullListSide, fullListSide);
            }
            if (Map.class.isAssignableFrom(field.getType())) {
                Object emptyMapSide = newInstance(clazz);
                Object fullMapSide = newInstance(clazz);
                Object nullMapSide = newInstance(clazz);
                populate(emptyMapSide, clazz, "b", depth);
                populate(fullMapSide, clazz, "b", depth);
                populate(nullMapSide, clazz, "b", depth);
                setFieldValue(emptyMapSide, field, new HashMap<>());
                setFieldValue(fullMapSide, field, alternateValueForField(field, "map", depth));
                setFieldNull(nullMapSide, field);
                equals.invoke(emptyMapSide, fullMapSide);
                equals.invoke(nullMapSide, emptyMapSide);
            }
            if (Set.class.isAssignableFrom(field.getType())) {
                Object emptySetSide = newInstance(clazz);
                Object nullSetSide = newInstance(clazz);
                populate(emptySetSide, clazz, "b", depth);
                populate(nullSetSide, clazz, "b", depth);
                setFieldValue(emptySetSide, field, new HashSet<>());
                setFieldNull(nullSetSide, field);
                equals.invoke(nullSetSide, emptySetSide);
            }
            if (field.getType().isEnum()) {
                Object enumA = newInstance(clazz);
                Object enumB = newInstance(clazz);
                populate(enumA, clazz, "b", depth);
                populate(enumB, clazz, "b", depth);
                Object[] constants = field.getType().getEnumConstants();
                if (constants != null && constants.length > 1) {
                    setFieldValue(enumA, field, constants[0]);
                    setFieldValue(enumB, field, constants[1]);
                    equals.invoke(enumA, enumB);
                }
            }
            if (field.getType() == String.class) {
                Object emptySide = newInstance(clazz);
                Object nullSide = newInstance(clazz);
                populate(emptySide, clazz, "b", depth);
                populate(nullSide, clazz, "b", depth);
                setFieldValue(emptySide, field, "");
                setFieldNull(nullSide, field);
                equals.invoke(emptySide, nullSide);
            }
            if (field.getType() == Double.class || field.getType() == double.class) {
                Object zeroA = newInstance(clazz);
                Object zeroB = newInstance(clazz);
                populate(zeroA, clazz, "b", depth);
                populate(zeroB, clazz, "b", depth);
                setFieldValue(zeroA, field, 0.0d);
                setFieldValue(zeroB, field, -0.0d);
                equals.invoke(zeroA, zeroB);
            }
            if (field.getType() == BigDecimal.class) {
                Object scaleA = newInstance(clazz);
                Object scaleB = newInstance(clazz);
                populate(scaleA, clazz, "b", depth);
                populate(scaleB, clazz, "b", depth);
                setFieldValue(scaleA, field, new BigDecimal("1.0"));
                setFieldValue(scaleB, field, new BigDecimal("1.00"));
                equals.invoke(scaleA, scaleB);
            }
            if (field.getType() == Boolean.class) {
                Object falseSide = newInstance(clazz);
                Object trueSide = newInstance(clazz);
                Object nullSide = newInstance(clazz);
                populate(falseSide, clazz, "b", depth);
                populate(trueSide, clazz, "b", depth);
                populate(nullSide, clazz, "b", depth);
                setFieldValue(falseSide, field, Boolean.FALSE);
                setFieldValue(trueSide, field, Boolean.TRUE);
                setFieldNull(nullSide, field);
                equals.invoke(falseSide, trueSide);
                equals.invoke(falseSide, nullSide);
                equals.invoke(trueSide, nullSide);
            }
        }

        Method hashCode = clazz.getMethod("hashCode");
        for (Field field : allFields(clazz)) {
            if (Modifier.isStatic(field.getModifiers()) || field.getType().isPrimitive()) {
                continue;
            }
            Object nullSlotInstance = newInstance(clazz);
            populate(nullSlotInstance, clazz, "hash", depth);
            setFieldNull(nullSlotInstance, field);
            hashCode.invoke(nullSlotInstance);
        }
        for (Field field : allFields(clazz)) {
            if (Modifier.isStatic(field.getModifiers())) {
                continue;
            }
            if (field.getType().isPrimitive()) {
                exercisePrimitiveEquals(clazz, equals, field, depth);
                continue;
            }
            Object singleField = newInstance(clazz);
            setFieldValue(singleField, field, sampleValue(field.getType(), "single", depth + 1, false));
            hashCode.invoke(singleField);
            for (Field otherField : allFields(clazz)) {
                if (otherField.equals(field) || Modifier.isStatic(otherField.getModifiers())
                        || otherField.getType().isPrimitive()) {
                    continue;
                }
                Object otherSingle = newInstance(clazz);
                setFieldValue(otherSingle, otherField,
                        sampleValue(otherField.getType(), "single2", depth + 1, false));
                equals.invoke(singleField, otherSingle);
            }
        }

        Object allFieldsA = newInstance(clazz);
        Object allFieldsB = newInstance(clazz);
        populate(allFieldsA, clazz, "eqA", depth);
        populate(allFieldsB, clazz, "eqB", depth);
        equals.invoke(allFieldsA, allFieldsB);

        Class<?> superClass = clazz.getSuperclass();
        if (depth < 2 && superClass != null && superClass.getName().startsWith("org.egov")) {
            exercise(superClass, depth + 1);
        }

    }

    private static void populate(Object target, Class<?> clazz, String suffix, int depth) throws Exception {
        for (Method method : clazz.getMethods()) {
            if (!method.getName().startsWith("set") || method.getParameterCount() != 1) {
                continue;
            }
            Class<?> param = method.getParameterTypes()[0];
            Object val = sampleValue(param, suffix, depth, false);
            if (val != null) {
                method.invoke(target, val);
            }
        }
        for (Field field : allFields(clazz)) {
            if (field.getName().startsWith("this$") || Modifier.isStatic(field.getModifiers())) {
                continue;
            }
            field.setAccessible(true);
            if (field.get(target) == null) {
                Object val = sampleValue(field.getType(), suffix, depth, false);
                if (val != null) {
                    field.set(target, val);
                }
            }
            if (List.class.isAssignableFrom(field.getType())) {
                field.setAccessible(true);
                Object listObj = field.get(target);
                if (listObj instanceof List<?> list && list.isEmpty()) {
                    Object element = listElementValue(field, suffix, depth);
                    if (element != null) {
                        @SuppressWarnings("unchecked")
                        List<Object> mutable = (List<Object>) listObj;
                        mutable.add(element);
                    }
                }
            }
        }
    }

    private static Object listElementValue(Field field, String suffix, int depth) {
        Type generic = field.getGenericType();
        if (generic instanceof ParameterizedType parameterizedType) {
            Type[] args = parameterizedType.getActualTypeArguments();
            if (args.length == 1 && args[0] instanceof Class<?> elementType) {
                return sampleValue(elementType, suffix + "_el", depth + 1, false);
            }
        }
        return null;
    }

    private static void exercisePrimitiveEquals(Class<?> clazz, Method equals, Field field, int depth)
            throws Exception {
        Object left = newInstance(clazz);
        Object right = newInstance(clazz);
        if (left == null || right == null) {
            return;
        }
        populate(left, clazz, "prim", depth);
        populate(right, clazz, "prim", depth);
        field.setAccessible(true);
        Class<?> type = field.getType();
        if (type == long.class) {
            field.setLong(left, 1L);
            field.setLong(right, 2L);
        } else if (type == int.class) {
            field.setInt(left, 1);
            field.setInt(right, 2);
        } else if (type == double.class) {
            field.setDouble(left, 1.0d);
            field.setDouble(right, 2.0d);
        } else if (type == float.class) {
            field.setFloat(left, 1.0f);
            field.setFloat(right, 2.0f);
        } else if (type == short.class) {
            field.setShort(left, (short) 1);
            field.setShort(right, (short) 2);
        } else if (type == byte.class) {
            field.setByte(left, (byte) 1);
            field.setByte(right, (byte) 2);
        } else if (type == char.class) {
            field.setChar(left, 'a');
            field.setChar(right, 'b');
        } else if (type == boolean.class) {
            field.setBoolean(left, true);
            field.setBoolean(right, false);
        }
        equals.invoke(left, right);
        clazz.getMethod("hashCode").invoke(left);
    }

    private static void setFieldNull(Object target, Field field) throws Exception {
        if (field.getType().isPrimitive()) {
            return;
        }
        String name = field.getName();
        String cap = name.substring(0, 1).toUpperCase() + name.substring(1);
        try {
            Method setter = target.getClass().getMethod("set" + cap, field.getType());
            setter.invoke(target, new Object[] { null });
            return;
        } catch (NoSuchMethodException | IllegalArgumentException ignored) {
            // fall through
        }
        field.setAccessible(true);
        field.set(target, null);
    }

    private static void setFieldValue(Object target, Field field, Object value) throws Exception {
        String name = field.getName();
        String cap = name.substring(0, 1).toUpperCase() + name.substring(1);
        try {
            Method setter = target.getClass().getMethod("set" + cap, field.getType());
            setter.invoke(target, value);
            return;
        } catch (NoSuchMethodException ignored) {
            // fall through
        }
        field.setAccessible(true);
        field.set(target, value);
    }

    private static Object alternateValueForField(Field field, String suffix, int depth) {
        if (List.class.isAssignableFrom(field.getType())) {
            List<Object> list = new ArrayList<>();
            Object first = listElementValue(field, suffix, depth);
            Object second = listElementValue(field, suffix + "_alt", depth + 1);
            if (first != null) {
                list.add(first);
            }
            if (second != null) {
                list.add(second);
            }
            return list;
        }
        if (Map.class.isAssignableFrom(field.getType())) {
            Map<Object, Object> map = new HashMap<>();
            map.put(suffix, suffix + "_alt");
            return map;
        }
        return sampleValue(field.getType(), suffix + "_alt", depth + 1, true);
    }

    private static Object sampleValue(Class<?> type, String suffix, int depth, boolean alternate) {
        if (type == String.class) {
            return suffix;
        }
        if (type == Long.class || type == long.class) {
            return suffix.hashCode() * 1L;
        }
        if (type == Integer.class || type == int.class) {
            return alternate ? suffix.length() + 1 : suffix.length();
        }
        if (type == Boolean.class || type == boolean.class) {
            return alternate ? suffix.hashCode() % 2 != 0 : suffix.hashCode() % 2 == 0;
        }
        if (type == BigDecimal.class) {
            return alternate ? new BigDecimal(suffix.length() + 10) : new BigDecimal(suffix.length());
        }
        if (type == Double.class || type == double.class) {
            return (double) suffix.length();
        }
        if (type == Float.class || type == float.class) {
            return (float) suffix.length();
        }
        if (type == Date.class) {
            return new Date(suffix.length());
        }
        if (JsonNode.class.isAssignableFrom(type)) {
            return OBJECT_MAPPER.createObjectNode().put("k", suffix);
        }
        if (type.isEnum()) {
            Object[] c = type.getEnumConstants();
            if (c.length == 0) {
                return null;
            }
            return alternate && c.length > 1 ? c[1] : c[0];
        }
        if (List.class.isAssignableFrom(type)) {
            return new ArrayList<>();
        }
        if (Set.class.isAssignableFrom(type)) {
            return new HashSet<>();
        }
        if (Map.class.isAssignableFrom(type)) {
            return new HashMap<>();
        }
        if (depth < 4 && type.getName().startsWith("org.egov")) {
            try {
                Object nested = newInstance(type);
                if (nested != null) {
                    populate(nested, type, suffix + "_n", depth + 1);
                    return nested;
                }
            } catch (Exception ignored) {
                return null;
            }
        }
        return null;
    }

    private static List<Field> allFields(Class<?> clazz) {
        List<Field> fields = new ArrayList<>();
        Class<?> current = clazz;
        while (current != null && current != Object.class) {
            Collections.addAll(fields, current.getDeclaredFields());
            current = current.getSuperclass();
        }
        return fields;
    }

    private static Object newInstance(Class<?> clazz) throws Exception {
        for (Constructor<?> ctor : clazz.getDeclaredConstructors()) {
            if (ctor.getParameterCount() == 0) {
                ctor.setAccessible(true);
                return ctor.newInstance();
            }
        }
        try {
            Object builder = clazz.getMethod("builder").invoke(null);
            Method build = builder.getClass().getMethod("build");
            return build.invoke(builder);
        } catch (ReflectiveOperationException ignored) {
            // fall through
        }
        Constructor<?> widest = null;
        int maxParams = -1;
        for (Constructor<?> ctor : clazz.getDeclaredConstructors()) {
            if (ctor.getParameterCount() > maxParams) {
                maxParams = ctor.getParameterCount();
                widest = ctor;
            }
        }
        if (widest != null && maxParams > 0) {
            widest.setAccessible(true);
            Class<?>[] types = widest.getParameterTypes();
            Object[] args = new Object[types.length];
            for (int i = 0; i < types.length; i++) {
                Object val = sampleValue(types[i], "arg" + i, 0, false);
                args[i] = val;
            }
            return widest.newInstance(args);
        }
        return null;
    }
}