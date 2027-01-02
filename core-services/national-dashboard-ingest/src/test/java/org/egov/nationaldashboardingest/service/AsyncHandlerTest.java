package org.egov.nationaldashboardingest.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.egov.nationaldashboardingest.producer.Producer;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Map;

import static org.mockito.Mockito.verify;

@ExtendWith(MockitoExtension.class)
class AsyncHandlerTest {

    @Mock
    private Producer producer;

    @InjectMocks
    private AsyncHandler asyncHandler;

    @Test
    void pushesEachDocumentToKafka() throws Exception {
        ObjectMapper mapper = new ObjectMapper();
        asyncHandler.pushDataToKafkaConnector(Map.of("idx", List.of(mapper.readTree("{\"a\":1}"))));
        verify(producer).push("idx", mapper.readTree("{\"a\":1}"));
    }
}