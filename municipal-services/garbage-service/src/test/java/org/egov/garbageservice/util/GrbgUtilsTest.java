package org.egov.garbageservice.util;

import org.egov.garbageservice.web.models.garbage.AuditDetails;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class GrbgUtilsTest {

    @Test
    void getAuditDetails_whenCreate_populatesCreatedAndModified() {
        AuditDetails audit = GrbgUtils.getAuditDetails("user-1", true);

        assertThat(audit.getCreatedBy()).isEqualTo("user-1");
        assertThat(audit.getLastModifiedBy()).isEqualTo("user-1");
        assertThat(audit.getCreatedTime()).isNotNull();
    }
}
