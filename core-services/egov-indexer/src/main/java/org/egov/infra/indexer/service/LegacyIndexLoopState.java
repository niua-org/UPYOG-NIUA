package org.egov.infra.indexer.service;

import org.egov.infra.indexer.web.contract.LegacyIndexRequest;

import lombok.extern.slf4j.Slf4j;

@Slf4j
final class LegacyIndexLoopState {

    final Integer maxRecords;
    int offset;
    int count;
    int presentCount;
    final int size;
    boolean processDone;

    LegacyIndexLoopState(LegacyIndexRequest legacyIndexRequest, int defaultPageSize) {
        Integer startingOffset = legacyIndexRequest.getApiDetails().getPaginationDetails().getStartingOffset();
        this.offset = startingOffset == null ? 0 : startingOffset;
        this.count = this.offset;
        this.maxRecords = legacyIndexRequest.getApiDetails().getPaginationDetails().getMaxRecords();
        Integer configuredSize = legacyIndexRequest.getApiDetails().getPaginationDetails().getMaxPageSize();
        this.size = configuredSize != null ? configuredSize : defaultPageSize;
    }

    boolean isProcessDone() {
        return processDone;
    }

    void markCompleted() {
        processDone = true;
    }

    boolean shouldStopForMaxRecords() {
        if (maxRecords > 0 && presentCount >= maxRecords) {
            log.info("Stopping since maxRecords have been processed: ", maxRecords);
            markCompleted();
            return true;
        }
        return false;
    }

    void finalizeCountOnEmptyPage() {
        if (count > size) {
            count = (count - size) + presentCount;
        } else if (count == size) {
            count = presentCount;
        }
    }

    void advanceOffset() {
        offset += size;
    }
}