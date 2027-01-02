package com.example.gateway.filters.pre;

import com.example.gateway.config.ApplicationProperties;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.cloud.gateway.filter.factory.rewrite.ModifyRequestBodyGatewayFilterFactory;
import org.springframework.http.server.RequestPath;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

import java.util.HashMap;
import java.util.List;
import java.util.stream.Stream;

import static com.example.gateway.constants.GatewayConstants.AUTH_BOOLEAN_FLAG_NAME;
import static com.example.gateway.constants.GatewayConstants.RBAC_BOOLEAN_FLAG_NAME;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class RbacPreCheckFilterTest {

    @Mock
    private ModifyRequestBodyGatewayFilterFactory modifyRequestBodyFilterFactory;
    @Mock
    private ServerWebExchange exchange;
    @Mock
    private ServerHttpRequest request;
    @Mock
    private RequestPath requestPath;
    @Mock
    private GatewayFilterChain chain;

    private ApplicationProperties applicationProperties;
    private RbacPreCheckFilter filter;

    @BeforeEach
    void setUp() {
        applicationProperties = new ApplicationProperties();
        applicationProperties.setOpenEndpointsWhitelist(List.of("/open"));
        applicationProperties.setMixedModeEndpointsWhitelist(List.of("/mixed"));
        filter = new RbacPreCheckFilter(List.of("/anonymous"), applicationProperties);
        when(exchange.getRequest()).thenReturn(request);
        when(request.getPath()).thenReturn(requestPath);
        when(chain.filter(exchange)).thenReturn(Mono.empty());
    }

    static Stream<Arguments> filterCases() {
        return Stream.of(
                Arguments.of("/open", null, false),
                Arguments.of("/protected", Boolean.FALSE, false),
                Arguments.of("/protected", null, true));
    }

    @ParameterizedTest(name = "path={0} authFlag={1} -> rbac={2}")
    @MethodSource("filterCases")
    void filter_setsRbacFlag(String path, Boolean authFlag, boolean expectedRbac) {
        when(requestPath.value()).thenReturn(path);
        HashMap<String, Object> attributes = new HashMap<>();
        when(exchange.getAttributes()).thenReturn(attributes);
        if (authFlag != null) {
            when(exchange.getAttribute(AUTH_BOOLEAN_FLAG_NAME)).thenReturn(authFlag);
        }

        filter.filter(exchange, chain).block();

        assertThat(attributes).containsEntry(RBAC_BOOLEAN_FLAG_NAME, expectedRbac);
        verify(chain).filter(exchange);
    }
}