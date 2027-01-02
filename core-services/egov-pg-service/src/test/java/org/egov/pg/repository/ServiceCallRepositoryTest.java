package org.egov.pg.repository;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.egov.tracer.model.CustomException;
import org.egov.tracer.model.ServiceCallException;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.MockitoJUnitRunner;
import org.springframework.http.HttpStatus;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestTemplate;

import java.nio.charset.StandardCharsets;
import java.util.Optional;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

@RunWith(MockitoJUnitRunner.class)
public class ServiceCallRepositoryTest {

    @Mock
    private RestTemplate restTemplate;

    @InjectMocks
    private ServiceCallRepository repository;

    @Test
    public void fetchResultReturnsOptionalWithBody() throws Exception {
        JsonNode node = new ObjectMapper().readTree("{\"ok\":true}");
        when(restTemplate.postForObject(eq("http://example.com"), any(), eq(JsonNode.class))).thenReturn(node);

        Optional<Object> result = repository.fetchResult("http://example.com", new Object());

        assertTrue(result.isPresent());
        assertEquals(node, result.get());
    }

    @Test(expected = ServiceCallException.class)
    public void fetchResultWrapsHttpClientError() {
        when(restTemplate.postForObject(any(String.class), any(), eq(JsonNode.class)))
                .thenThrow(HttpClientErrorException.create(HttpStatus.BAD_REQUEST, "bad",
                        null, "{}".getBytes(StandardCharsets.UTF_8), StandardCharsets.UTF_8));

        repository.fetchResult("http://example.com", new Object());
    }

    @Test(expected = CustomException.class)
    public void fetchResultWrapsGenericException() {
        when(restTemplate.postForObject(any(String.class), any(), eq(JsonNode.class)))
                .thenThrow(new RuntimeException("down"));

        repository.fetchResult("http://example.com", new Object());
    }
}