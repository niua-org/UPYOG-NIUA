package org.egov.core.smoke.support;

import java.util.Locale;
import java.util.Optional;

/**
 * Environment-only configuration. No URLs or secrets are compiled into this class.
 * Required: ENVIRONMENT, BASE_URL, SMOKE_TENANT_ID, and either SMOKE_TOKEN or
 * SMOKE_USER + SMOKE_PASSWORD. Optional: EXPECTED_VERSION, SERVICE (default all).
 */
public final class SmokeConfig {

    public static final String ALL_SERVICES = "all";

    private final String environment;
    private final String baseUrl;
    private final String tenantId;
    private final String token;
    private final String user;
    private final String password;
    private final String expectedVersion;
    private final String service;

    private SmokeConfig(
            String environment,
            String baseUrl,
            String tenantId,
            String token,
            String user,
            String password,
            String expectedVersion,
            String service) {
        this.environment = environment;
        this.baseUrl = baseUrl;
        this.tenantId = tenantId;
        this.token = token;
        this.user = user;
        this.password = password;
        this.expectedVersion = expectedVersion;
        this.service = service;
    }

    public static SmokeConfig load() {
        return load(EnvReader.system());
    }

    static SmokeConfig load(EnvReader env) {
        String environment = required(env, "ENVIRONMENT");
        String baseUrl = stripTrailingSlash(required(env, "BASE_URL"));
        String tenantId = required(env, "SMOKE_TENANT_ID");
        String token = env.optional("SMOKE_TOKEN").orElse("");
        String user = env.optional("SMOKE_USER").orElse("");
        String password = env.optional("SMOKE_PASSWORD").orElse("");
        if (token.isBlank() && (user.isBlank() || password.isBlank())) {
            throw new IllegalStateException(
                    "Missing credentials: set SMOKE_TOKEN, or both SMOKE_USER and SMOKE_PASSWORD");
        }
        String expectedVersion = expectedVersionOrNull(env);
        String service = serviceFilter(env);
        return new SmokeConfig(environment, baseUrl, tenantId, token, user, password, expectedVersion, service);
    }

    public String environment() {
        return environment;
    }

    public String baseUrl() {
        return baseUrl;
    }

    public String tenantId() {
        return tenantId;
    }

    public Optional<String> token() {
        return token.isBlank() ? Optional.empty() : Optional.of(token);
    }

    public Optional<String> user() {
        return user.isBlank() ? Optional.empty() : Optional.of(user);
    }

    public Optional<String> password() {
        return password.isBlank() ? Optional.empty() : Optional.of(password);
    }

    public boolean hasStaticToken() {
        return token().isPresent();
    }

    public Optional<String> expectedVersion() {
        return Optional.ofNullable(expectedVersion).filter(v -> !v.isBlank());
    }

    public String service() {
        return service;
    }

    public boolean matchesService(String serviceName) {
        return ALL_SERVICES.equalsIgnoreCase(service) || service.equalsIgnoreCase(serviceName);
    }

    static String expectedVersionOrNull(EnvReader env) {
        return env.optional("EXPECTED_VERSION").filter(SmokeConfig::nonBlank).orElse(null);
    }

    static String serviceFilter(EnvReader env) {
        return env.optional("SERVICE")
                .or(() -> env.optionalProperty("service"))
                .filter(SmokeConfig::nonBlank)
                .orElse(ALL_SERVICES);
    }

    static boolean nonBlank(String value) {
        return value != null && !value.isBlank();
    }

    static String required(EnvReader env, String name) {
        String value = env.read(name);
        if (missingRequired(value)) {
            throw new IllegalStateException("Missing required environment variable: " + name);
        }
        return value.trim();
    }

    static boolean missingRequired(String value) {
        return value == null || value.isBlank();
    }

    private static String stripTrailingSlash(String url) {
        String trimmed = url.trim();
        while (trimmed.endsWith("/")) {
            trimmed = trimmed.substring(0, trimmed.length() - 1);
        }
        return trimmed;
    }

    public static String normalizeService(String raw) {
        if (raw == null || raw.isBlank()) {
            return ALL_SERVICES;
        }
        return raw.trim().toLowerCase(Locale.ROOT);
    }
}