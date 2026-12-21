package org.egov.infra.indexer.web.contract;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class LombokCanEqualGapTest {

    static final class ReindexRequestCanEqualFalse extends ReindexRequest {
        @Override
        protected boolean canEqual(Object other) {
            return false;
        }
    }

    static final class ReindexResponseCanEqualFalse extends ReindexResponse {
        @Override
        protected boolean canEqual(Object other) {
            return false;
        }
    }

    static final class LegacyIndexRequestCanEqualFalse extends LegacyIndexRequest {
        @Override
        protected boolean canEqual(Object other) {
            return false;
        }
    }

    static final class LegacyIndexResponseCanEqualFalse extends LegacyIndexResponse {
        @Override
        protected boolean canEqual(Object other) {
            return false;
        }
    }

    static final class ESSearchCriteriaCanEqualFalse extends ESSearchCriteria {
        @Override
        protected boolean canEqual(Object other) {
            return false;
        }
    }

    static final class PaginationDetailsCanEqualFalse extends PaginationDetails {
        @Override
        protected boolean canEqual(Object other) {
            return false;
        }
    }

    @Test
    void canEqualFalseBranch_isExercised() {
        assertThat(new ReindexRequest().equals(new ReindexRequestCanEqualFalse())).isFalse();
        assertThat(new ReindexResponse().equals(new ReindexResponseCanEqualFalse())).isFalse();
        assertThat(new LegacyIndexRequest().equals(new LegacyIndexRequestCanEqualFalse())).isFalse();
        assertThat(new LegacyIndexResponse().equals(new LegacyIndexResponseCanEqualFalse())).isFalse();
        assertThat(new ESSearchCriteria().equals(new ESSearchCriteriaCanEqualFalse())).isFalse();
        assertThat(new PaginationDetails().equals(new PaginationDetailsCanEqualFalse())).isFalse();
    }
}