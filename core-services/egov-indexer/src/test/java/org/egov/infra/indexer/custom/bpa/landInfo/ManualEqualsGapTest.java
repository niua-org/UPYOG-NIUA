package org.egov.infra.indexer.custom.bpa.landInfo;

import org.egov.infra.indexer.custom.bpa.BPA;
import org.egov.infra.indexer.custom.bpa.Document;
import org.egov.infra.indexer.custom.bpa.EnrichedBPA;
import org.egov.infra.indexer.testutil.OpenApiBeanCoverageSupport;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class ManualEqualsGapTest {

    @Test
    void landInfo_equals_exercisesAuditDetailsBranch() throws Exception {
        LandInfo left = (LandInfo) OpenApiBeanCoverageSupport.materializeForTests(LandInfo.class, 3);
        LandInfo right = (LandInfo) OpenApiBeanCoverageSupport.copyForTests(left, LandInfo.class, 3);
        OpenApiBeanCoverageSupport.detachEqualInstances(left, right, LandInfo.class);
        right.setAuditDetails(null);
        assertThat(left.equals(right)).isFalse();

        LandInfo bareLeft = LandInfo.builder().id("id-1").tenantId("t").build();
        LandInfo bareRight = LandInfo.builder().id("id-1").tenantId("t").build();
        bareLeft.setAuditDetails(new org.egov.infra.indexer.custom.bpa.AuditDetails());
        assertThat(bareLeft).isNotEqualTo(bareRight);

        Unit unitLeft = Unit.builder().id("u1").tenantId("t").build();
        Unit unitRight = Unit.builder().id("u1").tenantId("t").build();
        unitLeft.setAdditionalDetails(new Object());
        assertThat(unitLeft).isNotEqualTo(unitRight);
    }

    @Test
    void bpaModels_equals_coverRemainingBranches() {
        BPA left = BPA.builder().id("1").tenantId("t").build();
        BPA right = BPA.builder().id("1").tenantId("t").build();
        left.setAdditionalDetails(new Object());
        assertThat(left).isNotEqualTo(right);

        EnrichedBPA enrichedLeft = EnrichedBPA.builder().id("1").tenantId("t").build();
        EnrichedBPA enrichedRight = EnrichedBPA.builder().id("1").tenantId("t").build();
        enrichedLeft.setAdditionalDetails(new Object());
        assertThat(enrichedLeft).isNotEqualTo(enrichedRight);

        Document docLeft = new Document();
        docLeft.setId("d1");
        Document docRight = new Document();
        docRight.setId("d1");
        docLeft.setAdditionalDetails(new Object());
        assertThat(docLeft).isNotEqualTo(docRight);

        GeoLocation geoLeft = new GeoLocation();
        geoLeft.setLatitude(1d);
        GeoLocation geoRight = new GeoLocation();
        geoRight.setLatitude(1d);
        geoLeft.setLongitude(2d);
        assertThat(geoLeft).isNotEqualTo(geoRight);

        Institution instLeft = new Institution();
        instLeft.setId("i");
        Institution instRight = new Institution();
        instRight.setId("i");
        instLeft.setType("a");
        assertThat(instLeft).isNotEqualTo(instRight);

        EnrichedUnit euLeft = EnrichedUnit.builder().id("eu").tenantId("t").build();
        EnrichedUnit euRight = EnrichedUnit.builder().id("eu").tenantId("t").build();
        euLeft.setTenantId("other");
        assertThat(euLeft).isNotEqualTo(euRight);
    }
}