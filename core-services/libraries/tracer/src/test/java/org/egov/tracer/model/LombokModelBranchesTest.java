package org.egov.tracer.model;

import org.egov.tracer.config.TracerProperties;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Exercises Lombok-generated equals/hashCode/toString branches for JaCoCo.
 */
class LombokModelBranchesTest {

    @Test
    void tracerPropertiesEqualsAndHashCode() {
        TracerProperties a = new TracerProperties();
        TracerProperties b = new TracerProperties();
        assertEquals(a, b);
        assertEquals(a.hashCode(), b.hashCode());
        assertNotNull(a.toString());

        a.setRequestLoggingEnabled(true);
        assertNotEquals(a, b);
        b.setRequestLoggingEnabled(true);
        assertEquals(a, b);

        a.setKafkaMessageLoggingEnabled(true);
        assertNotEquals(a, b);
        b.setKafkaMessageLoggingEnabled(true);

        a.setRestTemplateDetailedLoggingEnabled(true);
        b.setRestTemplateDetailedLoggingEnabled(true);
        a.setErrorsPublish(true);
        b.setErrorsPublish(true);
        a.setErrorsTopic("e");
        b.setErrorsTopic("e");
        a.setErrorDetailsTopic("d");
        b.setErrorDetailsTopic("d");
        a.setFilterSkipPattern(".*");
        b.setFilterSkipPattern(".*");
        a.setShouldPublishErrorDetailsFlag(true);
        b.setShouldPublishErrorDetailsFlag(true);
        assertEquals(a, b);

        assertNotEquals(a, new Object());
        assertEquals(a, a);
    }

    @Test
    void apiDetailsAndErrorEntityEquals() {
        ApiDetails x = ApiDetails.builder().id("1").url("u").contentType("json").methodType("POST")
                .requestBody("{}").requestHeaders(Map.of("h", "v")).additionalDetails(1).build();
        ApiDetails y = ApiDetails.builder().id("1").url("u").contentType("json").methodType("POST")
                .requestBody("{}").requestHeaders(Map.of("h", "v")).additionalDetails(1).build();
        assertEquals(x, y);
        y.setId("2");
        assertNotEquals(x, y);

        ErrorEntity e1 = ErrorEntity.builder().errorCode("c").errorMessage("m").errorType(ErrorType.RECOVERABLE)
                .exception(new RuntimeException()).additionalDetails("a").build();
        ErrorEntity e2 = ErrorEntity.builder().errorCode("c").errorMessage("m").errorType(ErrorType.RECOVERABLE)
                .exception(new RuntimeException()).additionalDetails("a").build();
        assertEquals(e1.getErrorCode(), e2.getErrorCode());
        assertNotNull(e1.toString());
        e2.setErrorCode("x");
        assertNotEquals(e1, e2);
    }

    @Test
    void errorDetailAndAuditEquals() {
        ErrorDetail d1 = new ErrorDetail(new ApiDetails(), List.of());
        ErrorDetail d2 = ErrorDetail.builder().apiDetails(new ApiDetails()).errors(List.of()).build();
        assertEquals(d1.getApiDetails(), d2.getApiDetails());
        assertEquals(d1.getErrors(), d2.getErrors());

        AuditDetails ad1 = AuditDetails.builder().createdBy("a").lastModifiedBy("b").createdTime(1L).lastModifiedTime(2L).build();
        AuditDetails ad2 = AuditDetails.builder().createdBy("a").lastModifiedBy("b").createdTime(1L).lastModifiedTime(2L).build();
        assertEquals(ad1.getCreatedBy(), ad2.getCreatedBy());
        ad2.setCreatedBy("c");
        assertNotEquals(ad1.getCreatedBy(), ad2.getCreatedBy());
    }

    @Test
    void errorResErrorQueueContractAndErrorDetailDto() {
        ErrorRes r1 = new ErrorRes();
        r1.setErrors(List.of(new Error()));
        ErrorRes r2 = new ErrorRes();
        r2.setErrors(List.of(new Error()));
        assertEquals(r1.getErrors().size(), r2.getErrors().size());

        ErrorQueueContract c1 = ErrorQueueContract.builder().id("1").source("s").body(Map.of()).ts(1L).message("m").build();
        ErrorQueueContract c2 = ErrorQueueContract.builder().id("1").source("s").body(Map.of()).ts(1L).message("m").build();
        assertEquals(c1.getId(), c2.getId());
        assertEquals(c1.getMessage(), c2.getMessage());

        ErrorDetailDTO dto = new ErrorDetailDTO("u", ad(), 0, Status.PENDING);
        dto.setApiDetails(new ApiDetails());
        assertEquals("u", dto.getUuid());
        ErrorDetailDTO other = new ErrorDetailDTO();
        other.setUuid("u");
        other.setAuditDetails(ad());
        other.setRetryCount(0);
        other.setStatus(Status.PENDING);
        other.setApiDetails(new ApiDetails());
        assertEquals(dto.getUuid(), other.getUuid());
        assertEquals(dto.getStatus(), other.getStatus());
    }

    @Test
    void errorFourArgConstructorAndCustomExceptionEmptyMap() {
        Error error = new Error("i", "c", "m", "d");
        error.setParentId("p");
        assertEquals("p", error.getParentId());

        CustomException withEmpty = new CustomException(new HashMap<>());
        assertTrue(withEmpty.getErrors().isEmpty());
        CustomException self = new CustomException("a", "b");
        assertEquals("a", self.getCode());
        assertEquals("b", self.getMessage());
    }

    private static AuditDetails ad() {
        return AuditDetails.builder().createdTime(1L).lastModifiedTime(1L).build();
    }
}