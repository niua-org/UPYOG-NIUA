package org.egov.tracer;

import com.fasterxml.jackson.core.JsonParseException;
import com.fasterxml.jackson.databind.JsonMappingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.ServletInputStream;
import jakarta.servlet.http.HttpServletRequest;
import org.egov.tracer.config.TracerProperties;
import org.egov.tracer.kafka.ErrorQueueProducer;
import org.egov.tracer.model.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.slf4j.MDC;
import org.springframework.core.MethodParameter;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.validation.BeanPropertyBindingResult;
import org.springframework.validation.BindException;
import org.springframework.validation.BindingResult;
import org.springframework.validation.ObjectError;
import org.springframework.web.HttpMediaTypeNotSupportedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.client.ResourceAccessException;

import java.io.IOException;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.egov.tracer.constants.TracerConstants.CORRELATION_ID_MDC;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ExceptionAdviseTest {

    @Mock
    private ErrorQueueProducer errorQueueProducer;

    private TracerProperties tracerProperties;
    private ExceptionAdvise exceptionAdvise;

    @BeforeEach
    void setUp() {
        tracerProperties = new TracerProperties();
        exceptionAdvise = new ExceptionAdvise(errorQueueProducer, tracerProperties);
        ReflectionTestUtils.setField(exceptionAdvise, "provideExceptionInDetails", false);
    }

    @Test
    void handlesGenericExceptionWithDefaultError() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setContentType("text/plain");
        ResponseEntity<Object> response = exceptionAdvise.exceptionHandler(request, new RuntimeException("boom"));
        assertEquals(HttpStatus.BAD_REQUEST, response.getStatusCode());
        ErrorRes body = (ErrorRes) response.getBody();
        assertNotNull(body.getErrors());
        assertEquals("RuntimeException", body.getErrors().get(0).getId());
        assertEquals("An unhandled exception occurred on the server", body.getErrors().get(0).getCode());
    }

    @Test
    void handlesHttpMediaTypeNotSupported() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setContentType("application/xml");
        ResponseEntity<Object> response =
                exceptionAdvise.exceptionHandler(request, new HttpMediaTypeNotSupportedException("bad"));
        ErrorRes body = (ErrorRes) response.getBody();
        assertEquals("UnsupportedMediaType", body.getErrors().get(0).getId());
    }

    @Test
    void handlesResourceAccessException() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        ResponseEntity<Object> response =
                exceptionAdvise.exceptionHandler(request, new ResourceAccessException("down"));
        assertEquals("ResourceAccessError", ((ErrorRes) response.getBody()).getErrors().get(0).getCode());
    }

    @Test
    void handlesJsonMappingExceptionCause() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        String msg =
                "through reference chain: com.example.Foo[\"fieldName\"]; Can not deserialize instance of java.lang.String out of START_OBJECT token";
        JsonMappingException mapping = mock(JsonMappingException.class);
        when(mapping.getMessage()).thenReturn(msg);
        HttpMessageNotReadableException ex = new HttpMessageNotReadableException(msg, mapping);
        ResponseEntity<Object> response = exceptionAdvise.exceptionHandler(request, ex);
        org.egov.tracer.model.Error err = ((ErrorRes) response.getBody()).getErrors().get(0);
        assertEquals("JsonMappingException", err.getCode());
        assertTrue(err.getMessage().contains("fieldName"));
    }

    @Test
    void jsonMappingUsesUnknownTypeWhenPatternMissing() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        String msg = "through reference chain: [\"fieldOnly\"]";
        JsonMappingException mapping = mock(JsonMappingException.class);
        when(mapping.getMessage()).thenReturn(msg);
        HttpMessageNotReadableException ex = new HttpMessageNotReadableException(msg, mapping);
        ResponseEntity<Object> response = exceptionAdvise.exceptionHandler(request, ex);
        assertTrue(((ErrorRes) response.getBody()).getErrors().get(0).getMessage().contains("unknown"));
    }

    @Test
    void handlesJsonMappingWithoutFieldPattern() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        JsonMappingException mapping = mock(JsonMappingException.class);
        when(mapping.getMessage()).thenReturn("plain message");
        HttpMessageNotReadableException ex = new HttpMessageNotReadableException("bad", mapping);
        ResponseEntity<Object> response = exceptionAdvise.exceptionHandler(request, ex);
        assertEquals("Failed to deserialize certain JSON fields",
                ((ErrorRes) response.getBody()).getErrors().get(0).getMessage());
    }

    @Test
    void handlesJsonParseExceptionCause() throws IOException {
        MockHttpServletRequest request = new MockHttpServletRequest();
        JsonParseException parse = new JsonParseException(null, "Unexpected char (code 32)");
        HttpMessageNotReadableException ex = new HttpMessageNotReadableException("bad", parse);
        ResponseEntity<Object> response = exceptionAdvise.exceptionHandler(request, ex);
        assertEquals("JsonParseException", ((ErrorRes) response.getBody()).getErrors().get(0).getCode());
    }

    @Test
    void handlesMissingJsonExceptionBranch() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        HttpMessageNotReadableException ex = new HttpMessageNotReadableException("not json path");
        ResponseEntity<Object> response = exceptionAdvise.exceptionHandler(request, ex);
        assertEquals("MissingJsonException", ((ErrorRes) response.getBody()).getErrors().get(0).getCode());
    }

    @Test
    void handlesMethodArgumentNotValidAndBindException() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest();
        BindingResult bindingResult = new BeanPropertyBindingResult(new Object(), "obj");
        bindingResult.addError(new ObjectError("obj", new String[]{"NotNull.obj"}, null, "err-msg"));
        MethodParameter parameter = new MethodParameter(ExceptionAdviseTest.class.getDeclaredMethod("dummy", String.class), 0);
        MethodArgumentNotValidException validEx = new MethodArgumentNotValidException(parameter, bindingResult);
        ResponseEntity<Object> r1 = exceptionAdvise.exceptionHandler(request, validEx);
        assertEquals("err-msg", ((ErrorRes) r1.getBody()).getErrors().get(0).getMessage());

        BindException bindEx = new BindException(bindingResult);
        ResponseEntity<Object> r2 = exceptionAdvise.exceptionHandler(request, bindEx);
        assertFalse(((ErrorRes) r2.getBody()).getErrors().isEmpty());
    }

    @Test
    void handlesCustomBindingResultException() {
        BindingResult bindingResult = mock(BindingResult.class);
        ObjectError objectError = new ObjectError("x", new String[]{"code0"}, null, "msg");
        when(bindingResult.getAllErrors()).thenReturn(List.of(objectError));
        MockHttpServletRequest request = new MockHttpServletRequest();
        ResponseEntity<Object> response =
                exceptionAdvise.exceptionHandler(request, new CustomBindingResultExceprion(bindingResult));
        assertEquals("code0", ((ErrorRes) response.getBody()).getErrors().get(0).getCode());
    }

    @Test
    void handlesCustomExceptionWithNullErrorsMapUsesCodePath() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        ResponseEntity<Object> response =
                exceptionAdvise.exceptionHandler(request, new CustomException("C", "M"));
        assertEquals("C", ((ErrorRes) response.getBody()).getErrors().get(0).getCode());
    }

    @Test
    void handlesCustomExceptionWithEmptyErrorsMapUsesCodePath() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        ResponseEntity<Object> response =
                exceptionAdvise.exceptionHandler(request, new CustomException("ONLY", "MSG"));
        org.egov.tracer.model.Error err = ((ErrorRes) response.getBody()).getErrors().get(0);
        assertEquals("ONLY", err.getCode());
    }

    @Test
    void handlesCustomExceptionWithMapAndSingleCode() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        Map<String, String> map = Map.of("E1", "M1");
        ResponseEntity<Object> r1 = exceptionAdvise.exceptionHandler(request, new CustomException(map));
        assertEquals("E1", ((ErrorRes) r1.getBody()).getErrors().get(0).getCode());

        ResponseEntity<Object> r2 =
                exceptionAdvise.exceptionHandler(request, new CustomException("C", "M"));
        assertEquals("C", ((ErrorRes) r2.getBody()).getErrors().get(0).getCode());
    }

    @Test
    void handlesMissingServletRequestParameter() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        MissingServletRequestParameterException ex =
                new MissingServletRequestParameterException("id", "String");
        ResponseEntity<Object> response = exceptionAdvise.exceptionHandler(request, ex);
        org.egov.tracer.model.Error err = ((ErrorRes) response.getBody()).getErrors().get(0);
        assertEquals(List.of("id"), err.getParams());
    }

    @Test
    void handlesServiceCallException() {
        tracerProperties.setShouldPublishErrorDetailsFlag(true);
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setRequestURI("/svc");
        String errorJson = "{\"Errors\":[{\"code\":\"X\"}]}";
        ResponseEntity<Object> response =
                exceptionAdvise.exceptionHandler(request, new ServiceCallException(errorJson));
        assertEquals(HttpStatus.BAD_REQUEST, response.getStatusCode());
        assertTrue(response.getBody() instanceof LinkedHashMap);
        verify(errorQueueProducer).sendErrorDetails(any());
    }

    @Test
    void enrichErrorDescriptionsWhenFlagEnabled() {
        ReflectionTestUtils.setField(exceptionAdvise, "provideExceptionInDetails", true);
        MockHttpServletRequest request = new MockHttpServletRequest();
        ResponseEntity<Object> response = exceptionAdvise.exceptionHandler(request, new RuntimeException("x"));
        assertNotNull(((ErrorRes) response.getBody()).getErrors().get(0).getDescription());
    }

    @Test
    void publishWithInvalidJsonFallsBackToRawBody() {
        tracerProperties.setErrorsPublish(true);
        exceptionAdvise.sendErrorMessage("{not-json", new RuntimeException(), "src", null, true);
        verify(errorQueueProducer).sendMessage(any());
    }

    @Test
    void missingJsonExceptionLogsJsonPathFailure() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        HttpMessageNotReadableException ex = new HttpMessageNotReadableException("$[?");
        ResponseEntity<Object> response = exceptionAdvise.exceptionHandler(request, ex);
        assertEquals("MissingJsonException", ((ErrorRes) response.getBody()).getErrors().get(0).getCode());
    }

    @Test
    void serviceCallWithoutPublishErrorDetailsSkipsIndexing() {
        tracerProperties.setShouldPublishErrorDetailsFlag(false);
        MockHttpServletRequest request = new MockHttpServletRequest();
        ResponseEntity<Object> response = exceptionAdvise.exceptionHandler(
                request, new ServiceCallException("{\"Errors\":[]}"));
        assertNotNull(response.getBody());
        verify(errorQueueProducer, never()).sendErrorDetails(any());
    }

    @Test
    void genericExceptionWithJsonContentType() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setContentType("application/json");
        tracerProperties.setErrorsPublish(true);
        exceptionAdvise.exceptionHandler(request, new RuntimeException("x"));
        verify(errorQueueProducer).sendMessage(any());
    }

    @Test
    void sendErrorMessagePublishesWhenEnabled() {
        tracerProperties.setErrorsPublish(true);
        tracerProperties.setErrorsTopic("err-topic");
        MDC.put(CORRELATION_ID_MDC, "c");
        exceptionAdvise.sendErrorMessage("{\"k\":1}", new RuntimeException("m"), "src", true);
        verify(errorQueueProducer).sendMessage(any(ErrorQueueContract.class));
        MDC.clear();
    }

    @Test
    void sendErrorMessageSkipsWhenDisabled() {
        tracerProperties.setErrorsPublish(false);
        exceptionAdvise.sendErrorMessage("body", new RuntimeException(), "src", false);
        verifyNoInteractions(errorQueueProducer);
    }

    @Test
    void sendErrorMessageInvalidJsonUsesRawBody() {
        tracerProperties.setErrorsPublish(true);
        exceptionAdvise.sendErrorMessage("not-json", new RuntimeException(), "src", true);
        verify(errorQueueProducer).sendMessage(any());
    }

    @Test
    void exceptionHandlerListGeneratesUuidWhenApiIdMissing() {
        ApiDetails api = new ApiDetails();
        ErrorEntity entity = new ErrorEntity();
        entity.setException(new RuntimeException("nested"));
        ErrorDetail detail = new ErrorDetail(api, List.of(entity));
        exceptionAdvise.exceptionHandler(List.of(detail));
        ArgumentCaptor<List<ErrorDetailDTO>> captor = ArgumentCaptor.forClass(List.class);
        verify(errorQueueProducer).sendErrorDetails(captor.capture());
        assertNotNull(captor.getValue().get(0).getUuid());
        assertEquals(Status.PENDING, captor.getValue().get(0).getStatus());
    }

    @Test
    void exceptionHandlerListUsesApiIdAsUuid() {
        ApiDetails api = ApiDetails.builder().id("existing-id").build();
        ErrorDetail detail = new ErrorDetail(api, Collections.emptyList());
        exceptionAdvise.exceptionHandler(List.of(detail));
        ArgumentCaptor<List<ErrorDetailDTO>> captor = ArgumentCaptor.forClass(List.class);
        verify(errorQueueProducer).sendErrorDetails(captor.capture());
        assertEquals("existing-id", captor.getValue().get(0).getUuid());
    }

    @Test
    void publishesDefaultUnhandledWithErrorDetailsFlag() {
        tracerProperties.setShouldPublishErrorDetailsFlag(true);
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setRequestURI("/api");
        exceptionAdvise.exceptionHandler(request, new IllegalStateException("s"));
        verify(errorQueueProducer).sendErrorDetails(any());
    }

    @Test
    void tracerInternalExceptionReturnsTracerError() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        tracerProperties.setErrorsPublish(true);
        doThrow(new RuntimeException("kafka down")).when(errorQueueProducer).sendMessage(any());
        ResponseEntity<Object> response = exceptionAdvise.exceptionHandler(request, new IllegalStateException());
        ErrorRes body = (ErrorRes) response.getBody();
        assertEquals("TracerException", body.getErrors().get(0).getId());
    }

    @SuppressWarnings("unused")
    private void dummy(String arg) {}
}