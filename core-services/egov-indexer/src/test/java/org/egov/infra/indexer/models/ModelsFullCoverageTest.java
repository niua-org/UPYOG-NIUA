package org.egov.infra.indexer.models;

import org.egov.infra.indexer.testutil.OpenApiBeanCoverageSupport;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;

class ModelsFullCoverageTest {

    static Stream<Class<?>> modelTypes() {
        return Stream.of(AuditDetails.class, IndexJob.class, IndexJobWrapper.class);
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("modelTypes")
    void exercisesModelType(Class<?> type) throws Exception {
        OpenApiBeanCoverageSupport.exercise(type);
        assertThat(type.getSimpleName()).isNotEmpty();
    }
}