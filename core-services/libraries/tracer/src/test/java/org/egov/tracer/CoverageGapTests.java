package org.egov.tracer;

import jakarta.servlet.FilterChain;
import org.egov.tracer.config.ObjectMapperFactory;
import org.egov.tracer.config.TracerProperties;
import org.egov.tracer.http.filters.TracerFilter;
import org.egov.tracer.model.CustomException;
import org.egov.tracer.model.ErrorRes;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.mock.env.MockEnvironment;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.util.ReflectionTestUtils;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class CoverageGapTests {

    @Test
    void missingJsonExceptionTriggersJsonPathParseCatch() {
        TracerProperties props = new TracerProperties();
        ExceptionAdvise advise = new ExceptionAdvise(mock(org.egov.tracer.kafka.ErrorQueueProducer.class), props);
        MockHttpServletRequest request = new MockHttpServletRequest();
        HttpMessageNotReadableException ex = new HttpMessageNotReadableException("$[\\");
        var response = advise.exceptionHandler(request, ex);
        assertEquals("MissingJsonException", ((ErrorRes) response.getBody()).getErrors().get(0).getCode());
    }

    @Test
    void applyDefaultErrorSkippedWhenErrorsAlreadyPresent() {
        TracerProperties props = new TracerProperties();
        ExceptionAdvise advise = new ExceptionAdvise(mock(org.egov.tracer.kafka.ErrorQueueProducer.class), props);
        ErrorRes errorRes = new ErrorRes();
        errorRes.setErrors(java.util.List.of(new org.egov.tracer.model.Error("id1", "code1", "msg1", null)));
        ReflectionTestUtils.invokeMethod(
                advise, "applyDefaultErrorIfNeeded", new MockHttpServletRequest(), new RuntimeException(), errorRes);
        assertEquals(1, errorRes.getErrors().size());
        assertEquals("code1", errorRes.getErrors().get(0).getCode());
    }

    @Test
    void enrichDescriptionsSkippedWhenErrorsEmpty() {
        ExceptionAdvise advise =
                new ExceptionAdvise(mock(org.egov.tracer.kafka.ErrorQueueProducer.class), new TracerProperties());
        ReflectionTestUtils.setField(advise, "provideExceptionInDetails", true);
        ErrorRes errorRes = new ErrorRes();
        errorRes.setErrors(java.util.Collections.emptyList());
        ReflectionTestUtils.invokeMethod(advise, "enrichErrorDescriptions", new RuntimeException("x"), errorRes);
        assertTrue(errorRes.getErrors().isEmpty());
    }

    @Test
    void customExceptionEmptyErrorsMapUsesCodePath() {
        TracerProperties props = new TracerProperties();
        ExceptionAdvise advise = new ExceptionAdvise(mock(org.egov.tracer.kafka.ErrorQueueProducer.class), props);
        CustomException ex = new CustomException(new java.util.HashMap<>());
        var response = advise.exceptionHandler(new MockHttpServletRequest(), ex);
        assertNotNull(((ErrorRes) response.getBody()).getErrors().get(0).getMessage());
    }

    @Test
    void tracerFilterTracesWhenSkipPatternDoesNotMatch() throws Exception {
        TracerProperties props = new TracerProperties();
        props.setFilterSkipPattern("/skip.*");
        TracerFilter filter = new TracerFilter(props, new ObjectMapperFactory(props, new MockEnvironment()));
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/data");
        request.setContextPath("");
        FilterChain chain = mock(FilterChain.class);
        filter.doFilter(request, new MockHttpServletResponse(), chain);
        verify(chain).doFilter(same(request), any());
    }

    @Test
    void tracerFilterNonJsonPostBranch() throws Exception {
        TracerProperties props = new TracerProperties();
        TracerFilter filter = new TracerFilter(props, new ObjectMapperFactory(props, new MockEnvironment()));
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api");
        request.setContentType(MediaType.TEXT_PLAIN_VALUE);
        request.setContent("x".getBytes());
        FilterChain chain = mock(FilterChain.class);
        filter.doFilter(request, new MockHttpServletResponse(), chain);
        verify(chain).doFilter(same(request), any());
    }

    @Test
    void tracerFilterRequestInfoNotMap() throws Exception {
        TracerProperties props = new TracerProperties();
        TracerFilter filter = new TracerFilter(props, new ObjectMapperFactory(props, new MockEnvironment()));
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api");
        request.setContentType(MediaType.APPLICATION_JSON_VALUE);
        request.setContent("{\"RequestInfo\":\"not-a-map\"}".getBytes());
        filter.doFilter(request, new MockHttpServletResponse(), mock(FilterChain.class));
        assertNotNull(org.slf4j.MDC.get(org.egov.tracer.constants.TracerConstants.CORRELATION_ID_MDC));
    }

}