package org.egov.infra.indexer.web.contract;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class APIDetailsCoverageTest {

    static final class CanEqualFalse extends APIDetails {
        @Override
        protected boolean canEqual(Object other) {
            return false;
        }
    }

    @Test
    void equals_coversDetachedValuesAndCanEqual() {
        PaginationDetails pagination = PaginationDetails.builder().build();
        APIDetails left = APIDetails.builder()
                .uri("http://x")
                .request(new Object())
                .tenantIdForOpenSearch("t")
                .customQueryParam("q")
                .paginationDetails(pagination)
                .responseJsonPath("$.hits")
                .build();
        Object sharedRequest = left.getRequest();
        PaginationDetails sharedPagination = left.getPaginationDetails();
        APIDetails right = APIDetails.builder()
                .uri(new String("http://x"))
                .request(sharedRequest)
                .tenantIdForOpenSearch(new String("t"))
                .customQueryParam(new String("q"))
                .paginationDetails(sharedPagination)
                .responseJsonPath(new String("$.hits"))
                .build();

        assertThat(left.equals(right)).isTrue();
        assertThat(right.equals(left)).isTrue();
        assertThat(left).isNotEqualTo(new CanEqualFalse());

        APIDetails nullUri = APIDetails.builder().uri(null).paginationDetails(sharedPagination).responseJsonPath("p").build();
        assertThat(left).isNotEqualTo(nullUri);
        left.hashCode();
    }
}