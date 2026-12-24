package org.egov.id.exception;

import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.egov.id.config.PropertiesManager;
import org.egov.id.model.Error;
import org.egov.id.model.ErrorRes;
import org.egov.id.model.IDSeqNotFoundException;
import org.egov.id.model.IDSeqOverflowException;
import org.egov.id.model.InvalidIDFormatException;
import org.egov.id.model.RequestInfo;
import org.egov.id.model.ResponseInfo;
import org.egov.id.model.ResponseStatusEnum;
import org.springframework.http.HttpStatus;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.WebRequest;

@RestControllerAdvice
public class GlobalExceptionHandler {

	private final PropertiesManager propertiesManager;

	public GlobalExceptionHandler(PropertiesManager propertiesManager) {
		this.propertiesManager = propertiesManager;
	}

	/**
	 * Handles bean-validation failures on incoming REST payloads.
	 *
	 * @param ex validation exception from Spring MVC
	 * @return standardized error response with field messages
	 */
	@ExceptionHandler(MethodArgumentNotValidException.class)
	@ResponseStatus(HttpStatus.BAD_REQUEST)
	public ErrorRes processValidationError(MethodArgumentNotValidException ex) {
		Map<String, String> errors = new HashMap<>();
		for (final FieldError error : ex.getBindingResult().getFieldErrors()) {
			errors.put(error.getField(), error.getDefaultMessage());
		}

		Error error = new Error(HttpStatus.BAD_REQUEST.toString(), propertiesManager.getInvalidInput(), null, errors);
		List<Error> errorList = new ArrayList<>();
		errorList.add(error);
		ResponseInfo responseInfo = new ResponseInfo();
		responseInfo.setStatus(ResponseStatusEnum.FAILED);
		return new ErrorRes(responseInfo, errorList);
	}

	/**
	 * General exception handler for domain-specific and unexpected errors.
	 *
	 * @param ex  thrown exception
	 * @param req web request context
	 * @return standardized error response
	 */
	@ExceptionHandler(value = { Exception.class })
	public ErrorRes unknownException(Exception ex, WebRequest req) {
		if (ex instanceof InvalidIDFormatException invalidIdFormatException) {
			return buildErrorResFromRequestInfo(invalidIdFormatException.getCustomMsg(),
					invalidIdFormatException.getRequestInfo());
		}
		if (ex instanceof IDSeqOverflowException seqOverflowException) {
			return buildErrorResFromRequestInfo(seqOverflowException.getCustomMsg(),
					seqOverflowException.getRequestInfo());
		}
		if (ex instanceof IDSeqNotFoundException seqNotFoundException) {
			return buildErrorResFromRequestInfo(seqNotFoundException.getCustomMsg(),
					seqNotFoundException.getRequestInfo());
		}
		Error error = new Error(HttpStatus.BAD_REQUEST.toString(), ex.getMessage(), null, new HashMap<>());
		ResponseInfo responseInfo = new ResponseInfo();
		responseInfo.setStatus(ResponseStatusEnum.FAILED);
		List<Error> errorList = new ArrayList<>();
		errorList.add(error);
		return new ErrorRes(responseInfo, errorList);
	}

	private ErrorRes buildErrorResFromRequestInfo(String customMsg, RequestInfo requestInfo) {
		Error error = new Error(HttpStatus.BAD_REQUEST.toString(), customMsg, null, new HashMap<>());
		ResponseInfo responseInfo = new ResponseInfo();
		responseInfo.setApiId(requestInfo.getApiId());
		responseInfo.setVer(requestInfo.getVer());
		responseInfo.setMsgId(requestInfo.getMsgId());
		responseInfo.setTs(Instant.now().toEpochMilli());
		responseInfo.setStatus(ResponseStatusEnum.FAILED);
		List<Error> errorList = new ArrayList<>();
		errorList.add(error);
		return new ErrorRes(responseInfo, errorList);
	}

}