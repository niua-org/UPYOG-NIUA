package upyog.repository;

import org.egov.tracer.model.CustomException;
import org.egov.tracer.model.ServiceCallException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestTemplate;
import upyog.config.ServiceConstants;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

/**
 * Unit tests for {@link ServiceRequestRepository} HTTP error handling and list deserialization.
 */
@ExtendWith(MockitoExtension.class)
class ServiceRequestRepositoryTest {

    @Mock
    private RestTemplate restTemplate;

    @InjectMocks
    private ServiceRequestRepository repository;

    @Test
    void fetchResult_whenHttpError_throwsServiceCallException() {
        StringBuilder uri = new StringBuilder("http://localhost:8090/test");
        Map<String, Object> req = Map.of("k", "v");
        when(restTemplate.postForObject(uri.toString(), req, Map.class))
                .thenThrow(HttpClientErrorException.create(
                        HttpStatus.BAD_REQUEST, "Bad Request", null,
                        "{\"error\":\"DUPLICATE_ADDRESS\"}".getBytes(StandardCharsets.UTF_8),
                        StandardCharsets.UTF_8));

        assertThatThrownBy(() -> repository.fetchResult(uri, req))
                .isInstanceOf(ServiceCallException.class);
    }

    @Test
    void fetchResult_whenConnectionError_throwsCustomException() {
        StringBuilder uri = new StringBuilder("http://localhost:8090/test");
        Map<String, Object> req = Map.of("k", "v");
        when(restTemplate.postForObject(uri.toString(), req, List.class))
                .thenThrow(new ResourceAccessException("Connection refused"));

        assertThatThrownBy(() -> repository.fetchResult(uri, req, List.class))
                .isInstanceOf(CustomException.class)
                .hasFieldOrPropertyWithValue("code", ServiceConstants.EXTERNAL_SERVICE_ERROR);
    }

    @Test
    void fetchResult_returnsDeserializedList() {
        StringBuilder uri = new StringBuilder("http://localhost:8090/enc");
        List<String> req = List.of("a");
        when(restTemplate.postForObject(uri.toString(), req, List.class))
                .thenReturn(List.of("encrypted-a"));

        List<?> result = repository.fetchResult(uri, req, List.class);
        assertThat(result).hasSize(1);
    }
}
