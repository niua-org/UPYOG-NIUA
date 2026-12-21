package org.egov.gis.repository;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.egov.tracer.model.CustomException;
import org.egov.tracer.model.ServiceCallException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestTemplate;

import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Tests {@link org.egov.gis.repository.ServiceRequestRepository} error mapping with a mocked {@code RestTemplate}.
 */
@ExtendWith(MockitoExtension.class)
class ServiceRequestRepositoryTest {

    @Mock
    private RestTemplate restTemplate;

    private ServiceRequestRepository repository;

    @BeforeEach
    void setUp() {
        repository = new ServiceRequestRepository(restTemplate, new ObjectMapper());
    }

    /** Verifies fetchResult returns the response body when the downstream call succeeds. */
    @Test
    void fetchResult_success_returnsOptionalWithBody() {
        StringBuilder uri = new StringBuilder("http://localhost/property/_search");
        Map<String, Object> request = Map.of("RequestInfo", Map.of());
        Map<String, Object> response = Map.of("Properties", java.util.List.of());

        when(restTemplate.postForObject(eq(uri.toString()), eq(request), eq(Map.class))).thenReturn(response);

        Optional<Object> result = repository.fetchResult(uri, request);

        assertThat(result).containsSame(response);
    }

    /** Verifies fetchResult returns an empty optional when the response body is null. */
    @Test
    void fetchResult_nullBody_returnsEmptyOptional() {
        StringBuilder uri = new StringBuilder("http://localhost/property/_search");
        when(restTemplate.postForObject(eq(uri.toString()), eq(Map.of()), eq(Map.class))).thenReturn(null);

        assertThat(repository.fetchResult(uri, Map.of())).isEmpty();
    }

    /** Verifies fetchResult propagates HTTP client errors as ServiceCallException. */
    @Test
    void fetchResult_httpClientError_throwsServiceCallException() {
        StringBuilder uri = new StringBuilder("http://localhost/property/_search");
        HttpClientErrorException clientError = HttpClientErrorException.create(
                HttpStatus.BAD_REQUEST,
                "Bad Request",
                null,
                "{\"Errors\":[{\"message\":\"invalid\"}]}".getBytes(StandardCharsets.UTF_8),
                StandardCharsets.UTF_8);
        when(restTemplate.postForObject(eq(uri.toString()), eq(Map.of()), eq(Map.class))).thenThrow(clientError);

        assertThatThrownBy(() -> repository.fetchResult(uri, Map.of()))
                .isInstanceOf(ServiceCallException.class);
    }

    /** Verifies fetchResult wraps unexpected exceptions as CustomException. */
    @Test
    void fetchResult_genericException_wrapsAsCustomException() {
        StringBuilder uri = new StringBuilder("http://localhost/property/_search");
        when(restTemplate.postForObject(eq(uri.toString()), eq(Map.of()), eq(Map.class)))
                .thenThrow(new IllegalStateException("connection reset"));

        assertThatThrownBy(() -> repository.fetchResult(uri, Map.of()))
                .isInstanceOf(CustomException.class)
                .hasMessageContaining("connection reset");

        ArgumentCaptor<String> uriCaptor = ArgumentCaptor.forClass(String.class);
        verify(restTemplate).postForObject(uriCaptor.capture(), eq(Map.of()), eq(Map.class));
        assertThat(uriCaptor.getValue()).contains("property/_search");
    }
}
