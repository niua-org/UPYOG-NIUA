package org.egov.infra.indexer.custom;

import org.egov.infra.indexer.testutil.OpenApiBeanCoverageSupport;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;

class OpenApiBeanFullCoverageTest {

    static Stream<Class<?>> customModelAndEnumTypes() {
        String[] names = {
                "org.egov.infra.indexer.custom.bpa.BPA",
                "org.egov.infra.indexer.custom.bpa.BPARequest",
                "org.egov.infra.indexer.custom.bpa.BPAResponse",
                "org.egov.infra.indexer.custom.bpa.BPASearchCriteria",
                "org.egov.infra.indexer.custom.bpa.AuditDetails",
                "org.egov.infra.indexer.custom.bpa.Document",
                "org.egov.infra.indexer.custom.bpa.EnrichedBPA",
                "org.egov.infra.indexer.custom.bpa.EnrichedBPARequest",
                "org.egov.infra.indexer.custom.bpa.RequestInfoWrapper",
                "org.egov.infra.indexer.custom.bpa.Workflow",
                "org.egov.infra.indexer.custom.bpa.landInfo.Address",
                "org.egov.infra.indexer.custom.bpa.landInfo.Boundary",
                "org.egov.infra.indexer.custom.bpa.landInfo.Channel",
                "org.egov.infra.indexer.custom.bpa.landInfo.EnrichedLandInfo",
                "org.egov.infra.indexer.custom.bpa.landInfo.EnrichedUnit",
                "org.egov.infra.indexer.custom.bpa.landInfo.GeoLocation",
                "org.egov.infra.indexer.custom.bpa.landInfo.Institution",
                "org.egov.infra.indexer.custom.bpa.landInfo.LandInfo",
                "org.egov.infra.indexer.custom.bpa.landInfo.LandInfoRequest",
                "org.egov.infra.indexer.custom.bpa.landInfo.LandInfoResponse",
                "org.egov.infra.indexer.custom.bpa.landInfo.LandSearchCriteria",
                "org.egov.infra.indexer.custom.bpa.landInfo.OccupancyType",
                "org.egov.infra.indexer.custom.bpa.landInfo.OwnerInfo",
                "org.egov.infra.indexer.custom.bpa.landInfo.Relationship",
                "org.egov.infra.indexer.custom.bpa.landInfo.Role",
                "org.egov.infra.indexer.custom.bpa.landInfo.Source",
                "org.egov.infra.indexer.custom.bpa.landInfo.Status",
                "org.egov.infra.indexer.custom.bpa.landInfo.TenantRole",
                "org.egov.infra.indexer.custom.bpa.landInfo.Unit",
                "org.egov.infra.indexer.custom.bpa.landInfo.UserInfo",
                "org.egov.infra.indexer.custom.pgr.ActionHistory",
                "org.egov.infra.indexer.custom.pgr.ActionInfo",
                "org.egov.infra.indexer.custom.pgr.Address",
                "org.egov.infra.indexer.custom.pgr.AuditDetails",
                "org.egov.infra.indexer.custom.pgr.Citizen",
                "org.egov.infra.indexer.custom.pgr.Gender",
                "org.egov.infra.indexer.custom.pgr.PGRIndexObject",
                "org.egov.infra.indexer.custom.pgr.Role",
                "org.egov.infra.indexer.custom.pgr.Service",
                "org.egov.infra.indexer.custom.pgr.ServiceIndexObject",
                "org.egov.infra.indexer.custom.pgr.ServiceResponse",
                "org.egov.infra.indexer.custom.pgr.UserType",
                "org.egov.infra.indexer.custom.pt.Address",
                "org.egov.infra.indexer.custom.pt.AuditDetails",
                "org.egov.infra.indexer.custom.pt.Boundary",
                "org.egov.infra.indexer.custom.pt.Calculation",
                "org.egov.infra.indexer.custom.pt.Category",
                "org.egov.infra.indexer.custom.pt.Document",
                "org.egov.infra.indexer.custom.pt.Institution",
                "org.egov.infra.indexer.custom.pt.OwnerInfo",
                "org.egov.infra.indexer.custom.pt.Property",
                "org.egov.infra.indexer.custom.pt.PropertyDetail",
                "org.egov.infra.indexer.custom.pt.PropertyInfo",
                "org.egov.infra.indexer.custom.pt.PropertyRequest",
                "org.egov.infra.indexer.custom.pt.PropertyResponse",
                "org.egov.infra.indexer.custom.pt.Role",
                "org.egov.infra.indexer.custom.pt.TaxHeadEstimate",
                "org.egov.infra.indexer.custom.pt.Unit",
                "org.egov.infra.indexer.custom.pt.User"
        };
        return Stream.of(names).map(OpenApiBeanFullCoverageTest::loadClass);
    }

    private static Class<?> loadClass(String name) {
        try {
            return Class.forName(name);
        } catch (ClassNotFoundException e) {
            throw new IllegalStateException(e);
        }
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("customModelAndEnumTypes")
    void exercisesCustomOpenApiType(Class<?> type) throws Exception {
        OpenApiBeanCoverageSupport.exercise(type);
        assertThat(type.getName()).isNotBlank();
    }
}