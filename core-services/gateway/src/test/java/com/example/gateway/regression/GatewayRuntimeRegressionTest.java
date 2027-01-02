package com.example.gateway.regression;

import com.example.gateway.GatewayApplication;
import com.example.gateway.config.GatewayCpuFixDiagnostics;
import com.example.gateway.filters.post.CustomAsyncFilter;
import com.example.gateway.filters.pre.helpers.AuthCheckFilterHelper;
import com.example.gateway.metrics.GatewayCpuFixMetrics;
import com.example.gateway.model.CustomAsyncRequest;
import com.example.gateway.utils.UserAuthCache;
import com.example.gateway.utils.UserUtils;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.egov.common.contract.request.RequestInfo;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Function;

import static com.example.gateway.constants.GatewayConstants.ORIGINAL_REQUEST_BODY;
import static com.example.gateway.constants.GatewayConstants.REQUEST_INFO_FIELD_NAME_PASCAL_CASE;
import static com.example.gateway.testsupport.GatewayRuntimeRegressionSupport.DEFAULT_ASYNC_URI;
import static com.example.gateway.testsupport.GatewayRuntimeRegressionSupport.captureKafkaThread;
import static com.example.gateway.testsupport.GatewayRuntimeRegressionSupport.configuredAsyncFilter;
import static com.example.gateway.testsupport.GatewayRuntimeRegressionSupport.exchangeForGatewayPath;
import static com.example.gateway.testsupport.GatewayRuntimeRegressionSupport.whenKafkaSendStarts;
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
        CustomAsyncFilter filter = configuredAsyncFilter(DEFAULT_ASYNC_URI, kafkaTemplate, userAuthCache, metrics);
        ServerWebExchange exchange = exchangeForGatewayPath("/billing-service/bill/v1/_search");
        when(chain.filter(exchange)).thenReturn(Mono.empty());

        filter.filter(exchange, chain).block();

        verify(kafkaTemplate, never()).send(any(), any());
        verify(metrics).recordCustomAsyncSkipped();
    }

    @Test
    void customAsyncFilter_matchingUri_setsSourceUriToPathOnly() throws Exception {
        CustomAsyncFilter filter = configuredAsyncFilter(DEFAULT_ASYNC_URI, kafkaTemplate, userAuthCache, metrics);
        Map<String, Object> body = Map.of("tenantId", "pg");
        ServerWebExchange exchange = exchangeForGatewayPath(DEFAULT_ASYNC_URI);
        exchange.getAttributes().put(ORIGINAL_REQUEST_BODY, body);

        AtomicReference<CustomAsyncRequest> payload = new AtomicReference<>();
        CompletableFuture<Void> kafkaSendStarted = whenKafkaSendStarts(kafkaTemplate, msg -> payload.set((CustomAsyncRequest) msg));
        when(chain.filter(exchange)).thenReturn(Mono.empty());

        filter.filter(exchange, chain).block();
        kafkaSendStarted.get(2, TimeUnit.SECONDS);

        assertThat(payload.get()).isNotNull();
        assertThat(payload.get().getSourceUri()).isEqualTo(DEFAULT_ASYNC_URI);
        assertThat(payload.get().getSourceUri()).doesNotContain("http://");
    }

    @Test
    void customAsyncFilter_matchingUri_runsKafkaSendOnBoundedElastic() throws Exception {
        CustomAsyncFilter filter = configuredAsyncFilter(DEFAULT_ASYNC_URI, kafkaTemplate, userAuthCache, metrics);
        ServerWebExchange exchange = exchangeForGatewayPath(DEFAULT_ASYNC_URI);
        exchange.getAttributes().put(ORIGINAL_REQUEST_BODY, Map.of("x", 1));

        AtomicReference<String> workerThread = new AtomicReference<>();
        CompletableFuture<Void> kafkaSendStarted = new CompletableFuture<>();
        captureKafkaThread(kafkaTemplate, workerThread, kafkaSendStarted);
        when(chain.filter(exchange)).thenReturn(Mono.empty());

        filter.filter(exchange, chain).block();
        kafkaSendStarted.get(2, TimeUnit.SECONDS);

        assertThat(workerThread.get()).isNotNull();
        assertThat(workerThread.get().toLowerCase()).contains("boundedelastic");
    }

    @Test
    void customAsyncFilter_logoutRequest_invalidatesUserAuthCache() {
        CustomAsyncFilter filter = configuredAsyncFilter(DEFAULT_ASYNC_URI, kafkaTemplate, userAuthCache, metrics);
        RequestInfo requestInfo = RequestInfo.builder().authToken("logout-token-1234").build();
        Map<String, Object> body = new HashMap<>();
        body.put(REQUEST_INFO_FIELD_NAME_PASCAL_CASE, requestInfo);

        ServerWebExchange exchange = exchangeForGatewayPath(DEFAULT_ASYNC_URI);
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

    @ParameterizedTest(name = "{0} contains {1}")
    @CsvSource({
            "filters/pre/helpers/RbacFilterHelper.java, subscribeOn(Schedulers.boundedElastic())",
            "filters/post/CustomAsyncFilter.java, isCustomAsyncUri(requestPath, sourceUri)",
            "filters/post/CustomAsyncFilter.java, .sourceUri(requestPath)"
    })
    void productionSource_retainsRegressionGuard(String relativePath, String expectedSnippet) throws Exception {
        String source = Files.readString(Path.of("src/main/java/com/example/gateway", relativePath));
        assertThat(source).contains(expectedSnippet);
    }

    @Test
    void requestEnrichmentHelper_doesNotLogSensitiveBodyAtInfo() throws Exception {
        String source = Files.readString(
                Path.of("src/main/java/com/example/gateway/filters/pre/helpers/RequestEnrichmentFilterHelper.java"));
        assertThat(source).doesNotContain("log.info");
        assertThat(source.toLowerCase()).doesNotContain("authToken".toLowerCase() + "\"");
    }
}