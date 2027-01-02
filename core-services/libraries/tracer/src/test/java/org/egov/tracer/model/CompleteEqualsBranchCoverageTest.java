package org.egov.tracer.model;

import org.egov.tracer.config.TracerProperties;
import org.junit.jupiter.api.Test;

import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Exercises remaining Lombok {@code equals} / {@code hashCode} branches field-by-field.
 */
class CompleteEqualsBranchCoverageTest {

    @Test
    void apiDetailsNullFieldBranches() {
        assertEquals(new ApiDetails(), new ApiDetails());
        assertFieldDiff(
                new ApiDetails(),
                (ApiDetails a) -> a.setId("id"),
                (ApiDetails a) -> a.setUrl("u"),
                (ApiDetails a) -> a.setContentType("json"),
                (ApiDetails a) -> a.setMethodType("POST"),
                (ApiDetails a) -> a.setRequestBody("{}"),
                (ApiDetails a) -> {
                    Map<String, Object> h = new HashMap<>();
                    h.put("k", 1);
                    a.setRequestHeaders(h);
                },
                (ApiDetails a) -> a.setAdditionalDetails(1));
    }

    @Test
    void errorEntityNullFieldBranches() {
        ErrorEntity empty = new ErrorEntity();
        assertEquals(empty, new ErrorEntity());

        RuntimeException ex = new RuntimeException("e");
        assertFieldDiff(
                new ErrorEntity(),
                (ErrorEntity e) -> e.setException(ex),
                (ErrorEntity e) -> e.setErrorType(ErrorType.RECOVERABLE),
                (ErrorEntity e) -> e.setErrorCode("c"),
                (ErrorEntity e) -> e.setErrorMessage("m"),
                (ErrorEntity e) -> e.setAdditionalDetails("a"));

        ErrorEntity withEx = new ErrorEntity();
        withEx.setException(ex);
        ErrorEntity otherEx = new ErrorEntity();
        otherEx.setException(new RuntimeException("e"));
        assertNotEquals(withEx, otherEx);
    }

    @Test
    void errorDetailNullFieldBranches() {
        assertEquals(new ErrorDetail(), new ErrorDetail());
        ApiDetails api = ApiDetails.builder().id("1").build();
        ErrorEntity entity = ErrorEntity.builder().errorCode("c").build();
        assertFieldDiff(
                new ErrorDetail(),
                (ErrorDetail d) -> d.setApiDetails(api),
                (ErrorDetail d) -> d.setErrors(List.of(entity)));

        ErrorDetail left = new ErrorDetail(api, null);
        ErrorDetail right = new ErrorDetail(api, Collections.emptyList());
        assertNotEquals(left, right);
    }

    @Test
    void tracerPropertiesNullAndPrimitiveBranches() {
        TracerProperties defaults = new TracerProperties();
        assertEquals(defaults, new TracerProperties());

        TracerProperties full = new TracerProperties();
        full.setRequestLoggingEnabled(true);
        full.setKafkaMessageLoggingEnabled(true);
        full.setRestTemplateDetailedLoggingEnabled(true);
        full.setErrorsPublish(true);
        full.setErrorsTopic("t");
        full.setErrorDetailsTopic("d");
        full.setFilterSkipPattern("p");
        full.setShouldPublishErrorDetailsFlag(true);

        assertFieldDiff(
                new TracerProperties(),
                (TracerProperties p) -> p.setRequestLoggingEnabled(true),
                (TracerProperties p) -> p.setKafkaMessageLoggingEnabled(true),
                (TracerProperties p) -> p.setRestTemplateDetailedLoggingEnabled(true),
                (TracerProperties p) -> p.setErrorsPublish(true),
                (TracerProperties p) -> p.setErrorsTopic("t"),
                (TracerProperties p) -> p.setErrorDetailsTopic("d"),
                (TracerProperties p) -> p.setFilterSkipPattern("p"),
                (TracerProperties p) -> p.setShouldPublishErrorDetailsFlag(true));

        TracerProperties fullRef = full;
        assertTrue(full.equals(fullRef));
        assertNotEquals(full, defaults);
    }

    @Test
    void errorDetailDtoFieldBranches() {
        ErrorDetailDTO dto = new ErrorDetailDTO();
        dto.setUuid("u");
        dto.setRetryCount(1);
        dto.setStatus(Status.PENDING);
        assertEquals("u", dto.getUuid());
        assertEquals(Status.PENDING, dto.getStatus());
    }

    @Test
    void customExceptionNullMapConstructor() {
        CustomException ex = new CustomException((Map<String, String>) null);
        assertNull(ex.getErrors());
        assertNull(ex.getCode());
    }

    @SafeVarargs
    private static <T> void assertFieldDiff(T base, java.util.function.Consumer<T>... setters) {
        for (java.util.function.Consumer<T> setter : setters) {
            T left = cloneViaReflection(base);
            T right = cloneViaReflection(base);
            setter.accept(left);
            assertNotEquals(left, right, "only left set");
            setter.accept(right);
            assertEquals(left, right, "both set");
        }
    }

  @SuppressWarnings("unchecked")
  private static <T> T cloneViaReflection(T base) {
    if (base instanceof ApiDetails) {
      return (T) new ApiDetails();
    }
    if (base instanceof ErrorEntity) {
      return (T) new ErrorEntity();
    }
    if (base instanceof ErrorDetail) {
      return (T) new ErrorDetail();
    }
    if (base instanceof TracerProperties) {
      return (T) new TracerProperties();
    }
    throw new IllegalArgumentException("unsupported " + base.getClass());
  }
}