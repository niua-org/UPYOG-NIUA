package org.egov.nationaldashboardingest.repository;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.egov.nationaldashboardingest.config.ApplicationProperties;
import org.egov.nationaldashboardingest.producer.Producer;
import org.egov.nationaldashboardingest.support.NationalDashboardTestFixtures;
import org.egov.nationaldashboardingest.utils.IngestConstants;
import org.egov.tracer.model.CustomException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestTemplate;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ElasticSearchRepositoryTest {

    @Mock
    private RestTemplate restTemplate;
    @Mock
    private Producer producer;

    private ElasticSearchRepository repository;
    private ApplicationProperties props;
    private final ObjectMapper objectMapper = new ObjectMapper();

    @BeforeEach
    void setUp() {
        props = NationalDashboardTestFixtures.minimalApplicationProperties();
        repository = new ElasticSearchRepository(restTemplate, objectMapper, props, producer);
    }

    @Test
    void indexBulk_legacyAndModern() throws Exception {
        Map<String, List<String>> payload = Map.of("idx", List.of("{\"a\":1}"));

        props.setIsLegacyVersionES(true);
        when(restTemplate.postForEntity(anyString(), any(), eq(Map.class)))
                .thenReturn(ResponseEntity.ok(Map.of(IngestConstants.ERRORS, false)));
        assertDoesNotThrow(() -> repository.indexFlattenedDataToES(payload));

        props.setIsLegacyVersionES(false);

        when(restTemplate.postForEntity(anyString(), any(), eq(Map.class)))
                .thenReturn(ResponseEntity.ok(Map.of(IngestConstants.ERRORS, true)));
        assertThrows(CustomException.class, () -> repository.indexFlattenedDataToES(payload));

        when(restTemplate.postForEntity(anyString(), any(), eq(Map.class)))
                .thenThrow(new ResourceAccessException("down"));
        assertThrows(CustomException.class, () -> repository.indexFlattenedDataToES(payload));
    }

    @Test
    void findIfRecordAlreadyExists_andKafkaChunking() {
        Map<String, Object> esBody = Map.of(IngestConstants.HITS, Map.of(IngestConstants.TOTAL, 2));
        when(restTemplate.postForEntity(anyString(), any(), eq(Map.class)))
                .thenReturn(new ResponseEntity<>(esBody, HttpStatus.OK));
        Integer total = repository.findIfRecordAlreadyExists(new StringBuilder("http://es/search"));
        assertEquals(2, total);

        props.setMaxDataSizeKafka(1);
        var node = objectMapper.createObjectNode().put("k", 1);
        repository.pushDataToKafkaConnector(Map.of("idx", List.of(node, node)));
        verify(producer, atLeast(2)).push(eq("persist-national-records"), any());
    }

    @Test
    void encodesCredentials() {
        assertTrue(repository.getESEncodedCredentials().startsWith("Basic "));
    }
}