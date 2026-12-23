package org.egov.tracer.model;

import org.egov.tracer.config.TracerProperties;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class LombokEqualsBytecodeBranchesTest {

    @Test
    void apiDetailsEqualsSpecialBranches() {
        assertNotEquals(new ApiDetails(), "not-api");

        assertNullAsymmetry(new ApiDetails(), a -> a.setId("id"));
        assertNullAsymmetry(new ApiDetails(), a -> a.setUrl("url"));
        assertNullAsymmetry(new ApiDetails(), a -> a.setContentType("json"));
        assertNullAsymmetry(new ApiDetails(), a -> a.setMethodType("POST"));
        assertNullAsymmetry(new ApiDetails(), a -> a.setRequestBody("body"));
        assertNullAsymmetry(new ApiDetails(), a -> a.setRequestHeaders(Map.of("k", 1)));
        assertNullAsymmetry(new ApiDetails(), a -> a.setAdditionalDetails(9));
    }

    @Test
    void errorEntityEqualsSpecialBranches() {
        assertNotEquals(new ErrorEntity(), "x");

        assertNullAsymmetry(new ErrorEntity(), e -> e.setErrorCode("c"));
        assertNullAsymmetry(new ErrorEntity(), e -> e.setErrorMessage("m"));
        assertNullAsymmetry(new ErrorEntity(), e -> e.setErrorType(ErrorType.RECOVERABLE));
        assertNullAsymmetry(new ErrorEntity(), e -> e.setException(new RuntimeException()));
        assertNullAsymmetry(new ErrorEntity(), e -> e.setAdditionalDetails("a"));
    }

    @Test
    void errorDetailEqualsSpecialBranches() {
        assertNotEquals(new ErrorDetail(), "x");

        ErrorDetail left = new ErrorDetail();
        ErrorDetail right = new ErrorDetail();
        right.setApiDetails(ApiDetails.builder().id("1").build());
        assertNotEquals(left, right);

        left.setApiDetails(ApiDetails.builder().id("1").build());
        right.setErrors(null);
        left.setErrors(null);
        assertEquals(left, right);
    }

    @Test
    void tracerPropertiesEqualsSpecialBranches() {
        assertNotEquals(new TracerProperties(), "x");

        assertNullAsymmetry(new TracerProperties(), p -> p.setErrorsTopic("t"));
        assertNullAsymmetry(new TracerProperties(), p -> p.setErrorDetailsTopic("d"));
        assertNullAsymmetry(new TracerProperties(), p -> p.setFilterSkipPattern("p"));
    }

    private static <T> void assertNullAsymmetry(T empty, java.util.function.Consumer<T> populate) {
        T other = cloneEmpty(empty);
        populate.accept(other);
        assertNotEquals(empty, other);

        T leftPopulated = cloneEmpty(empty);
        populate.accept(leftPopulated);
        T rightEmpty = cloneEmpty(empty);
        assertNotEquals(leftPopulated, rightEmpty);
    }

    @SuppressWarnings("unchecked")
    private static <T> T cloneEmpty(T seed) {
        if (seed instanceof ApiDetails) {
            return (T) new ApiDetails();
        }
        if (seed instanceof ErrorEntity) {
            return (T) new ErrorEntity();
        }
        if (seed instanceof ErrorDetail) {
            return (T) new ErrorDetail();
        }
        if (seed instanceof TracerProperties) {
            return (T) new TracerProperties();
        }
        throw new IllegalArgumentException();
    }
}