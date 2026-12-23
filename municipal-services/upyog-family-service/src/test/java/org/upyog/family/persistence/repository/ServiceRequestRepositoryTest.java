package org.upyog.family.persistence.repository;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.egov.tracer.model.ServiceCallException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpEntity;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestTemplate;

import java.nio.charset.StandardCharsets;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ServiceRequestRepositoryTest {

    @Mock
    private RestTemplate restTemplate;

    private ServiceRequestRepository repository;

    @BeforeEach
    void setUp() {
        repository = new ServiceRequestRepository(new ObjectMapper(), restTemplate);
    }

    @Test
    @DisplayName("fetchResult posts and returns map body")
    void fetchResult_PostSuccess() {
        when(restTemplate.postForObject(eq("http://svc/post"), any(HttpEntity.class), eq(Map.class)))
                .thenReturn(Map.of("ok", true));
        Object result = repository.fetchResult("http://svc/post", new HttpEntity<>(Map.of("a", 1)));
        assertEquals(true, ((Map<?, ?>) result).get("ok"));
    }

    @Test
    @DisplayName("fetchResult via StringBuilder delegates to string URI")
    void fetchResult_StringBuilder() {
        when(restTemplate.postForObject(eq("http://svc/a"), any(), eq(Map.class)))
                .thenReturn(Map.of("v", 1));
        Object result = repository.fetchResult(new StringBuilder("http://svc/a"), Map.of());
        assertEquals(1, ((Map<?, ?>) result).get("v"));
    }

    @Test
    @DisplayName("fetchResult maps HttpClientErrorException to ServiceCallException")
    void fetchResult_HttpError() {
        when(restTemplate.postForObject(any(), any(), eq(Map.class)))
                .thenThrow(HttpClientErrorException.create(
                        org.springframework.http.HttpStatus.BAD_REQUEST,
                        "bad",
                        null,
                        "err-body".getBytes(StandardCharsets.UTF_8),
                        StandardCharsets.UTF_8));
        assertThrows(ServiceCallException.class,
                () -> repository.fetchResult("http://svc/err", Map.of()));
    }

    @Test
    @DisplayName("getResult maps generic failures to ServiceCallException")
    void getResult_GenericFailure() {
        when(restTemplate.getForObject(eq("http://svc/get"), eq(String.class)))
                .thenThrow(new RuntimeException("down"));
        assertThrows(ServiceCallException.class,
                () -> repository.getResult("http://svc/get", String.class));
    }

    @Test
    @DisplayName("getResult returns deserialized response")
    void getResult_Success() {
        when(restTemplate.getForObject("http://svc/get", String.class)).thenReturn("ok");
        assertEquals("ok", repository.getResult("http://svc/get", String.class));
    }
}