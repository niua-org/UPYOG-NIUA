package org.egov.infra.indexer.web.contract;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Arrays;
import java.util.List;

class APIDetailsBruteForceEqualsTest {

    static final class CanEqualFalse extends APIDetails {
        @Override
        protected boolean canEqual(Object other) {
            return false;
        }
    }

    @Test
    void equals_exercisesBranchCombinations() {
        PaginationDetails pagination = PaginationDetails.builder().offsetKey("o").sizeKey("s").maxPageSize(10).build();
        List<String> uris = Arrays.asList(null, "http://example");
        List<Object> requests = Arrays.asList(null, "body");
        List<String> tenants = Arrays.asList(null, "tenant");
        List<String> queryParams = Arrays.asList(null, "q");
        List<PaginationDetails> pages = Arrays.asList(null, pagination);
        List<String> jsonPaths = Arrays.asList(null, "$.hits");

        for (String uriL : uris) {
            for (Object reqL : requests) {
                for (String tenL : tenants) {
                    for (String qL : queryParams) {
                        for (PaginationDetails pageL : pages) {
                            for (String pathL : jsonPaths) {
                                APIDetails left = build(uriL, reqL, tenL, qL, pageL, pathL);
                                for (String uriR : uris) {
                                    for (Object reqR : requests) {
                                        for (String tenR : tenants) {
                                            for (String qR : queryParams) {
                                                for (PaginationDetails pageR : pages) {
                                                    for (String pathR : jsonPaths) {
                                                        APIDetails right = build(uriR, reqR, tenR, qR, pageR, pathR);
                                                        left.equals(right);
                                                        right.equals(left);
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        CanEqualFalse cannotEqual = new CanEqualFalse();
        APIDetails sample = build("http://example", "body", "tenant", "q", pagination, "$.hits");
        sample.equals(cannotEqual);
        cannotEqual.equals(sample);
        sample.equals(sample);
        assertThat(sample).isEqualTo(sample).isNotEqualTo(cannotEqual).isNotEqualTo(null).isNotEqualTo("other");
    }

    private static APIDetails build(String uri, Object request, String tenant, String query,
                                      PaginationDetails pagination, String jsonPath) {
        return APIDetails.builder()
                .uri(uri)
                .request(request)
                .tenantIdForOpenSearch(tenant)
                .customQueryParam(query)
                .paginationDetails(pagination)
                .responseJsonPath(jsonPath)
                .build();
    }
}