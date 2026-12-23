package org.egov.nationaldashboardingest.service.impl;

import org.egov.nationaldashboardingest.config.ApplicationProperties;
import org.egov.nationaldashboardingest.service.IngestService;
import org.egov.nationaldashboardingest.support.NationalDashboardTestFixtures;
import org.egov.nationaldashboardingest.web.models.Data;
import org.egov.nationaldashboardingest.web.models.IngestRowData;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.ResponseEntity;
import org.upyog.externalaudit.service.ExternalApiAuditLogger;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class BatchIngestionProcessorImplTest {

    @Mock
    private IngestService ingestService;
    @Mock
    private ExternalApiAuditLogger integrationAuditLogger;
    @Mock
    private ApplicationProperties applicationProperties;

    @InjectMocks
    private BatchIngestionProcessorImpl processor;

    @Test
    void processesBatchWithSuccessAndFailure() {
        List<java.util.Map<String, Object>> failures = new ArrayList<>();
        processor.processBatchWithFallback(null, null, failures);
        assert failures.isEmpty();

        IngestRowData row = IngestRowData.builder().data(NationalDashboardTestFixtures.sampleMetricData()).build();
        when(integrationAuditLogger.logInboundApi(any(), any())).thenAnswer(inv -> {
            java.util.function.Supplier<?> callback = inv.getArgument(1);
            return callback.get();
        });
        when(ingestService.ingestData(any())).thenReturn(List.of(1));

        processor.processBatchWithFallback(List.of(row), NationalDashboardTestFixtures.requestInfo("u", "t"), failures);
        org.junit.jupiter.api.Assertions.assertTrue(failures.isEmpty());

        reset(ingestService, integrationAuditLogger);
        when(integrationAuditLogger.logInboundApi(any(), any())).thenAnswer(inv -> {
            java.util.function.Supplier<?> callback = inv.getArgument(1);
            return callback.get();
        });
        when(ingestService.ingestData(any())).thenThrow(new RuntimeException("boom"));
        processor.processBatchWithFallback(List.of(row), NationalDashboardTestFixtures.requestInfo("u", "t"), failures);
        assertEquals(1, failures.size());
    }

    @Test
    void fallbackUsesDefaultUuidWhenConfigMissingSuperUuid() {
        List<java.util.Map<String, Object>> failures = new ArrayList<>();
        when(applicationProperties.getNationalDashboardUser()).thenReturn(null);
        when(integrationAuditLogger.logInboundApi(any(), any())).thenAnswer(inv -> {
            java.util.function.Supplier<?> callback = inv.getArgument(1);
            return callback.get();
        });
        when(ingestService.ingestData(any())).thenReturn(List.of(1));
        Data stateTenant = Data.builder().date("01-01-2024").module("PT").state("pb").build();
        processor.processBatchWithFallback(
                List.of(IngestRowData.builder().data(stateTenant).build()), null, failures);
        verify(ingestService).ingestData(any());
    }

    @Test
    void buildsFallbackRequestInfoFromApplicationConfig() {
        List<java.util.Map<String, Object>> failures = new ArrayList<>();
        Map<String, String> users = new HashMap<>();
        users.put("SUPERUUID", "from-config");
        when(applicationProperties.getNationalDashboardUser()).thenReturn(users);
        when(integrationAuditLogger.logInboundApi(any(), any())).thenAnswer(inv -> {
            java.util.function.Supplier<?> callback = inv.getArgument(1);
            return callback.get();
        });
        when(ingestService.ingestData(any())).thenReturn(List.of(1));
        Data stateTenant = Data.builder().date("01-01-2024").module("PT").state("pb").build();
        processor.processBatchWithFallback(
                List.of(IngestRowData.builder().data(stateTenant).build()), null, failures);
        verify(ingestService).ingestData(any());
    }

    private static void assertEquals(int expected, int actual) {
        org.junit.jupiter.api.Assertions.assertEquals(expected, actual);
    }
}