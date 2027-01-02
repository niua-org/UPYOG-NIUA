package org.upyog.family.testsupport;

import org.egov.tracer.model.CustomException;
import org.junit.jupiter.api.function.Executable;

/**
 * Sonar S5778: assertThrows lambdas must contain a single invocation that may throw.
 */
public final class CustomExceptionTestSupport {

    private CustomExceptionTestSupport() {
    }

    public static CustomException assertThrows(Executable executable) {
        return org.junit.jupiter.api.Assertions.assertThrows(CustomException.class, executable);
    }
}