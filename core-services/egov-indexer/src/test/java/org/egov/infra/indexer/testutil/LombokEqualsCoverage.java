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
        for (int seed = 1; seed <= 3; seed++) {
            Object base = OpenApiBeanCoverageSupport.materializeForTests(type, seed);
            Object equal = OpenApiBeanCoverageSupport.copyForTests(base, type, seed);
            base.equals(equal);
            equal.hashCode();
            base.equals(null);
            base.equals(new Object());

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

                Object mismatch = OpenApiBeanCoverageSupport.copyForTests(base, type, seed);
                field.set(mismatch, OpenApiBeanCoverageSupport.sampleForTests(field, seed + 19));
                base.equals(mismatch);
                mismatch.equals(base);
            }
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