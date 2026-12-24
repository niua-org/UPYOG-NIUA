package org.egov.wf.web.models;

import static org.assertj.core.api.Assertions.assertThat;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

class ProcessInstanceSearchCriteriaEqualsTest {

    @Test
    void coversEqualsBranchesForEveryField() throws Exception {
        for (Field field : ProcessInstanceSearchCriteria.class.getDeclaredFields()) {
            if (field.isSynthetic() || java.lang.reflect.Modifier.isStatic(field.getModifiers())) {
                continue;
            }
            field.setAccessible(true);
            Object sample = sampleFor(field.getType());
            if (sample == null) {
                continue;
            }
            ProcessInstanceSearchCriteria left = new ProcessInstanceSearchCriteria();
            ProcessInstanceSearchCriteria right = new ProcessInstanceSearchCriteria();
            field.set(left, sample);
            assertThat(left).isNotEqualTo(right);
            field.set(right, sample);
            assertThat(left).isEqualTo(right);
            assertThat(left.hashCode()).isEqualTo(right.hashCode());
        }
    }

    private static Object sampleFor(Class<?> type) {
        if (type == String.class) {
            return "v";
        }
        if (type == Boolean.class) {
            return Boolean.TRUE;
        }
        if (type == Integer.class) {
            return 3;
        }
        if (type == Long.class) {
            return 4L;
        }
        if (List.class.isAssignableFrom(type)) {
            return new ArrayList<>(List.of("x"));
        }
        return null;
    }
}
