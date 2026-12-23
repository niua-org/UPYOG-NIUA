package org.egov.infra.indexer.consumer;

import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.egov.infra.indexer.custom.bpa.BPACustomDecorator;
import org.egov.infra.indexer.custom.bpa.BPARequest;
import org.egov.infra.indexer.custom.bpa.EnrichedBPARequest;
import org.egov.infra.indexer.producer.IndexerProducer;
import org.egov.infra.indexer.service.IndexerService;
import org.egov.infra.indexer.util.IndexerUtils;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.egov.infra.indexer.testutil.IndexerUtilsTestSupport;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.lang.reflect.Field;

import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class BPACustomIndexMessageListenerTest {

    @Mock
    private IndexerService indexerService;
    @Mock
    private IndexerUtils indexerUtils;
    @Mock
    private BPACustomDecorator bpaCustomDecorator;
    @Mock
    private IndexerProducer indexerProducer;

    private BPACustomIndexMessageListener listener;

    @BeforeEach
    void setUp() throws Exception {
        listener = new BPACustomIndexMessageListener(indexerService, indexerUtils, bpaCustomDecorator,
                indexerProducer);
        when(indexerUtils.getObjectMapperWithNull()).thenReturn(new IndexerUtils(null, null, null).getObjectMapperWithNull());
    }

    @Test
    void onMessage_validPayload_indexesTransformedData() throws Exception {
        String json = "{\"RequestInfo\":{\"apiId\":\"bpa\"},\"BPA\":{\"applicationNo\":\"APP-1\"}}";
        BPARequest request = new IndexerUtils(null, null, null).getObjectMapperWithNull().readValue(json, BPARequest.class);
        EnrichedBPARequest enriched = new EnrichedBPARequest();
        when(bpaCustomDecorator.transformData(request)).thenReturn(enriched);

        listener.onMessage(new ConsumerRecord<>("bpa-topic", 0, 0L, "k", json));

        verify(indexerService).esIndexer(eq("bpa-topic"), anyString());
    }

    @Test
    void onMessage_invalidJson_swallowsException() {
        listener.onMessage(new ConsumerRecord<>("bpa-topic", 0, 0L, "k", "{not-json"));
    }

}