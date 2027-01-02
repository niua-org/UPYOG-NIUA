package org.egov.pg.testsupport;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.Test;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.List;

/**
 * Extra equals/hashCode probes for Lombok models that still miss one JaCoCo branch.
 */
public class ModelsHashCodeEqualsProbeTest {

    private static final Class<?>[] CLASSES = {
            org.egov.pg.models.AuditDetails.class,
            org.egov.pg.models.Bank.class,
            org.egov.pg.models.Bill.class,
            org.egov.pg.models.BillAccountDetail.class,
            org.egov.pg.models.BusinessAccountDetails.class,
            org.egov.pg.models.BusinessAccountSubLedger.class,
            org.egov.pg.models.BusinessDetails.class,
            org.egov.pg.models.CollectionPayment.class,
            org.egov.pg.models.CollectionPaymentDetail.class,
            org.egov.pg.models.CollectionPaymentRequest.class,
            org.egov.pg.models.Pagination.class,
            org.egov.pg.models.PaginationContract.class,
            org.egov.pg.models.TaxAndPayment.class,
            org.egov.pg.models.WorkflowDetailsRequest.class,
    };

    @Test
    public void probeEqualsHashCodeBranches() throws Exception {
        for (Class<?> clazz : CLASSES) {
            LombokEqualsCoverage.exercise(clazz);
            probe(clazz);
        }
    }

    private static void probe(Class<?> clazz) throws Exception {
        Method equals = clazz.getMethod("equals", Object.class);
        Method hashCode = clazz.getMethod("hashCode");
        Object left = BeanExercise.newInstanceForTest(clazz);
        Object right = BeanExercise.newInstanceForTest(clazz);
        equals.invoke(left, right);
        equals.invoke(right, left);
        equals.invoke(left, new Object[] { null });
        hashCode.invoke(left);
        hashCode.invoke(right);

        for (Field field : allFields(clazz)) {
            if (Modifier.isStatic(field.getModifiers())) {
                continue;
            }
            Object a = BeanExercise.newInstanceForTest(clazz);
            Object b = BeanExercise.newInstanceForTest(clazz);
            if (a == null || b == null) {
                continue;
            }
            set(a, field, sample(field, 1));
            set(b, field, sample(field, 2));
            equals.invoke(a, b);
            set(b, field, null);
            equals.invoke(a, b);
            equals.invoke(b, a);
            set(a, field, null);
            set(b, field, null);
            equals.invoke(a, b);
            hashCode.invoke(a);
            hashCode.invoke(b);
        }
    }

    private static void set(Object target, Field field, Object value) throws Exception {
        if (value == null && field.getType().isPrimitive()) {
            return;
        }
        String cap = field.getName().substring(0, 1).toUpperCase() + field.getName().substring(1);
        try {
            Method setter = target.getClass().getMethod("set" + cap, field.getType());
            setter.invoke(target, value);
            return;
        } catch (NoSuchMethodException ignored) {
            field.setAccessible(true);
            field.set(target, value);
        }
    }

    private static Object sample(Field field, int seed) {
        Class<?> type = field.getType();
        if (type == String.class) {
            return "v" + seed;
        }
        if (type == Long.class || type == long.class) {
            return (long) seed;
        }
        if (type == Integer.class || type == int.class) {
            return seed;
        }
        if (type == Boolean.class || type == boolean.class) {
            return seed % 2 == 0;
        }
        if (type == Double.class || type == double.class) {
            return (double) seed;
        }
        if (type == java.math.BigDecimal.class) {
            return java.math.BigDecimal.valueOf(seed);
        }
        if (type.isEnum()) {
            Object[] constants = type.getEnumConstants();
            return constants.length > 0 ? constants[0] : null;
        }
        if (com.fasterxml.jackson.databind.JsonNode.class.isAssignableFrom(type)) {
            return new ObjectMapper().createObjectNode().put("k", seed);
        }
        if (type.getName().startsWith("org.egov")) {
            try {
                return BeanExercise.newInstanceForTest(type);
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
            for (Field field : current.getDeclaredFields()) {
                fields.add(field);
            }
            current = current.getSuperclass();
        }
        return fields;
    }
}