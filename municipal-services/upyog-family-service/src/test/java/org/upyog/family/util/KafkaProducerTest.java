package org.upyog.family.util;

import org.egov.tracer.kafka.CustomKafkaTemplate;
import org.egov.tracer.model.CustomException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.kafka.support.SendResult;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class KafkaProducerTest {

    @Mock
    private CustomKafkaTemplate<String, Object> kafkaTemplate;

    @InjectMocks
    private KafkaProducer kafkaProducer;

    @Test
    @DisplayName("push publishes via CustomKafkaTemplate")
    void push_Success() {
        when(kafkaTemplate.send(eq("topic-1"), eq("payload")))
                .thenReturn(new SendResult<>(null, null));
        kafkaProducer.push("topic-1", "payload");
        verify(kafkaTemplate).send("topic-1", "payload");
    }

    @Test
    @DisplayName("push wraps publish failures in CustomException")
    void push_Failure() {
        doThrow(new RuntimeException("broker down"))
                .when(kafkaTemplate).send(eq("topic-2"), eq("x"));

        CustomException ex = assertThrows(CustomException.class, () -> kafkaProducer.push("topic-2", "x"));
        assertEquals("KAFKA_PUBLISH_FAILED", ex.getCode());
    }

    @Test
    @DisplayName("push wraps tracer publish failures in CustomException")
    void push_TracerFailure() {
        doThrow(new CustomException("EVENT_BUS_FAILURE", "Failed to push event onto the event bus"))
                .when(kafkaTemplate).send(eq("topic-3"), eq("x"));

        CustomException ex = assertThrows(CustomException.class, () -> kafkaProducer.push("topic-3", "x"));
        assertEquals("KAFKA_PUBLISH_FAILED", ex.getCode());
    }
}