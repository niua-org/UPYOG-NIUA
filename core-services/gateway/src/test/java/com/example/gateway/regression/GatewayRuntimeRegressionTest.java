package com.example.gateway.regression;

import com.example.gateway.GatewayApplication;
import com.example.gateway.config.GatewayCpuFixDiagnostics;
import com.example.gateway.filters.post.CustomAsyncFilter;
import com.example.gateway.filters.pre.helpers.AuthCheckFilterHelper;
import com.example.gateway.filters.pre.helpers.RbacFilterHelper;
import com.example.gateway.metrics.GatewayCpuFixMetrics;
import com.example.gateway.model.CustomAsyncRequest;
import com.example.gateway.utils.UserAuthCache;
import com.example.gateway.utils.UserUtils;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.egov.common.contract.request.RequestInfo;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.support.SendResult;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

import java.net.URI;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Function;

import static com.example.gateway.constants.GatewayConstants.ORIGINAL_REQUEST_BODY;
import static com.example.gateway.constants.GatewayConstants.REQUEST_INFO_FIELD_NAME_PASCAL_CASE;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class GatewayRuntimeRegressionTest {

    private static final String ASYNC_URI = "/egov-mdms-service/mdms/v2/_search";

    @Mock
    private KafkaTemplate<String, Object> kafkaTemplate;
    @Mock
    private GatewayFilterChain chain;
    @Mock
    private UserAuthCache userAuthCache;
    @Mock
    private GatewayCpuFixMetrics metrics;
    @Mock
    private UserUtils userUtils;

    @Test
    void gatewayApplication_retainsEnableScheduling() {
        assertThat(GatewayApplication.class.isAnnotationPresent(EnableScheduling.class)).isTrue();
    }

    @Test
    void gatewayCpuFixDiagnostics_declaresScheduledTask() {
        boolean hasScheduled = java.util.Arrays.stream(GatewayCpuFixDiagnostics.class.getDeclaredMethods())
                .anyMatch(method -> method.isAnnotationPresent(Scheduled.class));
        assertThat(hasScheduled).isTrue();
    }

    @Test
    void customAsyncFilter_nonMatchingUri_doesNotPublishToKafka() {
        CustomAsyncFilter filter = configuredAsyncFilter();
        ServerWebExchange exchange = exchangeForPath("/billing-service/bill/v1/_search");
        when(chain.filter(exchange)).thenReturn(Mono.empty());

        filter.filter(exchange, chain).block();

        verify(kafkaTemplate, never()).send(any(), any());
        verify(metrics).recordCustomAsyncSkipped();
    }

    @Test
    void customAsyncFilter_matchingUri_setsSourceUriToPathOnly() throws Exception {
        CustomAsyncFilter filter = configuredAsyncFilter();
        Map<String, Object> body = Map.of("tenantId", "pg");
        ServerWebExchange exchange = exchangeForPath(ASYNC_URI);
        exchange.getAttributes().put(ORIGINAL_REQUEST_BODY, body);

        AtomicReference<CustomAsyncRequest> payload = new AtomicReference<>();
        CompletableFuture<Void> kafkaSendStarted = new CompletableFuture<>();
        when(kafkaTemplate.send(eq("custom-async-topic"), any(CustomAsyncRequest.class))).thenAnswer(invocation -> {
            payload.set(invocation.getArgument(1));
            kafkaSendStarted.complete(null);
            return CompletableFuture.completedFuture(mock(SendResult.class));
        });
        when(chain.filter(exchange)).thenReturn(Mono.empty());

        filter.filter(exchange, chain).block();
        kafkaSendStarted.get(2, TimeUnit.SECONDS);

        assertThat(payload.get()).isNotNull();
        assertThat(payload.get().getSourceUri()).isEqualTo(ASYNC_URI);
        assertThat(payload.get().getSourceUri()).doesNotContain("http://");
    }

    @Test
    void customAsyncFilter_matchingUri_runsKafkaSendOnBoundedElastic() throws Exception {
        CustomAsyncFilter filter = configuredAsyncFilter();
        ServerWebExchange exchange = exchangeForPath(ASYNC_URI);
        exchange.getAttributes().put(ORIGINAL_REQUEST_BODY, Map.of("x", 1));

        AtomicReference<String> workerThread = new AtomicReference<>();
        CompletableFuture<SendResult<String, Object>> future = new CompletableFuture<>();
        CompletableFuture<Void> kafkaSendStarted = new CompletableFuture<>();
        when(kafkaTemplate.send(any(), any())).thenAnswer(invocation -> {
            workerThread.set(Thread.currentThread().getName());
            future.complete(mock(SendResult.class));
            kafkaSendStarted.complete(null);
            return future;
        });
        when(chain.filter(exchange)).thenReturn(Mono.empty());

        filter.filter(exchange, chain).block();
        kafkaSendStarted.get(2, TimeUnit.SECONDS);

        assertThat(workerThread.get()).isNotNull();
        assertThat(workerThread.get().toLowerCase()).contains("boundedelastic");
    }

    @Test
    void customAsyncFilter_logoutRequest_invalidatesUserAuthCache() throws Exception {
        CustomAsyncFilter filter = configuredAsyncFilter();
        RequestInfo requestInfo = RequestInfo.builder().authToken("logout-token-1234").build();
        Map<String, Object> body = new HashMap<>();
        body.put(REQUEST_INFO_FIELD_NAME_PASCAL_CASE, requestInfo);

        ServerWebExchange exchange = exchangeForPath(ASYNC_URI);
        exchange.getAttributes().put(ORIGINAL_REQUEST_BODY, body);
        when(userAuthCache.invalidate("logout-token-1234")).thenReturn(true);
        when(kafkaTemplate.send(any(), any())).thenReturn(new CompletableFuture<>());
        when(chain.filter(exchange)).thenReturn(Mono.empty());

        filter.filter(exchange, chain).block();

        verify(userAuthCache).invalidate("logout-token-1234");
    }

    @Test
    void userUtils_getUser_delegatesToUserAuthCache() {
        UserUtils utils = new UserUtils(mock(org.springframework.web.client.RestTemplate.class),
                mock(com.example.gateway.config.ApplicationProperties.class), userAuthCache);
        when(userAuthCache.get(eq("tok"), any())).thenReturn(
                org.egov.common.contract.request.User.builder().uuid("u1").build());

        org.egov.common.contract.request.User user = utils.getUser("tok");

        verify(userAuthCache).get(eq("tok"), any(Function.class));
        assertThat(user.getUuid()).isEqualTo("u1");
    }

    @Test
    void authCheckFilterHelper_schedulesBlockingWorkOnBoundedElastic() {
        AuthCheckFilterHelper helper = new AuthCheckFilterHelper(new ObjectMapper(), userUtils);
        ServerWebExchange exchange = mock(ServerWebExchange.class);
        Map<String, Object> body = new HashMap<>();
        body.put(REQUEST_INFO_FIELD_NAME_PASCAL_CASE, RequestInfo.builder().authToken("t").build());
        when(userUtils.getUser("t")).thenReturn(
                org.egov.common.contract.request.User.builder().uuid("u").build());

        AtomicReference<String> threadName = new AtomicReference<>();
        Mono.from(helper.apply(exchange, body))
                .doOnNext(ignored -> threadName.set(Thread.currentThread().getName()))
                .block();

        assertThat(threadName.get().toLowerCase()).contains("boundedelastic");
    }

    @Test
    void rbacFilterHelper_usesBoundedElasticScheduler() throws Exception {
        String source = java.nio.file.Files.readString(
                java.nio.file.Path.of("src/main/java/com/example/gateway/filters/pre/helpers/RbacFilterHelper.java"));
        assertThat(source).contains("subscribeOn(Schedulers.boundedElastic())");
    }

    @Test
    void customAsyncFilter_usesCustomAsyncUriGuard() throws Exception {
        String source = java.nio.file.Files.readString(
                java.nio.file.Path.of("src/main/java/com/example/gateway/filters/post/CustomAsyncFilter.java"));
        assertThat(source).contains("isCustomAsyncUri(requestPath, sourceUri)");
        assertThat(source).contains(".sourceUri(requestPath)");
    }

    @Test
    void requestEnrichmentHelper_doesNotLogRequestBodyAtInfo() throws Exception {
        String source = java.nio.file.Files.readString(
                java.nio.file.Path.of("src/main/java/com/example/gateway/filters/pre/helpers/RequestEnrichmentFilterHelper.java"));
        assertThat(source).doesNotContain("log.info");
        assertThat(source.toLowerCase()).doesNotContain("authToken".toLowerCase() + "\"");
    }

    private CustomAsyncFilter configuredAsyncFilter() {
        CustomAsyncFilter filter = new CustomAsyncFilter();
        ReflectionTestUtils.setField(filter, "sourceUri", List.of(ASYNC_URI));
        ReflectionTestUtils.setField(filter, "topic", "custom-async-topic");
        ReflectionTestUtils.setField(filter, "objectMapper", new ObjectMapper());
        ReflectionTestUtils.setField(filter, "kafkaTemplate", kafkaTemplate);
        ReflectionTestUtils.setField(filter, "userAuthCache", userAuthCache);
        ReflectionTestUtils.setField(filter, "gatewayCpuFixMetrics", metrics);
        return filter;
    }

    private static ServerWebExchange exchangeForPath(String path) {
        ServerWebExchange exchange = mock(ServerWebExchange.class);
        org.springframework.http.server.reactive.ServerHttpRequest request =
                mock(org.springframework.http.server.reactive.ServerHttpRequest.class);
        when(exchange.getRequest()).thenReturn(request);
        when(request.getURI()).thenReturn(URI.create("http://gateway.example" + path));
        when(request.getQueryParams()).thenReturn(new org.springframework.util.LinkedMultiValueMap<>());
        when(exchange.getAttributes()).thenReturn(new HashMap<>());
        return exchange;
    }
}