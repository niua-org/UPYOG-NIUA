package org.egov.access.web.errorhandlers;

import org.egov.access.web.contract.factory.ResponseInfoFactory;
import org.egov.common.contract.request.RequestInfo;
import org.egov.common.contract.response.ResponseInfo;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.MockitoJUnitRunner;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.BeanPropertyBindingResult;
import org.springframework.validation.BindingResult;
import org.springframework.validation.FieldError;

import java.util.Date;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

@RunWith(MockitoJUnitRunner.class)
public class ErrorHandlerTest {

    @Mock
    private ResponseInfoFactory responseInfoFactory;

    @InjectMocks
    private ErrorHandler errorHandler;

    @Test
    public void buildsMissingRequestInfoErrorResponse() {
        BindingResult bindingResult = new BeanPropertyBindingResult(new Object(), "request");
        RequestInfo requestInfo = new RequestInfo();
        when(responseInfoFactory.createResponseInfoFromRequestInfo(requestInfo, false))
                .thenReturn(ResponseInfo.builder().status("400").build());

        ResponseEntity<ErrorResponse> response =
                errorHandler.getErrorResponseEntityForMissingRequestInfo(bindingResult, requestInfo);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(response.getBody()).isNotNull();
        assertThat(response.getBody().getError().getCode()).isEqualTo(400);
    }

    @Test
    public void buildsMissingParametersErrorResponse() {
        BindingResult bindingResult = new BeanPropertyBindingResult(new Object(), "request");
        RequestInfo requestInfo = new RequestInfo();
        when(responseInfoFactory.createResponseInfoFromRequestInfo(requestInfo, false))
                .thenReturn(ResponseInfo.builder().status("400").build());

        ResponseEntity<ErrorResponse> response =
                errorHandler.getErrorResponseEntityForMissingParameters(bindingResult, requestInfo);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
    }

    @Test
    public void buildsUnexpectedErrorResponse() {
        RequestInfo requestInfo = new RequestInfo();
        when(responseInfoFactory.createResponseInfoFromRequestInfo(requestInfo, false))
                .thenReturn(ResponseInfo.builder().status("500").build());

        ResponseEntity<ErrorResponse> response = errorHandler.getResponseEntityForUnexpectedErrors(requestInfo);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.INTERNAL_SERVER_ERROR);
    }

    @Test
    public void buildsBindingErrorsWithoutFieldErrors() {
        BindingResult bindingResult = new BeanPropertyBindingResult(new Object(), "request");
        RequestInfo requestInfo = new RequestInfo();
        when(responseInfoFactory.createResponseInfoFromRequestInfo(requestInfo, false))
                .thenReturn(ResponseInfo.builder().status("400").build());

        ResponseEntity<ErrorResponse> response =
                errorHandler.getErrorResponseEntityForBindingErrors(bindingResult, requestInfo);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
    }

    @Test
    public void buildsBindingErrorsResponseIncludingDateFields() {
        BindingResult bindingResult = new BeanPropertyBindingResult(new Object(), "request");
        bindingResult.addError(new FieldError("request", "startDate", new Date(), false, null, null, "invalid"));
        RequestInfo requestInfo = new RequestInfo();
        when(responseInfoFactory.createResponseInfoFromRequestInfo(requestInfo, false))
                .thenReturn(ResponseInfo.builder().status("400").build());

        ResponseEntity<ErrorResponse> response =
                errorHandler.getErrorResponseEntityForBindingErrors(bindingResult, requestInfo);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(response.getBody().getError().getFields()).isNotEmpty();
    }
}