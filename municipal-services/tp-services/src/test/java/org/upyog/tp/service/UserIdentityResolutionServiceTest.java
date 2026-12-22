package org.upyog.tp.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.egov.common.contract.request.RequestInfo;
import org.egov.common.contract.request.Role;
import org.egov.common.contract.request.User;
import org.egov.tracer.model.CustomException;
import org.junit.jupiter.api.Test;
import org.upyog.tp.config.TreePruningConfiguration;
import org.upyog.tp.repository.ServiceRequestRepository;
import org.upyog.tp.web.models.treePruning.TreePruningBookingDetail;

import java.util.Collections;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class UserIdentityResolutionServiceTest {

    @Test
    void resolveAndAuthorize_citizenSpoofingAnotherUuid_throws() {
        TreePruningConfiguration config = new TreePruningConfiguration();
        config.setOnBehalfRoles(Collections.singletonList("EMPLOYEE"));

        ServiceRequestRepository repo = new ServiceRequestRepository(new ObjectMapper(), null);
        UserIdentityResolutionService service = new UserIdentityResolutionService(
                config, repo, new UserAddressMapper(), new ObjectMapper());

        User citizen = User.builder().uuid("citizen-1").type("CITIZEN").build();
        RequestInfo requestInfo = RequestInfo.builder().userInfo(citizen).build();
        TreePruningBookingDetail detail = TreePruningBookingDetail.builder()
                .tenantId("pg.citya")
                .applicantUuid("citizen-2")
                .build();

        CustomException ex = assertThrows(CustomException.class,
                () -> service.resolveAndAuthorize(requestInfo, detail));
        assertEquals("UNAUTHORIZED_USER_UUID", ex.getCode());
    }

    @Test
    void resolveAndAuthorize_unauthorizedEmployeeRole_throws() {
        TreePruningConfiguration config = new TreePruningConfiguration();
        config.setOnBehalfRoles(Collections.singletonList("TP_CEMP"));

        ServiceRequestRepository repo = new ServiceRequestRepository(new ObjectMapper(), null);
        UserIdentityResolutionService service = new UserIdentityResolutionService(
                config, repo, new UserAddressMapper(), new ObjectMapper());

        User employee = User.builder()
                .uuid("emp-1")
                .type("EMPLOYEE")
                .roles(Collections.singletonList(Role.builder().code("OTHER_ROLE").build()))
                .build();
        RequestInfo requestInfo = RequestInfo.builder().userInfo(employee).build();
        TreePruningBookingDetail detail = TreePruningBookingDetail.builder()
                .tenantId("pg.citya")
                .build();

        CustomException ex = assertThrows(CustomException.class,
                () -> service.resolveAndAuthorize(requestInfo, detail));
        assertEquals("UNAUTHORIZED_ROLE", ex.getCode());
    }
}
