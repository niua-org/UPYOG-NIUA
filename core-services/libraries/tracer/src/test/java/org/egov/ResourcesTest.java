package org.egov;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class ResourcesTest {

    private final Resources resources = new Resources();

    @Test
    void loadsJsonFixture() {
        String content = resources.getFileContents("requestBodyWithCorrelationIdPresentInRequestInfo.json");
        assertTrue(content.contains("correlationId"));
    }

    @Test
    void missingFileThrows() {
        assertThrows(IllegalArgumentException.class, () -> resources.getFileContents("missing.json"));
    }
}