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
import java.nio.charset.StandardCharsets;
import java.util.logging.Handler;
import java.util.logging.Level;
import java.util.logging.LogRecord;
import java.util.logging.Logger;
import java.util.logging.SimpleFormatter;
import java.util.logging.StreamHandler;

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
        assertThat(RequestSpecFactory.mask("Authorization: Bearer secret token password=abc"))
                .contains("***")
                .doesNotContain("secret");
    }

    @Test
    void correlationIdStartsWithSmokePrefix() {
        assertThat(RequestSpecFactory.correlationId()).startsWith("smoke-");
    }

    @Test
    void failureFilterSkipsSuccessfulResponses(WireMockRuntimeInfo wm) {
        stubFor(get(urlEqualTo("/ok")).willReturn(aResponse().withStatus(200).withBody("UP")));
        SmokeConfig config = minimalConfig(wm.getHttpBaseUrl());
        Logger log = Logger.getLogger(RequestSpecFactory.class.getName());
        String logged = captureLog(log, () -> getOk(config));
        clearMinimalProps();
        assertThat(logged).isEmpty();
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

        Logger log = Logger.getLogger(RequestSpecFactory.class.getName());
        String logged = captureLog(log, () -> runFailureFilter(request, responseSpec, context));
        assertThat(logged).contains("SMOKE_HTTP_FAILURE");
    }

    @Test
    void failureFilterTruncatesLargeBodies(WireMockRuntimeInfo wm) {
        String payload = "x".repeat(500);
        stubFor(get(urlEqualTo("/big")).willReturn(aResponse().withStatus(500).withBody(payload)));
        Logger log = Logger.getLogger(RequestSpecFactory.class.getName());
        String logged = captureLog(log, () -> getBigFailurePayload(wm.getHttpBaseUrl()));
        assertThat(logged).contains("...");
        long bodyChars = logged.chars().filter(ch -> ch == 'x').count();
        assertThat(bodyChars).isLessThanOrEqualTo(400);
    }

    @Test
    void failureFilterSkipsLoggingWhenLoggerLevelOff(WireMockRuntimeInfo wm) {
        stubFor(get(urlEqualTo("/fail")).willReturn(aResponse().withStatus(502).withBody("err")));
        Logger moduleLogger = Logger.getLogger(RequestSpecFactory.class.getName());
        Level previous = moduleLogger.getLevel();
        moduleLogger.setLevel(Level.OFF);
        try {
            String logged = captureLog(moduleLogger, () -> getFail(minimalConfig(wm.getHttpBaseUrl())));
            assertThat(logged).isEmpty();
        } finally {
            moduleLogger.setLevel(previous);
            clearMinimalProps();
        }
    }

    @Test
    void failureFilterLogs4xxResponses(WireMockRuntimeInfo wm) {
        stubFor(get(urlEqualTo("/fail")).willReturn(
                aResponse().withStatus(502).withBody("{\"password\":\"leak\"}")));

        SmokeConfig config = minimalConfig(wm.getHttpBaseUrl());
        Logger log = Logger.getLogger(RequestSpecFactory.class.getName());
        String logged = captureLog(log, () -> getFail(config));
        clearMinimalProps();
        assertThat(logged)
                .contains("SMOKE_HTTP_FAILURE")
                .contains("502")
                .doesNotContain("leak")
                .contains("***");
    }

    private static void getOk(SmokeConfig config) {
        given().spec(RequestSpecFactory.spec(config)).get("/ok");
    }

    private static void getFail(SmokeConfig config) {
        given().spec(RequestSpecFactory.spec(config)).get("/fail");
    }

    private static void getBigFailurePayload(String baseUrl) {
        given()
                .spec(new RequestSpecBuilder()
                        .setBaseUri(baseUrl)
                        .addFilter(new RequestSpecFactory.FailureLogFilter())
                        .build())
                .get("/big");
    }

    private static void runFailureFilter(
            FilterableRequestSpecification request,
            FilterableResponseSpecification responseSpec,
            FilterContext context) {
        new RequestSpecFactory.FailureLogFilter().filter(request, responseSpec, context);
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

    private static String captureLog(Logger logger, Runnable action) {
        ByteArrayOutputStream buffer = new ByteArrayOutputStream();
        Handler handler = new StreamHandler(buffer, new SimpleFormatter()) {
            @Override
            public synchronized void publish(LogRecord logRecord) {
                super.publish(logRecord);
                flush();
            }
        };
        handler.setLevel(Level.ALL);
        logger.addHandler(handler);
        try {
            action.run();
            handler.flush();
            return buffer.toString(StandardCharsets.UTF_8);
        } finally {
            logger.removeHandler(handler);
        }
    }
}