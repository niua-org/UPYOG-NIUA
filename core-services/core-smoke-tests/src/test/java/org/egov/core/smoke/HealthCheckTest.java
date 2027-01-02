package org.egov.core.smoke;

import com.github.tomakehurst.wiremock.junit5.WireMockRuntimeInfo;
import com.github.tomakehurst.wiremock.junit5.WireMockTest;
import io.restassured.response.Response;
import org.junit.jupiter.api.Test;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.get;
import static com.github.tomakehurst.wiremock.client.WireMock.stubFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo;
import static io.restassured.RestAssured.given;
import static org.assertj.core.api.Assertions.assertThat;

@WireMockTest
class HealthCheckTest {

    @Test
    void accepts200WithUpBody(WireMockRuntimeInfo wm) {
        stubFor(get(urlEqualTo("/health")).willReturn(aResponse().withStatus(200).withBody("{\"status\":\"UP\"}")));
        Response response = given().baseUri(wm.getHttpBaseUrl()).get("/health");
        assertThat(HealthCheck.healthy(response)).isTrue();
    }

    @Test
    void acceptsBlank200Body(WireMockRuntimeInfo wm) {
        stubFor(get(urlEqualTo("/ping")).willReturn(aResponse().withStatus(200)));
        Response response = given().baseUri(wm.getHttpBaseUrl()).get("/ping");
        assertThat(HealthCheck.healthy(response)).isTrue();
    }

    @Test
    void rejectsNon200(WireMockRuntimeInfo wm) {
        stubFor(get(urlEqualTo("/down")).willReturn(aResponse().withStatus(503).withBody("DOWN")));
        Response response = given().baseUri(wm.getHttpBaseUrl()).get("/down");
        assertThat(HealthCheck.healthy(response)).isFalse();
    }

    @Test
    void rejects200WithoutUpMarker(WireMockRuntimeInfo wm) {
        stubFor(get(urlEqualTo("/bad")).willReturn(aResponse().withStatus(200).withBody("DOWN")));
        Response response = given().baseUri(wm.getHttpBaseUrl()).get("/bad");
        assertThat(HealthCheck.healthy(response)).isFalse();
    }

    @Test
    void treatsNullBodyAsHealthyWhenStatusIs200() {
        Response response = org.mockito.Mockito.mock(Response.class);
        org.mockito.Mockito.when(response.statusCode()).thenReturn(200);
        org.mockito.Mockito.when(response.getBody()).thenReturn(null);
        assertThat(HealthCheck.healthy(response)).isTrue();
    }
}