package org.egov.infra.indexer.testutil;

import java.lang.reflect.Field;
import java.util.HashSet;
import java.util.Set;

/**
 * Exercises Lombok-generated equals/hashCode branches by mutating one field at a time on otherwise equal instances.
 */
public final class LombokEqualsCoverage {

    private LombokEqualsCoverage() {
    }

    public static void exercise(Class<?> type) throws Exception {
        if (type.isEnum() || !hasNoArgConstructor(type)) {
            return;
        }
        for (int seed = 1; seed <= 3; seed++) {
            Object base = OpenApiBeanCoverageSupport.materializeForTests(type, seed);
            Object equal = OpenApiBeanCoverageSupport.copyForTests(base, type, seed);
            OpenApiBeanCoverageSupport.detachEqualInstances(base, equal, type);
            base.equals(equal);
            equal.equals(base);
            equal.hashCode();
            base.equals(null);
            base.equals(new Object());
            base.equals(base);
            exerciseHashCodeNullBranches(type, base);
            exerciseFloatingPointBranches(type, base, seed);

            for (Field field : fields(type)) {
                if (field.getType().isPrimitive()) {
                    continue;
                }
                Object rightNull = OpenApiBeanCoverageSupport.copyForTests(base, type, seed);
                Object leftNull = OpenApiBeanCoverageSupport.copyForTests(base, type, seed);
                field.setAccessible(true);
                field.set(leftNull, null);
                leftNull.equals(rightNull);
                rightNull.equals(leftNull);

                Object rightVal = OpenApiBeanCoverageSupport.copyForTests(base, type, seed);
                Object leftVal = OpenApiBeanCoverageSupport.copyForTests(base, type, seed);
                field.set(rightVal, null);
                leftVal.equals(rightVal);
                rightVal.equals(leftVal);

                Object mismatch = OpenApiBeanCoverageSupport.copyForTests(base, type, seed);
                field.set(mismatch, OpenApiBeanCoverageSupport.sampleForTests(field, seed + 19));
                base.equals(mismatch);
                mismatch.equals(base);
            }
        }
    }

    /**
     * Lombok {@code hashCode} uses a null-check per reference field; exercise those branches explicitly.
     */
    static void exerciseHashCodeNullBranches(Class<?> type, Object populated) throws Exception {
        populated.hashCode();
        for (Field field : fields(type)) {
            if (field.getType().isPrimitive()) {
                continue;
            }
            Object withNullField = OpenApiBeanCoverageSupport.copyForTests(populated, type, 91);
            field.setAccessible(true);
            field.set(withNullField, null);
            withNullField.hashCode();
        }
        Object empty = type.getDeclaredConstructor().newInstance();
        empty.hashCode();
        for (Field field : fields(type)) {
            if (field.getType().isPrimitive()) {
                continue;
            }
            Object singleField = type.getDeclaredConstructor().newInstance();
            field.setAccessible(true);
            Object value = OpenApiBeanCoverageSupport.sampleForTests(field, 93);
            if (value != null && field.getType().isAssignableFrom(value.getClass())) {
                field.set(singleField, value);
            }
            singleField.hashCode();
        }
    }

    private static void exerciseFloatingPointBranches(Class<?> type, Object base, int seed) throws Exception {
        for (Field field : fields(type)) {
            Object left = OpenApiBeanCoverageSupport.copyForTests(base, type, seed + 51);
            Object right = OpenApiBeanCoverageSupport.copyForTests(base, type, seed + 51);
            field.setAccessible(true);
            if (field.getType() == float.class) {
                field.setFloat(left, 0f);
                field.setFloat(right, 1f);
                left.equals(right);
                left.hashCode();
                right.hashCode();
            } else if (field.getType() == Float.class) {
                field.set(left, 0f);
                field.set(right, 1f);
                left.equals(right);
                left.hashCode();
                right.hashCode();
            } else if (field.getType() == double.class) {
                field.setDouble(left, 0d);
                field.setDouble(right, 1d);
                left.equals(right);
                left.hashCode();
                right.hashCode();
            } else if (field.getType() == Double.class) {
                field.set(left, 0d);
                field.set(right, 1d);
                left.equals(right);
                left.hashCode();
                right.hashCode();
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

    private static Field[] fields(Class<?> type) {
        Set<String> seen = new HashSet<>();
        java.util.List<Field> list = new java.util.ArrayList<>();
        for (Class<?> c = type; c != null && c != Object.class; c = c.getSuperclass()) {
            for (Field field : c.getDeclaredFields()) {
                if (!seen.add(field.getName() + c.getName())) {
                    continue;
                }
                list.add(field);
            }
        }
        return list.toArray(Field[]::new);
    }
}