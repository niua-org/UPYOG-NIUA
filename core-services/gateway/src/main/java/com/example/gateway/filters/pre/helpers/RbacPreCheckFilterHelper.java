package com.example.gateway.filters.pre.helpers;

import com.example.gateway.config.ApplicationProperties;
import org.reactivestreams.Publisher;
import org.springframework.cloud.gateway.filter.factory.rewrite.RewriteFunction;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

import java.util.List;
import java.util.Map;

@Component
public class RbacPreCheckFilterHelper implements RewriteFunction<Map<String, Object>, Map<String, Object>> {

    private final List<String> anonymousEndpointsWhitelist;

    private final ApplicationProperties applicationProperties;

    public RbacPreCheckFilterHelper(List<String> anonymousEndpointsWhitelist, ApplicationProperties applicationProperties) {
        this.anonymousEndpointsWhitelist = anonymousEndpointsWhitelist;
        this.applicationProperties = applicationProperties;
    }

    @Override
    public Publisher<Map<String, Object>> apply(ServerWebExchange serverWebExchange, Map<String, Object> map) {
        String endPointPath = serverWebExchange.getRequest().getPath().value();
        RbacPreCheckSupport.setRbacBooleanFlag(
                serverWebExchange, endPointPath, applicationProperties, anonymousEndpointsWhitelist);
        return Mono.just(map);
    }
}