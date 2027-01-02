package org.egov.infra.indexer.util;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class IndexerConstantsTest {

    @Test
    void constants_areNonEmpty() {
        assertThat(IndexerConstants.ES_INDEX_HEADER_FORMAT).contains("%s");
        assertThat(IndexerConstants.RAINMAKER_PGR_MODULE_NAME).isEqualTo("RAINMAKER-PGR");
        assertThat(IndexerConstants.SAVE_PGR_TOPIC).isEqualTo("save-pgr-request");
    }

    @Test
    void privateConstructor_isReachable() throws Exception {
        var constructor = IndexerConstants.class.getDeclaredConstructor();
        constructor.setAccessible(true);
        assertThat(constructor.newInstance()).isNotNull();
    }
}