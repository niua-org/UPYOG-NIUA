package org.egov.tracer;

import com.jayway.jsonpath.JsonPath;
import org.egov.tracer.config.TracerProperties;
import org.egov.tracer.model.ErrorRes;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.test.util.ReflectionTestUtils;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

class ExceptionAdviseBranchCoverageTest {

    @Test
    void missingJsonBranchWhenJsonPathParseFails() {
        TracerProperties props = new TracerProperties();
        ExceptionAdvise advise = new ExceptionAdvise(mock(org.egov.tracer.kafka.ErrorQueueProducer.class), props);
        MockHttpServletRequest request = new MockHttpServletRequest();
        HttpMessageNotReadableException ex = new HttpMessageNotReadableException("valid-path-syntax");
        try (MockedStatic<JsonPath> mocked = mockStatic(JsonPath.class)) {
            mocked.when(() -> JsonPath.parse(anyString())).thenThrow(new IllegalArgumentException("bad"));
            var response = advise.exceptionHandler(request, ex);
            assertEquals("MissingJsonException", ((ErrorRes) response.getBody()).getErrors().get(0).getCode());
        }
    }

    @Test
    void applyDefaultErrorWhenErrorsListEmpty() {
        ExceptionAdvise advise =
                new ExceptionAdvise(mock(org.egov.tracer.kafka.ErrorQueueProducer.class), new TracerProperties());
        ErrorRes errorRes = new ErrorRes();
        errorRes.setErrors(new java.util.ArrayList<>());
        ReflectionTestUtils.invokeMethod(
                advise,
                "applyDefaultErrorIfNeeded",
                new MockHttpServletRequest(),
                new RuntimeException("fail"),
                errorRes);
        assertFalse(errorRes.getErrors().isEmpty());
    }

    @Test
    void applyDefaultErrorWhenErrorsListNull() {
        ExceptionAdvise advise =
                new ExceptionAdvise(mock(org.egov.tracer.kafka.ErrorQueueProducer.class), new TracerProperties());
        ErrorRes errorRes = new ErrorRes();
        ReflectionTestUtils.invokeMethod(
                advise,
                "applyDefaultErrorIfNeeded",
                new MockHttpServletRequest(),
                new RuntimeException("fail"),
                errorRes);
        assertNotNull(errorRes.getErrors());
        assertFalse(errorRes.getErrors().isEmpty());
    }

    @Test
    void enrichDescriptionsWhenErrorsNull() {
        ExceptionAdvise advise =
                new ExceptionAdvise(mock(org.egov.tracer.kafka.ErrorQueueProducer.class), new TracerProperties());
        ReflectionTestUtils.setField(advise, "provideExceptionInDetails", true);
        ErrorRes errorRes = new ErrorRes();
        errorRes.setErrors(null);
        ReflectionTestUtils.invokeMethod(advise, "enrichErrorDescriptions", new RuntimeException("x"), errorRes);
        assertNull(errorRes.getErrors());
    }
}