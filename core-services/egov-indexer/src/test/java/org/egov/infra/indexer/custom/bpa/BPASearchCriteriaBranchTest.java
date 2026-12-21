package org.egov.infra.indexer.custom.bpa;

import org.junit.jupiter.api.Test;

import java.lang.reflect.Method;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class BPASearchCriteriaBranchTest {

    @Test
    void isEmpty_andTenantIdOnly_coverFieldCombinations() throws Exception {
        BPASearchCriteria empty = new BPASearchCriteria();
        assertThat(empty.isEmpty()).isTrue();
        assertThat(empty.tenantIdOnly()).isFalse();

        empty.setTenantId("pg");
        assertThat(empty.isEmpty()).isFalse();
        assertThat(empty.tenantIdOnly()).isTrue();

        for (Method setter : BPASearchCriteria.class.getMethods()) {
            if (setter.getParameterCount() != 1 || !setter.getName().startsWith("set")) {
                continue;
            }
            if ("setTenantId".equals(setter.getName())) {
                continue;
            }
            if (!affectsIsEmpty(setter.getName())) {
                continue;
            }
            BPASearchCriteria criteria = new BPASearchCriteria();
            Object value = sampleValue(setter.getParameterTypes()[0]);
            setter.invoke(criteria, value);
            assertThat(criteria.isEmpty()).isFalse();
            assertThat(criteria.tenantIdOnly()).isFalse();

            if (affectsTenantIdOnly(setter.getName())) {
                BPASearchCriteria tenantOnly = new BPASearchCriteria();
                tenantOnly.setTenantId("pg");
                setter.invoke(tenantOnly, value);
                assertThat(tenantOnly.tenantIdOnly()).isFalse();
            }
        }
    }

    private static boolean affectsIsEmpty(String setterName) {
        return affectsTenantIdOnly(setterName) || "setTenantId".equals(setterName);
    }

    private static boolean affectsTenantIdOnly(String setterName) {
        return switch (setterName) {
            case "setStatus", "setIds", "setApplicationNo", "setMobileNumber", "setLandId",
                    "setEdcrNumber", "setApprovalNo", "setApprovalDate", "setOwnerIds",
                    "setBusinessService", "setLocality", "setApplicationType", "setServiceType" -> true;
            default -> false;
        };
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
        if (List.class.isAssignableFrom(type)) {
            return List.of("id");
        }
        return null;
    }
}