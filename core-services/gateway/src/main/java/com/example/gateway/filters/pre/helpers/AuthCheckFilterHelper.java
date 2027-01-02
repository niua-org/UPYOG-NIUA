package com.example.gateway.filters.pre.helpers;

import static com.example.gateway.constants.GatewayConstants.REQUEST_INFO_FIELD_NAME_PASCAL_CASE;

import java.util.HashMap;
import java.util.Map;

import org.egov.common.contract.request.RequestInfo;
import org.egov.common.contract.request.User;
import org.egov.tracer.model.CustomException;
import org.reactivestreams.Publisher;
import org.springframework.cloud.gateway.filter.factory.rewrite.RewriteFunction;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;

import com.example.gateway.utils.UserUtils;
import com.fasterxml.jackson.databind.ObjectMapper;

import lombok.extern.slf4j.Slf4j;
import reactor.core.publisher.Mono;
import reactor.core.scheduler.Schedulers;

@Slf4j
@Component
public class AuthCheckFilterHelper implements RewriteFunction<Map<String, Object>, Map<String, Object>> {

    private ObjectMapper objectMapper;

    private UserUtils userUtils;

    public AuthCheckFilterHelper(ObjectMapper objectMapper, UserUtils userUtils) {
        this.objectMapper = objectMapper;
        this.userUtils = userUtils;
    }

    @Override
    public Publisher<Map<String, Object>> apply(ServerWebExchange serverWebExchange, Map<String, Object> body) {
        // RestTemplate in enrichWithAuthenticatedUser is blocking; must not run on reactor-http-epoll.
        return Mono.fromCallable(() -> enrichWithAuthenticatedUser(serverWebExchange, body))
                .subscribeOn(Schedulers.boundedElastic());
    }

    private Map<String, Object> enrichWithAuthenticatedUser(ServerWebExchange serverWebExchange, Map<String, Object> body) {
        String authToken = null;
        RequestInfo requestInfo = new RequestInfo();

        try {
            if (body != null) {
                requestInfo = objectMapper.convertValue(body.get(REQUEST_INFO_FIELD_NAME_PASCAL_CASE), RequestInfo.class);
                authToken = requestInfo.getAuthToken();
            } else {
                HttpHeaders httpHeader = serverWebExchange.getRequest().getHeaders();
                authToken = httpHeader.get("Auth-Token").get(0);
            }
            User user = userUtils.getUser(authToken);

            log.debug("AUTH CHECK: user uuid={}, userName={}, roleCount={}",
                    user.getUuid(), user.getUserName(), user.getRoles() != null ? user.getRoles().size() : 0);
            if (user.getRoles() != null && log.isDebugEnabled()) {
                user.getRoles().forEach(role ->
                        log.debug("AUTH CHECK: role code={}, tenantId={}", role.getCode(), role.getTenantId())
                );
            } else if (user.getRoles() == null || user.getRoles().isEmpty()) {
                log.warn("AUTH CHECK: user {} has no roles", user.getUuid());
            }

            requestInfo.setUserInfo(user);

            if (body == null) {
                body = new HashMap<>();
            }

            body.put(REQUEST_INFO_FIELD_NAME_PASCAL_CASE, requestInfo);
            return body;
        } catch (Exception ex) {
            log.error("An error occured while transforming the request body in class RequestBodyRewrite.", ex);
            throw new CustomException("AUTHENTICATION_ERROR", ex.getMessage());
        }
    }

}
