package org.egov.wf.repository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.HashMap;
import java.util.Map;

import org.egov.tracer.model.ServiceCallException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestTemplate;

import com.fasterxml.jackson.databind.ObjectMapper;

@ExtendWith(MockitoExtension.class)
class ServiceRequestRepositoryCoverageTest {

    @Mock
    private RestTemplate restTemplate;

    private ServiceRequestRepository repository;

    @BeforeEach
    void setUp() {
        repository = new ServiceRequestRepository(new ObjectMapper(), restTemplate);
    }

    @Test
    void fetchResult_returnsPostResponse() {
        Map<String, Object> body = new HashMap<>();
        body.put("ok", true);
        when(restTemplate.postForObject(anyString(), any(), eq(Map.class))).thenReturn(body);

        Object result = repository.fetchResult(new StringBuilder("http://localhost/search"), Map.of("k", "v"));
        assertThat(result).isSameAs(body);
    }

    @Test
    void fetchResult_wrapsHttpClientErrorInServiceCallException() {
        when(restTemplate.postForObject(anyString(), any(), eq(Map.class)))
                .thenThrow(new HttpClientErrorException(HttpStatus.BAD_REQUEST, "bad", "error-body".getBytes(), null));

        assertThatThrownBy(() -> repository.fetchResult(new StringBuilder("http://localhost/search"), "req"))
                .isInstanceOf(ServiceCallException.class);
    }

    @Test
    void fetchResult_returnsNullWhenUnexpectedExceptionOccurs() {
        when(restTemplate.postForObject(anyString(), any(), eq(Map.class)))
                .thenThrow(new RuntimeException("network down"));

        assertThat(repository.fetchResult(new StringBuilder("http://localhost/search"), "req")).isNull();
    }
}
