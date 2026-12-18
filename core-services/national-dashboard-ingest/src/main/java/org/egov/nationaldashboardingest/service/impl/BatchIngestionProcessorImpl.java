package org.egov.nationaldashboardingest.service.impl;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.egov.common.contract.request.RequestInfo;
import org.egov.common.contract.request.User;
import org.egov.common.contract.response.ResponseInfo;
import org.egov.nationaldashboardingest.config.ApplicationProperties;
import org.egov.nationaldashboardingest.service.BatchIngestionProcessor;
import org.egov.nationaldashboardingest.service.IngestService;
import org.egov.nationaldashboardingest.utils.ResponseInfoFactory;
import org.egov.nationaldashboardingest.web.models.Data;
import org.egov.nationaldashboardingest.web.models.IngestRequest;
import org.egov.nationaldashboardingest.web.models.IngestResponse;
import org.egov.nationaldashboardingest.web.models.IngestRowData;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;
import org.upyog.externalaudit.constants.ExternalApiAuditConstants;
import org.upyog.externalaudit.model.ExternalApiAuditDetail;
import org.upyog.externalaudit.service.ExternalApiAuditLogger;

import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class BatchIngestionProcessorImpl implements BatchIngestionProcessor {

    private final IngestService ingestService;
    private final ExternalApiAuditLogger integrationAuditLogger;
    private final ApplicationProperties applicationProperties;

    @Override
    public void processBatchWithFallback(List<IngestRowData> batchRowList, RequestInfo defaultRequestInfo,
            List<Map<String, Object>> failedDatesList) {
        if (batchRowList == null || batchRowList.isEmpty()) {
            return;
        }

        for (IngestRowData rowData : batchRowList) {
            if (rowData == null || rowData.getData() == null) {
                continue;
            }

            Data singleData = rowData.getData();
            String tenantId = singleData.getUlb() != null ? singleData.getUlb() : singleData.getState();
            RequestInfo effectiveRequestInfo = resolveEffectiveRequestInfo(rowData, defaultRequestInfo, tenantId);

            IngestRequest singleRequest = IngestRequest.builder()
                    .requestInfo(effectiveRequestInfo)
                    .ingestData(List.of(singleData))
                    .build();

            String rowCorrelationId = UUID.randomUUID().toString();

            try {
                integrationAuditLogger.logInboundApi(
                        ExternalApiAuditDetail.builder()
                                .originatingCorrelationId(rowCorrelationId)
                                .tenantId(tenantId)
                                .externalApiName(ExternalApiAuditConstants.API_NATIONAL_DASHBOARD_METRIC_INGEST)
                                .requestPayload(singleRequest)
                                .endpoint("/national-dashboard/bulk/v1/_init")
                                .method("POST")
                                .build(),
                        () -> {
                            List<Integer> responseHash = ingestService.ingestData(singleRequest);
                            ResponseInfo responseInfo = ResponseInfoFactory.createResponseInfoFromRequestInfo(
                                    singleRequest.getRequestInfo(), true);
                            IngestResponse response = IngestResponse.builder()
                                    .responseInfo(responseInfo)
                                    .responseHash(responseHash)
                                    .build();
                            return new ResponseEntity<>(response, HttpStatus.OK);
                        });
                log.info("Successfully ingested and audited row for date: {}, ulb: {}", singleData.getDate(),
                        singleData.getUlb());
            } catch (Exception singleException) {
                log.error("Failed to ingest row for date: {}, ulb: {}, error: {}",
                        singleData.getDate(), singleData.getUlb(), singleException.getMessage());

                Map<String, Object> failedRecord = new HashMap<>();
                failedRecord.put("date", singleData.getDate());
                failedRecord.put("ulb", singleData.getUlb());
                failedRecord.put("module", singleData.getModule());
                failedRecord.put("region", singleData.getRegion());
                failedRecord.put("state", singleData.getState());
                failedRecord.put("error", singleException.getMessage());

                failedDatesList.add(failedRecord);
            }
        }
    }

    private RequestInfo resolveEffectiveRequestInfo(IngestRowData rowData, RequestInfo defaultRequestInfo,
            String tenantId) {
        if (rowData.getRequestInfo() != null) {
            return rowData.getRequestInfo();
        }
        if (defaultRequestInfo != null) {
            return defaultRequestInfo;
        }
        return createFallbackSystemRequestInfo(tenantId);
    }

    private RequestInfo createFallbackSystemRequestInfo(String tenantId) {
        String systemUuid = "b3177c56-a9f2-4b59-a00c-9e9c38b5f28f";
        if (applicationProperties.getNationalDashboardUser() != null
                && applicationProperties.getNationalDashboardUser().containsKey("SUPERUUID")) {
            systemUuid = applicationProperties.getNationalDashboardUser().get("SUPERUUID");
        }

        User userInfo = User.builder()
                .uuid(systemUuid)
                .tenantId(tenantId)
                .roles(Collections.emptyList())
                .build();

        return RequestInfo.builder()
                .apiId("national-dashboard-ingest-bulk")
                .ver("1.0")
                .ts(System.currentTimeMillis())
                .msgId(UUID.randomUUID().toString())
                .userInfo(userInfo)
                .build();
    }
}