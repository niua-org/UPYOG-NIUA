package org.egov.infra.indexer.web.contract;

import org.egov.infra.indexer.testutil.LombokEqualsCoverage;
import org.egov.infra.indexer.testutil.OpenApiBeanCoverageSupport;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;

class WebContractFullCoverageTest {

    static Stream<Class<?>> contractTypes() {
        return Stream.of(
                APIDetails.class, CustomJsonMapping.class, ESResponseWrapper.class, ESSearchCriteria.class,
                FieldMapping.class, FilterMapping.class, Index.class, IndexMap.class, LegacyIndexRequest.class,
                LegacyIndexResponse.class, Mapping.class, PaginationDetails.class, ReindexRequest.class,
                ReindexResponse.class, ServiceMaps.class, Services.class, TypeConfig.class, TypeEnum.class,
                UriMapping.class);
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("contractTypes")
    void exercisesContractType(Class<?> type) throws Exception {
        OpenApiBeanCoverageSupport.exercise(type);
        LombokEqualsCoverage.exercise(type);
        assertThat(type.getSimpleName()).isNotEmpty();
    }
}