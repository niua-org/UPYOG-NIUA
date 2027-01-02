package org.egov.core.smoke.support;

import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class SmokeConfigTest {

    @Test
    void nonBlankRejectsNullAndWhitespace() {
        assertThat(SmokeConfig.nonBlank(null)).isFalse();
        assertThat(SmokeConfig.nonBlank(" ")).isFalse();
        assertThat(SmokeConfig.nonBlank("v")).isTrue();
    }

    @Test
    void missingRequiredDetectsNullAndBlank() {
        assertThat(SmokeConfig.missingRequired(null)).isTrue();
        assertThat(SmokeConfig.missingRequired("")).isTrue();
        assertThat(SmokeConfig.missingRequired("   ")).isTrue();
        assertThat(SmokeConfig.missingRequired("dev")).isFalse();
    }

    @Test
    void expectedVersionOrNullKeepsNonBlankValues() {
        Map<String, String> env = baseEnv();
        env.put("EXPECTED_VERSION", "1.2.3");
        assertThat(SmokeConfig.expectedVersionOrNull(reader(env, Map.of()))).isEqualTo("1.2.3");
        env.put("EXPECTED_VERSION", "  ");
        assertThat(SmokeConfig.expectedVersionOrNull(reader(env, Map.of()))).isNull();
    }

    @Test
    void serviceFilterFallsBackToPropertyAndAll() {
        Map<String, String> env = baseEnv();
        assertThat(SmokeConfig.serviceFilter(reader(env, Map.of("service", "idgen")))).isEqualTo("idgen");
        env.put("SERVICE", "user");
        assertThat(SmokeConfig.serviceFilter(reader(env, Map.of()))).isEqualTo("user");
        assertThat(SmokeConfig.serviceFilter(reader(baseEnv(), Map.of()))).isEqualTo(SmokeConfig.ALL_SERVICES);
    }

    @Test
    void loadFromReaderWithStaticToken() {
        Map<String, String> env = baseEnv();
        env.put("SMOKE_TOKEN", "static-token");
        env.put("EXPECTED_VERSION", "2.9.0");
        EnvReader reader = reader(env, Map.of("service", "egov-user"));

        SmokeConfig config = SmokeConfig.load(reader);
        assertThat(config.environment()).isEqualTo("dev");
        assertThat(config.baseUrl()).isEqualTo("https://gateway.example");
        assertThat(config.hasStaticToken()).isTrue();
        assertThat(config.expectedVersion()).contains("2.9.0");
        assertThat(config.service()).isEqualTo("egov-user");
        assertThat(config.matchesService("egov-user")).isTrue();
        assertThat(config.matchesService("other")).isFalse();
        assertThat(config.password()).isEmpty();
        assertThat(config.user()).isEmpty();
        assertThat(config.expectedVersion()).contains("2.9.0");
    }

    @Test
    void loadWithPasswordCredentials() {
        Map<String, String> env = baseEnv();
        env.put("SMOKE_USER", "u");
        env.put("SMOKE_PASSWORD", "p");
        SmokeConfig config = SmokeConfig.load(reader(env, Map.of()));
        assertThat(config.hasStaticToken()).isFalse();
        assertThat(config.user()).contains("u");
        assertThat(config.password()).contains("p");
        assertThat(config.matchesService("any")).isTrue();
    }

    @Test
    void rejectsMissingRequiredVariable() {
        assertThatThrownBy(() -> loadEnv(Map.of(), Map.of()))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("ENVIRONMENT");
    }

    @Test
    void rejectsMissingCredentials() {
        assertThatThrownBy(SmokeConfigTest::loadEnvWithoutCredentials)
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("credentials");
    }

    @Test
    void normalizeServiceDefaultsToAll() {
        assertThat(SmokeConfig.normalizeService(null)).isEqualTo(SmokeConfig.ALL_SERVICES);
        assertThat(SmokeConfig.normalizeService("  ")).isEqualTo(SmokeConfig.ALL_SERVICES);
        assertThat(SmokeConfig.normalizeService("Egov-User")).isEqualTo("egov-user");
    }

    @Test
    void ignoresBlankExpectedVersionAndService() {
        Map<String, String> env = baseEnv();
        env.put("SMOKE_TOKEN", "tok");
        env.put("EXPECTED_VERSION", "   ");
        env.put("SERVICE", "   ");
        SmokeConfig config = SmokeConfig.load(reader(env, Map.of()));
        assertThat(config.expectedVersion()).isEmpty();
        assertThat(config.service()).isEqualTo(SmokeConfig.ALL_SERVICES);
    }

    @Test
    void rejectsBlankRequiredValues() {
        Map<String, String> env = baseEnv();
        env.put("ENVIRONMENT", "   ");
        assertThatThrownBy(() -> loadEnv(env, Map.of()))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("ENVIRONMENT");
    }

    @Test
    void rejectsPasswordWhenUserMissing() {
        Map<String, String> env = baseEnv();
        env.put("SMOKE_PASSWORD", "only-password");
        assertThatThrownBy(() -> loadEnv(env, Map.of()))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("credentials");
    }

    @Test
    void rejectsUserWhenPasswordMissing() {
        Map<String, String> env = baseEnv();
        env.put("SMOKE_USER", "only-user");
        assertThatThrownBy(() -> loadEnv(env, Map.of()))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("credentials");
    }

    @Test
    void expectedVersionFiltersBlankStoredValue() throws Exception {
        Map<String, String> env = baseEnv();
        env.put("SMOKE_TOKEN", "tok");
        SmokeConfig config = SmokeConfig.load(reader(env, Map.of()));
        var field = SmokeConfig.class.getDeclaredField("expectedVersion");
        field.setAccessible(true);
        field.set(config, "   ");
        assertThat(config.expectedVersion()).isEmpty();
    }

    @Test
    void serviceFilterUsesExplicitServiceName() {
        Map<String, String> env = baseEnv();
        env.put("SMOKE_TOKEN", "tok");
        env.put("SERVICE", "egov-user");
        SmokeConfig config = SmokeConfig.load(reader(env, Map.of()));
        assertThat(config.service()).isEqualTo("egov-user");
        assertThat(config.matchesService("egov-user")).isTrue();
    }

    @Test
    void resolvesServiceFromPropertyWhenEnvAbsent() {
        Map<String, String> env = baseEnv();
        env.put("SMOKE_TOKEN", "tok");
        SmokeConfig config = SmokeConfig.load(reader(env, Map.of("service", "mdms-v2")));
        assertThat(config.service()).isEqualTo("mdms-v2");
    }

    @Test
    void resolvesExpectedVersionFromProperties() {
        Map<String, String> env = baseEnv();
        env.put("SMOKE_TOKEN", "tok");
        SmokeConfig config = SmokeConfig.load(reader(env, Map.of("EXPECTED_VERSION", "3.0.1")));
        assertThat(config.expectedVersion()).contains("3.0.1");
    }

    @Test
    void rejectsEmptyRequiredVariable() {
        Map<String, String> env = baseEnv();
        env.put("ENVIRONMENT", "");
        assertThatThrownBy(() -> loadEnv(env, Map.of()))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("ENVIRONMENT");
    }

    @Test
    void trimsRequiredValues() {
        Map<String, String> env = baseEnv();
        env.put("ENVIRONMENT", "  dev  ");
        env.put("SMOKE_TOKEN", "tok");
        SmokeConfig config = SmokeConfig.load(reader(env, Map.of()));
        assertThat(config.environment()).isEqualTo("dev");
    }

    @Test
    void treatsEmptyExpectedVersionAsAbsent() {
        Map<String, String> env = baseEnv();
        env.put("SMOKE_TOKEN", "tok");
        env.put("EXPECTED_VERSION", "");
        SmokeConfig config = SmokeConfig.load(reader(env, Map.of()));
        assertThat(config.expectedVersion()).isEmpty();
    }

    @Test
    void treatsEmptyServiceAsAll() {
        Map<String, String> env = baseEnv();
        env.put("SMOKE_TOKEN", "tok");
        env.put("SERVICE", "");
        SmokeConfig config = SmokeConfig.load(reader(env, Map.of()));
        assertThat(config.service()).isEqualTo(SmokeConfig.ALL_SERVICES);
    }

    @Test
    void stripsMultipleTrailingSlashesFromBaseUrl() {
        Map<String, String> env = baseEnv();
        env.put("BASE_URL", "https://gateway.example///");
        env.put("SMOKE_TOKEN", "tok");
        SmokeConfig config = SmokeConfig.load(reader(env, Map.of()));
        assertThat(config.baseUrl()).isEqualTo("https://gateway.example");
    }

    @Test
    void loadUsesSystemReaderForProductionEntryPoint() {
        System.setProperty("ENVIRONMENT", "dev");
        System.setProperty("BASE_URL", "https://host");
        System.setProperty("SMOKE_TENANT_ID", "t1");
        System.setProperty("SMOKE_TOKEN", "tok");
        try {
            assertThat(SmokeConfig.load().tenantId()).isEqualTo("t1");
        } finally {
            System.clearProperty("ENVIRONMENT");
            System.clearProperty("BASE_URL");
            System.clearProperty("SMOKE_TENANT_ID");
            System.clearProperty("SMOKE_TOKEN");
        }
    }

    private static Map<String, String> baseEnv() {
        Map<String, String> env = new HashMap<>();
        env.put("ENVIRONMENT", "dev");
        env.put("BASE_URL", "https://gateway.example/");
        env.put("SMOKE_TENANT_ID", "pb.amritsar");
        return env;
    }

    private static EnvReader reader(Map<String, String> env, Map<String, String> props) {
        return new EnvReader(env::get, props::get);
    }

    private static void loadEnv(Map<String, String> env, Map<String, String> props) {
        SmokeConfig.load(reader(env, props));
    }

    private static void loadEnvWithoutCredentials() {
        loadEnv(baseEnv(), Map.of());
    }
}