package com.example.gateway.filters.post;

import com.example.gateway.utils.EventLoggerUtil;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.cloud.gateway.filter.GlobalFilter;
import org.springframework.cloud.gateway.filter.factory.rewrite.ModifyResponseBodyGatewayFilterFactory;
import org.springframework.core.Ordered;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Slf4j
@Component
public class PostEventLogFilter implements GlobalFilter , Ordered {

    @Value("${eventlog.enabled:false}")
    boolean eventLogEnabled;

    @Value("${eventlog.topic}")
    String eventLogSuccessTopic;

    @Value("#{'${eventlog.urls.whitelist}'.split(',')}")
    private List<String> urlsWhiteList;

    private final EventLoggerUtil eventLoggerUtil;
    private final ModifyResponseBodyGatewayFilterFactory modifyResponseBodyGatewayFilter;

    public PostEventLogFilter(
            EventLoggerUtil eventLoggerUtil,
            ModifyResponseBodyGatewayFilterFactory modifyResponseBodyGatewayFilter) {
        this.eventLoggerUtil = eventLoggerUtil;
        this.modifyResponseBodyGatewayFilter = modifyResponseBodyGatewayFilter;
    }

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {

        String requestURL = exchange.getRequest().getURI().toString();
        boolean toLog = urlsWhiteList.stream().anyMatch(requestURL::startsWith) || urlsWhiteList.isEmpty();

       return modifyResponseBodyGatewayFilter.apply(new ModifyResponseBodyGatewayFilterFactory
                .Config()
                .setRewriteFunction(Map.class, Map.class,
                (exchange1, body) -> {
                    if(eventLogEnabled && toLog && body instanceof Map<?, ?> mapBody) {
                        Map<String, Object> typedBody = new HashMap<>();
                        mapBody.forEach((k, v) -> typedBody.put(String.valueOf(k), v));
                        eventLoggerUtil.logCurrentRequest(exchange1, typedBody, eventLogSuccessTopic);
                    }

                    return Mono.just(body);
                }
                )).filter(exchange, chain);

    }

    @Override
    public int getOrder() {
        return Ordered.LOWEST_PRECEDENCE-1;
    }
}