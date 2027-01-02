package com.example.gateway.filters.pre.helpers;

import com.example.gateway.config.ApplicationProperties;
import com.example.gateway.utils.CommonUtils;
import lombok.extern.slf4j.Slf4j;
import org.egov.common.utils.MultiStateInstanceUtil;
import org.reactivestreams.Publisher;
import org.slf4j.MDC;
import org.springframework.cloud.gateway.filter.factory.rewrite.RewriteFunction;
import org.springframework.stereotype.Component;
import org.springframework.util.MultiValueMap;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

import java.util.HashMap;
import java.util.UUID;

import static com.example.gateway.constants.GatewayConstants.CORRELATION_ID_KEY;
import static com.example.gateway.constants.GatewayConstants.RECEIVED_REQUEST_MESSAGE;

@Slf4j
@Component
public class CorrIdFormDataFilterHelper implements RewriteFunction<MultiValueMap<String, String>, MultiValueMap<String, String>> {

    private final ApplicationProperties applicationProperties;

    private final MultiStateInstanceUtil centralInstanceUtil;

    private final CommonUtils commonUtils;

    public CorrIdFormDataFilterHelper(ApplicationProperties applicationProperties, MultiStateInstanceUtil centralInstanceUtil,
                                      CommonUtils commonUtils) {
        this.applicationProperties = applicationProperties;
        this.centralInstanceUtil = centralInstanceUtil;
        this.commonUtils = commonUtils;
    }

    @Override
    public Publisher<MultiValueMap<String, String>> apply(ServerWebExchange exchange, MultiValueMap<String, String> body) {

        String requestURI = exchange.getRequest().getPath().value();
        String requestPath = exchange.getRequest().getPath().toString();

        CentralInstanceTenantEnrichment.enrichIfCentralOpenOrMixed(
                exchange,
                new HashMap<>(body.toSingleValueMap()),
                applicationProperties,
                centralInstanceUtil,
                commonUtils,
                requestURI,
                requestPath);

        String correlationId = UUID.randomUUID().toString();
        MDC.put(CORRELATION_ID_KEY, correlationId);
        exchange.getAttributes().put(CORRELATION_ID_KEY, correlationId);
        log.debug(RECEIVED_REQUEST_MESSAGE, requestURI);

        return Mono.just(body);
    }
}