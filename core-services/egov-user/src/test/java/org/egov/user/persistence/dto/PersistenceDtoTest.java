package org.egov.user.persistence.dto;

import org.egov.common.contract.request.RequestInfo;
import org.egov.common.contract.response.ResponseInfo;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PersistenceDtoTest {

    @Test
    void action_toDomain_mapsFields() {
        Action action = Action.builder()
                .name("SEARCH")
                .url("/search")
                .displayName("Search")
                .orderNumber(1)
                .queryParams("q")
                .parentModule("parent")
                .serviceCode("egov-user")
                .build();

        assertEquals("SEARCH", action.getName());
        org.egov.user.domain.model.Action domain = action.toDomain();
        assertEquals(action.getUrl(), domain.getUrl());
        assertEquals(action.getServiceCode(), domain.getServiceCode());
    }

    @Test
    void actionRequest_builderAndAccessors() {
        ActionRequest request = ActionRequest.builder()
                .tenantId("pb")
                .roleCodes(List.of("CITIZEN"))
                .actionMaster("actions-test")
                .requestInfo(RequestInfo.builder().apiId("api").build())
                .build();

        request.setTenantId("pg");
        assertEquals("pg", request.getTenantId());
        assertThat(request.getRoleCodes()).contains("CITIZEN");
    }

    @Test
    void actionResponse_toDomainActions() {
        ActionResponse response = new ActionResponse(List.of(Action.builder().name("A").url("/a").build()));
        assertEquals(1, response.getActions().size());
        assertEquals(1, response.toDomainActions().size());
    }

    @Test
    void otpDtos_validationHelpers() {
        Otp otp = Otp.builder().validationSuccessful(true).identity("9999999999").tenantId("pb").build();
        assertTrue(otp.isValidationComplete("9999999999"));
        assertFalse(otp.isValidationComplete("8888888888"));

        OtpRequest otpRequest = new OtpRequest(otp);
        assertEquals(otp, otpRequest.getOtp());

        OtpResponse otpResponse = new OtpResponse(otp, ResponseInfo.builder().status("ok").build());
        assertTrue(otpResponse.isValidationComplete("9999999999"));
    }

    @Test
    void failedLoginAttempt_dataMethods() {
        FailedLoginAttempt attempt = new FailedLoginAttempt("uuid", "127.0.0.1", 12345L, true);
        attempt.setActive(false);
        assertEquals("uuid", attempt.getUserUuid());
        assertFalse(attempt.isActive());
        assertThat(attempt.toString()).contains("uuid");
    }
}