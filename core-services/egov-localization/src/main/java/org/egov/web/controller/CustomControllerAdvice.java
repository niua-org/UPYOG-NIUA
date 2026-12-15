package org.egov.web.controller;

import org.egov.common.contract.response.Error;
import org.egov.common.contract.response.ErrorField;
import org.egov.common.contract.response.ErrorResponse;
import org.egov.common.contract.response.ResponseInfo;
import org.egov.constants.LocalizationConstants;
import org.egov.domain.model.DuplicateMessageIdentityException;
import org.egov.domain.model.MessagePersistException;
import org.egov.domain.model.NotAuthenticatedException;
import org.egov.tracer.ExceptionAdvise;
import org.egov.tracer.model.ErrorRes;
import org.egov.web.exception.InvalidMessageRequest;
import org.egov.web.exception.MessageSearchValidationException;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.ResponseBody;
import org.springframework.web.bind.annotation.ResponseStatus;

import jakarta.servlet.http.HttpServletRequest;
import java.util.Collections;
import java.util.List;
import java.util.stream.Collectors;

/**
 * Maps localization domain validation failures to API error payloads. Search validation uses
 * the tracer {@link ErrorRes} / {@code Errors[]} shape; persistence and binding errors keep
 * the existing {@link ErrorResponse} contract. {@link org.egov.tracer.model.CustomException}
 * is not handled here so tracer can format codes such as {@code DUPLICATE_RECORDS}.
 *
 * <p>Also handles {@link MissingServletRequestParameterException}: a missing {@code module}
 * parameter is mapped to {@link LocalizationConstants#MODULE_REQUIRED} with
 * {@code params: ["module"]}; other missing parameters are delegated to the tracer when available.
 */
@ControllerAdvice
@Order(Ordered.HIGHEST_PRECEDENCE)
public class CustomControllerAdvice {

	private static final String DUPLICATE_MESSAGE_IDENTITY = "core.DUPLICATE_MESSAGE_IDENTITY";
	private static final String UNIQUE_MESSAGE = "Combination of tenant, locale, module and code should be unique.";

	private static final String PERSIST_FAILED_CODE = "core.MESSAGE_PERSIST_FAILED";
	private static final String PERSIST_FAILED_MESSAGE = "Message persist failed";

	private static final String NOT_AUTHENTICATED_CODE = "core.NOT_AUTHENTICATED";
	private static final String NOT_AUTHENTICATED_MESSAGE = "Not authenticated";

	private final ObjectProvider<ExceptionAdvise> tracerAdviseProvider;

	/**
	 * @param tracerAdviseProvider tracer exception handler for non-module missing-parameter cases;
	 *        may be absent in standalone MockMvc tests
	 */
	public CustomControllerAdvice(ObjectProvider<ExceptionAdvise> tracerAdviseProvider) {
		this.tracerAdviseProvider = tracerAdviseProvider;
	}

	/**
	 * @param ex module required, module cap, or module length validation failure
	 * @return tracer-style error body with a single entry in {@code Errors}
	 */
	@ExceptionHandler(MessageSearchValidationException.class)
	@ResponseStatus(HttpStatus.BAD_REQUEST)
	@ResponseBody
	public ErrorRes handleMessageSearchValidation(MessageSearchValidationException ex) {
		return buildTracerErrorRes(ex.getCode(), ex.getMessage(), null);
	}

