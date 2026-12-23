package org.egov.core.smoke.support;

import com.github.tomakehurst.wiremock.junit5.WireMockRuntimeInfo;
import com.github.tomakehurst.wiremock.junit5.WireMockTest;
import io.restassured.builder.RequestSpecBuilder;
import io.restassured.filter.FilterContext;
import io.restassured.response.Response;
import io.restassured.specification.FilterableRequestSpecification;
import io.restassured.specification.FilterableResponseSpecification;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.get;
import static com.github.tomakehurst.wiremock.client.WireMock.stubFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo;
import static io.restassured.RestAssured.given;
import static org.assertj.core.api.Assertions.assertThat;

@WireMockTest
class RequestSpecFactoryTest {

    @Test
    void maskRedactsSecrets() {
        assertThat(RequestSpecFactory.mask(null)).isEmpty();
        assertThat(RequestSpecFactory.mask("  ")).isEmpty();
        String masked = RequestSpecFactory.mask("Authorization: Bearer secret token password=abc");
        assertThat(masked).contains("***");
        assertThat(masked).doesNotContain("secret");
    }

    @Test
    void correlationIdStartsWithSmokePrefix() {
        assertThat(RequestSpecFactory.correlationId()).startsWith("smoke-");
    }

    @Test
    void failureFilterSkipsSuccessfulResponses(WireMockRuntimeInfo wm) {
        stubFor(get(urlEqualTo("/ok")).willReturn(aResponse().withStatus(200).withBody("UP")));
        SmokeConfig config = minimalConfig(wm.getHttpBaseUrl());
        PrintStream original = System.err;
        ByteArrayOutputStream capture = new ByteArrayOutputStream();
        System.setErr(new PrintStream(capture, true, StandardCharsets.UTF_8));
        try {
            given().spec(RequestSpecFactory.spec(config)).get("/ok");
        } finally {
            System.setErr(original);
            clearMinimalProps();
        }
        assertThat(capture.toString(StandardCharsets.UTF_8)).isEmpty();
    }

    @Test
    void failureFilterHandlesNullResponseBody() {
        Response response = Mockito.mock(Response.class);
        Mockito.when(response.getStatusCode()).thenReturn(500);
        Mockito.when(response.getBody()).thenReturn(null);

        FilterableRequestSpecification request = Mockito.mock(FilterableRequestSpecification.class);
        FilterableResponseSpecification responseSpec = Mockito.mock(FilterableResponseSpecification.class);
        FilterContext context = Mockito.mock(FilterContext.class);
        Mockito.when(context.next(request, responseSpec)).thenReturn(response);
        Mockito.when(request.getHeaders()).thenReturn(new io.restassured.http.Headers());
        Mockito.when(request.getMethod()).thenReturn("GET");
        Mockito.when(request.getURI()).thenReturn("http://example/fail");

        PrintStream original = System.err;
        ByteArrayOutputStream capture = new ByteArrayOutputStream();
        System.setErr(new PrintStream(capture, true, StandardCharsets.UTF_8));
        try {
            new RequestSpecFactory.FailureLogFilter().filter(request, responseSpec, context);
        } finally {
            System.setErr(original);
        }
        assertThat(capture.toString(StandardCharsets.UTF_8)).contains("SMOKE_HTTP_FAILURE");
    }

    @Test
    void failureFilterTruncatesLargeBodies(WireMockRuntimeInfo wm) {
        String payload = "x".repeat(500);
        stubFor(get(urlEqualTo("/big")).willReturn(aResponse().withStatus(500).withBody(payload)));
        PrintStream original = System.err;
        ByteArrayOutputStream capture = new ByteArrayOutputStream();
        System.setErr(new PrintStream(capture, true, StandardCharsets.UTF_8));
        try {
            given()
                    .spec(new RequestSpecBuilder()
                            .setBaseUri(wm.getHttpBaseUrl())
                            .addFilter(new RequestSpecFactory.FailureLogFilter())
                            .build())
                    .get("/big");
        } finally {
            System.setErr(original);
        }
        String logged = capture.toString(StandardCharsets.UTF_8);
        assertThat(logged).contains("...");
        assertThat(logged.length()).isLessThan(payload.length());
    }

    @Test
    void failureFilterLogs4xxResponses(WireMockRuntimeInfo wm) {
        stubFor(get(urlEqualTo("/fail")).willReturn(
                aResponse().withStatus(502).withBody("{\"password\":\"leak\"}")));

        SmokeConfig config = minimalConfig(wm.getHttpBaseUrl());
        PrintStream original = System.err;
        ByteArrayOutputStream capture = new ByteArrayOutputStream();
        System.setErr(new PrintStream(capture, true, StandardCharsets.UTF_8));
        try {
            given().spec(RequestSpecFactory.spec(config)).get("/fail");
        } finally {
            System.setErr(original);
            clearMinimalProps();
        }
        String logged = capture.toString(StandardCharsets.UTF_8);
        assertThat(logged).contains("SMOKE_HTTP_FAILURE");
        assertThat(logged).contains("502");
        assertThat(logged).doesNotContain("leak");
        assertThat(logged).contains("***");
    }

    private static SmokeConfig minimalConfig(String baseUrl) {
        System.setProperty("ENVIRONMENT", "dev");
        System.setProperty("BASE_URL", baseUrl);
        System.setProperty("SMOKE_TENANT_ID", "t");
        System.setProperty("SMOKE_TOKEN", "token");
        return SmokeConfig.load();
    }

    private static void clearMinimalProps() {
        System.clearProperty("ENVIRONMENT");
        System.clearProperty("BASE_URL");
        System.clearProperty("SMOKE_TENANT_ID");
        System.clearProperty("SMOKE_TOKEN");
    }
}