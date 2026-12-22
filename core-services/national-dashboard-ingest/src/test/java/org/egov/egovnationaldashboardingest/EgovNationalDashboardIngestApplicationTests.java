package org.egov.egovnationaldashboardingest;

import org.egov.nationaldashboardingest.NationalDashboardIngestApplication;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;

/**
 * Replaces the former full-stack {@code @SpringBootTest} context load with an offline smoke that does
 * not require Kafka, Postgres, or Elasticsearch on the developer machine.
 */
class EgovNationalDashboardIngestApplicationTests {

    @Test
    void offlineTlsBootstrapDoesNotRequireInfrastructure() {
        assertDoesNotThrow(NationalDashboardIngestApplication::trustSelfSignedSSL);
    }
}