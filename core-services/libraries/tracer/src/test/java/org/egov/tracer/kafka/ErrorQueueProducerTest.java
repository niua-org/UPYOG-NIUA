package org.egov.tracer.kafka;

import org.apache.kafka.common.errors.SerializationException;
import org.egov.tracer.config.ObjectMapperFactory;
import org.egov.tracer.config.TracerProperties;
import org.egov.tracer.model.ErrorDetailDTO;
import org.egov.tracer.model.ErrorQueueContract;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.mock.env.MockEnvironment;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ErrorQueueProducerTest {

    @Mock
    private KafkaTemplate<String, Object> kafkaTemplate;

    private TracerProperties tracerProperties;
    private ObjectMapperFactory objectMapperFactory;
    private ErrorQueueProducer producer;

    @BeforeEach
    void setUp() {
        tracerProperties = new TracerProperties();
        tracerProperties.setErrorsTopic("errors");
        tracerProperties.setErrorDetailsTopic("details");
        objectMapperFactory = new ObjectMapperFactory(tracerProperties, new MockEnvironment());
        producer = new ErrorQueueProducer(kafkaTemplate, tracerProperties, objectMapperFactory);
    }

    @Test
    void sendMessageSuccess() {
        producer.sendMessage(ErrorQueueContract.builder().id("1").build());
        verify(kafkaTemplate).send(eq("errors"), any());
    }

    @Test
    void sendMessageSerializationFallback() {
        when(kafkaTemplate.send(eq("errors"), any(ErrorQueueContract.class)))
                .thenThrow(new SerializationException("ser"));
        producer.sendMessage(ErrorQueueContract.builder().id("1").build());
        verify(kafkaTemplate, times(2)).send(eq("errors"), any());
    }

    @Test
    void sendMessageGenericException() {
        when(kafkaTemplate.send(anyString(), any())).thenThrow(new RuntimeException("fail"));
        producer.sendMessage(ErrorQueueContract.builder().build());
        verify(kafkaTemplate).send(anyString(), any());
    }

    @Test
    void sendErrorDetailsSuccess() {
        producer.sendErrorDetails(List.of(new ErrorDetailDTO()));
        verify(kafkaTemplate).send(eq("details"), any());
    }

    @Test
    void sendErrorDetailsSerializationAndGenericFailure() {
        when(kafkaTemplate.send(eq("details"), anyList())).thenThrow(new SerializationException("ser"));
        producer.sendErrorDetails(List.of(new ErrorDetailDTO()));
        verify(kafkaTemplate, atLeast(2)).send(eq("details"), any());

        reset(kafkaTemplate);
        when(kafkaTemplate.send(anyString(), any())).thenThrow(new RuntimeException("x"));
        producer.sendErrorDetails(List.of(new ErrorDetailDTO()));
        assertNotNull(producer);
    }
}