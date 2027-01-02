package org.egov.nationaldashboardingest.producer;

import org.egov.tracer.kafka.CustomKafkaTemplate;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.mockito.Mockito.verify;

@ExtendWith(MockitoExtension.class)
class ProducerTest {

    @Mock
    private CustomKafkaTemplate<String, Object> kafkaTemplate;

    @InjectMocks
    private Producer producer;

    @Test
    void pushesWithAndWithoutKey() {
        producer.push("topic", "value");
        producer.push("topic", "key", "value");
        verify(kafkaTemplate).send("topic", "value");
        verify(kafkaTemplate).send("topic", "key", "value");
    }
}