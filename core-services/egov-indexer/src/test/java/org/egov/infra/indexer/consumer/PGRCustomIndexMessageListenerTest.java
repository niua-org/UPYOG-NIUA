package org.egov.infra.indexer.consumer;

import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.egov.infra.indexer.custom.pgr.PGRCustomDecorator;
import org.egov.infra.indexer.custom.pgr.PGRIndexObject;
import org.egov.infra.indexer.custom.pgr.ServiceResponse;
import org.egov.infra.indexer.service.DataTransformationService;
import org.egov.infra.indexer.service.IndexerService;
import org.egov.infra.indexer.util.IndexerConstants;
import org.egov.infra.indexer.util.IndexerUtils;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class PGRCustomIndexMessageListenerTest {

    @Mock
    private IndexerService indexerService;
    @Mock
    private DataTransformationService transformationService;
    @Mock
    private IndexerUtils indexerUtils;
    @Mock
    private PGRCustomDecorator pgrCustomDecorator;

    private PGRCustomIndexMessageListener listener;

    @BeforeEach
    void setUp() {
        listener = new PGRCustomIndexMessageListener(indexerService, transformationService, indexerUtils,
                pgrCustomDecorator);
        when(indexerUtils.getObjectMapper()).thenReturn(new IndexerUtils(null, null, null).getObjectMapper());
    }

    @Test
    void onMessage_savePgrTopic_enrichesDepartmentAndIndexes() throws Exception {
        String raw = "{\"department\":\"dept\"}";
        when(pgrCustomDecorator.enrichDepartmentPlaceholderInPgrRequest(raw)).thenReturn(raw);
        when(pgrCustomDecorator.getDepartmentCodeForPgrRequest(raw)).thenReturn("\"DEPT-1\"");

        listener.onMessage(new ConsumerRecord<>(IndexerConstants.SAVE_PGR_TOPIC, 0, 0L, "k", raw));

        verify(indexerService).esIndexer(eq(IndexerConstants.SAVE_PGR_TOPIC), anyString());
    }

    @Test
    void onMessage_savePgrBatchTopic_indexesEnrichedPayload() throws Exception {
        when(pgrCustomDecorator.enrichDepartmentPlaceholderInPgrRequest(anyString())).thenReturn("json");
        when(pgrCustomDecorator.getDepartmentCodeForPgrRequest(anyString())).thenReturn("\"DEPT\"");

        listener.onMessage(new ConsumerRecord<>(IndexerConstants.SAVE_PGR_REQUEST_BATCH_TOPIC, 0, 0L, "k", "json"));

        verify(indexerService).esIndexer(eq(IndexerConstants.SAVE_PGR_REQUEST_BATCH_TOPIC), anyString());
    }

    @Test
    void onMessage_savePgrTopic_indexFailure_isCaught() throws Exception {
        when(pgrCustomDecorator.enrichDepartmentPlaceholderInPgrRequest(anyString())).thenReturn("json");
        when(pgrCustomDecorator.getDepartmentCodeForPgrRequest(anyString())).thenReturn("\"DEPT\"");
        doThrow(new RuntimeException("es")).when(indexerService).esIndexer(anyString(), anyString());

        listener.onMessage(new ConsumerRecord<>(IndexerConstants.SAVE_PGR_TOPIC, 0, 0L, "k", "json"));

        verify(indexerService).esIndexer(eq(IndexerConstants.SAVE_PGR_TOPIC), anyString());
    }

    @Test
    void onMessage_serviceResponseTopic_transformsAndIndexes() throws Exception {
        String json = "{\"services\":[{\"serviceRequestId\":\"SR-1\"}]}";
        ServiceResponse response = new IndexerUtils(null, null, null).getObjectMapper().readValue(json, ServiceResponse.class);
        when(pgrCustomDecorator.dataTransformationForPGR(any())).thenReturn(new PGRIndexObject());

        listener.onMessage(new ConsumerRecord<>("pgr-service-topic", 0, 0L, "k", json));

        verify(pgrCustomDecorator).dataTransformationForPGR(response);
        verify(indexerService).esIndexer(eq("pgr-service-topic"), anyString());
    }

    @Test
    void onMessage_invalidServiceJson_swallowsException() throws Exception {
        listener.onMessage(new ConsumerRecord<>("pgr-service-topic", 0, 0L, "k", "{bad"));

        verify(indexerService, never()).esIndexer(anyString(), anyString());
    }
}