package org.egov.core.smoke.support;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class TenantContextTest {

    @Test
    void exposesSmokeAndIsolationTenants() {
        SmokeConfig config = minimalConfig("pb.smoke");
        TenantContext ctx = TenantContext.from(config);
        assertThat(ctx.smokeTenant()).isEqualTo("pb.smoke");
        assertThat(TenantContext.OTHER_TENANT_ID).isEqualTo("SMOKE_ISOLATION");
        assertThat(TenantContext.OTHER_TENANT_ID).isNotEqualTo(ctx.smokeTenant());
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