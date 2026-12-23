package org.egov.tracer.kafka;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.egov.tracer.config.ObjectMapperFactory;
import org.egov.tracer.config.TracerProperties;
import org.egov.tracer.model.CustomException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.support.SendResult;
import org.springframework.mock.env.MockEnvironment;
import org.springframework.test.util.ReflectionTestUtils;

import java.lang.reflect.Method;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class LogAwareKafkaTemplateTest {

    @Mock
    private KafkaTemplate<String, Object> kafkaTemplate;

    private TracerProperties tracerProperties;
    private LogAwareKafkaTemplate<String, Object> template;

    @BeforeEach
    void setUp() {
        tracerProperties = new TracerProperties();
        ObjectMapperFactory factory = new ObjectMapperFactory(tracerProperties, new MockEnvironment());
        template = new LogAwareKafkaTemplate<>(tracerProperties, kafkaTemplate, factory);
    }

    private SendResult<String, Object> successResult() {
        ProducerRecord<String, Object> record = new ProducerRecord<>("topic", 0, "key", Map.of("a", 1));
        return new SendResult<>(record, null);
    }

    @Test
    void sendSuccessWithAndWithoutBodyLogging() throws Exception {
        when(kafkaTemplate.send(anyString(), any())).thenReturn(CompletableFuture.completedFuture(successResult()));
        template.send("topic", Map.of("a", 1));

        tracerProperties.setKafkaMessageLoggingEnabled(true);
        when(kafkaTemplate.send(anyString(), anyString(), any())).thenReturn(CompletableFuture.completedFuture(successResult()));
        template.send("topic", "key", Map.of("a", 1));

        when(kafkaTemplate.send(anyString(), anyInt(), anyString(), any()))
                .thenReturn(CompletableFuture.completedFuture(successResult()));
        template.send("topic", "key", 1, Map.of("a", 1));
    }

    @Test
    void sendExecutionFailureThrowsCustomException() {
        when(kafkaTemplate.send(eq("t"), any()))
                .thenReturn(CompletableFuture.failedFuture(new RuntimeException("x")));
        assertThrows(CustomException.class, () -> template.send("t", "v"));
    }

    @Test
    void keyedSendFailures() {
        when(kafkaTemplate.send(eq("k"), eq("key"), any()))
                .thenReturn(CompletableFuture.failedFuture(new RuntimeException()));
        assertThrows(CustomException.class, () -> template.send("k", "key", "v"));

        when(kafkaTemplate.send(eq("p"), eq(0), eq("key"), any()))
                .thenReturn(CompletableFuture.failedFuture(new RuntimeException()));
        assertThrows(CustomException.class, () -> template.send("p", "key", 0, "v"));
    }

    @Test
    void sendInterruptedFailureThrowsCustomException() throws Exception {
        @SuppressWarnings("unchecked")
        CompletableFuture<SendResult<String, Object>> future = mock(CompletableFuture.class);
        when(kafkaTemplate.send(eq("t2"), any())).thenReturn(future);
        when(future.get()).thenThrow(new InterruptedException("int"));
        assertThrows(CustomException.class, () -> template.send("t2", "v"));
    }

    @Test
    void serializationErrorInLogUsesEmptyBody() throws Exception {
        ObjectMapper failingMapper = new ObjectMapper().configure(SerializationFeature.FAIL_ON_EMPTY_BEANS, true);
        ReflectionTestUtils.setField(template, "objectMapper", failingMapper);
        tracerProperties.setKafkaMessageLoggingEnabled(true);
        when(kafkaTemplate.send(anyString(), any())).thenReturn(CompletableFuture.completedFuture(successResult()));
        template.send("topic", new Object());

        Method method = LogAwareKafkaTemplate.class.getDeclaredMethod("getMessageBodyAsJsonString", Object.class);
        method.setAccessible(true);
        assertEquals("<EMPTY BODY>", method.invoke(template, new Object()));
    }
}