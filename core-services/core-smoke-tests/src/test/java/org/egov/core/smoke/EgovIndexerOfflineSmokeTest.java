package org.egov.core.smoke;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.egov.common.contract.request.RequestInfo;
import org.egov.infra.indexer.controller.IndexerController;
import org.egov.infra.indexer.producer.IndexerProducer;
import org.egov.infra.indexer.service.LegacyIndexService;
import org.egov.infra.indexer.service.ReindexService;
import org.egov.infra.indexer.validator.Validator;
import org.egov.infra.indexer.web.contract.LegacyIndexResponse;
import org.egov.infra.indexer.web.contract.ReindexResponse;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.util.Map;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Offline MockMvc checks for egov-indexer REST contracts (no Spring Boot context, no gateway).
 */
@ExtendWith(MockitoExtension.class)
@Tag("egov-indexer-offline")
class EgovIndexerOfflineSmokeTest {

    @Mock
    private IndexerProducer indexerProducer;
    @Mock
    private ReindexService reindexService;
    @Mock
    private LegacyIndexService legacyIndexService;
    @Mock
    private Validator validator;

    private MockMvc mockMvc;
    private final ObjectMapper objectMapper = new ObjectMapper();

    @BeforeEach
    void setUp() {
        IndexerController controller = new IndexerController(
                indexerProducer, reindexService, legacyIndexService, validator);
        mockMvc = MockMvcBuilders.standaloneSetup(controller).build();
    }

    @Test
    void indexOperations_postToTopic_returns200() throws Exception {
        Map<String, Object> body = Map.of("id", "smoke-1");

        mockMvc.perform(post("/index-operations/save-property/_index")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(body)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value("smoke-1"));

        verify(indexerProducer).producer(eq("save-property"), eq(body));
    }

    @Test
    void indexOperations_kafkaFailure_returns500WithBody() throws Exception {
        Map<String, Object> body = Map.of("id", "smoke-2");
        doThrow(new RuntimeException("kafka down")).when(indexerProducer).producer(eq("save-property"), any());

        mockMvc.perform(post("/index-operations/save-property/_index")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(body)))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.id").value("smoke-2"));
    }

    @Test
    void reindex_returns200Payload() throws Exception {
        ReindexResponse response = ReindexResponse.builder().jobId("job-1").message("started").build();
        when(reindexService.createReindexJob(any())).thenReturn(response);
        String request = objectMapper.writeValueAsString(Map.of(
                "RequestInfo", new RequestInfo(),
                "reindexTopic", "reindex-topic",
                "index", "source-index",
                "type", "_doc"));

        mockMvc.perform(post("/index-operations/_reindex")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(request))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.jobId").value("job-1"));

        verify(validator).validaterReindexRequest(any());
    }

    @Test
    void legacyIndex_returns200Payload() throws Exception {
        LegacyIndexResponse response = LegacyIndexResponse.builder().jobId("legacy-1").message("queued").build();
        when(legacyIndexService.createLegacyindexJob(any())).thenReturn(response);
        String request = objectMapper.writeValueAsString(Map.of(
                "RequestInfo", new RequestInfo(),
                "legacyIndexTopic", "legacy-topic"));

        mockMvc.perform(post("/index-operations/_legacyindex")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(request))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.jobId").value("legacy-1"));

        verify(validator).validaterLegacyindexRequest(any());
    }
}