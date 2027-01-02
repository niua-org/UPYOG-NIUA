package org.egov.tracer.http;

import org.egov.tracer.config.TracerProperties;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.client.ClientHttpRequestExecution;
import org.springframework.http.client.ClientHttpResponse;
import org.springframework.mock.http.client.MockClientHttpRequest;

import java.io.ByteArrayInputStream;
import java.io.IOException;

import static org.egov.tracer.constants.TracerConstants.CORRELATION_ID_MDC;
import static org.egov.tracer.constants.TracerConstants.TENANTID_MDC;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class RestTemplateLoggingInterceptorTest {

    private TracerProperties properties;
    private RestTemplateLoggingInterceptor interceptor;

    @BeforeEach
    void setUp() {
        properties = new TracerProperties();
        interceptor = new RestTemplateLoggingInterceptor(properties);
        MDC.put(CORRELATION_ID_MDC, "cid");
        MDC.put(TENANTID_MDC, "tenant1");
    }

    @AfterEach
    void tearDown() {
        MDC.clear();
    }

    @Test
    void interceptAddsHeadersAndLogsSimpleResponse() throws IOException {
        MockClientHttpRequest request = new MockClientHttpRequest(HttpMethod.POST, java.net.URI.create("http://localhost/x"));
        request.getHeaders().setContentType(MediaType.APPLICATION_JSON);
        ClientHttpRequestExecution execution = mock(ClientHttpRequestExecution.class);
        ClientHttpResponse response = mock(ClientHttpResponse.class);
        when(response.getStatusCode()).thenReturn(HttpStatus.OK);
        when(execution.execute(any(), any())).thenReturn(response);

        ClientHttpResponse result = interceptor.intercept(request, "{\"a\":1}".getBytes(), execution);
        assertSame(response, result);
        assertEquals("cid", request.getHeaders().getFirst("x-correlation-id"));
    }

    @Test
    void detailedLoggingReadsResponseBody() throws IOException {
        properties.setRestTemplateDetailedLoggingEnabled(true);
        MockClientHttpRequest request = new MockClientHttpRequest(HttpMethod.POST, java.net.URI.create("http://localhost/x"));
        request.getHeaders().setContentType(MediaType.APPLICATION_JSON);
        ClientHttpRequestExecution execution = mock(ClientHttpRequestExecution.class);
        ClientHttpResponse response = mock(ClientHttpResponse.class);
        when(response.getStatusCode()).thenReturn(HttpStatus.OK);
        when(response.getBody()).thenReturn(new ByteArrayInputStream("body".getBytes()));
        when(execution.execute(any(), any())).thenReturn(response);

        interceptor.intercept(request, null, execution);
        verify(execution).execute(any(), any());
    }

    @Test
    void interceptRethrowsOnExecutionFailure() throws IOException {
        MockClientHttpRequest request = new MockClientHttpRequest(HttpMethod.GET, java.net.URI.create("http://localhost/x"));
        ClientHttpRequestExecution execution = mock(ClientHttpRequestExecution.class);
        when(execution.execute(any(), any())).thenThrow(new IOException("fail"));

        assertThrows(IOException.class, () -> interceptor.intercept(request, new byte[0], execution));
    }

    @Test
    void responseBodyIOExceptionReturnsEmptyBody() throws IOException {
        properties.setRestTemplateDetailedLoggingEnabled(true);
        MockClientHttpRequest request = new MockClientHttpRequest(HttpMethod.POST, java.net.URI.create("http://localhost/x"));
        request.getHeaders().setContentType(MediaType.APPLICATION_JSON);
        ClientHttpRequestExecution execution = mock(ClientHttpRequestExecution.class);
        ClientHttpResponse response = mock(ClientHttpResponse.class);
        when(response.getStatusCode()).thenReturn(HttpStatus.OK);
        when(response.getBody()).thenThrow(new IOException("read"));
        when(execution.execute(any(), any())).thenReturn(response);

        ClientHttpResponse result = interceptor.intercept(request, "x".getBytes(), execution);
        assertSame(response, result);
    }

    @Test
    void preservesExistingTenantHeader() throws IOException {
        MockClientHttpRequest request = new MockClientHttpRequest(HttpMethod.GET, java.net.URI.create("http://localhost/x"));
        request.getHeaders().add("tenantId", "existing");
        ClientHttpRequestExecution execution = mock(ClientHttpRequestExecution.class);
        ClientHttpResponse response = mock(ClientHttpResponse.class);
        when(response.getStatusCode()).thenReturn(HttpStatus.OK);
        when(execution.execute(any(), any())).thenReturn(response);

        interceptor.intercept(request, new byte[0], execution);
        assertEquals("existing", request.getHeaders().getFirst("tenantId"));
    }
}