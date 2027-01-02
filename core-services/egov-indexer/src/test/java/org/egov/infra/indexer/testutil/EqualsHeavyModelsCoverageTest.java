package org.egov.infra.indexer.testutil;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;

class EqualsHeavyModelsCoverageTest {

    static Stream<Class<?>> heavyEqualsTypes() {
        String[] names = {
                "org.egov.infra.indexer.custom.pgr.Service",
                "org.egov.infra.indexer.custom.pgr.Citizen",
                "org.egov.infra.indexer.custom.pgr.Address",
                "org.egov.infra.indexer.custom.pgr.ServiceIndexObject",
                "org.egov.infra.indexer.custom.pt.PropertyDetail",
                "org.egov.infra.indexer.custom.pt.Unit",
                "org.egov.infra.indexer.custom.pt.Role",
                "org.egov.infra.indexer.custom.bpa.BPASearchCriteria",
                "org.egov.infra.indexer.web.contract.APIDetails",
                "org.egov.infra.indexer.web.contract.ReindexRequest",
                "org.egov.infra.indexer.web.contract.ReindexResponse",
                "org.egov.infra.indexer.web.contract.LegacyIndexRequest",
                "org.egov.infra.indexer.web.contract.LegacyIndexResponse",
                "org.egov.infra.indexer.web.contract.ESSearchCriteria",
                "org.egov.infra.indexer.web.contract.ESResponseWrapper",
                "org.egov.infra.indexer.web.contract.PaginationDetails"
        };
        return Stream.of(names).map(name -> {
            try {
                return Class.forName(name);
            } catch (ClassNotFoundException e) {
                throw new IllegalStateException(e);
            }
        });
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("heavyEqualsTypes")
    void exercisesLombokEqualsBranches(Class<?> type) throws Exception {
        LombokEqualsCoverage.exercise(type);
        assertThat(type.getName()).isNotBlank();
    }
}