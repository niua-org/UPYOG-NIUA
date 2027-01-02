package com.example.gateway.filters.pre.helpers;

import com.example.gateway.config.ApplicationProperties;
import com.example.gateway.utils.CommonUtils;
import org.egov.common.utils.MultiStateInstanceUtil;
import org.egov.tracer.model.CustomException;
import org.slf4j.MDC;
import org.springframework.util.CollectionUtils;
import org.springframework.web.server.ServerWebExchange;

import java.util.Map;
import java.util.Set;

import static com.example.gateway.constants.GatewayConstants.TENANTID_MDC;

final class CentralInstanceTenantEnrichment {

    private CentralInstanceTenantEnrichment() {
    }

    static void enrichIfCentralOpenOrMixed(
            ServerWebExchange exchange,
            Map<String, Object> bodyAsMap,
            ApplicationProperties applicationProperties,
            MultiStateInstanceUtil centralInstanceUtil,
            CommonUtils commonUtils,
            String requestUri,
            String requestPath) {
        boolean isOpenRequest = applicationProperties.getOpenEndpointsWhitelist().contains(requestPath);
        boolean isMixModeRequest = applicationProperties.getMixedModeEndpointsWhitelist().contains(requestPath);

        if (!Boolean.TRUE.equals(centralInstanceUtil.getIsEnvironmentCentralInstance())) {
            return;
        }
        if (!(isOpenRequest || isMixModeRequest) || requestUri.equalsIgnoreCase("/user/oauth/token")) {
            return;
        }

        Set<String> tenantIds = commonUtils.getTenantIdsFromRequest(exchange.getRequest(), bodyAsMap);

        if (CollectionUtils.isEmpty(tenantIds) && isOpenRequest) {
            throw new CustomException("INVALID_TENANT_ID", "No tenantId in the request");
        }

        String tenantId = commonUtils.getLowLevelTenantIdFromSet(tenantIds);
        MDC.put(TENANTID_MDC, tenantId);
        exchange.getAttributes().put(TENANTID_MDC, tenantId);
    }
}