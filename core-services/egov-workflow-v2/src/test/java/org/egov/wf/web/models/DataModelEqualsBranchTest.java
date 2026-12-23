package org.egov.wf.web.models;

import static org.assertj.core.api.Assertions.assertThat;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

/** Field-wise equals/hashCode coverage for {@code @Data} models. */
class DataModelEqualsBranchTest {

    static Stream<Class<?>> types() {
        return Stream.of(Escalation.class, EscalationSearchCriteria.class, DashboardProcessInstance.class,
                DashboardProcessInstanceResponse.class, BusinessServiceRequest.class, BusinessServiceSearchCriteria.class,
                ProcessStateAndAction.class, StatusCountRequest.class, BusinessServiceResponse.class);
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("types")
    void equalsBranches(Class<?> type) throws Exception {
        Object left = newInstance(type);
        Object right = newInstance(type);
        assertThat(left).isEqualTo(right);

        for (Field field : type.getDeclaredFields()) {
            if (field.isSynthetic() || java.lang.reflect.Modifier.isStatic(field.getModifiers())) {
                continue;
            }
            field.setAccessible(true);
            Object value = sample(field.getType());
            if (value == null) {
                continue;
            }
            left = newInstance(type);
            right = newInstance(type);
            field.set(left, value);
            assertThat(left).isNotEqualTo(right);
            field.set(right, value);
            assertThat(left).isEqualTo(right);
        }
    }

    private static Object newInstance(Class<?> type) throws Exception {
        if (Escalation.class.equals(type)) {
            return Escalation.builder().status("S").moduleName("M").action("A").businessService("BS").build();
        }
        if (EscalationSearchCriteria.class.equals(type)) {
            return EscalationSearchCriteria.builder().tenantId("t").status("S").businessService("BS").build();
        }
        if (BusinessServiceResponse.class.equals(type)) {
            return BusinessServiceResponse.builder().businessServices(new ArrayList<>()).build();
        }
        return type.getDeclaredConstructor().newInstance();
    }

    private static Object sample(Class<?> fieldType) {
        if (fieldType == String.class) {
            return "x";
        }
        if (fieldType == Boolean.class || fieldType == boolean.class) {
            return true;
        }
        if (fieldType == Integer.class || fieldType == int.class) {
            return 1;
        }
        if (fieldType == Long.class || fieldType == long.class) {
            return 2L;
        }
        if (List.class.isAssignableFrom(fieldType)) {
            return new ArrayList<>(List.of("a"));
        }
        try {
            return fieldType.getDeclaredConstructor().newInstance();
        } catch (ReflectiveOperationException e) {
            return null;
        }
    }
}
