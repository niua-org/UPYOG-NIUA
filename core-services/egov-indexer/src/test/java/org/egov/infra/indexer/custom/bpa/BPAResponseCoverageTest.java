package org.egov.infra.indexer.custom.bpa;

import org.junit.jupiter.api.Test;

import java.util.Collections;

import static org.assertj.core.api.Assertions.assertThat;

class BPAResponseCoverageTest {

    @Test
    void allArgsConstructor_andAccessors() {
        BPAResponse response = new BPAResponse(null, Collections.emptyList(), 0);
        assertThat(response.getBPA()).isEmpty();
    }
}