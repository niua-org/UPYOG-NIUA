package org.egov.tracer.model;

import lombok.Getter;
import lombok.Setter;

import java.util.Map;

/**
 * Application exception with an optional error code, message, and field-level error map.
 * Exposes Lombok-generated setters so downstream services (for example API gateway) can
 * populate fields after construction.
 */
@Setter
@Getter
@SuppressWarnings("java:S1165")
public class CustomException extends RuntimeException {

    private static final long serialVersionUID = 8859144435338793971L;

    // Not final: @Setter keeps gateway and other consumers able to mutate fields after construction.
    private String code;
    // Not final: see comment on {@link #code}.
    private String message;
    // Not final: see comment on {@link #code}.
    private Map<String, String> errors;

    /** Creates an empty exception; use setters to populate fields. */
    public CustomException() {
        super();
    }

    /**
     * Creates an exception with the given code and message.
     *
     * @param code    application-specific error code
     * @param message human-readable error message
     */
    public CustomException(String code, String message) {
        super();
        this.code = code;
        this.message = message;
    }

    /**
     * Creates an exception from a map of error keys to messages.
     *
     * @param errors map of errors; {@link #message} is derived from {@link Map#toString()} when non-null
     */
    public CustomException(Map<String, String> errors) {
        super();
        this.message = errors != null ? errors.toString() : null;
        this.errors = errors;
    }
}