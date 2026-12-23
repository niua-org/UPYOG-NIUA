package org.egov.tracer.kafka;

import org.egov.tracer.config.ObjectMapperFactory;
import org.egov.tracer.config.TracerProperties;
import org.egov.tracer.model.CustomException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.support.SendResult;
import org.springframework.mock.env.MockEnvironment;

import java.util.concurrent.CompletableFuture;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class KafkaTemplateInterruptedPathsTest {

    @Mock
    private KafkaTemplate<String, String> stringKafka;

    @Mock
    private KafkaTemplate<String, Object> objectKafka;

    @Test
    void customKafkaTemplateKeyedSendInterrupted() throws Exception {
        CustomKafkaTemplate<String, String> template = new CustomKafkaTemplate<>(stringKafka);
        @SuppressWarnings("unchecked")
        CompletableFuture<SendResult<String, String>> future = mock(CompletableFuture.class);
        when(stringKafka.send(eq("k1"), eq("key"), any())).thenReturn(future);
        when(stringKafka.send(eq("p1"), eq(0), eq("key"), any())).thenReturn(future);
        when(future.get()).thenThrow(new InterruptedException("i"));

        assertThrows(CustomException.class, () -> template.send("k1", "key", "v"));
        assertThrows(CustomException.class, () -> template.send("p1", "key", 0, "v"));
        Thread.interrupted();
    }

    @Test
    void logAwareKafkaTemplateKeyedSendInterrupted() throws Exception {
        TracerProperties props = new TracerProperties();
        ObjectMapperFactory factory = new ObjectMapperFactory(props, new MockEnvironment());
        LogAwareKafkaTemplate<String, Object> template = new LogAwareKafkaTemplate<>(props, objectKafka, factory);
        @SuppressWarnings("unchecked")
        CompletableFuture<SendResult<String, Object>> future = mock(CompletableFuture.class);
        when(objectKafka.send(eq("k1"), eq("key"), any())).thenReturn(future);
        when(objectKafka.send(eq("p1"), eq(0), eq("key"), any())).thenReturn(future);
        when(future.get()).thenThrow(new InterruptedException("i"));

        assertThrows(CustomException.class, () -> template.send("k1", "key", "v"));
        assertThrows(CustomException.class, () -> template.send("p1", "key", 0, "v"));
        Thread.interrupted();
    }
}