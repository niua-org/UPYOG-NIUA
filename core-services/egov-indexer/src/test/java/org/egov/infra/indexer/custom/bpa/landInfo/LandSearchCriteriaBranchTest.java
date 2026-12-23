package org.egov.infra.indexer.custom.bpa.landInfo;

import org.junit.jupiter.api.Test;

import java.lang.reflect.Method;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class LandSearchCriteriaBranchTest {

    @Test
    void isEmpty_andTenantIdOnly_coverEachField() throws Exception {
        LandSearchCriteria empty = new LandSearchCriteria();
        assertThat(empty.isEmpty()).isTrue();
        assertThat(empty.tenantIdOnly()).isFalse();

        empty.setTenantId("pg");
        assertThat(empty.tenantIdOnly()).isTrue();

        for (Method setter : LandSearchCriteria.class.getMethods()) {
            if (setter.getParameterCount() != 1 || !setter.getName().startsWith("set")
                    || "setTenantId".equals(setter.getName())) {
                continue;
            }
            if (!affectsIsEmpty(setter.getName())) {
                continue;
            }
            Object value = sample(setter.getParameterTypes()[0]);
            LandSearchCriteria criteria = new LandSearchCriteria();
            setter.invoke(criteria, value);
            assertThat(criteria.isEmpty()).isFalse();

            if (affectsTenantIdOnly(setter.getName())) {
                LandSearchCriteria tenantOnly = new LandSearchCriteria();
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
            case "setIds", "setLandUId", "setMobileNumber", "setLocality" -> true;
            default -> false;
        };
    }

    private static Object sample(Class<?> type) {
        if (type == String.class) {
            return "v";
        }
        if (type == Integer.class) {
            return 1;
        }
        if (List.class.isAssignableFrom(type)) {
            return List.of("x");
        }
        return null;
    }
}