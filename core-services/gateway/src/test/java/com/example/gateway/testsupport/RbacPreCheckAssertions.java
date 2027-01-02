package com.example.gateway.testsupport;

import com.example.gateway.config.ApplicationProperties;
import com.example.gateway.filters.pre.helpers.RbacPreCheckFilterHelper;
import com.example.gateway.filters.pre.helpers.RbacPreCheckFormDataFilterHelper;
import org.springframework.http.server.RequestPath;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

import org.junit.jupiter.params.provider.Arguments;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

import static com.example.gateway.constants.GatewayConstants.RBAC_BOOLEAN_FLAG_NAME;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

public final class RbacPreCheckAssertions {

    private RbacPreCheckAssertions() {
    }

    public static Stream<Arguments> standardRbacFlagCases() {
        return Stream.of(
                Arguments.of("/user/_login", List.of("/user/_login"), false),
                Arguments.of("/billing-service/bill/v2/_search", List.of(), true),
                Arguments.of("/public/ping", List.of(), false));
    }

    public static void assertJsonBodyRbacFlag(
            RbacPreCheckFilterHelper helper,
            ServerWebExchange exchange,
            ServerHttpRequest request,
            RequestPath requestPath,
            ApplicationProperties applicationProperties,
            String path,
            List<String> openWhitelist,
            boolean expectedFlag) {
        when(requestPath.value()).thenReturn(path);
        when(applicationProperties.getOpenEndpointsWhitelist()).thenReturn(openWhitelist);
        Map<String, Object> attributes = new HashMap<>();
        when(exchange.getAttributes()).thenReturn(attributes);

        Mono.from(helper.apply(exchange, Map.of())).block();

        assertThat(attributes).containsEntry(RBAC_BOOLEAN_FLAG_NAME, expectedFlag);
    }

    public static void assertFormDataRbacFlag(
            RbacPreCheckFormDataFilterHelper helper,
            ServerWebExchange exchange,
            ServerHttpRequest request,
            RequestPath requestPath,
            ApplicationProperties applicationProperties,
            String path,
            List<String> openWhitelist,
            boolean expectedFlag) {
        when(requestPath.value()).thenReturn(path);
        when(applicationProperties.getOpenEndpointsWhitelist()).thenReturn(openWhitelist);
        Map<String, Object> attributes = new HashMap<>();
        when(exchange.getAttributes()).thenReturn(attributes);
        MultiValueMap<String, String> body = new LinkedMultiValueMap<>();

        MultiValueMap<String, String> result =
                Mono.from(helper.apply(exchange, body)).block();

        assertThat(result).isSameAs(body);
        assertThat(attributes).containsEntry(RBAC_BOOLEAN_FLAG_NAME, expectedFlag);
    }
}