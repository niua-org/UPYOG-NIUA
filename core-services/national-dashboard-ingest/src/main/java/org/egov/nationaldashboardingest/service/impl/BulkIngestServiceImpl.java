package org.egov.nationaldashboardingest.service.impl;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.egov.nationaldashboardingest.config.ApplicationProperties;
import org.egov.nationaldashboardingest.producer.Producer;
import org.egov.nationaldashboardingest.service.BulkIngestService;
import org.egov.nationaldashboardingest.utils.BulkIngestConstants;
import org.egov.nationaldashboardingest.web.models.BulkIngestInitRequest;
import org.egov.tracer.model.CustomException;
import org.springframework.stereotype.Service;

@Slf4j
@Service
@RequiredArgsConstructor
public class BulkIngestServiceImpl implements BulkIngestService {

    private final Producer producer;
    private final ApplicationProperties applicationProperties;

    @Override
    public Integer init(BulkIngestInitRequest bulkIngestInitRequest) {
        if (!isInitRequestValid(bulkIngestInitRequest)) {
            throw new CustomException(
                    BulkIngestConstants.ERR_CODE_INVALID_INIT_REQUEST,
                    BulkIngestConstants.MSG_INVALID_INIT_REQUEST);
        }

        try {
            producer.push(
                    applicationProperties.getBulkIngestTopic(),
                    bulkIngestInitRequest.getDetails().getFileName(),
                    bulkIngestInitRequest.getDetails());
            return BulkIngestConstants.STATUS_CODE_SUCCESS;
        } catch (CustomException e) {
            log.error("Error in bulk ingest init", e);
            if (BulkIngestConstants.ERR_CODE_DUPLICATE_FILE.equalsIgnoreCase(e.getCode())
                    || BulkIngestConstants.ERR_CODE_ALREADY_EXISTS.equalsIgnoreCase(e.getCode())) {
                return BulkIngestConstants.STATUS_CODE_ALREADY_PRESENT;
            }
            return BulkIngestConstants.STATUS_CODE_FAILED;
        } catch (Exception e) {
            log.error("Error in bulk ingest init", e);
            return BulkIngestConstants.STATUS_CODE_FAILED;
        }
    }

    private boolean isInitRequestValid(BulkIngestInitRequest bulkIngestInitRequest) {
        if (bulkIngestInitRequest == null || bulkIngestInitRequest.getDetails() == null) {
            return false;
        }
        if (StringUtils.isBlank(bulkIngestInitRequest.getDetails().getFileName())) {
            return false;
        }
        return !StringUtils.isBlank(bulkIngestInitRequest.getDetails().getStateCode());
    }
}