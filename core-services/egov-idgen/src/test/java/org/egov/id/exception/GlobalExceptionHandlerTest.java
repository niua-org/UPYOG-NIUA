package org.egov.id.exception;

import org.egov.id.config.PropertiesManager;
import org.egov.id.model.Error;
import org.egov.id.model.ErrorRes;
import org.egov.id.model.IDSeqNotFoundException;
import org.egov.id.model.IDSeqOverflowException;
import org.egov.id.model.InvalidIDFormatException;
import org.egov.id.model.RequestInfo;
import org.egov.id.model.ResponseInfo;
import org.egov.id.model.ResponseStatusEnum;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.validation.BeanPropertyBindingResult;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.context.request.ServletWebRequest;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class GlobalExceptionHandlerTest {

	@Mock
	private PropertiesManager propertiesManager;

	private GlobalExceptionHandler globalExceptionHandler;

	@BeforeEach
	void setUp() {
		when(propertiesManager.getInvalidInput()).thenReturn("Invalid input");
		globalExceptionHandler = new GlobalExceptionHandler(propertiesManager);
	}

	@Test
	void processValidationError_returnsFieldErrors() {
		Object target = new Object();
		BeanPropertyBindingResult bindingResult = new BeanPropertyBindingResult(target, "target");
		bindingResult.addError(new FieldError("target", "tenantId", "must not be null"));
		MethodArgumentNotValidException ex = new MethodArgumentNotValidException(null, bindingResult);

		ErrorRes errorRes = globalExceptionHandler.processValidationError(ex);

		assertThat(errorRes.getErrors()).hasSize(1);
		assertThat(errorRes.getErrors().get(0).getFileds()).containsEntry("tenantId", "must not be null");
		assertThat(errorRes.getResponseInfo().getStatus()).isEqualTo(ResponseStatusEnum.FAILED);
	}

	@Test
	void unknownException_handlesGenericException() {
		ErrorRes errorRes = globalExceptionHandler.unknownException(new Exception("boom"),
				new ServletWebRequest(new MockHttpServletRequest()));

		assertThat(errorRes.getErrors().get(0).getMessage()).isEqualTo("boom");
		assertThat(errorRes.getResponseInfo().getStatus()).isEqualTo(ResponseStatusEnum.FAILED);
	}

	@Test
	void unknownException_handlesTypedIdExceptions() {
		RequestInfo requestInfo = new RequestInfo();
		requestInfo.setApiId("api");
		requestInfo.setVer("1.0");
		requestInfo.setMsgId("msg");

		ErrorRes invalidFormat = globalExceptionHandler.unknownException(
				new InvalidIDFormatException("bad format", requestInfo),
				new ServletWebRequest(new MockHttpServletRequest()));
		assertResponseFromRequestInfo(invalidFormat, "bad format");

		ErrorRes overflow = globalExceptionHandler.unknownException(
				new IDSeqOverflowException("overflow", requestInfo),
				new ServletWebRequest(new MockHttpServletRequest()));
		assertResponseFromRequestInfo(overflow, "overflow");

		ErrorRes notFound = globalExceptionHandler.unknownException(
				new IDSeqNotFoundException("missing seq", requestInfo),
				new ServletWebRequest(new MockHttpServletRequest()));
		assertResponseFromRequestInfo(notFound, "missing seq");
	}

	private static void assertResponseFromRequestInfo(ErrorRes errorRes, String expectedMessage) {
		List<Error> errors = errorRes.getErrors();
		ResponseInfo responseInfo = errorRes.getResponseInfo();
		assertThat(errors).hasSize(1);
		assertThat(errors.get(0).getMessage()).isEqualTo(expectedMessage);
		assertThat(responseInfo.getApiId()).isEqualTo("api");
		assertThat(responseInfo.getVer()).isEqualTo("1.0");
		assertThat(responseInfo.getMsgId()).isEqualTo("msg");
		assertThat(responseInfo.getTs()).isNotNull();
		assertThat(responseInfo.getStatus()).isEqualTo(ResponseStatusEnum.FAILED);
	}
}