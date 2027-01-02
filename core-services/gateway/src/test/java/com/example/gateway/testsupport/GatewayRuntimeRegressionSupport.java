package com.example.gateway.testsupport;

import com.example.gateway.filters.post.CustomAsyncFilter;
import com.example.gateway.metrics.GatewayCpuFixMetrics;
import com.example.gateway.utils.UserAuthCache;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.web.server.ServerWebExchange;

import java.net.URI;
import java.util.HashMap;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

public final class GatewayRuntimeRegressionSupport {

    public static final String DEFAULT_ASYNC_URI = "/egov-mdms-service/mdms/v2/_search";

    private GatewayRuntimeRegressionSupport() {
    }

    public static CustomAsyncFilter configuredAsyncFilter(
            String asyncUri,
            KafkaTemplate<String, Object> kafkaTemplate,
            UserAuthCache userAuthCache,
            GatewayCpuFixMetrics metrics) {
        return new CustomAsyncFilter(
                List.of(asyncUri),
                "custom-async-topic",
                new ObjectMapper(),
                kafkaTemplate,
                userAuthCache,
                metrics);
    }

    public static ServerWebExchange exchangeForGatewayPath(String path) {
        ServerWebExchange exchange = mock(ServerWebExchange.class);
        ServerHttpRequest request = mock(ServerHttpRequest.class);
        when(exchange.getRequest()).thenReturn(request);
        when(request.getURI()).thenReturn(URI.create("http://gateway.example" + path));
        when(request.getQueryParams()).thenReturn(new org.springframework.util.LinkedMultiValueMap<>());
        when(exchange.getAttributes()).thenReturn(new HashMap<>());
        return exchange;
    }

    public static CompletableFuture<Void> whenKafkaSendStarts(
            KafkaTemplate<String, Object> kafkaTemplate,
            Consumer<Object> payloadConsumer) {
        CompletableFuture<Void> started = new CompletableFuture<>();
        when(kafkaTemplate.send(any(), any())).thenAnswer(invocation -> {
            if (payloadConsumer != null) {
                payloadConsumer.accept(invocation.getArgument(1));
            }
            started.complete(null);
            return CompletableFuture.completedFuture(mock(org.springframework.kafka.support.SendResult.class));
        });
        return started;
    }

    public static void captureKafkaThread(
            KafkaTemplate<String, Object> kafkaTemplate,
            AtomicReference<String> threadName,
            CompletableFuture<Void> started) {
        when(kafkaTemplate.send(any(), any())).thenAnswer(invocation -> {
            threadName.set(Thread.currentThread().getName());
            started.complete(null);
            return CompletableFuture.completedFuture(mock(org.springframework.kafka.support.SendResult.class));
        });
    }
}