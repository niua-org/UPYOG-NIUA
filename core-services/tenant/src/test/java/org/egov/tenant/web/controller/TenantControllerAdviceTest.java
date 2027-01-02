package org.egov.tenant.web.controller;

import org.egov.common.contract.response.ErrorResponse;
import org.egov.tenant.domain.exception.DuplicateTenantCodeException;
import org.egov.tenant.domain.exception.InvalidTenantDetailsException;
import org.egov.tenant.domain.exception.TenantInvalidCodeException;
import org.egov.tenant.domain.model.Tenant;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class TenantControllerAdviceTest {

    private final TenantControllerAdvice advice = new TenantControllerAdvice();

    @Test
    void handlesInvalidTenantDetails() {
        Tenant tenant = Tenant.builder().code("x").build();
        ErrorResponse response = advice.handleInvalidTenantDetailsException(new InvalidTenantDetailsException(tenant));
        assertThat(response.getError().getFields()).isNotEmpty();
    }

    @Test
    void handlesDuplicateTenantCode() {
        Tenant tenant = Tenant.builder().code("x").build();
        ErrorResponse response = advice.handleDuplicateTenantCodeException(new DuplicateTenantCodeException(tenant));
        assertThat(response.getError().getFields()).isNotEmpty();
    }

    @Test
    void handlesInvalidTenantCodeOnUpdate() {
        Tenant tenant = Tenant.builder().code("x").build();
        ErrorResponse response = advice.handleTenantCodeExitException(new TenantInvalidCodeException(tenant));
        assertThat(response.getError().getFields()).isNotEmpty();
    }
}