package org.egov.infra.indexer.custom.pt;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class LombokCanEqualGapTest {

    static final class UnitCanEqualFalse extends Unit {
        @Override
        protected boolean canEqual(Object other) {
            return false;
        }
    }

    static final class RoleCanEqualFalse extends Role {
        @Override
        protected boolean canEqual(Object other) {
            return false;
        }
    }

    static final class DocumentCanEqualFalse extends Document {
        @Override
        protected boolean canEqual(Object other) {
            return false;
        }
    }

    static final class PropertyInfoCanEqualFalse extends PropertyInfo {
        @Override
        protected boolean canEqual(Object other) {
            return false;
        }
    }

    static final class TaxHeadEstimateCanEqualFalse extends TaxHeadEstimate {
        @Override
        protected boolean canEqual(Object other) {
            return false;
        }
    }

    @Test
    void canEqualFalseBranch_isExercised() {
        assertThat(new Unit().equals(new UnitCanEqualFalse())).isFalse();
        assertThat(new Role().equals(new RoleCanEqualFalse())).isFalse();
        assertThat(new Document().equals(new DocumentCanEqualFalse())).isFalse();
        assertThat(new PropertyInfo().equals(new PropertyInfoCanEqualFalse())).isFalse();
        assertThat(new TaxHeadEstimate().equals(new TaxHeadEstimateCanEqualFalse())).isFalse();
    }

    @Test
    void property_builderConstructor_initializesFields() {
        Property property = Property.builder()
                .propertyId("PT-1")
                .tenantId("pg.citya")
                .propertyDetails(java.util.List.of(new PropertyDetail()))
                .build();
        assertThat(property.getPropertyId()).isEqualTo("PT-1");
    }
}