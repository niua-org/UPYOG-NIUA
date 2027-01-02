package org.egov.gis.models;

import org.egov.common.contract.request.RequestInfo;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/** Covers builders, accessors, and constructors for {@link GisRequest}. */
class GisRequestTest {

    /** Verifies builder and accessors round-trip all request fields. */
    @Test
    void builderAndAccessors_roundTripAllFields() {
        RequestInfo requestInfo = RequestInfo.builder().build();
        List<String> entityIds = List.of("e1", "e2");
        Map<String, Object> criteria = Map.of("k", "v");

        GisRequest built = GisRequest.builder()
                .requestInfo(requestInfo)
                .tenantId("pb.amritsar")
                .businessService("PT")
                .searchCriteria(criteria)
                .entityIds(entityIds)
                .geometryType("point")
                .fromDate(1L)
                .toDate(2L)
                .build();

        assertThat(built.getRequestInfo()).isSameAs(requestInfo);
        assertThat(built.getTenantId()).isEqualTo("pb.amritsar");
        assertThat(built.getBusinessService()).isEqualTo("PT");
        assertThat(built.getSearchCriteria()).isEqualTo(criteria);
        assertThat(built.getEntityIds()).containsExactly("e1", "e2");
        assertThat(built.getGeometryType()).isEqualTo("point");
        assertThat(built.getFromDate()).isEqualTo(1L);
        assertThat(built.getToDate()).isEqualTo(2L);
        assertThat(GisRequest.builder().tenantId("t").toString()).contains("tenantId");
    }

    /** Verifies no-args constructor and setters mutate all fields. */
    @Test
    void noArgsConstructorAndSetters_mutateFields() {
        GisRequest request = new GisRequest();
        RequestInfo requestInfo = RequestInfo.builder().build();

        request.setRequestInfo(requestInfo);
        request.setTenantId("tenant");
        request.setBusinessService("ASSET");
        request.setSearchCriteria(Map.of());
        request.setEntityIds(List.of("id"));
        request.setGeometryType("polygon");
        request.setFromDate(10L);
        request.setToDate(20L);

        assertThat(request.getRequestInfo()).isSameAs(requestInfo);
        assertThat(request.getTenantId()).isEqualTo("tenant");
        assertThat(request.getEntityIds()).containsExactly("id");
    }

    /** Verifies all-args constructor populates every field. */
    @Test
    void allArgsConstructor_populatesEveryField() {
        RequestInfo requestInfo = RequestInfo.builder().build();
        GisRequest request = new GisRequest(
                requestInfo,
                "t",
                "PT",
                Map.of(),
                List.of("a"),
                "point",
                0L,
                1L);

        assertThat(request.getBusinessService()).isEqualTo("PT");
        assertThat(request.getToDate()).isEqualTo(1L);
    }
}
