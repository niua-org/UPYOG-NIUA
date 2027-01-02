package org.egov.infra.indexer.consumer.config;

import org.junit.jupiter.api.Test;
import org.springframework.kafka.config.KafkaListenerEndpointRegistry;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

class StoppingErrorHandlerTest {

    @Test
    void handler_canBeConstructed() {
        KafkaListenerEndpointRegistry registry = mock(KafkaListenerEndpointRegistry.class);
        StoppingErrorHandler handler = new StoppingErrorHandler(registry);
        assertThat(handler.endpointRegistry()).isSameAs(registry);
    }
}