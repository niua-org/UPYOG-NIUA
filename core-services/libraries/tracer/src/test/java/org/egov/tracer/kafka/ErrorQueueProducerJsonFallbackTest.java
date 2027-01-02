package org.egov.tracer.kafka;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.apache.kafka.common.errors.SerializationException;
import org.egov.tracer.config.ObjectMapperFactory;
import org.egov.tracer.config.TracerProperties;
import org.egov.tracer.model.ErrorQueueContract;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.kafka.core.KafkaTemplate;

import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ErrorQueueProducerJsonFallbackTest {

    @Mock
    private KafkaTemplate<String, Object> kafkaTemplate;

    @Test
    void sendMessageJsonFallbackProcessingExceptionIsHandled() throws Exception {
        TracerProperties props = new TracerProperties();
        props.setErrorsTopic("errors");
        ObjectMapperFactory factory = mock(ObjectMapperFactory.class);
        ObjectMapper mapper = mock(ObjectMapper.class);
        when(factory.getObjectMapper()).thenReturn(mapper);
        when(kafkaTemplate.send(eq("errors"), any())).thenThrow(new SerializationException("ser"));
        when(mapper.writeValueAsString(any())).thenThrow(new JsonProcessingException("json") {});

        ErrorQueueProducer producer = new ErrorQueueProducer(kafkaTemplate, props, factory);
        producer.sendMessage(ErrorQueueContract.builder().id("1").build());
        verify(kafkaTemplate, times(1)).send(eq("errors"), any());
        verify(mapper).writeValueAsString(any());
    }

    @Test
    void sendErrorDetailsJsonFallbackProcessingExceptionIsHandled() throws Exception {
        TracerProperties props = new TracerProperties();
        props.setErrorDetailsTopic("details");
        ObjectMapperFactory factory = mock(ObjectMapperFactory.class);
        ObjectMapper mapper = mock(ObjectMapper.class);
        when(factory.getObjectMapper()).thenReturn(mapper);
        when(kafkaTemplate.send(eq("details"), anyList())).thenThrow(new SerializationException("ser"));
        when(mapper.writeValueAsString(anyList())).thenThrow(new JsonProcessingException("json") {});

        ErrorQueueProducer producer = new ErrorQueueProducer(kafkaTemplate, props, factory);
        producer.sendErrorDetails(java.util.List.of(new org.egov.tracer.model.ErrorDetailDTO()));
        verify(kafkaTemplate).send(eq("details"), anyList());
    }
}