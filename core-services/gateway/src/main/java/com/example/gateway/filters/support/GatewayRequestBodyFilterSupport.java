package com.example.gateway.filters.support;

import org.apache.http.HttpHeaders;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.cloud.gateway.filter.factory.rewrite.ModifyRequestBodyGatewayFilterFactory;
import org.springframework.cloud.gateway.filter.factory.rewrite.RewriteFunction;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

import java.util.Map;

import static com.example.gateway.constants.GatewayConstants.FORM_DATA;
import static com.example.gateway.constants.GatewayConstants.X_WWW_FORM_URLENCODED_TYPE;
import static com.example.gateway.constants.GatewayRewriteTypes.MAP_STRING_OBJECT;

public final class GatewayRequestBodyFilterSupport {

    private GatewayRequestBodyFilterSupport() {
    }

    public static boolean isFormDataContentType(ServerWebExchange exchange) {
        String contentType = exchange.getRequest().getHeaders().getFirst(HttpHeaders.CONTENT_TYPE);
        return contentType != null
                && (contentType.contains(FORM_DATA) || contentType.contains(X_WWW_FORM_URLENCODED_TYPE));
    }

    public static Mono<Void> rewriteJsonBodyOrPassThroughFormData(
            ServerWebExchange exchange,
            GatewayFilterChain chain,
            ModifyRequestBodyGatewayFilterFactory modifyRequestBodyFilter,
            RewriteFunction<Map<String, Object>, Map<String, Object>> rewriteFunction) {
        if (isFormDataContentType(exchange)) {
            return chain.filter(exchange);
        }
        return modifyRequestBodyFilter.apply(new ModifyRequestBodyGatewayFilterFactory.Config()
                        .setRewriteFunction(MAP_STRING_OBJECT, MAP_STRING_OBJECT, rewriteFunction))
                .filter(exchange, chain);
    }
}