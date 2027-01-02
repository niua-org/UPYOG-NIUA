package com.example.gateway.filters.pre.helpers;

import com.example.gateway.config.ApplicationProperties;
import com.example.gateway.testsupport.RbacPreCheckAssertions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

import java.util.List;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.server.RequestPath;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.web.server.ServerWebExchange;

@ExtendWith(MockitoExtension.class)
class RbacPreCheckFormDataFilterHelperTest {

    @Mock
    private ApplicationProperties applicationProperties;
    @Mock
    private ServerWebExchange exchange;
    @Mock
    private ServerHttpRequest request;
    @Mock
    private RequestPath requestPath;

    private RbacPreCheckFormDataFilterHelper helper;

    @BeforeEach
    void setUp() {
        helper = new RbacPreCheckFormDataFilterHelper(List.of("/public/ping"), applicationProperties);
        org.mockito.Mockito.when(exchange.getRequest()).thenReturn(request);
        org.mockito.Mockito.when(request.getPath()).thenReturn(requestPath);
    }

    @ParameterizedTest(name = "path={0} open={1} -> rbacFlag={2}")
    @MethodSource("com.example.gateway.testsupport.RbacPreCheckAssertions#standardRbacFlagCases")
    void apply_setsRbacFlag(String path, java.util.List<String> openWhitelist, boolean expectedFlag) {
        RbacPreCheckAssertions.assertFormDataRbacFlag(
                helper, exchange, request, requestPath, applicationProperties, path, openWhitelist, expectedFlag);
    }
}