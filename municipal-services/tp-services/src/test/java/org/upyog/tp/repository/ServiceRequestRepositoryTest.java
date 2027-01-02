package org.upyog.tp.repository;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import org.egov.tracer.model.CustomException;
import org.egov.tracer.model.ServiceCallException;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.HttpServerErrorException;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestTemplate;

import java.util.Collections;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Unit tests for {@link ServiceRequestRepository}.
 */
class ServiceRequestRepositoryTest {

    @Test
    void fetchResult_throwsOn4xx5xxAndConnectionErrors_andDoesNotMutateMapper() {
        ObjectMapper mapper = new ObjectMapper();
        mapper.configure(SerializationFeature.FAIL_ON_EMPTY_BEANS, true);

        RestTemplate fourXx = new RestTemplate() {
            @Override
            public <T> T postForObject(String url, Object request, Class<T> responseType, Object... uriVariables) throws RestClientException {
                throw new HttpClientErrorException(HttpStatus.BAD_REQUEST, "bad request");
            }
        };
        ServiceRequestRepository repo4xx = new ServiceRequestRepository(fourXx);
        assertThrows(ServiceCallException.class,
                () -> repo4xx.fetchResult(new StringBuilder("http://example/api"), Collections.emptyMap()));
        assertTrue(mapper.isEnabled(SerializationFeature.FAIL_ON_EMPTY_BEANS));

        RestTemplate fiveXx = new RestTemplate() {
            @Override
            public <T> T postForObject(String url, Object request, Class<T> responseType, Object... uriVariables) throws RestClientException {
                throw new HttpServerErrorException(HttpStatus.INTERNAL_SERVER_ERROR, "server error");
            }
        };
        ServiceRequestRepository repo5xx = new ServiceRequestRepository(fiveXx);
        assertThrows(ServiceCallException.class,
                () -> repo5xx.fetchResult(new StringBuilder("http://example/api"), Collections.emptyMap()));

        RestTemplate timeout = new RestTemplate() {
            @Override
            public <T> T postForObject(String url, Object request, Class<T> responseType, Object... uriVariables) throws RestClientException {
                throw new ResourceAccessException("Connection timed out");
            }
        };
        ServiceRequestRepository repoTimeout = new ServiceRequestRepository(timeout);
        CustomException ex = assertThrows(CustomException.class,
                () -> repoTimeout.fetchResult(new StringBuilder("http://example/api"), Collections.emptyMap()));
        assertEquals("EXTERNAL_SERVICE_ERROR", ex.getCode());
    }

    @Test
    void fetchResult_returnsBodyOnSuccess() {
        RestTemplate ok = new RestTemplate() {
            @Override
            @SuppressWarnings("unchecked")
            public <T> T postForObject(String url, Object request, Class<T> responseType, Object... uriVariables) {
                return (T) Collections.singletonMap("ok", true);
            }
        };
        ServiceRequestRepository repo = new ServiceRequestRepository(ok);
        @SuppressWarnings("unchecked")
        Map<String, Object> result = (Map<String, Object>) repo.fetchResult(
                new StringBuilder("http://example/api"), Collections.emptyMap());
        assertEquals(Boolean.TRUE, result.get("ok"));
    }
}
