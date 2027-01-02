package com.example.gateway.filters.pre.helpers;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.egov.common.contract.request.RequestInfo;
import org.egov.common.contract.request.User;
import org.egov.common.utils.MultiStateInstanceUtil;
import org.egov.tracer.model.CustomException;
import org.reactivestreams.Publisher;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.cloud.gateway.filter.factory.rewrite.RewriteFunction;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

import java.util.List;
import java.util.Map;
import java.util.Objects;

import static com.example.gateway.constants.GatewayConstants.*;
import static com.example.gateway.utils.CommonUtils.isCustomAsyncUri;
import static com.example.gateway.utils.CommonUtils.isRequestBodyCompatible;

@Component
public class RequestEnrichmentFilterHelper implements RewriteFunction<Map<String, Object>, Map<String, Object>> {

    private final MultiStateInstanceUtil centralInstanceUtil;
    private static final String SKIPPED_BODY_ENRICHMENT_DUE_TO_NO_KNOWN_FIELD_MESSAGE =
            "Skipped enriching request body since request info field is not present.";
    private static final String BODY_ENRICHED_MESSAGE = "Enriched request payload.";
    private static final String ADDED_USER_INFO_TO_HEADER_MESSAGE = "Adding user info to header.";
    private final ObjectMapper objectMapper;

    @Value("#{'${egov.custom.async.uris}'.split(',')}")
    private List<String> customAsyncUris;

    private static final String USER_INFO_HEADER_NAME = "x-user-info";
    private static final String PASS_THROUGH_GATEWAY_HEADER_NAME = "x-pass-through-gateway";
    private static final String PASS_THROUGH_GATEWAY_HEADER_VALUE = "true";
    private final Logger logger = LoggerFactory.getLogger(this.getClass());

    public RequestEnrichmentFilterHelper(MultiStateInstanceUtil centralInstanceUtil, ObjectMapper objectMapper) {
        this.centralInstanceUtil = centralInstanceUtil;
        this.objectMapper = objectMapper;
    }

    @Override
    public Publisher<Map<String, Object>> apply(ServerWebExchange exchange, Map<String, Object> body) {

        // Enrich User Info and Correlation Id in the request
        modifyRequestBody(exchange , body);

        // Add User_Info and Correlation Id in the header
        addRequestHeaders(exchange , body);

        if (body != null && isCustomAsyncUri(exchange.getRequest().getURI().getPath(), customAsyncUris)) {
            exchange.getAttributes().put(ORIGINAL_REQUEST_BODY, body);
        }
        if(Objects.isNull(body)){
            return Mono.empty();
        }
        else
            return Mono.just(body);
    }

    private void addRequestHeaders(ServerWebExchange exchange , Map<String, Object> body) {
        addCorrelationIdHeader(exchange);
        addUserInfoHeader(exchange,body);
        addPassThroughGatewayHeader(exchange);
    }

    private void addCorrelationIdHeader(ServerWebExchange exchange) {

        String correlationId = (String) exchange.getAttributes().get(CORRELATION_ID_KEY);
        String tenantId = (String) exchange.getAttributes().get(TENANTID_MDC);

        exchange.getRequest().mutate()
                .headers(httpHeaders -> {
                    httpHeaders.add(CORRELATION_ID_HEADER_NAME, correlationId);
                    if (Boolean.TRUE.equals(centralInstanceUtil.getIsEnvironmentCentralInstance())) {
                        httpHeaders.add(REQUEST_TENANT_ID_KEY, tenantId);
                    }
                });
    }

    private void addUserInfoHeader(ServerWebExchange exchange , Map<String, Object> body) {
        if (isUserInfoPresent(body) && !isRequestBodyCompatible(exchange.getRequest())) {
            User user = getUser(body);
            exchange.getRequest().mutate().headers(httpHeaders -> {
                try {
                    httpHeaders.add(USER_INFO_HEADER_NAME, objectMapper.writeValueAsString(user));
                } catch (JsonProcessingException e) {
                    throw new CustomException("USER_SERIALIZATION_FAILED", "Failed to serialize user");
                }
            });
            logger.debug(ADDED_USER_INFO_TO_HEADER_MESSAGE);
        }
    }

    private User getUser(Map<String, Object> body) {
        RequestInfo requestInfo = objectMapper.convertValue(body.get(REQUEST_INFO_FIELD_NAME_PASCAL_CASE), RequestInfo.class);
        return requestInfo.getUserInfo();
    }
    private void addPassThroughGatewayHeader(ServerWebExchange exchange) {
        exchange.getRequest().mutate().headers(httpHeaders ->
            httpHeaders.add(PASS_THROUGH_GATEWAY_HEADER_NAME, PASS_THROUGH_GATEWAY_HEADER_VALUE));
    }

    private boolean isUserInfoPresent(Map<String, Object> body) {

        if(Objects.isNull(body) || Objects.isNull(body.get(REQUEST_INFO_FIELD_NAME_PASCAL_CASE))){
            return false;
        }

        RequestInfo requestInfo = objectMapper.convertValue(body.get(REQUEST_INFO_FIELD_NAME_PASCAL_CASE), RequestInfo.class);
        return requestInfo.getUserInfo() != null;
    }

    private void modifyRequestBody(ServerWebExchange exchange , Map<String, Object> body) {

        if(!isRequestBodyCompatible(exchange.getRequest())) {
            return;
        }
        enrichRequestBody(exchange , body);
    }

    private void enrichRequestBody(ServerWebExchange exchange , Map<String, Object> body) {

        // Deferred: also accept camelCase requestInfo when enriching the body.
        if(Objects.isNull(body) || Objects.isNull(body.get(REQUEST_INFO_FIELD_NAME_PASCAL_CASE))){
            logger.debug(SKIPPED_BODY_ENRICHMENT_DUE_TO_NO_KNOWN_FIELD_MESSAGE);
            return;
        }
        RequestInfo requestInfo = objectMapper.convertValue(body.get(REQUEST_INFO_FIELD_NAME_PASCAL_CASE), RequestInfo.class);
        requestInfo.setCorrelationId((String) exchange.getAttributes().get(CORRELATION_ID_KEY));
        body.put(REQUEST_INFO_FIELD_NAME_PASCAL_CASE, requestInfo);

        logger.debug(BODY_ENRICHED_MESSAGE);
    }
}