	/**
	 * Maps a missing {@code module} query parameter to {@code MODULE_REQUIRED} so clients receive the
	 * documented search error code instead of the tracer's empty-code missing-parameter body.
	 * Other missing parameters are forwarded to the tracer to preserve existing behaviour.
	 *
	 * @param request current HTTP request
	 * @param ex Spring binding exception for a required query parameter
	 * @return HTTP 400 with tracer {@link ErrorRes} body
	 */
	@ExceptionHandler(MissingServletRequestParameterException.class)
	public ResponseEntity<?> handleMissingParameter(HttpServletRequest request,
			MissingServletRequestParameterException ex) {
		if (LocalizationConstants.MODULE_PARAM.equals(ex.getParameterName())) {
			ErrorRes errorRes = buildTracerErrorRes(LocalizationConstants.MODULE_REQUIRED,
					LocalizationConstants.MODULE_REQUIRED_MESSAGE,
					Collections.singletonList(LocalizationConstants.MODULE_PARAM));
			return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(errorRes);
		}
		ExceptionAdvise tracerAdvise = tracerAdviseProvider != null ? tracerAdviseProvider.getIfAvailable() : null;
		if (tracerAdvise != null) {
			return tracerAdvise.exceptionHandler(request, ex);
		}
		org.egov.tracer.model.Error error = new org.egov.tracer.model.Error();
		error.setCode("");
		error.setMessage(ex.getMessage());
		error.setParams(Collections.singletonList(ex.getParameterName()));
		ErrorRes errorRes = new ErrorRes();
		errorRes.setErrors(Collections.singletonList(error));
		return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(errorRes);
	}

	/**
	 * @param ex bean-validation failure from create/update/delete request bodies
	 * @return field-level {@link ErrorResponse}
	 */
	@ExceptionHandler(InvalidMessageRequest.class)
	@ResponseStatus(HttpStatus.BAD_REQUEST)
	@ResponseBody
	public ErrorResponse processValidationError(InvalidMessageRequest ex) {
		List<ErrorField> errorFields = ex.getErrors().stream()
				.map(e -> new ErrorField(e.getCode(), e.getDefaultMessage(), e.getField()))
				.collect(Collectors.toList());
		return createErrorResponse(errorFields);
	}

	/**
	 * @return error response for duplicate message identity
	 */
	@ExceptionHandler(DuplicateMessageIdentityException.class)
	@ResponseStatus(HttpStatus.BAD_REQUEST)
	@ResponseBody
	public ErrorResponse handleDuplicateMessageIdentityException() {
		final ErrorField errorField = new ErrorField(DUPLICATE_MESSAGE_IDENTITY, UNIQUE_MESSAGE,
				DUPLICATE_MESSAGE_IDENTITY);
		return createErrorResponse(Collections.singletonList(errorField));
	}

	/**
	 * @return error response when persistence fails
	 */
	@ExceptionHandler(MessagePersistException.class)
	@ResponseStatus(HttpStatus.BAD_REQUEST)
	@ResponseBody
	public ErrorResponse handleMessagePersistException() {
		final ErrorField errorField = new ErrorField(PERSIST_FAILED_CODE, PERSIST_FAILED_MESSAGE, PERSIST_FAILED_CODE);
		return createErrorResponse(Collections.singletonList(errorField));
	}

	/**
	 * @return error response when the caller is not authenticated
	 */
	@ExceptionHandler(NotAuthenticatedException.class)
	@ResponseStatus(HttpStatus.BAD_REQUEST)
	@ResponseBody
	public ErrorResponse handleNotAuthenticatedException() {
		final ErrorField errorField = new ErrorField(NOT_AUTHENTICATED_CODE, NOT_AUTHENTICATED_MESSAGE,
				NOT_AUTHENTICATED_CODE);
		return createErrorResponse(Collections.singletonList(errorField));
	}

	/**
	 * @param code error code in {@code Errors[0].code}
	 * @param message error detail in {@code Errors[0].message}
	 * @param params optional {@code Errors[0].params}
	 * @return tracer-style error payload
	 */
	private ErrorRes buildTracerErrorRes(String code, String message, List<String> params) {
		org.egov.tracer.model.Error error = new org.egov.tracer.model.Error();
		error.setCode(code);
		error.setMessage(message);
		error.setParams(params);
		ErrorRes errorRes = new ErrorRes();
		errorRes.setErrors(Collections.singletonList(error));
		return errorRes;
	}

	/**
	 * @param errorFields field-level validation errors
	 * @return legacy {@link ErrorResponse} wrapper
	 */
	private ErrorResponse createErrorResponse(List<ErrorField> errorFields) {
		final ResponseInfo responseInfo = ResponseInfo.builder().build();
		final Error error = Error.builder().code(HttpStatus.BAD_REQUEST.value()).fields(errorFields).build();
		return new ErrorResponse(responseInfo, error);
	}

}