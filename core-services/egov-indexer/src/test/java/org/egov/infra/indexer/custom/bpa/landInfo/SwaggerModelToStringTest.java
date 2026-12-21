package org.egov.infra.indexer.custom.bpa.landInfo;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class SwaggerModelToStringTest {

    @Test
    void toString_includesNullFields() {
        assertThat(new GeoLocation().toString()).contains("null");
        assertThat(new Institution().toString()).contains("null");
        assertThat(new EnrichedUnit().toString()).contains("null");
    }
}