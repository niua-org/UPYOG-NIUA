package org.egov.infra.indexer.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.egov.common.contract.request.RequestInfo;
import org.egov.infra.indexer.producer.IndexerProducer;
import org.egov.infra.indexer.service.LegacyIndexService;
import org.egov.infra.indexer.service.ReindexService;
import org.egov.infra.indexer.validator.Validator;
import org.egov.infra.indexer.web.contract.LegacyIndexRequest;
import org.egov.infra.indexer.web.contract.LegacyIndexResponse;
import org.egov.infra.indexer.web.contract.ReindexRequest;
import org.egov.infra.indexer.web.contract.ReindexResponse;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@ExtendWith(MockitoExtension.class)
class IndexerControllerTest {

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
    void produceIndexJson_success_returnsOk() throws Exception {
        String body = "{\"id\":\"1\"}";

        mockMvc.perform(post("/index-operations/my-topic/_index")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value("1"));

        verify(indexerProducer).producer(eq("my-topic"), any());
    }

    @Test
    void produceIndexJson_producerThrows_returnsInternalServerError() throws Exception {
        String body = "{\"id\":\"1\"}";
        doThrow(new RuntimeException("kafka down")).when(indexerProducer).producer(eq("my-topic"), any());

        mockMvc.perform(post("/index-operations/my-topic/_index")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isInternalServerError());
    }

    @Test
    void reIndexData_returnsOkWithResponse() throws Exception {
        ReindexRequest request = ReindexRequest.builder()
                .requestInfo(RequestInfo.builder().apiId("indexer").build())
                .index("idx")
                .type("typ")
                .reindexTopic("topic")
                .build();
        when(reindexService.createReindexJob(any())).thenReturn(
                ReindexResponse.builder().jobId("job-1").message("started").build());

        mockMvc.perform(post("/index-operations/_reindex")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.jobId").value("job-1"));

        verify(validator).validaterReindexRequest(any());
    }

    @Test
    void legacyIndexData_returnsOkWithResponse() throws Exception {
        LegacyIndexRequest request = LegacyIndexRequest.builder()
                .requestInfo(RequestInfo.builder().apiId("indexer").build())
                .legacyIndexTopic("legacy-topic")
                .build();
        when(legacyIndexService.createLegacyindexJob(any())).thenReturn(
                LegacyIndexResponse.builder().jobId("legacy-job").build());

        mockMvc.perform(post("/index-operations/_legacyindex")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.jobId").value("legacy-job"));

        verify(validator).validaterLegacyindexRequest(any());
    }

}