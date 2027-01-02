package com.example.gateway.filters.pre.helpers;

import com.example.gateway.config.ApplicationProperties;
import com.example.gateway.utils.CommonUtils;
import lombok.extern.slf4j.Slf4j;
import org.egov.common.utils.MultiStateInstanceUtil;
import org.egov.tracer.model.CustomException;
import org.reactivestreams.Publisher;
import org.slf4j.MDC;
import org.springframework.cloud.gateway.filter.factory.rewrite.RewriteFunction;
import org.springframework.stereotype.Component;
import org.springframework.util.CollectionUtils;
import org.springframework.util.MultiValueMap;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

import java.util.*;

import static com.example.gateway.constants.GatewayConstants.*;

@Slf4j
@Component
public class CorrIdFormDataFilterHelper implements RewriteFunction<MultiValueMap<String, String>, MultiValueMap<String, String>> {

    private ApplicationProperties applicationProperties;

    private MultiStateInstanceUtil centralInstanceUtil;

    private CommonUtils commonUtils;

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
        boolean isOpenRequest = applicationProperties.getOpenEndpointsWhitelist().contains(requestPath);
        boolean isMixModeRequest = applicationProperties.getMixedModeEndpointsWhitelist().contains(requestPath);

        if (Boolean.TRUE.equals(centralInstanceUtil.getIsEnvironmentCentralInstance()) && (isOpenRequest || isMixModeRequest)
                && !requestURI.equalsIgnoreCase("/user/oauth/token")) {
            /*
             * Adding tenantid to header for open urls, authorized urls will get ovverrided
             * in RBAC filter
             */
            Set<String> tenantIds = commonUtils.getTenantIdsFromRequest(exchange.getRequest(), new HashMap<>(body.toSingleValueMap()));

            if (CollectionUtils.isEmpty(tenantIds) && isOpenRequest) {
                throw new CustomException("INVALID_TENANT_ID", "No tenantId in the request");
            }

            String tenantId = commonUtils.getLowLevelTenantIdFromSet(tenantIds);
            MDC.put(TENANTID_MDC, tenantId);
            exchange.getAttributes().put(TENANTID_MDC, tenantId);

        }

        String correlationId = UUID.randomUUID().toString();
        MDC.put(CORRELATION_ID_KEY, correlationId);
        exchange.getAttributes().put(CORRELATION_ID_KEY, correlationId);
        log.debug(RECEIVED_REQUEST_MESSAGE, requestURI);

        return Mono.just(body);
    }

}
