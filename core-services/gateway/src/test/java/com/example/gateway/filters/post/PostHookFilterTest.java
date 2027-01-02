package com.example.gateway.filters.post;

import org.junit.jupiter.api.Test;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.http.server.reactive.ServerHttpResponse;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class PostHookFilterTest {

    @Test
    void filter_delegatesToChainWithoutWritingResponse() {
        PostHookFilter filter = new PostHookFilter();
        ServerWebExchange exchange = mock(ServerWebExchange.class);
        ServerHttpResponse response = mock(ServerHttpResponse.class);
        GatewayFilterChain chain = mock(GatewayFilterChain.class);
        when(exchange.getResponse()).thenReturn(response);
        when(chain.filter(exchange)).thenReturn(Mono.empty());

        filter.filter(exchange, chain).block();

        verify(chain).filter(exchange);
        verify(response, never()).writeWith(org.mockito.ArgumentMatchers.any());
        verify(response, never()).setComplete();
    }
}