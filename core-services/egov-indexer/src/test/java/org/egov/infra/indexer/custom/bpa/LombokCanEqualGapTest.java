package org.egov.infra.indexer.custom.bpa;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class LombokCanEqualGapTest {

    static final class BpaSearchCriteriaCanEqualFalse extends BPASearchCriteria {
        @Override
        protected boolean canEqual(Object other) {
            return false;
        }
    }

    @Test
    void canEqualFalseBranch_isExercised() {
        assertThat(new BPASearchCriteria().equals(new BpaSearchCriteriaCanEqualFalse())).isFalse();
    }
}