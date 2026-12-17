// generated-by: generate_per_class_unit_tests.py
package org.egov.ptr.web.controllers;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.util.List;

import org.egov.common.contract.request.RequestInfo;
import org.egov.common.contract.request.Role;
import org.egov.common.contract.request.User;
import org.egov.ptr.config.PetConfiguration;
import org.egov.ptr.models.PetBackfillCountResponse;
import org.egov.ptr.service.PetBackfillService;
import org.egov.ptr.util.PTRConstants;
import org.egov.ptr.web.contracts.RequestInfoWrapper;
import org.egov.tracer.model.CustomException;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.egov.ptr.service.PetRegistrationService;
import org.egov.ptr.service.PetSchedulerService;
import org.egov.ptr.util.ResponseInfoFactory;

@ExtendWith(MockitoExtension.class)
class PetControllerTest {
    @Mock
    private PetRegistrationService petRegistrationService;
    @Mock
    private PetSchedulerService petSchedulerService;
    @Mock
    private ResponseInfoFactory responseInfoFactory;

    @Mock
    private PetBackfillService petBackfillService;

    @Mock
    private PetConfiguration petConfiguration;

    @InjectMocks
    private PetController controller;
    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.standaloneSetup(controller).build();
    }

    @Test
    void mockMvc_whenStandaloneSetup_isNotNull() {
        assertThat(mockMvc).isNotNull();
    }

    @Test
    void backfillCount_whenFeatureDisabled_isRejected() {
        when(petConfiguration.isBackfillEnabled()).thenReturn(false);

        assertThatThrownBy(() -> controller.countLegacyApplicationsPendingBackfill(new RequestInfoWrapper()))
                .isInstanceOf(CustomException.class)
                .hasMessage("Pet application backfill is disabled");
        verifyNoInteractions(petBackfillService);
    }

    @Test
    void backfillCount_withApproverRole_returnsRemainingCount() {
        when(petConfiguration.isBackfillEnabled()).thenReturn(true);
        when(petConfiguration.getStateLevelTenantId()).thenReturn("pg");
        when(petBackfillService.countRemaining()).thenReturn(2);

        Role approver = Role.builder().code(PTRConstants.BACKFILL_EMPLOYEE_ROLE).tenantId("pg").build();
        User user = User.builder().type("EMPLOYEE").roles(List.of(approver)).build();
        RequestInfo requestInfo = new RequestInfo();
        requestInfo.setUserInfo(user);
        RequestInfoWrapper request = new RequestInfoWrapper();
        request.setRequestInfo(requestInfo);

        PetBackfillCountResponse response = controller.countLegacyApplicationsPendingBackfill(request).getBody();

        assertThat(response).isEqualTo(new PetBackfillCountResponse(2));
    }

    @Test
    void backfillCount_withoutApproverRole_isRejected() {
        when(petConfiguration.isBackfillEnabled()).thenReturn(true);

        Role citizen = Role.builder().code(PTRConstants.CITIZEN).tenantId("pg").build();
        User user = User.builder().type("EMPLOYEE").roles(List.of(citizen)).build();
        RequestInfo requestInfo = new RequestInfo();
        requestInfo.setUserInfo(user);
        RequestInfoWrapper request = new RequestInfoWrapper();
        request.setRequestInfo(requestInfo);

        assertThatThrownBy(() -> controller.countLegacyApplicationsPendingBackfill(request))
                .isInstanceOf(CustomException.class)
                .hasMessage("An employee with PTR_APPROVER role is required");
        verifyNoInteractions(petBackfillService);
    }
}
