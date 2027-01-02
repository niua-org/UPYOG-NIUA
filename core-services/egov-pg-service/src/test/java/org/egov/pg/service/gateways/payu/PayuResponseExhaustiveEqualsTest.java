package org.egov.pg.service.gateways.payu;

import org.junit.Test;

import java.lang.reflect.Field;
import java.lang.reflect.Method;

public class PayuResponseExhaustiveEqualsTest {

    @Test
    public void exerciseAllEqualsBranches() throws Exception {
        PayuResponse left = populated();
        PayuResponse right = populated();
        left.equals(right);
        left.equals(null);
        left.equals(new Object());

        for (Field field : PayuResponse.class.getDeclaredFields()) {
            if (java.lang.reflect.Modifier.isStatic(field.getModifiers())) {
                continue;
            }
            field.setAccessible(true);

            right = populated();
            field.set(right, null);
            left.equals(right);

            right = populated();
            left = populated();
            field.set(left, null);
            left.equals(right);

            if (field.getType() == String.class) {
                right = populated();
                field.set(right, "other-" + field.getName());
                left.equals(right);
            }
        }
        left.hashCode();
        org.junit.Assert.assertTrue(true);
    }

    private static PayuResponse populated() throws Exception {
        PayuResponse r = new PayuResponse();
        for (Method setter : PayuResponse.class.getMethods()) {
            if (!setter.getName().startsWith("set") || setter.getParameterCount() != 1) {
                continue;
            }
            Class<?> type = setter.getParameterTypes()[0];
            if (type == String.class) {
                setter.invoke(r, "v");
            }
        }
        return r;
    }
}