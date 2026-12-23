package org.egov.tracer.model;

import org.egov.tracer.config.TracerProperties;
import org.junit.jupiter.api.Test;

import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class ExhaustiveLombokEqualsTest {

    @Test
    void apiDetailsPairwiseNullFields() {
        assertMutualExclusiveField(
                new ApiDetails(),
                new ApiDetails(),
                (ApiDetails a) -> a.setId("a"),
                (ApiDetails a) -> a.setUrl("u"),
                (ApiDetails a) -> a.setContentType("json"),
                (ApiDetails a) -> a.setMethodType("POST"),
                (ApiDetails a) -> a.setRequestBody("b"),
                (ApiDetails a) -> a.setRequestHeaders(Collections.emptyMap()),
                (ApiDetails a) -> a.setAdditionalDetails(Boolean.TRUE));
    }

    @Test
    void errorEntityPairwiseNullFields() {
        RuntimeException ex = new RuntimeException();
        assertMutualExclusiveField(
                new ErrorEntity(),
                new ErrorEntity(),
                (ErrorEntity e) -> e.setException(ex),
                (ErrorEntity e) -> e.setErrorType(ErrorType.RECOVERABLE),
                (ErrorEntity e) -> e.setErrorCode("c"),
                (ErrorEntity e) -> e.setErrorMessage("m"),
                (ErrorEntity e) -> e.setAdditionalDetails(1));
    }

    @Test
    void errorDetailPairwiseNullFields() {
        ApiDetails api = ApiDetails.builder().id("1").build();
        ErrorEntity entity = ErrorEntity.builder().errorCode("e").build();
        assertMutualExclusiveField(
                new ErrorDetail(),
                new ErrorDetail(),
                (ErrorDetail d) -> d.setApiDetails(api),
                (ErrorDetail d) -> d.setErrors(List.of(entity)));

        ErrorDetail bothNullLists = new ErrorDetail();
        bothNullLists.setApiDetails(api);
        ErrorDetail emptyList = new ErrorDetail();
        emptyList.setApiDetails(api);
        emptyList.setErrors(List.of());
        assertNotEquals(bothNullLists, emptyList);
    }

    @Test
    void tracerPropertiesPairwiseFalseTrue() {
        TracerProperties defaults = new TracerProperties();
        TracerProperties toggled = new TracerProperties();
        toggled.setRequestLoggingEnabled(true);
        assertNotEquals(defaults, toggled);
        assertNotEquals(defaults, toggled(t -> t.setKafkaMessageLoggingEnabled(true)));
        assertNotEquals(defaults, toggled(t -> t.setRestTemplateDetailedLoggingEnabled(true)));
        assertNotEquals(defaults, toggled(t -> t.setErrorsPublish(true)));
        assertNotEquals(defaults, toggled(t -> t.setShouldPublishErrorDetailsFlag(true)));

        TracerProperties s1 = new TracerProperties();
        s1.setErrorsTopic("a");
        TracerProperties s2 = new TracerProperties();
        s2.setErrorsTopic("b");
        assertNotEquals(s1, s2);

        s2.setErrorsTopic("a");
        assertEquals(s1, s2);
    }

    @Test
    void modelConstructorsAndHashCodes() {
        assertDoesNotThrow(() -> {
            new AuditDetails().hashCode();
            new ErrorRes().hashCode();
            new Error().hashCode();
            new ErrorQueueContract().hashCode();
            ErrorQueueContract.builder().id("1").build();
            new ApiDetails().hashCode();
            ApiDetails.builder().build();
            new ErrorEntity().hashCode();
            ErrorEntity.builder().build();
            new ErrorDetail().hashCode();
            ErrorDetail.builder().build();
            new TracerProperties().hashCode();
        });
    }

    @SafeVarargs
    private static <T> void assertMutualExclusiveField(
            T leftBase, T rightBase, java.util.function.Consumer<T>... setters) {
        for (java.util.function.Consumer<T> setter : setters) {
            @SuppressWarnings("unchecked")
            T left = (T) cloneShallow(leftBase);
            @SuppressWarnings("unchecked")
            T right = (T) cloneShallow(rightBase);
            setter.accept(left);
            assertNotEquals(left, right);
            setter.accept(right);
            assertEquals(left, right);
            assertEquals(left.hashCode(), right.hashCode());
        }
    }

    private static Object cloneShallow(Object o) {
        if (o instanceof ApiDetails) {
            return new ApiDetails();
        }
        if (o instanceof ErrorEntity) {
            return new ErrorEntity();
        }
        if (o instanceof ErrorDetail) {
            return new ErrorDetail();
        }
        if (o instanceof TracerProperties) {
            return new TracerProperties();
        }
        throw new IllegalArgumentException();
    }

    private static TracerProperties toggled(java.util.function.Consumer<TracerProperties> c) {
        TracerProperties p = new TracerProperties();
        c.accept(p);
        return p;
    }
}