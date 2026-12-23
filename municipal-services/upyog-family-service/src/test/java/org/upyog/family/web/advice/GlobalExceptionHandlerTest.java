package org.upyog.family.web.advice;

import org.egov.tracer.model.CustomException;
import org.egov.tracer.model.ErrorRes;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.BeanPropertyBindingResult;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

class GlobalExceptionHandlerTest {

    private GlobalExceptionHandler handler;

    @BeforeEach
    void setUp() {
        handler = new GlobalExceptionHandler();
    }

    @Test
    @DisplayName("handleCustomException maps single code and message")
    void handleCustomException_SingleError() {
        CustomException ex = new CustomException("FAMILY_NOT_FOUND", "Family missing");

        ResponseEntity<ErrorRes> response = handler.handleCustomException(ex);

        assertEquals(HttpStatus.BAD_REQUEST, response.getStatusCode());
        assertNotNull(response.getBody());
        assertEquals(1, response.getBody().getErrors().size());
        assertEquals("FAMILY_NOT_FOUND", response.getBody().getErrors().get(0).getCode());
    }

    @Test
    @DisplayName("handleCustomException expands multiple field errors map")
    void handleCustomException_MultipleErrors() {
        CustomException ex = new CustomException(Map.of("field1", "error1", "field2", "error2"));

        ResponseEntity<ErrorRes> response = handler.handleCustomException(ex);

        assertEquals(2, response.getBody().getErrors().size());
    }

    @Test
    @DisplayName("handleValidationException returns field binding errors")
    void handleValidationException_FieldErrors() {
        BeanPropertyBindingResult bindingResult = new BeanPropertyBindingResult(new Object(), "target");
        bindingResult.addError(new FieldError("target", "familyId", "must not be blank"));
        MethodArgumentNotValidException ex = org.mockito.Mockito.mock(MethodArgumentNotValidException.class);
        org.mockito.Mockito.when(ex.getBindingResult()).thenReturn(bindingResult);

        ResponseEntity<ErrorRes> response = handler.handleValidationException(ex);

        assertEquals(HttpStatus.BAD_REQUEST, response.getStatusCode());
        assertEquals("familyId", response.getBody().getErrors().get(0).getCode());
    }

    @Test
    @DisplayName("handleIllegalArgumentException maps to INVALID_ARGUMENT")
    void handleIllegalArgumentException() {
        ResponseEntity<ErrorRes> response = handler.handleIllegalArgumentException(new IllegalArgumentException("bad filter"));

        assertEquals("INVALID_ARGUMENT", response.getBody().getErrors().get(0).getCode());
        assertEquals("bad filter", response.getBody().getErrors().get(0).getMessage());
    }

    @Test
    @DisplayName("handleGeneralException returns 500 with fallback message")
    void handleGeneralException() {
        ResponseEntity<ErrorRes> response = handler.handleGeneralException(new RuntimeException());

        assertEquals(HttpStatus.INTERNAL_SERVER_ERROR, response.getStatusCode());
        assertEquals("INTERNAL_SERVER_ERROR", response.getBody().getErrors().get(0).getCode());
    }
}