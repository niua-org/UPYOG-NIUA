package org.egov.tracer.kafka;

import org.egov.tracer.model.CustomException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.support.SendResult;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class CustomKafkaTemplateTest {

    @Mock
    private KafkaTemplate<String, String> kafkaTemplate;

    private CustomKafkaTemplate<String, String> customKafkaTemplate;

    @BeforeEach
    void setUp() {
        customKafkaTemplate = new CustomKafkaTemplate<>(kafkaTemplate);
    }

    @Test
    void sendVariantsSuccess() throws Exception {
        @SuppressWarnings("unchecked")
        SendResult<String, String> result = mock(SendResult.class);
        when(kafkaTemplate.send(anyString(), any())).thenReturn(CompletableFuture.completedFuture(result));
        when(kafkaTemplate.send(anyString(), anyString(), any())).thenReturn(CompletableFuture.completedFuture(result));
        when(kafkaTemplate.send(anyString(), anyInt(), anyString(), any())).thenReturn(CompletableFuture.completedFuture(result));

        assertSame(result, customKafkaTemplate.send("t", "v"));
        assertSame(result, customKafkaTemplate.send("t", "k", "v"));
        assertSame(result, customKafkaTemplate.send("t", "k", 0, "v"));
    }

    @Test
    void sendExecutionExceptionThrowsCustomException() throws Exception {
        @SuppressWarnings("unchecked")
        CompletableFuture<SendResult<String, String>> future = mock(CompletableFuture.class);
        when(kafkaTemplate.send(eq("t"), any())).thenReturn(future);
        when(future.get()).thenThrow(new ExecutionException(new RuntimeException("x")));
        assertThrows(CustomException.class, () -> customKafkaTemplate.send("t", "v"));
    }

    @Test
    void keyedAndPartitionSendFailures() {
        when(kafkaTemplate.send(eq("k"), eq("key"), any()))
                .thenReturn(CompletableFuture.failedFuture(new RuntimeException()));
        when(kafkaTemplate.send(eq("p"), eq(0), eq("key"), any()))
                .thenReturn(CompletableFuture.failedFuture(new RuntimeException()));

        assertThrows(CustomException.class, () -> customKafkaTemplate.send("k", "key", "v"));
        assertThrows(CustomException.class, () -> customKafkaTemplate.send("p", "key", 0, "v"));
    }

    @Test
    void sendInterruptedThrowsCustomException() throws Exception {
        @SuppressWarnings("unchecked")
        CompletableFuture<SendResult<String, String>> future = mock(CompletableFuture.class);
        when(kafkaTemplate.send(eq("t2"), any())).thenReturn(future);
        when(future.get()).thenThrow(new InterruptedException("int"));
        assertThrows(CustomException.class, () -> customKafkaTemplate.send("t2", "v"));
        assertTrue(Thread.interrupted());
    }
}