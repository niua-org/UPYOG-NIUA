package org.upyog.sv.repository.querybuilder;

import org.junit.jupiter.api.Test;
import org.upyog.sv.web.models.StreetVendingSearchCriteria;

import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class StreetVendingQueryBuilderTest {

    private final StreetVendingQueryBuilder queryBuilder = new StreetVendingQueryBuilder();

    @Test
    void getStreetVendingSearchQuery_withTenantId_addsTenantPredicate() {
        StreetVendingSearchCriteria criteria = StreetVendingSearchCriteria.builder()
                .tenantId("pb.amritsar")
                .build();
        criteria.setCountCall(true);
        List<Object> params = new ArrayList<>();

        String query = queryBuilder.getStreetVendingSearchQuery(criteria, params);

        assertThat(query).contains("sv.tenant_id LIKE ?");
        assertThat(params).contains("%pb.amritsar%");
    }

    /** Verifies that citizen scoping filters by {@code sv.vendor_uuid} rather than {@code sv.createdby}. */
    @Test
    void getStreetVendingSearchQuery_withCreatedBy_usesVendorUuidFilter() {
        StreetVendingSearchCriteria criteria = StreetVendingSearchCriteria.builder()
                .tenantId("pg.citya")
                .createdBy(List.of("citizen-uuid-1"))
                .build();
        List<Object> params = new ArrayList<>();

        String query = queryBuilder.getStreetVendingSearchQuery(criteria, params);

        assertThat(query).contains("sv.vendor_uuid IN ( ?)");
        assertThat(query).doesNotContain("eg_sv_address_detail ");
        assertThat(params).contains("citizen-uuid-1");
    }
}
