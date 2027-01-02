package com.example.gateway.filters.pre;

import com.example.gateway.filters.pre.helpers.PreHookFilterHelper;
import com.example.gateway.filters.support.GatewayRequestBodyFilterSupport;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.cloud.gateway.filter.GlobalFilter;
import org.springframework.cloud.gateway.filter.factory.rewrite.ModifyRequestBodyGatewayFilterFactory;
import org.springframework.core.Ordered;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

public class PreHookFilter implements GlobalFilter, Ordered {

    private ModifyRequestBodyGatewayFilterFactory modifyRequestBodyFilter;

    private PreHookFilterHelper preHookFilterHelper;

    public PreHookFilter(ModifyRequestBodyGatewayFilterFactory modifyRequestBodyFilter, PreHookFilterHelper preHookFilterHelper) {
        this.modifyRequestBodyFilter = modifyRequestBodyFilter;
        this.preHookFilterHelper = preHookFilterHelper;
    }

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {
        return GatewayRequestBodyFilterSupport.rewriteJsonBodyOrPassThroughFormData(
                exchange, chain, modifyRequestBodyFilter, preHookFilterHelper);
    }

    @Override
    public int getOrder() {
        return 3;
    }
}