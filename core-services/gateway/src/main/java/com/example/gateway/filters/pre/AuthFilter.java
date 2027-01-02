package com.example.gateway.filters.pre;

import com.example.gateway.filters.pre.helpers.AuthCheckFilterHelper;
import lombok.extern.slf4j.Slf4j;
import org.apache.http.HttpHeaders;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.cloud.gateway.filter.GlobalFilter;
import org.springframework.cloud.gateway.filter.factory.rewrite.ModifyRequestBodyGatewayFilterFactory;
import org.springframework.core.Ordered;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

import static com.example.gateway.constants.GatewayConstants.AUTH_BOOLEAN_FLAG_NAME;
import static com.example.gateway.constants.GatewayRewriteTypes.MAP_STRING_OBJECT;
import static com.example.gateway.constants.GatewayConstants.FORM_DATA;
import static com.example.gateway.constants.GatewayConstants.X_WWW_FORM_URLENCODED_TYPE;

@Slf4j
@Component
public class AuthFilter implements GlobalFilter, Ordered {

    private ModifyRequestBodyGatewayFilterFactory modifyRequestBodyFilter;

    private AuthCheckFilterHelper authCheckFilterHelper;

    public AuthFilter(ModifyRequestBodyGatewayFilterFactory modifyRequestBodyFilter, AuthCheckFilterHelper authCheckFilterHelper) {
        this.modifyRequestBodyFilter = modifyRequestBodyFilter;
        this.authCheckFilterHelper = authCheckFilterHelper;
    }

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {

        Boolean doAuth = exchange.getAttribute(AUTH_BOOLEAN_FLAG_NAME);

        if(Boolean.TRUE.equals(doAuth)) {

            String contentType = exchange.getRequest().getHeaders().getFirst(HttpHeaders.CONTENT_TYPE);

            // Skip body modification for multipart/form-data and application/x-www-form-urlencoded
            // These content types cannot be parsed as Map and should pass through unchanged
            if (contentType != null && (contentType.contains(FORM_DATA) ||
                contentType.contains(X_WWW_FORM_URLENCODED_TYPE))) {
                return chain.filter(exchange);
            }


            return modifyRequestBodyFilter.apply(new ModifyRequestBodyGatewayFilterFactory.Config()
                            .setRewriteFunction(MAP_STRING_OBJECT, MAP_STRING_OBJECT, authCheckFilterHelper))
                    .filter(exchange, chain);
        }
        else {
            return chain.filter(exchange);
        }
    }

    @Override
    public int getOrder() {
        return 4;
    }

}
