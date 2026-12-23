package org.egov.infra.indexer.custom.bpa;

import org.junit.jupiter.api.Test;

import java.lang.reflect.Field;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class BPASearchCriteriaEqualsBranchTest {

    @Test
    void equals_branches() throws Exception {
        BPASearchCriteria left = full();
        BPASearchCriteria right = full();
        assertThat(left).isEqualTo(right);

        for (Field field : BPASearchCriteria.class.getDeclaredFields()) {
            field.setAccessible(true);
            if (field.getType().isPrimitive()) {
                continue;
            }
            BPASearchCriteria a = full();
            BPASearchCriteria b = full();
            field.set(a, null);
            a.equals(b);
            field.set(b, null);
            field.set(a, sample(field));
            a.equals(b);
        }
    }

    private static BPASearchCriteria full() {
        return BPASearchCriteria.builder()
                .tenantId("pg")
                .ids(List.of("1"))
                .status("S")
                .edcrNumber("e")
                .applicationNo("a")
                .approvalNo("ap")
                .mobileNumber("9999999999")
                .landId(List.of("l"))
                .offset(0)
                .limit(10)
                .approvalDate(1L)
                .fromDate(2L)
                .toDate(3L)
                .ownerIds(List.of("o"))
                .businessService(List.of("b"))
                .createdBy(List.of("c"))
                .locality("loc")
                .applicationType("at")
                .serviceType("st")
                .build();
    }

    private static Object sample(Field field) {
        return switch (field.getType().getSimpleName()) {
            case "String" -> "x";
            case "Integer" -> 1;
            case "Long" -> 2L;
            case "List" -> List.of("z");
            default -> null;
        };
    }
}