package org.egov.constants;

/**
 * Shared constants for localization message search validation and API contracts.
 */
public final class LocalizationConstants {

	private LocalizationConstants() {
		throw new UnsupportedOperationException("Utility class");
	}

	/** Error code when search is attempted without an effective module list. */
	public static final String MODULE_REQUIRED = "MODULE_REQUIRED";

	/** Error code when the parsed module list exceeds {@code egov.localization.search.max-modules}. */
	public static final String TOO_MANY_MODULES = "TOO_MANY_MODULES";

	/** Error code when a module name exceeds {@code egov.localization.search.max-module-name-length}. */
	public static final String INVALID_MODULE = "INVALID_MODULE";

	/** Query/body parameter name for the module list on search endpoints. */
	public static final String MODULE_PARAM = "module";

	/** Detail message paired with {@link #MODULE_REQUIRED}. */
	public static final String MODULE_REQUIRED_MESSAGE = "Search requires at least one module name";

	/**
	 * {@link String#format} pattern for {@link #TOO_MANY_MODULES} detail text; one {@code int} argument
	 * (the configured maximum).
	 */
	public static final String TOO_MANY_MODULES_MESSAGE_FORMAT = "Search accepts at most %d modules per request";

	/**
	 * {@link String#format} pattern for {@link #INVALID_MODULE} detail text; one {@code int} argument
	 * (the configured maximum length).
	 */
	public static final String INVALID_MODULE_MESSAGE_FORMAT = "Module name exceeds maximum length of %d";

	/** Fallback locale whose default-tenant messages fill codes missing in the requested locale. */
	public static final String ENGLISH_INDIA = "en_IN";

}