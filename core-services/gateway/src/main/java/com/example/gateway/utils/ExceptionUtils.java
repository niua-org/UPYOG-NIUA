package com.example.gateway.utils;

import com.example.gateway.exception.RbacUserMissingException;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.cloud.gateway.support.NotFoundException;
import org.springframework.http.HttpStatus;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

import java.io.IOException;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public final class ExceptionUtils {

    private static final Logger logger = LoggerFactory.getLogger(ExceptionUtils.class);
    private static final String INVALID_ACCESS_TOKEN_EXCEPTION = "InvalidAccessTokenException";

    private ExceptionUtils() {
    }

    public static Mono<Void> raiseErrorFilterException(ServerWebExchange exchange , Throwable e) {

        try {
            if (e == null) {
                return handleNullThrowable(exchange);
            }

            Throwable resolved = unwrapGatewayExceptions(e);
            return mapThrowableToResponse(exchange, resolved);
        } catch (Exception e1) {
            logger.error("Exception while raising error filter exception: {}", e1.getMessage());
        }
        return null;
    }

    private static Mono<Void> handleNullThrowable(ServerWebExchange exchange) throws JsonProcessingException {
        HttpStatus status = (HttpStatus) exchange.getResponse().getStatusCode();
        if (status == HttpStatus.NOT_FOUND) {
            return setExceptionBody(exchange, HttpStatus.NOT_FOUND, getErrorInfoObject("ResourceNotFoundException",
                    "The resource - " + exchange.getRequest().getPath() + " not found", null));
        }
        if (status == HttpStatus.BAD_REQUEST) {
            String existingResponse = exchange.getResponse().toString();
            if (existingResponse != null && existingResponse.contains(INVALID_ACCESS_TOKEN_EXCEPTION)) {
                return setExceptionBody(exchange, HttpStatus.UNAUTHORIZED, existingResponse);
            }
        }
        return null;
    }

    private static Throwable unwrapGatewayExceptions(Throwable e) {
        while ((e instanceof NotFoundException || e instanceof ResponseStatusException) && e.getCause() != null) {
            e = e.getCause();
        }
        return e;
    }

    private static Mono<Void> mapThrowableToResponse(ServerWebExchange exchange, Throwable e) throws JsonProcessingException {
        String exceptionName = e.getClass().getSimpleName();
        String exceptionMessage = e.getMessage();

        if (isUnreachableBackend(exceptionName)) {
            return setExceptionBody(exchange, HttpStatus.BAD_GATEWAY,
                    getErrorInfoObject(exceptionName, "The backend service is unreachable", null));
        }
        if (exceptionName.equalsIgnoreCase("NullPointerException")) {
            logger.error("NullPointerException in error filter", e);
            return setExceptionBody(exchange, HttpStatus.INTERNAL_SERVER_ERROR,
                    getErrorInfoObject(exceptionName, exceptionMessage, exceptionMessage));
        }
        if (exceptionName.equalsIgnoreCase("HttpClientErrorException")) {
            return handleHttpClientError(exchange, (HttpClientErrorException) e);
        }
        if (exceptionName.equalsIgnoreCase(INVALID_ACCESS_TOKEN_EXCEPTION)) {
            return setExceptionBody(exchange, HttpStatus.UNAUTHORIZED,
                    getErrorInfoObject(exceptionName, exceptionMessage, exceptionMessage));
        }
        if (exceptionName.equalsIgnoreCase("RateLimitExceededException")) {
            return setExceptionBody(exchange, HttpStatus.TOO_MANY_REQUESTS,
                    getErrorInfoObject(exceptionName, "Rate limit exceeded", null));
        }
        if (exceptionName.equalsIgnoreCase("JsonParseException")) {
            return setExceptionBody(exchange, HttpStatus.BAD_REQUEST,
                    getErrorInfoObject(exceptionName, "Bad request", null));
        }
        if (exceptionName.equalsIgnoreCase("CustomException")) {
            return setExceptionBody(exchange, HttpStatus.valueOf(401),
                    getErrorInfoObject(exceptionName, exceptionMessage, exceptionMessage));
        }
        if (e instanceof RbacUserMissingException) {
            return setExceptionBody(exchange, HttpStatus.INTERNAL_SERVER_ERROR,
                    getErrorInfoObject("RuntimeException", exceptionMessage, exceptionMessage));
        }
        return setExceptionBody(exchange, HttpStatus.INTERNAL_SERVER_ERROR,
                getErrorInfoObject(exceptionName, exceptionMessage, exceptionMessage));
    }

    private static boolean isUnreachableBackend(String exceptionName) {
        return exceptionName.equalsIgnoreCase("HttpHostConnectException")
                || exceptionName.equalsIgnoreCase("ResourceAccessException");
    }

    private static Mono<Void> handleHttpClientError(ServerWebExchange exchange, HttpClientErrorException e)
            throws JsonProcessingException {
        String existingResponse = e.getResponseBodyAsString();
        if (existingResponse.contains(INVALID_ACCESS_TOKEN_EXCEPTION)) {
            return setExceptionBody(exchange, HttpStatus.UNAUTHORIZED, existingResponse);
        }
        return setExceptionBody(exchange, (HttpStatus) e.getStatusCode(), existingResponse);
    }

    private static Mono<Void> setExceptionBody(ServerWebExchange exchange , HttpStatus status, Object body) throws JsonProcessingException {
        exchange.getResponse().setStatusCode(status);
        return exchange.getResponse().writeWith(Mono.just(exchange.getResponse()
                .bufferFactory().wrap(getObjectJSONString(body).getBytes())));

    }

    private static String getObjectJSONString(Object obj) throws JsonProcessingException {
        return new ObjectMapper().writeValueAsString(obj);
    }

    private static Map<String, Object> getErrorInfoObject(String code, String message, String description) {
        String errorTemplate = """
                {
                    "ResponseInfo": null,
                    "Errors": [
                        {
                            "code": "Exception",
                            "message": null,
                            "description": null,
                            "params": null
                        }
                    ]
                }""";
        ObjectMapper objectMapper = new ObjectMapper();
        try {
            HashMap<String, Object> errorInfo = objectMapper.readValue(errorTemplate, new TypeReference<HashMap<String, Object>>() {
            });
            HashMap<String, Object> error = (HashMap<String, Object>) ((List<Object>) errorInfo.get("Errors")).get(0);
            error.put("code", code);
            error.put("message", message);
            error.put("description", description);
            return errorInfo;
        } catch (IOException e) {
            logger.error("IO Exception while getting errorInfo object: {}", e.getMessage());
        }

        return Collections.emptyMap();
    }

}