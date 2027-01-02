package org.egov.nationaldashboardingest.web.models;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

import static org.junit.jupiter.api.Assertions.assertEquals;

class BulkIngestStatusTest {

    @Test
    void fromCode_resolvesKnownStatuses() {
        assertEquals(BulkIngestStatus.SUCCESS, BulkIngestStatus.fromCode(BulkIngestStatus.SUCCESS.getCode()));
        assertEquals(BulkIngestStatus.ALREADY_PRESENT, BulkIngestStatus.fromCode(BulkIngestStatus.ALREADY_PRESENT.getCode()));
        assertEquals(BulkIngestStatus.FAILED, BulkIngestStatus.fromCode(BulkIngestStatus.FAILED.getCode()));
    }

    @Test
    void fromCode_defaultsToFailedForUnknownCode() {
        BulkIngestStatus resolved = BulkIngestStatus.fromCode(-99);
        assertEquals(BulkIngestStatus.FAILED, resolved);
        assertEquals(HttpStatus.INTERNAL_SERVER_ERROR, resolved.getHttpStatus());
    }

    @Test
    void enumValuesExposeMetadata() {
        for (BulkIngestStatus status : BulkIngestStatus.values()) {
            assertEquals(status.getCode(), BulkIngestStatus.fromCode(status.getCode()).getCode());
            assertEquals(status.getStatus(), BulkIngestStatus.fromCode(status.getCode()).getStatus());
            assertEquals(status.getMessage(), BulkIngestStatus.fromCode(status.getCode()).getMessage());
        }
    }
}