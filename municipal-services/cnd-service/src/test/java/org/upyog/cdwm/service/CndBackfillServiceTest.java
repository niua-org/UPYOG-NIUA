package org.upyog.cdwm.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.util.Collections;
import java.util.HashMap;
import java.util.Map;

import org.egov.common.contract.request.RequestInfo;
import org.egov.tracer.model.CustomException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.upyog.cdwm.config.CNDConfiguration;
import org.upyog.cdwm.repository.CndBackfillRepository;

@ExtendWith(MockitoExtension.class)
class CndBackfillServiceTest {

    @Mock
    private CndBackfillRepository backfillRepository;
    @Mock
    private UserIdentityResolutionService identityResolutionService;
    @Mock
    private CNDConfiguration config;

    private CndBackfillService backfillService;

    @BeforeEach
    void setUp() {
        backfillService = new CndBackfillService(backfillRepository, identityResolutionService, config);
    }

    @Test
    void runBackfillBatch_throwsWhenDisabled() {
        when(config.isBackfillEnabled()).thenReturn(false);
        assertThrows(CustomException.class,
                () -> backfillService.runBackfillBatch(new RequestInfo(), null, 10));
    }

    @Test
    void runBackfillBatch_processesBatchAndReturnsSummary() {
        when(config.isBackfillEnabled()).thenReturn(true);
        when(config.getBackfillMaxBatchSize()).thenReturn(200);

        Map<String, Object> row = new HashMap<>();
        row.put("application_id", "app-1");
        row.put("tenant_id", "pb.amritsar");
        row.put("applicant_mobile_number", "9999999999");

        when(backfillRepository.fetchBackfillBatch(null, 50)).thenReturn(Collections.singletonList(row));
        when(identityResolutionService.fetchUserUuidsByMobile(any(), eq("9999999999"), eq("pb.amritsar")))
                .thenReturn(Collections.singletonList("uuid-1"));
        when(backfillRepository.countRemaining("app-1")).thenReturn(0L);

        Map<String, Object> result = backfillService.runBackfillBatch(new RequestInfo(), null, 50);
        assertEquals(1, result.get("processed"));
        assertEquals(0, result.get("failed"));
        assertEquals("app-1", result.get("lastId"));
        assertEquals(0L, result.get("remaining"));
        verify(backfillRepository).updateUserAndAddress("app-1", "uuid-1", null);
    }
}
