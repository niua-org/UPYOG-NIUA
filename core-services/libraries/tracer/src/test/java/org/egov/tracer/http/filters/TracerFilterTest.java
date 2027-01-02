package org.egov.tracer.http.filters;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import org.egov.Resources;
import org.egov.tracer.config.ObjectMapperFactory;
import org.egov.tracer.config.TracerProperties;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;
import org.springframework.http.MediaType;
import org.springframework.mock.env.MockEnvironment;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import java.io.IOException;

import static org.egov.tracer.constants.TracerConstants.CORRELATION_ID_HEADER;
import static org.egov.tracer.constants.TracerConstants.CORRELATION_ID_MDC;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class TracerFilterTest {

    private TracerProperties tracerProperties;
    private ObjectMapperFactory objectMapperFactory;
    private FilterChain filterChain;

    @BeforeEach
    void setUp() {
        tracerProperties = new TracerProperties();
        objectMapperFactory = new ObjectMapperFactory(tracerProperties, new MockEnvironment());
        filterChain = mock(FilterChain.class);
    }

    @AfterEach
    void tearDown() {
        MDC.clear();
    }

    @Test
    void skipsTracingWhenPatternMatches() throws ServletException, IOException {
        tracerProperties.setFilterSkipPattern("/health.*");
        TracerFilter filter = new TracerFilter(tracerProperties, objectMapperFactory);
        filter.init(null);

        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/health/check");
        request.setContextPath("");
        MockHttpServletResponse response = new MockHttpServletResponse();

        filter.doFilter(request, response, filterChain);
        verify(filterChain).doFilter(request, response);
    }

    @Test
    void postJsonCachesBodyAndSetsCorrelationFromHeader() throws Exception {
        TracerFilter filter = new TracerFilter(tracerProperties, objectMapperFactory);
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api");
        request.setContentType(MediaType.APPLICATION_JSON_VALUE);
        request.addHeader(CORRELATION_ID_HEADER, "hdr-id");
        request.setContent("{}".getBytes());
        MockHttpServletResponse response = new MockHttpServletResponse();

        filter.doFilter(request, response, filterChain);
        verify(filterChain).doFilter(any(MultiReadRequestWrapper.class), eq(response));
        assertEquals("hdr-id", MDC.get(CORRELATION_ID_MDC));
    }

    @Test
    void correlationFromRequestInfoInBody() throws Exception {
        tracerProperties.setRequestLoggingEnabled(true);
        TracerFilter filter = new TracerFilter(tracerProperties, objectMapperFactory);
        String body = new Resources().getFileContents("requestBodyWithCorrelationIdPresentInRequestInfo.json");
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api");
        request.setContentType(MediaType.APPLICATION_JSON_VALUE);
        request.setContent(body.getBytes());
        request.setQueryString("q=1");
        MockHttpServletResponse response = new MockHttpServletResponse();

        filter.doFilter(request, response, filterChain);
        assertNotNull(MDC.get(CORRELATION_ID_MDC));
    }

    @Test
    void nonJsonGetUsesPlainRequest() throws Exception {
        TracerFilter filter = new TracerFilter(tracerProperties, objectMapperFactory);
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api");
        MockHttpServletResponse response = new MockHttpServletResponse();

        filter.doFilter(request, response, filterChain);
        verify(filterChain).doFilter(same(request), eq(response));
        assertNotNull(MDC.get(CORRELATION_ID_MDC));
    }

    @Test
    void requestInfoCamelCaseAndMissingRequestInfo() throws Exception {
        TracerFilter filter = new TracerFilter(tracerProperties, objectMapperFactory);
        String camelBody = new Resources().getFileContents("requestBodyWithoutCorrelationIdPresentInRequestInfo.json");
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api");
        request.setContentType(MediaType.APPLICATION_JSON_VALUE);
        request.setContent(camelBody.getBytes());
        filter.doFilter(request, new MockHttpServletResponse(), filterChain);

        String noInfo = new Resources().getFileContents("requestBodyWithoutRequestInfoField.json");
        MockHttpServletRequest request2 = new MockHttpServletRequest("POST", "/api2");
        request2.setContentType(MediaType.APPLICATION_JSON_VALUE);
        request2.setContent(noInfo.getBytes());
        filter.doFilter(request2, new MockHttpServletResponse(), filterChain);
        verify(filterChain, atLeast(2)).doFilter(any(), any());
    }

    @Test
    void logRequestBodyIOExceptionViaReflection() throws Exception {
        tracerProperties.setRequestLoggingEnabled(true);
        TracerFilter filter = new TracerFilter(tracerProperties, objectMapperFactory);
        HttpServletRequest broken = mock(HttpServletRequest.class);
        when(broken.getInputStream()).thenThrow(new IOException("x"));
        when(broken.getQueryString()).thenReturn("q=1");
        java.lang.reflect.Method m =
                TracerFilter.class.getDeclaredMethod("logRequestBodyAndParams", HttpServletRequest.class);
        m.setAccessible(true);
        m.invoke(filter, broken);
        verify(broken, atLeastOnce()).getInputStream();
    }

    @Test
    void logRequestBodyIOExceptionIsHandled() throws Exception {
        tracerProperties.setRequestLoggingEnabled(true);
        TracerFilter filter = new TracerFilter(tracerProperties, objectMapperFactory);
        HttpServletRequest delegate = mock(HttpServletRequest.class);
        when(delegate.getMethod()).thenReturn("POST");
        when(delegate.getContentType()).thenReturn(MediaType.APPLICATION_JSON_VALUE);
        when(delegate.getRequestURL()).thenReturn(new StringBuffer("http://localhost/x"));
        when(delegate.getContextPath()).thenReturn("");
        when(delegate.getRequestURI()).thenReturn("/x");
        when(delegate.getHeader(anyString())).thenReturn(null);
        when(delegate.getInputStream()).thenThrow(new IOException("read"));
        MultiReadRequestWrapper wrapper = new MultiReadRequestWrapper(delegate);
        filter.doFilter(wrapper, new MockHttpServletResponse(), filterChain);
        verify(filterChain).doFilter(any(MultiReadRequestWrapper.class), any());
    }

    @Test
    void destroyClearsMdc() {
        MDC.put(CORRELATION_ID_MDC, "x");
        new TracerFilter(tracerProperties, objectMapperFactory).destroy();
        assertNull(MDC.get(CORRELATION_ID_MDC));
    }
}