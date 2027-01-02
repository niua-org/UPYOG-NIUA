package com.example.gateway.testsupport;

import com.example.gateway.config.ApplicationProperties;
import com.example.gateway.filters.pre.helpers.RbacPreCheckFilterHelper;
import com.example.gateway.filters.pre.helpers.RbacPreCheckFormDataFilterHelper;
import org.junit.jupiter.params.provider.Arguments;
import org.springframework.http.server.RequestPath;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BiConsumer;
import java.util.stream.Stream;

import static com.example.gateway.constants.GatewayConstants.RBAC_BOOLEAN_FLAG_NAME;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

public final class RbacPreCheckAssertions {

    public enum BodyStyle {
        JSON((helper, exchange) -> Mono.from(((RbacPreCheckFilterHelper) helper).apply(exchange, Map.of())).block()),
        FORM_DATA((helper, exchange) -> {
            MultiValueMap<String, String> body = new LinkedMultiValueMap<>();
            MultiValueMap<String, String> result =
                    Mono.from(((RbacPreCheckFormDataFilterHelper) helper).apply(exchange, body)).block();
            assertThat(result).isSameAs(body);
        });

        private final BiConsumer<Object, ServerWebExchange> runner;

        BodyStyle(BiConsumer<Object, ServerWebExchange> runner) {
            this.runner = runner;
        }

        void runApply(Object helper, ServerWebExchange exchange) {
            runner.accept(helper, exchange);
        }
    }

    private RbacPreCheckAssertions() {
    }

    public static Stream<Arguments> standardRbacFlagCases() {
        return Stream.of(
                Arguments.of("/user/_login", List.of("/user/_login"), false),
                Arguments.of("/billing-service/bill/v2/_search", List.of(), true),
                Arguments.of("/public/ping", List.of(), false));
    }

    public static void assertRbacFlag(
            BodyStyle bodyStyle,
            Object helper,
            ServerWebExchange exchange,
            RequestPath requestPath,
            ApplicationProperties applicationProperties,
            String path,
            List<String> openWhitelist,
            boolean expectedFlag) {
        when(requestPath.value()).thenReturn(path);
        when(applicationProperties.getOpenEndpointsWhitelist()).thenReturn(openWhitelist);
        Map<String, Object> attributes = new HashMap<>();
        when(exchange.getAttributes()).thenReturn(attributes);

        bodyStyle.runApply(helper, exchange);

        assertThat(attributes).containsEntry(RBAC_BOOLEAN_FLAG_NAME, expectedFlag);
    }
}