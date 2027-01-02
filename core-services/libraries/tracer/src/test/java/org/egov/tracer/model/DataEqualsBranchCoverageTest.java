package org.egov.tracer.model;

import org.egov.tracer.config.TracerProperties;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class DataEqualsBranchCoverageTest {

    @Test
    void apiDetailsEqualsBranches() {
        ApiDetails base = fullApi();
        assertEquals(base, fullApi());
        assertNotEquals(base, ApiDetails.builder().id("x").url("url").contentType("application/json").methodType("POST")
                .requestBody("{}").requestHeaders(Map.of("h", 1)).additionalDetails(1).build());
        assertNotEquals(base, ApiDetails.builder().id("id").url("x").contentType("application/json").methodType("POST")
                .requestBody("{}").requestHeaders(Map.of("h", 1)).additionalDetails(1).build());
        assertNotEquals(base, ApiDetails.builder().id("id").url("url").contentType("x").methodType("POST")
                .requestBody("{}").requestHeaders(Map.of("h", 1)).additionalDetails(1).build());
        assertNotEquals(base, ApiDetails.builder().id("id").url("url").contentType("application/json").methodType("GET")
                .requestBody("{}").requestHeaders(Map.of("h", 1)).additionalDetails(1).build());
        assertNotEquals(base, ApiDetails.builder().id("id").url("url").contentType("application/json").methodType("POST")
                .requestBody("x").requestHeaders(Map.of("h", 1)).additionalDetails(1).build());
        assertNotEquals(base, ApiDetails.builder().id("id").url("url").contentType("application/json").methodType("POST")
                .requestBody("{}").requestHeaders(Map.of("a", "b")).additionalDetails(1).build());
        assertNotEquals(base, ApiDetails.builder().id("id").url("url").contentType("application/json").methodType("POST")
                .requestBody("{}").requestHeaders(Map.of("h", 1)).additionalDetails(2).build());
        assertNotEquals(null, base);
        assertEquals(false, base.equals(null));
        assertNotEquals("x", base);
        assertEquals(false, base.equals("x"));
    }

    @Test
    void errorEntityAndDetailEqualsBranches() {
        RuntimeException ex = new RuntimeException("e");
        ErrorEntity base = ErrorEntity.builder().errorCode("c").errorMessage("m").errorType(ErrorType.RECOVERABLE)
                .exception(ex).additionalDetails("a").build();
        assertEquals(base, ErrorEntity.builder().errorCode("c").errorMessage("m").errorType(ErrorType.RECOVERABLE)
                .exception(ex).additionalDetails("a").build());
        assertNotEquals(base, ErrorEntity.builder().errorCode("x").errorMessage("m").errorType(ErrorType.RECOVERABLE)
                .exception(new RuntimeException("e")).additionalDetails("a").build());
        assertNotEquals(base, ErrorEntity.builder().errorCode("c").errorMessage("x").errorType(ErrorType.RECOVERABLE)
                .exception(new RuntimeException("e")).additionalDetails("a").build());
        assertNotEquals(base, ErrorEntity.builder().errorCode("c").errorMessage("m").errorType(ErrorType.NON_RECOVERABLE)
                .exception(new RuntimeException("e")).additionalDetails("a").build());
        assertNotEquals(base, ErrorEntity.builder().errorCode("c").errorMessage("m").errorType(ErrorType.RECOVERABLE)
                .exception(new RuntimeException("e")).additionalDetails("b").build());

        ErrorDetail detail = ErrorDetail.builder().apiDetails(fullApi()).errors(List.of(base)).build();
        assertEquals(detail, ErrorDetail.builder().apiDetails(fullApi()).errors(List.of(base)).build());
        assertNotEquals(detail, ErrorDetail.builder().apiDetails(fullApi()).errors(List.of()).build());
    }

    @Test
    void tracerPropertiesEqualsBranches() {
        TracerProperties base = fullProps();
        assertEquals(base, fullProps());
        assertNotEquals(base, toggled(p -> p.setRequestLoggingEnabled(false)));
        assertNotEquals(base, toggled(p -> p.setKafkaMessageLoggingEnabled(false)));
        assertNotEquals(base, toggled(p -> p.setRestTemplateDetailedLoggingEnabled(false)));
        assertNotEquals(base, toggled(p -> p.setErrorsPublish(false)));
        assertNotEquals(base, toggled(p -> p.setErrorsTopic("other")));
        assertNotEquals(base, toggled(p -> p.setErrorDetailsTopic("other")));
        assertNotEquals(base, toggled(p -> p.setFilterSkipPattern("x")));
        assertNotEquals(base, toggled(p -> p.setShouldPublishErrorDetailsFlag(false)));
    }

    private static TracerProperties toggled(java.util.function.Consumer<TracerProperties> c) {
        TracerProperties p = fullProps();
        c.accept(p);
        return p;
    }

  private static ApiDetails fullApi() {
    return ApiDetails.builder()
        .id("id")
        .url("url")
        .contentType("application/json")
        .methodType("POST")
        .requestBody("{}")
        .requestHeaders(Map.of("h", 1))
        .additionalDetails(1)
        .build();
  }

  private static TracerProperties fullProps() {
    TracerProperties p = new TracerProperties();
    p.setRequestLoggingEnabled(true);
    p.setKafkaMessageLoggingEnabled(true);
    p.setRestTemplateDetailedLoggingEnabled(true);
    p.setErrorsPublish(true);
    p.setErrorsTopic("e");
    p.setErrorDetailsTopic("d");
    p.setFilterSkipPattern(".*");
    p.setShouldPublishErrorDetailsFlag(true);
    return p;
  }
}