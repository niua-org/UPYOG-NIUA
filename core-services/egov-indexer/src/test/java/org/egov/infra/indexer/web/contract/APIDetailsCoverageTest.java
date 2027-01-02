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

        assertSymmetricEquality(left, right);
        assertOptionalFieldNullBranches(left, sharedPagination);
        assertQueryPathAndPaginationBranches();
        left.hashCode();
    }

    private static void assertSymmetricEquality(APIDetails left, APIDetails right) {
        assertThat(left.equals(right)).isTrue();
        assertThat(right.equals(left)).isTrue();
        CanEqualFalse cannotEqual = new CanEqualFalse();
        assertThat(left).isNotEqualTo(cannotEqual);
        assertThat(cannotEqual.equals(left)).isFalse();
        assertThat(new CanEqualFalse().equals(new APIDetails())).isTrue();

        APIDetails noRequestLeft = APIDetails.builder().uri("http://y").request(null).responseJsonPath("p").build();
        APIDetails noRequestRight = APIDetails.builder().uri("http://y").request(null).responseJsonPath("p").build();
        assertThat(noRequestLeft).isEqualTo(noRequestRight).hasSameHashCodeAs(noRequestRight);

        assertThat(left.equals(new Object())).isFalse();
        assertThat(left.equals(left)).isTrue();
    }

    private static void assertOptionalFieldNullBranches(APIDetails left, PaginationDetails sharedPagination) {
        APIDetails nullUri = APIDetails.builder().uri(null).paginationDetails(sharedPagination).responseJsonPath("p").build();
        assertThat(left).isNotEqualTo(nullUri);

        APIDetails nullTenant = APIDetails.builder().uri("u").tenantIdForOpenSearch(null).responseJsonPath("p").build();
        APIDetails withTenant = APIDetails.builder().uri("u").tenantIdForOpenSearch("t").responseJsonPath("p").build();
        assertThat(nullTenant).isNotEqualTo(withTenant);

        APIDetails nullPagination = APIDetails.builder().uri("u").paginationDetails(null).responseJsonPath("p").build();
        APIDetails withPagination = APIDetails.builder().uri("u").paginationDetails(new PaginationDetails()).responseJsonPath("p").build();
        assertThat(nullPagination).isNotEqualTo(withPagination);
        assertThat(withPagination).isNotEqualTo(nullPagination);

        APIDetails nullQuery = APIDetails.builder().uri("u").customQueryParam(null).responseJsonPath("p").build();
        APIDetails withQuery = APIDetails.builder().uri("u").customQueryParam("q").responseJsonPath("p").build();
        assertThat(nullQuery).isNotEqualTo(withQuery);

        APIDetails allOptionalNullLeft = APIDetails.builder()
                .uri("same")
                .request(null)
                .tenantIdForOpenSearch(null)
                .customQueryParam(null)
                .paginationDetails(null)
                .responseJsonPath("path")
                .build();
        APIDetails allOptionalNullRight = APIDetails.builder()
                .uri("same")
                .request(null)
                .tenantIdForOpenSearch(null)
                .customQueryParam(null)
                .paginationDetails(null)
                .responseJsonPath("path")
                .build();
        assertThat(allOptionalNullLeft).isEqualTo(allOptionalNullRight);

        APIDetails nullPath = APIDetails.builder().uri("u").responseJsonPath(null).build();
        APIDetails withPath = APIDetails.builder().uri("u").responseJsonPath("$.p").build();
        assertThat(nullPath).isNotEqualTo(withPath);

        APIDetails withRequest = APIDetails.builder().uri("u").request(new Object()).responseJsonPath("p").build();
        APIDetails withoutRequest = APIDetails.builder().uri("u").request(null).responseJsonPath("p").build();
        assertThat(withRequest).isNotEqualTo(withoutRequest);

        APIDetails nullUriLeft = APIDetails.builder().uri(null).responseJsonPath("p").build();
        APIDetails nullUriRight = APIDetails.builder().uri(null).responseJsonPath("p").build();
        assertThat(nullUriLeft).isEqualTo(nullUriRight);
    }

    private static void assertQueryPathAndPaginationBranches() {
        APIDetails queryA = APIDetails.builder().uri("u").customQueryParam("alpha").responseJsonPath("p").build();
        APIDetails queryB = APIDetails.builder().uri("u").customQueryParam("beta").responseJsonPath("p").build();
        assertThat(queryA).isNotEqualTo(queryB);

        PaginationDetails pageOne = PaginationDetails.builder().offsetKey("o").sizeKey("s").maxPageSize(10).build();
        PaginationDetails pageTwo = PaginationDetails.builder().offsetKey("o").sizeKey("s").maxPageSize(20).build();
        APIDetails pageLeft = APIDetails.builder().uri("u").paginationDetails(pageOne).responseJsonPath("p").build();
        APIDetails pageRight = APIDetails.builder().uri("u").paginationDetails(pageTwo).responseJsonPath("p").build();
        assertThat(pageLeft).isNotEqualTo(pageRight);

        APIDetails tenantA = APIDetails.builder().uri("u").tenantIdForOpenSearch("a").responseJsonPath("p").build();
        APIDetails tenantB = APIDetails.builder().uri("u").tenantIdForOpenSearch("b").responseJsonPath("p").build();
        assertThat(tenantA).isNotEqualTo(tenantB);

        APIDetails pathA = APIDetails.builder().uri("u").responseJsonPath("$.a").build();
        APIDetails pathB = APIDetails.builder().uri("u").responseJsonPath("$.b").build();
        assertThat(pathA).isNotEqualTo(pathB);

        APIDetails reqLeft = APIDetails.builder().uri("u").request(new String("payload")).responseJsonPath("p").build();
        APIDetails reqRight = APIDetails.builder().uri("u").request(new String("payload")).responseJsonPath("p").build();
        assertThat(reqLeft).isEqualTo(reqRight);

        APIDetails uriLeft = APIDetails.builder().uri("http://one").responseJsonPath("p").build();
        APIDetails uriRight = APIDetails.builder().uri("http://two").responseJsonPath("p").build();
        assertThat(uriLeft).isNotEqualTo(uriRight);

        PaginationDetails equalPageA = PaginationDetails.builder().offsetKey("o").sizeKey("s").maxPageSize(5).build();
        PaginationDetails equalPageB = PaginationDetails.builder().offsetKey("o").sizeKey("s").maxPageSize(5).build();
        APIDetails samePaginationLeft = APIDetails.builder().uri("u").paginationDetails(equalPageA).responseJsonPath("p").build();
        APIDetails samePaginationRight = APIDetails.builder().uri("u").paginationDetails(equalPageB).responseJsonPath("p").build();
        assertThat(samePaginationLeft).isEqualTo(samePaginationRight);

        APIDetails queryEqualLeft = APIDetails.builder().uri("u").customQueryParam(new String("q")).responseJsonPath("p").build();
        APIDetails queryEqualRight = APIDetails.builder().uri("u").customQueryParam(new String("q")).responseJsonPath("p").build();
        assertThat(queryEqualLeft).isEqualTo(queryEqualRight);
    }
}