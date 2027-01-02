package com.example.gateway.filters.pre;

import com.example.gateway.filters.pre.helpers.CorrIdFormDataFilterHelper;
import com.example.gateway.filters.pre.helpers.CorrelationIdFilterHelper;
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
import static com.example.gateway.constants.GatewayRewriteTypes.MULTI_VALUE_MAP_STRING_STRING;
import static com.example.gateway.constants.GatewayConstants.X_WWW_FORM_URLENCODED_TYPE;

@Slf4j
@Component
public class CorrelationIdFilter implements GlobalFilter, Ordered {

    private ModifyRequestBodyGatewayFilterFactory modifyRequestBodyFilter;

    private CorrelationIdFilterHelper correlationIdFilterHelper;

    private CorrIdFormDataFilterHelper correlationIdFormDataFilterHelper;

    public CorrelationIdFilter(ModifyRequestBodyGatewayFilterFactory modifyRequestBodyGatewayFilter, CorrelationIdFilterHelper correlationIdFilterHelper,
                               CorrIdFormDataFilterHelper correlationIdFormDataFilterHelper) {

        this.modifyRequestBodyFilter = modifyRequestBodyGatewayFilter;
        this.correlationIdFilterHelper = correlationIdFilterHelper;
        this.correlationIdFormDataFilterHelper = correlationIdFormDataFilterHelper;
    }

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {

        String contentType = exchange.getRequest().getHeaders().getFirst(HttpHeaders.CONTENT_TYPE);
        String endPointPath = exchange.getRequest().getPath().value();

        if(endPointPath.contains("/filestore")){
            return chain.filter(exchange);
        }
        else if (contentType != null && (contentType.contains(FORM_DATA) || contentType.contains(X_WWW_FORM_URLENCODED_TYPE))) {
            return modifyRequestBodyFilter.apply(new ModifyRequestBodyGatewayFilterFactory.Config()
                    .setRewriteFunction(MULTI_VALUE_MAP_STRING_STRING, MULTI_VALUE_MAP_STRING_STRING, correlationIdFormDataFilterHelper))
                    .filter(exchange, chain);
        }
        else {
            return modifyRequestBodyFilter.apply(new ModifyRequestBodyGatewayFilterFactory.Config()
                            .setRewriteFunction(MAP_STRING_OBJECT, MAP_STRING_OBJECT, correlationIdFilterHelper))
                            .filter(exchange, chain);
        }
    }

    @Override
    public int getOrder() {
        return 1;
    }
}