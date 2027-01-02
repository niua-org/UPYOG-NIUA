package com.example.gateway.filters.pre.helpers;

import com.example.gateway.config.ApplicationProperties;
import org.reactivestreams.Publisher;
import org.springframework.cloud.gateway.filter.factory.rewrite.RewriteFunction;
import org.springframework.stereotype.Component;
import org.springframework.util.MultiValueMap;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

import java.util.List;

@Component
public class RbacPreCheckFormDataFilterHelper implements RewriteFunction<MultiValueMap<String, String>, MultiValueMap<String, String>> {

    private final List<String> anonymousEndpointsWhitelist;

    private final ApplicationProperties applicationProperties;

    public RbacPreCheckFormDataFilterHelper(List<String> anonymousEndpointsWhitelist, ApplicationProperties applicationProperties) {
        this.anonymousEndpointsWhitelist = anonymousEndpointsWhitelist;
        this.applicationProperties = applicationProperties;
    }

    @Override
    public Publisher<MultiValueMap<String, String>> apply(ServerWebExchange exchange, MultiValueMap<String, String> body) {
        String endPointPath = exchange.getRequest().getPath().value();
        RbacPreCheckSupport.setRbacBooleanFlag(exchange, endPointPath, applicationProperties, anonymousEndpointsWhitelist);
        return Mono.just(body);
    }
}