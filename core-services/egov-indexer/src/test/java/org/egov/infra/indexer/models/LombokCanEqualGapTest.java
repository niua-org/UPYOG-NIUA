package org.egov.infra.indexer.models;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class LombokCanEqualGapTest {

    static final class IndexJobCanEqualFalse extends IndexJob {
        @Override
        protected boolean canEqual(Object other) {
            return false;
        }
    }

    static final class IndexJobWrapperCanEqualFalse extends IndexJobWrapper {
        @Override
        protected boolean canEqual(Object other) {
            return false;
        }
    }

    @Test
    void canEqualFalseBranch_isExercised() {
        assertThat(new IndexJob().equals(new IndexJobCanEqualFalse())).isFalse();
        assertThat(new IndexJobWrapper().equals(new IndexJobWrapperCanEqualFalse())).isFalse();
    }
}