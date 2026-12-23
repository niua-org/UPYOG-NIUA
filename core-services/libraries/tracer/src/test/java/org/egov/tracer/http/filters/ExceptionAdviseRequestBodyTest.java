package org.egov.tracer.http.filters;

import jakarta.servlet.http.HttpServletRequest;
import org.egov.tracer.ExceptionAdvise;
import org.egov.tracer.config.TracerProperties;
import org.egov.tracer.kafka.ErrorQueueProducer;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.ResponseEntity;
import org.springframework.mock.web.MockHttpServletRequest;

import java.io.IOException;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ExceptionAdviseRequestBodyTest {

    @Mock
    private ErrorQueueProducer errorQueueProducer;

    private ExceptionAdvise exceptionAdvise;

    @BeforeEach
    void setUp() {
        exceptionAdvise = new ExceptionAdvise(errorQueueProducer, new TracerProperties());
    }

    @Test
    void readRequestBodyFromWrapper() throws Exception {
        MockHttpServletRequest base = new MockHttpServletRequest();
        base.setContent("{\"a\":1}".getBytes());
        MultiReadRequestWrapper wrapper = new MultiReadRequestWrapper(base);
        ResponseEntity<Object> response = exceptionAdvise.exceptionHandler(wrapper, new RuntimeException());
        assertNotNull(response.getBody());
    }

    @Test
    void readRequestBodyIOExceptionOnWrapper() throws Exception {
        HttpServletRequest delegate = mock(HttpServletRequest.class);
        when(delegate.getInputStream()).thenThrow(new IOException("io"));
        MultiReadRequestWrapper wrapper = new MultiReadRequestWrapper(delegate);
        when(delegate.getContentType()).thenReturn(null);
        when(delegate.getRequestURL()).thenReturn(new StringBuffer("http://x"));
        ResponseEntity<Object> response = exceptionAdvise.exceptionHandler(wrapper, new RuntimeException());
        assertNotNull(response);
    }
}