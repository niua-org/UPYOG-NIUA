package org.niua.smoke.upyogfamilyservice;

import io.restassured.response.Response;
import org.junit.jupiter.api.Test;
import org.niua.smoke.support.AbstractServiceSmokeTest;
import org.niua.smoke.support.ServiceDefinition;
import org.niua.smoke.support.ServiceRegistry;
import org.niua.smoke.support.SmokeConfig;
import org.niua.smoke.support.SmokeService;
import org.niua.smoke.support.TenantContext;

import java.util.Map;

import static io.restassured.RestAssured.given;
import static org.assertj.core.api.Assertions.assertThat;

@SmokeService("upyog-family-service")
public class UpyogFamilyServiceSmokeTest extends AbstractServiceSmokeTest {

    @Override
    protected ServiceDefinition serviceDefinition() {
        return ServiceRegistry.require("upyog-family-service");
    }

    /**
     * Live-stack probe: urban consent validate endpoint is reachable and rejects blank tokens with 4xx
     * (does not require a real OTP session).
     */
    @Test
    void urbanPropertyConsentValidate_blankToken_returns4xx() {
        String url = service.serviceUrl(SmokeConfig.baseUrl()) + "/v1/urban-property/consent/_validate";
        Response response = given()
                .spec(specFactory.authenticated(authToken, TenantContext.smokeTenant()))
                .body(Map.of(
                        "RequestInfo", Map.of(),
                        "propertyId", "SMOKE-PT-PLACEHOLDER",
                        "consentToken", ""))
                .post(url)
                .then()
                .extract()
                .response();
        assertThat(response.statusCode()).isBetween(400, 422);
    }
}