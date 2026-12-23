package org.egov.infra.indexer.consumer.config;

import org.junit.jupiter.api.Test;
import org.springframework.kafka.config.KafkaListenerEndpointRegistry;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

class StoppingErrorHandlerTest {

    @Test
    void handler_canBeConstructed() throws Exception {
        StoppingErrorHandler handler = new StoppingErrorHandler(mock(KafkaListenerEndpointRegistry.class));
        assertThat(handler).isNotNull();
    }
}