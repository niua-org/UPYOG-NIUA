package org.egov.nationaldashboardingest.service.impl;

import org.egov.nationaldashboardingest.config.ApplicationProperties;
import org.egov.nationaldashboardingest.producer.Producer;
import org.egov.nationaldashboardingest.support.NationalDashboardTestFixtures;
import org.egov.nationaldashboardingest.utils.BulkIngestConstants;
import org.egov.nationaldashboardingest.web.models.BulkIngestInitDetail;
import org.egov.nationaldashboardingest.web.models.BulkIngestInitRequest;
import org.egov.tracer.model.CustomException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class BulkIngestServiceImplTest {

    @Mock
    private Producer producer;
    @Mock
    private ApplicationProperties applicationProperties;

    @InjectMocks
    private BulkIngestServiceImpl bulkIngestService;

    @Test
    void init_successAndFailures() {
        BulkIngestInitRequest request = BulkIngestInitRequest.builder()
                .requestInfo(NationalDashboardTestFixtures.requestInfo("u", "t"))
                .details(BulkIngestInitDetail.builder().fileName("f.xlsx").stateCode("PB").build())
                .build();
        when(applicationProperties.getBulkIngestTopic()).thenReturn("bulk");
        assertEquals(BulkIngestConstants.STATUS_CODE_SUCCESS, bulkIngestService.init(request));

        doThrow(new CustomException(BulkIngestConstants.ERR_CODE_DUPLICATE_FILE, "dup"))
                .when(producer).push(anyString(), anyString(), any());
        assertEquals(BulkIngestConstants.STATUS_CODE_ALREADY_PRESENT, bulkIngestService.init(request));

        doThrow(new RuntimeException("fail")).when(producer).push(anyString(), anyString(), any());
        assertEquals(BulkIngestConstants.STATUS_CODE_FAILED, bulkIngestService.init(request));

        assertThrows(CustomException.class, () -> bulkIngestService.init(null));
        BulkIngestInitRequest missingDetails = BulkIngestInitRequest.builder().details(null).build();
        assertThrows(CustomException.class, () -> bulkIngestService.init(missingDetails));
    }
}