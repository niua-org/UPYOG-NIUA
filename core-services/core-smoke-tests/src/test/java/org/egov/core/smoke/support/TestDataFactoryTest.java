package org.egov.core.smoke.support;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class TestDataFactoryTest {

    @Test
    void markerUsesSmokePrefixOnConfiguredTenant() {
        SmokeConfig config = minimalConfig("pb.demo");
        TestDataFactory factory = TestDataFactory.from(config);
        assertThat(factory.tenantId()).isEqualTo("pb.demo");
        assertThat(factory.marker()).startsWith("SMOKE_");
    }

    private static SmokeConfig minimalConfig(String tenant) {
        System.setProperty("ENVIRONMENT", "dev");
        System.setProperty("BASE_URL", "https://example");
        System.setProperty("SMOKE_TENANT_ID", tenant);
        System.setProperty("SMOKE_TOKEN", "t");
        try {
            return SmokeConfig.load();
        } finally {
            System.clearProperty("ENVIRONMENT");
            System.clearProperty("BASE_URL");
            System.clearProperty("SMOKE_TENANT_ID");
            System.clearProperty("SMOKE_TOKEN");
        }
    }
}