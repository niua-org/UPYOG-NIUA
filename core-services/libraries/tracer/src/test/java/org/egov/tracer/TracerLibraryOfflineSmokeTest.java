package org.egov.tracer;

import jakarta.servlet.FilterChain;
import org.egov.tracer.config.TracerConfiguration;
import org.egov.tracer.http.filters.MultiReadRequestWrapper;
import org.egov.tracer.http.filters.TracerFilter;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.http.MediaType;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import static org.egov.tracer.constants.TracerConstants.CORRELATION_ID_HEADER;
import static org.egov.tracer.constants.TracerConstants.CORRELATION_ID_MDC;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

/**
 * Offline smoke: boots Spring context with {@link TracerConfiguration} and exercises the filter pipeline
 * without a live UPYOG deployment.
 */
@Tag("smoke")
@SpringBootTest(classes = TracerConfiguration.class)
class TracerLibraryOfflineSmokeTest {

    @MockBean
    private KafkaTemplate<String, Object> kafkaTemplate;

    @Autowired
    private FilterRegistrationBean<TracerFilter> tracerFilterRegistration;

    @Test
    void contextLoadsAndTracerFilterTracesJsonPost() throws Exception {
        assertNotNull(tracerFilterRegistration.getFilter());
        TracerFilter filter = tracerFilterRegistration.getFilter();
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/offline-smoke");
        request.setContentType(MediaType.APPLICATION_JSON_VALUE);
        request.addHeader(CORRELATION_ID_HEADER, "offline-correlation");
        request.setContent("{\"RequestInfo\":{\"correlationId\":\"body-id\"}}".getBytes());
        FilterChain chain = mock(FilterChain.class);
        filter.doFilter(request, new MockHttpServletResponse(), chain);
        verify(chain).doFilter(any(MultiReadRequestWrapper.class), any());
        assertEquals("offline-correlation", org.slf4j.MDC.get(CORRELATION_ID_MDC));
    }
}