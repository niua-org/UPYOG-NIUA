package org.egov.tracer.model;

import org.egov.tracer.config.TracerProperties;
import org.junit.jupiter.api.Test;

import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

import static org.junit.jupiter.api.Assertions.*;

class CombinatorialEqualsCoverageTest {

    @Test
    void tracerPropertiesBooleanCombinations() {
        for (int mask = 0; mask < 32; mask++) {
            TracerProperties left = propsFromBooleanMask(mask);
            TracerProperties same = propsFromBooleanMask(mask);
            assertEquals(left, same);
            assertEquals(left.hashCode(), same.hashCode());
            for (int bit = 0; bit < 5; bit++) {
                TracerProperties diff = propsFromBooleanMask(mask ^ (1 << bit));
                assertNotEquals(left, diff);
            }
        }
    }

    @Test
    void tracerPropertiesStringCombinations() {
        String[] samples = {null, "", "value"};
        for (String errorsTopic : samples) {
            for (String detailsTopic : samples) {
                for (String skip : samples) {
                    TracerProperties a = new TracerProperties();
                    a.setErrorsTopic(errorsTopic);
                    a.setErrorDetailsTopic(detailsTopic);
                    a.setFilterSkipPattern(skip);
                    TracerProperties b = new TracerProperties();
                    b.setErrorsTopic(errorsTopic);
                    b.setErrorDetailsTopic(detailsTopic);
                    b.setFilterSkipPattern(skip);
                    assertEquals(a, b);
                }
            }
        }
    }

    @Test
    void apiDetailsFieldMatrix() {
        ApiDetails base = fullApiDetails();
        assertEquals(base, fullApiDetails());
        mutateAndAssertNotEqual(base, d -> d.setId("other"));
        mutateAndAssertNotEqual(base, d -> d.setUrl("other"));
        mutateAndAssertNotEqual(base, d -> d.setContentType("text/plain"));
        mutateAndAssertNotEqual(base, d -> d.setMethodType("GET"));
        mutateAndAssertNotEqual(base, d -> d.setRequestBody("other"));
        mutateAndAssertNotEqual(base, d -> d.setRequestHeaders(Map.of("k2", 2)));
        mutateAndAssertNotEqual(base, d -> d.setAdditionalDetails(Boolean.FALSE));

        ApiDetails nulls = new ApiDetails();
        ApiDetails oneField = new ApiDetails();
        oneField.setId("only");
        assertNotEquals(nulls, oneField);
        oneField.setId(null);
        oneField.setUrl("only");
        assertNotEquals(nulls, oneField);
    }

    @Test
    void errorEntityFieldMatrix() {
        RuntimeException ex = new RuntimeException();
        ErrorEntity base =
                ErrorEntity.builder()
                        .errorCode("c")
                        .errorMessage("m")
                        .errorType(ErrorType.RECOVERABLE)
                        .exception(ex)
                        .additionalDetails("a")
                        .build();
        assertEquals(base, ErrorEntity.builder()
                .errorCode("c")
                .errorMessage("m")
                .errorType(ErrorType.RECOVERABLE)
                .exception(ex)
                .additionalDetails("a")
                .build());

        mutateAndAssertNotEqual(base, e -> e.setErrorCode("x"));
        mutateAndAssertNotEqual(base, e -> e.setErrorMessage("x"));
        mutateAndAssertNotEqual(base, e -> e.setErrorType(ErrorType.NON_RECOVERABLE));
        mutateAndAssertNotEqual(base, e -> e.setException(new RuntimeException()));
        mutateAndAssertNotEqual(base, e -> e.setAdditionalDetails("b"));
    }

    @Test
    void errorDetailFieldMatrix() {
        ApiDetails api = ApiDetails.builder().id("1").build();
        ErrorEntity entity = ErrorEntity.builder().errorCode("e").build();
        ErrorDetail base = ErrorDetail.builder().apiDetails(api).errors(List.of(entity)).build();
        mutateAndAssertNotEqual(base, d -> d.setApiDetails(ApiDetails.builder().id("2").build()));
        mutateAndAssertNotEqual(base, d -> d.setErrors(List.of()));

        ErrorDetail leftNullApi = new ErrorDetail(null, List.of(entity));
        ErrorDetail rightNullApi = new ErrorDetail(null, List.of(entity));
        assertEquals(leftNullApi, rightNullApi);
        rightNullApi.setErrors(Collections.emptyList());
        assertNotEquals(leftNullApi, rightNullApi);
    }

    private static TracerProperties propsFromBooleanMask(int mask) {
        TracerProperties p = new TracerProperties();
        p.setRequestLoggingEnabled((mask & 1) != 0);
        p.setKafkaMessageLoggingEnabled((mask & 2) != 0);
        p.setRestTemplateDetailedLoggingEnabled((mask & 4) != 0);
        p.setErrorsPublish((mask & 8) != 0);
        p.setShouldPublishErrorDetailsFlag((mask & 16) != 0);
        return p;
    }

    private static ApiDetails fullApiDetails() {
        Map<String, Object> headers = new HashMap<>();
        headers.put("h", 1);
        return ApiDetails.builder()
                .id("id")
                .url("url")
                .contentType("application/json")
                .methodType("POST")
                .requestBody("{}")
                .requestHeaders(headers)
                .additionalDetails(1)
                .build();
    }

    private static <T> void mutateAndAssertNotEqual(T base, Consumer<T> mutation) {
        @SuppressWarnings("unchecked")
        T copy = (T) copyOf(base);
        mutation.accept(copy);
        assertNotEquals(base, copy);
    }

    private static Object copyOf(Object base) {
        if (base instanceof ApiDetails api) {
            return ApiDetails.builder()
                    .id(api.getId())
                    .url(api.getUrl())
                    .contentType(api.getContentType())
                    .methodType(api.getMethodType())
                    .requestBody(api.getRequestBody())
                    .requestHeaders(api.getRequestHeaders() == null ? null : new HashMap<>(api.getRequestHeaders()))
                    .additionalDetails(api.getAdditionalDetails())
                    .build();
        }
        if (base instanceof ErrorEntity e) {
            return ErrorEntity.builder()
                    .errorCode(e.getErrorCode())
                    .errorMessage(e.getErrorMessage())
                    .errorType(e.getErrorType())
                    .exception(e.getException())
                    .additionalDetails(e.getAdditionalDetails())
                    .build();
        }
        if (base instanceof ErrorDetail d) {
            return ErrorDetail.builder().apiDetails(d.getApiDetails()).errors(d.getErrors()).build();
        }
        throw new IllegalArgumentException();
    }
}