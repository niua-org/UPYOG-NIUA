package com.example.gateway.filters.pre.helpers;

import com.example.gateway.config.ApplicationProperties;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.server.ServerWebExchange;

import java.util.List;

import static com.example.gateway.constants.GatewayConstants.RBAC_BOOLEAN_FLAG_NAME;
import static com.example.gateway.constants.GatewayConstants.SKIP_RBAC;

@Slf4j
final class RbacPreCheckSupport {

    private RbacPreCheckSupport() {
    }

    static void setRbacBooleanFlag(
            ServerWebExchange exchange,
            String endPointPath,
            ApplicationProperties applicationProperties,
            List<String> anonymousEndpointsWhitelist) {
        if (applicationProperties.getOpenEndpointsWhitelist().contains(endPointPath)
                || anonymousEndpointsWhitelist.contains(endPointPath)) {
            exchange.getAttributes().put(RBAC_BOOLEAN_FLAG_NAME, false);
            log.info(SKIP_RBAC, endPointPath);
        } else {
            exchange.getAttributes().put(RBAC_BOOLEAN_FLAG_NAME, true);
        }
    }
}