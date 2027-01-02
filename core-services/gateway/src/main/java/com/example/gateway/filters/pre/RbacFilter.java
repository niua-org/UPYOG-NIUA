package com.example.gateway.filters.pre;

import com.example.gateway.filters.pre.helpers.RbacFilterHelper;
import lombok.extern.slf4j.Slf4j;
import org.apache.http.HttpHeaders;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.cloud.gateway.filter.GlobalFilter;
import org.springframework.cloud.gateway.filter.factory.rewrite.ModifyRequestBodyGatewayFilterFactory;
import org.springframework.core.Ordered;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

import static com.example.gateway.constants.GatewayConstants.FORM_DATA;
import static com.example.gateway.constants.GatewayRewriteTypes.MAP_STRING_OBJECT;
import static com.example.gateway.constants.GatewayConstants.RBAC_BOOLEAN_FLAG_NAME;
import static com.example.gateway.constants.GatewayConstants.X_WWW_FORM_URLENCODED_TYPE;

@Slf4j
@Component
public class RbacFilter implements GlobalFilter , Ordered {

    private ModifyRequestBodyGatewayFilterFactory modifyRequestBodyFilter;
    private RbacFilterHelper rbacFilterHelper;

    public RbacFilter(ModifyRequestBodyGatewayFilterFactory modifyRequestBodyFilter, RbacFilterHelper rbacFilterHelper) {
        this.modifyRequestBodyFilter = modifyRequestBodyFilter;
        this.rbacFilterHelper = rbacFilterHelper;
    }

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {

        Boolean rbacFlag = exchange.getAttribute(RBAC_BOOLEAN_FLAG_NAME);

        if(Boolean.TRUE.equals(rbacFlag)) {
            String contentType = exchange.getRequest().getHeaders().getFirst(HttpHeaders.CONTENT_TYPE);

            // Skip body modification for multipart/form-data and application/x-www-form-urlencoded
            // These content types cannot be parsed as Map and should pass through unchanged
            if (contentType != null && (contentType.contains(FORM_DATA) ||
                contentType.contains(X_WWW_FORM_URLENCODED_TYPE))) {
                return chain.filter(exchange);
            }


            return modifyRequestBodyFilter.apply(new ModifyRequestBodyGatewayFilterFactory.Config()
                    .setRewriteFunction(MAP_STRING_OBJECT, MAP_STRING_OBJECT, rbacFilterHelper))
                    .filter(exchange, chain);

        }

        return chain.filter(exchange);
    }

    @Override
    public int getOrder() {
        return 5;
    }
}
