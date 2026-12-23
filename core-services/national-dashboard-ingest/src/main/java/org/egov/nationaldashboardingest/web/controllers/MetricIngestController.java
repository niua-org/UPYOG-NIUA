package org.egov.nationaldashboardingest.web.controllers;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.egov.common.contract.response.ResponseInfo;
import org.egov.nationaldashboardingest.service.IngestService;
import org.egov.nationaldashboardingest.utils.ResponseInfoFactory;
import org.egov.nationaldashboardingest.web.models.IngestRequest;
import org.egov.nationaldashboardingest.web.models.IngestResponse;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.upyog.externalaudit.constants.ExternalApiAuditConstants;
import org.upyog.externalaudit.model.ExternalApiAuditDetail;
import org.upyog.externalaudit.service.ExternalApiAuditLogger;

import java.util.List;

@Slf4j
@RestController
@RequestMapping("/metric")
@RequiredArgsConstructor
public class MetricIngestController {

    private final IngestService ingestService;
    private final ExternalApiAuditLogger integrationAuditLogger;

    @PostMapping("/_ingest")
    public ResponseEntity<IngestResponse> create(@RequestBody @Valid IngestRequest ingestRequest) {
        return integrationAuditLogger.logInboundApi(
                ExternalApiAuditDetail.builder()
                        .originatingCorrelationId(resolveCorrelationId(ingestRequest))
                        .tenantId(resolveTenantId(ingestRequest))
                        .externalApiName(ExternalApiAuditConstants.API_NATIONAL_DASHBOARD_METRIC_INGEST)
                        .requestPayload(ingestRequest)
                        .endpoint("/national-dashboard/metric/_ingest")
                        .method("POST")
                        .build(),
                () -> {
                    log.info("Received request: {}", ingestRequest.getIngestData());
                    List<Integer> responseHash = ingestService.ingestData(ingestRequest);
                    ResponseInfo responseInfo = ResponseInfoFactory.createResponseInfoFromRequestInfo(
                            ingestRequest.getRequestInfo(), true);
                    IngestResponse response = IngestResponse.builder()
                            .responseInfo(responseInfo)
                            .responseHash(responseHash)
                            .build();
                    return new ResponseEntity<>(response, HttpStatus.OK);
                });
    }

    private String resolveCorrelationId(IngestRequest ingestRequest) {
        if (ingestRequest.getRequestInfo() != null
                && ingestRequest.getRequestInfo().getCorrelationId() != null
                && !ingestRequest.getRequestInfo().getCorrelationId().isBlank()) {
            return ingestRequest.getRequestInfo().getCorrelationId();
        }
        return null;
    }

    private String resolveTenantId(IngestRequest ingestRequest) {
        if (ingestRequest.getIngestData() != null && !ingestRequest.getIngestData().isEmpty()) {
            return ingestRequest.getIngestData().get(0).getUlb();
        }
        if (ingestRequest.getRequestInfo() != null
                && ingestRequest.getRequestInfo().getUserInfo() != null
                && ingestRequest.getRequestInfo().getUserInfo().getTenantId() != null) {
            return ingestRequest.getRequestInfo().getUserInfo().getTenantId();
        }
        return null;
    }
}