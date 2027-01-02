package org.egov.tracer.testsupport;

import org.springframework.http.HttpInputMessage;
import org.springframework.http.converter.HttpMessageNotReadableException;

/** Builds {@link HttpMessageNotReadableException} without deprecated two-argument constructors. */
public final class HttpMessageNotReadableExceptions {

    private HttpMessageNotReadableExceptions() {}

    public static HttpMessageNotReadableException withMessage(String message) {
        return new HttpMessageNotReadableException(message, (HttpInputMessage) null);
    }

    public static HttpMessageNotReadableException withMessageAndCause(String message, Throwable cause) {
        return new HttpMessageNotReadableException(message, cause, (HttpInputMessage) null);
    }
}