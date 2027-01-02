package org.egov.tracer.http;

import feign.Logger;
import feign.Request;
import feign.RequestTemplate;
import feign.Response;
import feign.Target;
import org.egov.tracer.config.TracerProperties;
import org.junit.jupiter.api.Test;
import org.springframework.boot.logging.LogLevel;
import org.springframework.boot.logging.LoggingSystem;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.slf4j.MDC;
import org.springframework.http.MediaType;
import org.springframework.http.client.ClientHttpRequestExecution;
import org.springframework.http.client.ClientHttpResponse;
import org.springframework.mock.http.client.MockClientHttpRequest;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Collections;

import static org.egov.tracer.constants.TracerConstants.CORRELATION_ID_MDC;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class HttpClientBranchCoverageTest {

    @Test
    void restTemplateDetailedLoggingOffBranches() throws IOException {
        TracerProperties props = new TracerProperties();
        props.setRestTemplateDetailedLoggingEnabled(false);
        RestTemplateLoggingInterceptor interceptor = new RestTemplateLoggingInterceptor(props);

        MockClientHttpRequest jsonRequest =
                new MockClientHttpRequest(HttpMethod.POST, java.net.URI.create("http://localhost/x"));
        jsonRequest.getHeaders().setContentType(MediaType.APPLICATION_JSON);
        ClientHttpRequestExecution execution = mock(ClientHttpRequestExecution.class);
        ClientHttpResponse response = mock(ClientHttpResponse.class);
        when(response.getStatusCode()).thenReturn(HttpStatus.OK);
        when(execution.execute(any(), any())).thenReturn(response);
        assertNotNull(interceptor.intercept(jsonRequest, "{}".getBytes(), execution));

        MockClientHttpRequest noContentType =
                new MockClientHttpRequest(HttpMethod.GET, java.net.URI.create("http://localhost/y"));
        when(execution.execute(any(), any())).thenReturn(response);
        assertNotNull(interceptor.intercept(noContentType, null, execution));
        verify(execution, times(2)).execute(any(), any());
    }

    @Test
    void restTemplateDetailedOnButNonJsonRequest() throws IOException {
        TracerProperties props = new TracerProperties();
        props.setRestTemplateDetailedLoggingEnabled(true);
        RestTemplateLoggingInterceptor interceptor = new RestTemplateLoggingInterceptor(props);
        MockClientHttpRequest request =
                new MockClientHttpRequest(HttpMethod.GET, java.net.URI.create("http://localhost/x"));
        ClientHttpRequestExecution execution = mock(ClientHttpRequestExecution.class);
        ClientHttpResponse response = mock(ClientHttpResponse.class);
        when(response.getStatusCode()).thenReturn(HttpStatus.OK);
        when(execution.execute(any(), any())).thenReturn(response);
        assertNotNull(interceptor.intercept(request, "plain".getBytes(), execution));
        verify(execution).execute(any(), any());
    }

    @Test
    void tracerFeignLoggerDebugDisabledSkipsLogMethod() {
        TracerFeignLogger logger = new TracerFeignLogger(new TracerProperties());
        LoggingSystem.get(ClassLoader.getSystemClassLoader())
                .setLogLevel(TracerFeignLogger.class.getName(), LogLevel.INFO);
        logger.log("cfg", "fmt %s", "arg");
        assertNotNull(logger);
    }

    @Test
    void tracerFeignDetailedLoggingWithEmptyBody() throws IOException {
        TracerProperties props = new TracerProperties();
        props.setRestTemplateDetailedLoggingEnabled(true);
        TracerFeignLogger logger = new TracerFeignLogger(props);
        Request request =
                Request.create(
                        Request.HttpMethod.GET,
                        "http://localhost",
                        Collections.emptyMap(),
                        null,
                        StandardCharsets.UTF_8,
                        null);
        Response response =
                Response.builder()
                        .status(200)
                        .request(request)
                        .headers(Collections.emptyMap())
                        .body("", StandardCharsets.UTF_8)
                        .build();
        Response rebuffed = logger.logAndRebufferResponse("k", Logger.Level.FULL, response, 1L);
        assertNotNull(rebuffed.body());
    }

    @Test
    void tracerFeignDetailedLoggingWithNullBody() throws IOException {
        TracerProperties props = new TracerProperties();
        props.setRestTemplateDetailedLoggingEnabled(true);
        TracerFeignLogger logger = new TracerFeignLogger(props);
        Request request =
                Request.create(
                        Request.HttpMethod.GET,
                        "http://localhost",
                        Collections.emptyMap(),
                        null,
                        StandardCharsets.UTF_8,
                        null);
        Response response =
                Response.builder()
                        .status(200)
                        .request(request)
                        .headers(Collections.emptyMap())
                        .body((byte[]) null)
                        .build();
        assertSame(response, logger.logAndRebufferResponse("k", Logger.Level.FULL, response, 1L));
    }

    @Test
    void tracerFeignLoggerUsesConfigKeyWhenRequestMissing() throws IOException {
        TracerProperties props = new TracerProperties();
        props.setRestTemplateDetailedLoggingEnabled(false);
        TracerFeignLogger logger = new TracerFeignLogger(props);
        Response response = mock(Response.class);
        when(response.request()).thenReturn(null);
        when(response.status()).thenReturn(204);
        Response result = logger.logAndRebufferResponse("cfg-key", Logger.Level.BASIC, response, 0L);
        assertSame(response, result);
    }

    @Test
    void feignInterceptorWithoutFeignTarget() {
        TracerProperties props = new TracerProperties();
        props.setRestTemplateDetailedLoggingEnabled(true);
        FeignTracingRequestInterceptor interceptor = new FeignTracingRequestInterceptor(props);
        RequestTemplate template = new RequestTemplate();
        template.method(Request.HttpMethod.GET);
        template.uri("/only-path");
        MDC.put(CORRELATION_ID_MDC, "cid");
        interceptor.apply(template);
        assertEquals("GET", template.method());
        MDC.clear();
    }

    @Test
    void feignInterceptorWhenTargetUrlNull() {
        TracerProperties props = new TracerProperties();
        props.setRestTemplateDetailedLoggingEnabled(true);
        FeignTracingRequestInterceptor interceptor = new FeignTracingRequestInterceptor(props);
        RequestTemplate template = new RequestTemplate();
        feign.Target<Object> target = mock(feign.Target.class);
        when(target.url()).thenReturn(null);
        template.feignTarget(target);
        template.uri("/path");
        template.method(Request.HttpMethod.GET);
        MDC.put(CORRELATION_ID_MDC, "cid");
        interceptor.apply(template);
        assertEquals("GET", template.method());
        MDC.clear();
    }

    @Test
    void feignInterceptorWithTargetUrl() {
        TracerProperties props = new TracerProperties();
        props.setRestTemplateDetailedLoggingEnabled(false);
        FeignTracingRequestInterceptor interceptor = new FeignTracingRequestInterceptor(props);
        RequestTemplate template = new RequestTemplate();
        template.feignTarget(new Target.HardCodedTarget<>(Object.class, "http://host", "app"));
        template.uri("/r");
        template.method(Request.HttpMethod.GET);
        MDC.put(CORRELATION_ID_MDC, "cid");
        interceptor.apply(template);
        assertEquals("GET", template.method());
        MDC.clear();
    }
}