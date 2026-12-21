package org.egov.infra.indexer.custom.pt;

import org.egov.infra.indexer.testutil.LombokEqualsCoverage;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class PropertyDetailLombokEqualsTest {

    @Test
    void lombokEqualsCoverageHelper_exercisesRemainingBranches() throws Exception {
        LombokEqualsCoverage.exercise(PropertyDetail.class);
    }

    static final class CanEqualFalse extends PropertyDetail {
        @Override
        protected boolean canEqual(Object other) {
            return false;
        }
    }

    @Test
    void equals_coversFloatingPointAndCanEqual() {
        PropertyDetail left = PropertyDetail.builder()
                .tenantId("t")
                .financialYear("2024-25")
                .landArea(1.5f)
                .buildUpArea(2.5f)
                .units(List.of())
                .build();
        PropertyDetail right = PropertyDetail.builder()
                .tenantId(new String("t"))
                .financialYear(new String("2024-25"))
                .landArea(Float.valueOf(1.5f))
                .buildUpArea(Float.valueOf(2.5f))
                .units(List.of())
                .build();

        assertThat(left).isEqualTo(right);
        assertThat(left).isNotEqualTo(new CanEqualFalse());

        PropertyDetail nullInstitution = PropertyDetail.builder().tenantId("t").financialYear("fy").build();
        PropertyDetail withInstitution = PropertyDetail.builder().tenantId("t").financialYear("fy")
                .institution(new Institution()).build();
        assertThat(nullInstitution).isNotEqualTo(withInstitution);

        left.hashCode();
        nullInstitution.hashCode();
    }
}