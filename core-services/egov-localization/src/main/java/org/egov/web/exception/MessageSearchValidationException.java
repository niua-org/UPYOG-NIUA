package org.egov.web.exception;

/**
 * Search request failed validation before loading messages (module required, too many modules,
 * or module name too long). Handled locally so {@link org.egov.tracer.model.CustomException}
 * from persistence keeps the tracer {@code Errors[]} contract.
 */
public class MessageSearchValidationException extends RuntimeException {

	private static final long serialVersionUID = 1L;

	private final String code;

	/**
	 * @param code error code returned in the API response (for example {@code MODULE_REQUIRED})
	 * @param message human-readable detail
	 */
	public MessageSearchValidationException(String code, String message) {
		super(message);
		this.code = code;
	}

	/** @return API error code */
	public String getCode() {
		return code;
	}

}