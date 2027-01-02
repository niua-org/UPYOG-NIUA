package org.egov.infra.indexer.consumer;

import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.egov.infra.indexer.custom.pt.PTCustomDecorator;
import org.egov.infra.indexer.custom.pt.Property;
import org.egov.infra.indexer.custom.pt.PropertyRequest;
import org.egov.infra.indexer.service.IndexerService;
import org.egov.infra.indexer.util.IndexerUtils;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.lang.reflect.Field;
import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class PTCustomIndexMessageListenerTest {

    @Mock
    private IndexerService indexerService;
    @Mock
    private IndexerUtils indexerUtils;
    @Mock
    private PTCustomDecorator ptCustomDecorator;

    private PTCustomIndexMessageListener listener;
    private static final String PT_UPDATE = "pt-update-topic";

    @BeforeEach
    void setUp() throws Exception {
        listener = new PTCustomIndexMessageListener(indexerService, indexerUtils, ptCustomDecorator);
        inject(listener, "ptUpdateTopic", PT_UPDATE);
        when(indexerUtils.getObjectMapper()).thenReturn(new IndexerUtils(null, null, null).getObjectMapper());
        when(ptCustomDecorator.transformData(any())).thenAnswer(inv -> inv.getArgument(0));
    }

    @Test
    void onMessage_createTopic_transformsAndIndexes() throws Exception {
        String json = "{\"RequestInfo\":{\"apiId\":\"pt\"},\"Properties\":[{\"propertyId\":\"P-1\"}]}";

        listener.onMessage(new ConsumerRecord<>("pt-create", 0, 0L, "k", json));

        verify(ptCustomDecorator, never()).dataTransformForPTUpdate(any());
        verify(indexerService).esIndexer(eq("pt-create"), anyString());
    }

    @Test
    void onMessage_updateTopic_appliesUpdateTransform() throws Exception {
        String json = "{\"RequestInfo\":{\"apiId\":\"pt\"},\"Properties\":[{\"propertyId\":\"P-2\"}]}";
        PropertyRequest updateRequest = PropertyRequest.builder()
                .requestInfo(org.egov.common.contract.request.RequestInfo.builder().apiId("pt").build())
                .properties(List.of(Property.builder().propertyId("P-2").build()))
                .build();
        when(ptCustomDecorator.dataTransformForPTUpdate(any())).thenReturn(updateRequest);

        listener.onMessage(new ConsumerRecord<>(PT_UPDATE, 0, 0L, "k", json));

        verify(ptCustomDecorator).dataTransformForPTUpdate(any());
        verify(indexerService).esIndexer(eq(PT_UPDATE), anyString());
    }

    @Test
    void onMessage_invalidJson_swallowsException() throws Exception {
        listener.onMessage(new ConsumerRecord<>("pt-create", 0, 0L, "k", "{bad"));
        verify(indexerService, never()).esIndexer(anyString(), anyString());
    }

    private static void inject(Object target, String name, Object value) throws Exception {
        Field field = target.getClass().getDeclaredField(name);
        field.setAccessible(true);
        field.set(target, value);
    }
}