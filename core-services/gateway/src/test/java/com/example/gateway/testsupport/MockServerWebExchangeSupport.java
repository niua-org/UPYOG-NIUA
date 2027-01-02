package com.example.gateway.testsupport;

import org.springframework.http.server.RequestPath;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.web.server.ServerWebExchange;

import java.util.HashMap;

import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;

public final class MockServerWebExchangeSupport {

    private MockServerWebExchangeSupport() {
    }

  /** Minimal exchange mock with path and mutable attributes (lenient stubs). */
    public static ServerWebExchange exchangeForPath(String path) {
        ServerWebExchange exchange = mock(ServerWebExchange.class);
        ServerHttpRequest request = mock(ServerHttpRequest.class);
        RequestPath requestPath = mock(RequestPath.class);
        lenient().when(requestPath.value()).thenReturn(path);
        lenient().when(requestPath.toString()).thenReturn(path);
        lenient().when(request.getPath()).thenReturn(requestPath);
        lenient().when(exchange.getRequest()).thenReturn(request);
        lenient().when(exchange.getAttributes()).thenReturn(new HashMap<>());
        return exchange;
    }
}