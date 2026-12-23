package org.egov.infra.indexer.custom.pgr;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class ActionHistoryCoverageTest {

    @Test
    void toString_rendersNullFields() {
        ActionHistory history = new ActionHistory();
        assertThat(history.toString()).contains("null");
    }
}