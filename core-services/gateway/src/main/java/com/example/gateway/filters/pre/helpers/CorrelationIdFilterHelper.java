package com.example.gateway.filters.pre.helpers;

import com.example.gateway.config.ApplicationProperties;
import com.example.gateway.utils.CommonUtils;
import lombok.extern.slf4j.Slf4j;
import org.egov.common.utils.MultiStateInstanceUtil;
import org.reactivestreams.Publisher;
import org.slf4j.MDC;
import org.springframework.cloud.gateway.filter.factory.rewrite.RewriteFunction;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

import java.util.Map;
import java.util.UUID;

import static com.example.gateway.constants.GatewayConstants.CORRELATION_ID_KEY;
import static com.example.gateway.constants.GatewayConstants.RECEIVED_REQUEST_MESSAGE;

@Slf4j
@Component
public class CorrelationIdFilterHelper implements RewriteFunction<Map<String, Object>, Map<String, Object>> {

    private final ApplicationProperties applicationProperties;

    private final MultiStateInstanceUtil centralInstanceUtil;

    private final CommonUtils commonUtils;

    public CorrelationIdFilterHelper(ApplicationProperties applicationProperties, MultiStateInstanceUtil centralInstanceUtil,
                                     CommonUtils commonUtils) {
        this.applicationProperties = applicationProperties;
        this.centralInstanceUtil = centralInstanceUtil;
        this.commonUtils = commonUtils;
    }

    @Override
    public Publisher<Map<String, Object>> apply(ServerWebExchange exchange, Map<String, Object> body) {
        String requestURI = exchange.getRequest().getPath().value();
        String requestPath = exchange.getRequest().getPath().toString();

        CentralInstanceTenantEnrichment.enrichIfCentralOpenOrMixed(
                exchange, body, applicationProperties, centralInstanceUtil, commonUtils, requestURI, requestPath);

        String correlationId = UUID.randomUUID().toString();
        MDC.put(CORRELATION_ID_KEY, correlationId);
        exchange.getAttributes().put(CORRELATION_ID_KEY, correlationId);
        log.debug(RECEIVED_REQUEST_MESSAGE, requestURI);

        if (body == null) {
            return Mono.empty();
        }

        return Mono.just(body);
    }
}