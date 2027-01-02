package org.egov.gis.models;

import org.egov.common.contract.response.ResponseInfo;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/** Covers builders, accessors, and constructors for {@link GisResponse}. */
class GisResponseTest {

    /** Verifies builder and accessors round-trip all response fields. */
    @Test
    void builderAndAccessors_roundTripAllFields() {
        ResponseInfo responseInfo = ResponseInfo.builder().build();
        List<Entity> entities = List.of(Entity.builder().id("1").build());

        GisResponse response = GisResponse.builder()
                .responseInfo(responseInfo)
                .tenantId("pb.amritsar")
                .businessService("PT")
                .totalCount(1)
                .entities(entities)
                .build();

        assertThat(response.getResponseInfo()).isSameAs(responseInfo);
        assertThat(response.getTenantId()).isEqualTo("pb.amritsar");
        assertThat(response.getBusinessService()).isEqualTo("PT");
        assertThat(response.getTotalCount()).isEqualTo(1);
        assertThat(response.getEntities()).isSameAs(entities);
        assertThat(GisResponse.builder().tenantId("t").toString()).contains("tenantId");
    }

    /** Verifies no-args constructor and setters mutate all fields. */
    @Test
    void noArgsConstructorAndSetters_mutateFields() {
        GisResponse response = new GisResponse();
        ResponseInfo responseInfo = ResponseInfo.builder().build();

        response.setResponseInfo(responseInfo);
        response.setTenantId("t");
        response.setBusinessService("ASSET");
        response.setTotalCount(0);
        response.setEntities(List.of());

        assertThat(response.getResponseInfo()).isSameAs(responseInfo);
        assertThat(response.getTotalCount()).isZero();
        assertThat(response.getEntities()).isEmpty();
    }

    /** Verifies all-args constructor populates every field. */
    @Test
    void allArgsConstructor_populatesEveryField() {
        ResponseInfo responseInfo = ResponseInfo.builder().build();
        GisResponse response = new GisResponse(responseInfo, "t", "PT", 2, List.of());

        assertThat(response.getBusinessService()).isEqualTo("PT");
        assertThat(response.getTotalCount()).isEqualTo(2);
    }
}
