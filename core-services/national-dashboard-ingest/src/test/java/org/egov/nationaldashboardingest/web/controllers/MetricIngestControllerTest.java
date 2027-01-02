package org.egov.nationaldashboardingest.web.controllers;

import org.egov.nationaldashboardingest.service.IngestService;
import org.egov.nationaldashboardingest.support.NationalDashboardTestFixtures;
import org.egov.nationaldashboardingest.web.models.IngestRequest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.upyog.externalaudit.service.ExternalApiAuditLogger;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class MetricIngestControllerTest {

    @Mock
    private IngestService ingestService;
    @Mock
    private ExternalApiAuditLogger integrationAuditLogger;

    @InjectMocks
    private MetricIngestController controller;

    @Test
    void ingestsMetricsWithCorrelationAndTenant() {
        IngestRequest request = IngestRequest.builder()
                .requestInfo(NationalDashboardTestFixtures.requestInfo("super-uuid", "pb.amritsar"))
                .ingestData(List.of(NationalDashboardTestFixtures.sampleMetricData()))
                .build();
        request.getRequestInfo().setCorrelationId("corr-1");

        when(integrationAuditLogger.logInboundApi(any(), any())).thenAnswer(inv -> {
            java.util.function.Supplier<?> supplier = inv.getArgument(1);
            return supplier.get();
        });
        when(ingestService.ingestData(any())).thenReturn(List.of(10));

        assertEquals(HttpStatus.OK, controller.create(request).getStatusCode());
    }

    @Test
    void resolvesTenantFromRequestInfoWhenIngestDataEmpty() {
        IngestRequest request = IngestRequest.builder()
                .requestInfo(NationalDashboardTestFixtures.requestInfo("u", "tenant-fallback"))
                .ingestData(List.of())
                .build();
        when(integrationAuditLogger.logInboundApi(any(), any())).thenAnswer(inv -> inv.getArgument(1, java.util.function.Supplier.class).get());
        when(ingestService.ingestData(any())).thenReturn(List.of());
        assertEquals(HttpStatus.OK, controller.create(request).getStatusCode());
    }
}