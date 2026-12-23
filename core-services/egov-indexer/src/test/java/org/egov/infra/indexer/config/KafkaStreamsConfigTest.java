package org.egov.infra.indexer.config;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class KafkaStreamsConfigTest {

    @Test
    void privateConstructor_isReachable() throws Exception {
        var constructor = KafkaStreamsConfig.class.getDeclaredConstructor();
        constructor.setAccessible(true);
        assertThat(constructor.newInstance()).isNotNull();
    }
}