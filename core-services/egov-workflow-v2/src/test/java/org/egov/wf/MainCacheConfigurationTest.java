package org.egov.wf;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.cache.CacheManager;
import org.springframework.test.util.ReflectionTestUtils;

class MainCacheConfigurationTest {

    @Test
    void cacheManagerRegistersWorkflowCaches() {
        Main application = new Main();
        ReflectionTestUtils.setField(application, "workflowExpiry", 5);

        CacheManager cacheManager = application.cacheManager();

        assertThat(cacheManager.getCache("businessService")).isNotNull();
        assertThat(cacheManager.getCache("roleTenantAndStatusesMapping")).isNotNull();
    }
}
