package org.egov.tracer.model;

import org.junit.jupiter.api.Test;
import org.springframework.validation.BindException;
import org.springframework.validation.BindingResult;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.mock;

class ModelCoverageTest {

    @Test
    void customExceptionConstructorsAndGetters() {
        CustomException empty = new CustomException();
        assertNull(empty.getCode());
        assertNull(empty.getMessage());
        assertNull(empty.getErrors());

        CustomException coded = new CustomException("C", "M");
        assertEquals("C", coded.getCode());
        assertEquals("M", coded.getMessage());

        Map<String, String> errs = Map.of("k", "v");
        CustomException mapEx = new CustomException(errs);
        assertEquals(errs, mapEx.getErrors());
    }

    @Test
    void customExceptionSetters() {
        CustomException ex = new CustomException();
        ex.setCode("GATEWAY");
        ex.setMessage("gateway message");
        Map<String, String> errors = Map.of("field", "invalid");
        ex.setErrors(errors);
        assertEquals("GATEWAY", ex.getCode());
        assertEquals("gateway message", ex.getMessage());
        assertEquals(errors, ex.getErrors());
    }

    @Test
    void serviceCallException() {
        ServiceCallException ex = new ServiceCallException("{\"Errors\":[]}");
        assertEquals("{\"Errors\":[]}", ex.getError());
        assertNotNull(ex.toString());

        ServiceCallException noArg = new ServiceCallException();
        assertNull(noArg.getError());
    }

    @Test
    void customBindingResultException() {
        BindingResult bindingResult = mock(BindingResult.class);
        CustomBindingResultExceprion ex = new CustomBindingResultExceprion(bindingResult);
        assertSame(bindingResult, ex.getBindingResult());
    }

    @Test
    void auditDetailsNoArgsAndErrorModels() {
        AuditDetails audit = new AuditDetails();
        audit.setCreatedBy("a");
        audit.setLastModifiedBy("b");
        audit.setCreatedTime(1L);
        audit.setLastModifiedTime(2L);
        assertEquals("b", audit.getLastModifiedBy());

        ErrorQueueContract contract = new ErrorQueueContract();
        contract.setCorrelationId("c");
        contract.setErrorRes(new ErrorRes());

        Error allArgs = new Error("i", "p", "c", "m", "d", List.of("x"));
        assertEquals("p", allArgs.getParentId());

        ErrorDetailDTO dto = new ErrorDetailDTO();
        dto.setRetryCount(1);
        assertEquals(1, dto.getRetryCount());
        assertNotNull(dto.toString());
        assertNull(new AuditDetails().getLastModifiedTime());
    }

    @Test
    void errorAndErrorRes() {
        Error e = new Error("id", "code", "msg", "desc");
        assertEquals("id", e.getId());
        assertEquals("code", e.getCode());
        e.setParams(List.of("p"));
        assertEquals(List.of("p"), e.getParams());

        ErrorRes res = new ErrorRes();
        res.setErrors(List.of(e));
        assertEquals(1, res.getErrors().size());
        assertNotNull(res.toString());
    }

    @Test
    void errorQueueContractBuilder() {
        ErrorQueueContract contract = ErrorQueueContract.builder()
                .id("id")
                .source("src")
                .body("body")
                .ts(1L)
                .message("m")
                .build();
        assertEquals("id", contract.getId());
        assertNotNull(contract.toString());
    }

    @Test
    void errorDetailDtoAndRelated() {
        ApiDetails api = ApiDetails.builder().url("u").id("api-id").build();
        ErrorEntity entity = ErrorEntity.builder()
                .errorCode("E")
                .errorType(ErrorType.RECOVERABLE)
                .build();
        ErrorDetail detail = ErrorDetail.builder().apiDetails(api).errors(List.of(entity)).build();
        assertEquals("u", detail.getApiDetails().getUrl());

        ErrorDetailDTO dto = new ErrorDetailDTO();
        dto.setUuid("u");
        dto.setStatus(Status.PENDING);
        dto.setRetryCount(0);
        dto.setApiDetails(api);
        assertEquals(Status.PENDING, dto.getStatus());

        AuditDetails audit = AuditDetails.builder().createdTime(1L).lastModifiedTime(2L).build();
        assertEquals(1L, audit.getCreatedTime());
    }

    @Test
    void errorTypeAndStatusEnums() {
        assertEquals("RECOVERABLE", ErrorType.RECOVERABLE.toString());
        assertEquals(ErrorType.RECOVERABLE, ErrorType.fromValue("recoverable"));
        assertNull(ErrorType.fromValue("unknown"));

        assertEquals("PENDING", Status.PENDING.toString());
        assertEquals(Status.SUCCESS, Status.fromValue("SUCCESS"));
        assertNull(Status.fromValue("nope"));
    }
}