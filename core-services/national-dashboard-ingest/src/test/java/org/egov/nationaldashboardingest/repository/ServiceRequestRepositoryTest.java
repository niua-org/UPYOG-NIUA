package org.egov.nationaldashboardingest.repository;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.egov.tracer.model.CustomException;
import org.egov.tracer.model.ServiceCallException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestTemplate;

import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ServiceRequestRepositoryTest {

    @Mock
    private RestTemplate restTemplate;
    @Mock
    private ObjectMapper mapper;

    @InjectMocks
    private ServiceRequestRepository repository;

    @Test
    void fetchResult_success() throws Exception {
        when(mapper.writeValueAsString(any())).thenReturn("{}");
        when(restTemplate.postForObject(anyString(), any(), eq(Map.class))).thenReturn(Map.of("ok", true));
        Optional<Object> result = repository.fetchResult(new StringBuilder("http://x"), Map.of());
        assertTrue(result.isPresent());
    }

    @Test
    void fetchResult_httpError() throws Exception {
        when(mapper.writeValueAsString(any())).thenReturn("{}");
        when(restTemplate.postForObject(anyString(), any(), eq(Map.class)))
                .thenThrow(HttpClientErrorException.create(HttpStatus.BAD_REQUEST, "bad", null, "err".getBytes(StandardCharsets.UTF_8), null));
        StringBuilder httpUri = new StringBuilder("http://x");
        Map<String, Object> requestBody = Map.of();
        assertThrows(ServiceCallException.class, () -> repository.fetchResult(httpUri, requestBody));
    }

    @Test
    void fetchResult_genericError() throws Exception {
        when(mapper.writeValueAsString(any())).thenReturn("{}");
        when(restTemplate.postForObject(anyString(), any(), eq(Map.class))).thenThrow(new RuntimeException("down"));
        StringBuilder errorUri = new StringBuilder("http://x");
        Map<String, Object> errorBody = Map.of();
        assertThrows(CustomException.class, () -> repository.fetchResult(errorUri, errorBody));
    }
}