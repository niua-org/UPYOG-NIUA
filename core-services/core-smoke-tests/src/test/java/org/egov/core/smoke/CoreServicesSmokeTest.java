package org.egov.core.smoke;

import io.restassured.response.Response;
import io.restassured.specification.RequestSpecification;
import org.egov.core.smoke.support.AuthClient;
import org.egov.core.smoke.support.Polling;
import org.egov.core.smoke.support.RequestSpecFactory;
import org.egov.core.smoke.support.SmokeConfig;
import org.egov.core.smoke.support.TenantContext;
import org.egov.core.smoke.support.TestDataFactory;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.TestInstance;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

import java.util.stream.Stream;

import static io.restassured.RestAssured.given;
import static org.assertj.core.api.Assertions.assertThat;

/**
 * One parameterized smoke class for every catalog entry. Empty paths are skipped.
 * {@code -Dservice=} / {@code SERVICE} selects a name; {@code all} and {@code ALL} run every entry.
 */
@Tag("smoke")
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class CoreServicesSmokeTest {

    private static SmokeConfig config;
    private static RequestSpecification spec;

    @BeforeAll
    static void loadConfig() {
        config = SmokeConfig.load();
        spec = RequestSpecFactory.spec(config);
    }

    static Stream<ServiceDefinition> services() {
        return ServiceCatalog.loadFromClasspath().stream();
    }

    @ParameterizedTest(name = "{0} health")
    @MethodSource("services")
    @Tag("smoke")
    void healthIsUp(ServiceDefinition service) {
        selected(service);
        Assumptions.assumeTrue(service.has(service.healthPath()),
                "health path not confirmed in application.properties or application.yml");
        String url = SmokeUrlBuilder.endpoint(service.basePath(), service.healthPath());
        Polling.until(() -> healthResponseHealthy(url));
        Response health = given().spec(spec).get(url);
        assertThat(HealthCheck.healthy(health)).isTrue();
    }

    @ParameterizedTest(name = "{0} version")
    @MethodSource("services")
    @Tag("smoke")
    void versionMatchesWhenExpected(ServiceDefinition service) {
        selected(service);
        Assumptions.assumeTrue(config.expectedVersion().isPresent() && service.has(service.versionPath()),
                "version check skipped: EXPECTED_VERSION or versionPath is not set");
        String expected = config.expectedVersion().orElseThrow();
        Response response = given().spec(spec).get(SmokeUrlBuilder.endpoint(service.basePath(), service.versionPath()));
        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(response.asString()).contains(expected);
    }

    @ParameterizedTest(name = "{0} read")
    @MethodSource("services")
    @Tag("smoke")
    void coreRead(ServiceDefinition service) {
        selected(service);
        Assumptions.assumeTrue(service.has(service.readPath()),
                "read path not confirmed; skipped");
        Response response = given().spec(spec).get(SmokeUrlBuilder.endpoint(service.basePath(), service.readPath()));
        assertThat(response.statusCode()).isEqualTo(200);
    }

    @ParameterizedTest(name = "{0} write")
    @MethodSource("services")
    @Tag("smoke")
    void writeFlow(ServiceDefinition service) {
        selected(service);
        Assumptions.assumeTrue(service.has(service.writePath()),
                "write path not confirmed; create API was not taken from application config");
        TenantContext tenants = TenantContext.from(config);
        TestDataFactory data = TestDataFactory.from(config);
        assertThat(data.tenantId()).isEqualTo(tenants.smokeTenant());
        assertThat(data.marker()).startsWith("SMOKE_");
        String token = AuthClient.from(config).accessToken();
        Response response = given().spec(spec)
                .header("Auth-Token", token)
                .post(SmokeUrlBuilder.endpoint(service.basePath(), service.writePath()));
        assertThat(response.statusCode()).isBetween(200, 299);
    }

    @ParameterizedTest(name = "{0} auth")
    @MethodSource("services")
    @Tag("smoke")
    void unauthenticatedIsRejected(ServiceDefinition service) {
        selected(service);
        Assumptions.assumeTrue(service.has(service.authPath()),
                "auth path not confirmed; service enforcement was not taken from application config");
        Response response = given().spec(spec).get(SmokeUrlBuilder.endpoint(service.basePath(), service.authPath()));
        assertThat(response.statusCode()).isIn(401, 403);
    }

    @ParameterizedTest(name = "{0} tenant")
    @MethodSource("services")
    @Tag("smoke")
    void tenantIsolation(ServiceDefinition service) {
        selected(service);
        Assumptions.assumeTrue(service.has(service.tenantPath()),
                "tenant-scoped path not confirmed; isolation skipped");
        TenantContext tenants = TenantContext.from(config);
        assertThat(TenantContext.OTHER_TENANT_ID).isNotEqualTo(tenants.smokeTenant());
        String path = SmokeUrlBuilder.endpoint(service.basePath(), service.tenantPath());
        Response smoke = given().spec(spec).queryParam("tenantId", tenants.smokeTenant()).get(path);
        Response other = given().spec(spec).queryParam("tenantId", TenantContext.OTHER_TENANT_ID).get(path);
        assertThat(smoke.statusCode()).isEqualTo(200);
        assertThat(other.statusCode()).isEqualTo(200);
        assertThat(other.asString()).doesNotContain(tenants.smokeTenant());
    }

    private static void selected(ServiceDefinition service) {
        Assumptions.assumeTrue(config.matchesService(service.name()),
                "filtered by SERVICE/-Dservice=" + config.service());
    }

    private boolean healthResponseHealthy(String url) {
        return HealthCheck.healthy(given().spec(spec).get(url));
    }
}