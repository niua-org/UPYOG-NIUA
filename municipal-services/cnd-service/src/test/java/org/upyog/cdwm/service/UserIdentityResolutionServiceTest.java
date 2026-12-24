package org.upyog.cdwm.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

import java.util.Collections;

import org.egov.common.contract.request.RequestInfo;
import org.egov.common.contract.request.Role;
import org.egov.common.contract.request.User;
import org.egov.tracer.model.CustomException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.upyog.cdwm.config.CNDConfiguration;
import org.upyog.cdwm.repository.ServiceRequestRepository;
import org.upyog.cdwm.web.models.CNDApplicationDetail;
import org.upyog.cdwm.web.models.user.AddressResponseV2;
import org.upyog.cdwm.web.models.user.AddressV2;
import org.upyog.cdwm.web.models.user.UserDetailResponseV2;

import com.fasterxml.jackson.databind.ObjectMapper;

@ExtendWith(MockitoExtension.class)
class UserIdentityResolutionServiceTest {

    @Mock
    private CNDConfiguration config;
    @Mock
    private ServiceRequestRepository serviceRequestRepository;
    @Mock
    private UserService userService;

    private UserIdentityResolutionService service;
    private final ObjectMapper objectMapper = new ObjectMapper();

    @BeforeEach
    void setUp() {
        service = new UserIdentityResolutionService(
                config, serviceRequestRepository, objectMapper, userService, new UserAddressMapper());
    }

    @Test
    void resolveAndValidate_citizenCannotSpoofAnotherUuid() {
        RequestInfo requestInfo = RequestInfo.builder()
                .userInfo(User.builder().uuid("citizen-1").type("CITIZEN").build())
                .build();
        CNDApplicationDetail detail = CNDApplicationDetail.builder()
                .tenantId("pb.amritsar")
                .userUuid("citizen-2")
                .build();

        CustomException ex = assertThrows(CustomException.class,
                () -> service.resolveAndValidateUserAndAddress(requestInfo, detail));
        assertEquals("UNAUTHORIZED_USER_UUID", ex.getCode());
    }

    @Test
    void resolveAndValidate_employeeWithoutOnBehalfRoleThrows() {
        when(config.getOnBehalfRoles()).thenReturn("EMPLOYEE,CSR");
        RequestInfo requestInfo = RequestInfo.builder()
                .userInfo(User.builder()
                        .uuid("emp-1")
                        .type("EMPLOYEE")
                        .roles(Collections.singletonList(Role.builder().code("OTHER").build()))
                        .build())
                .build();
        CNDApplicationDetail detail = CNDApplicationDetail.builder()
                .tenantId("pb.amritsar")
                .userUuid("citizen-1")
                .build();

        CustomException ex = assertThrows(CustomException.class,
                () -> service.resolveAndValidateUserAndAddress(requestInfo, detail));
        assertEquals("UNAUTHORIZED_ONBEHALF", ex.getCode());
    }

    @Test
    void resolveAndValidate_addressOwnershipMismatchThrows() {
        when(config.getUserHost()).thenReturn("http://egov-user:8080/");
        when(config.getUserV2SearchEndpoint()).thenReturn("user/users/v2/_search");
        when(config.getUserSearchAddressEndpointV2()).thenReturn("user/_searchAddress");

        org.upyog.cdwm.web.models.user.User resolvedUser = org.upyog.cdwm.web.models.user.User.builder()
                .id(10L)
                .uuid("citizen-1")
                .build();
        UserDetailResponseV2 userResp = new UserDetailResponseV2(null, Collections.singletonList(resolvedUser));
        AddressResponseV2 addrResp = new AddressResponseV2(null,
                Collections.singletonList(AddressV2.builder().id(99L).userId(20L).build()));

        when(serviceRequestRepository.fetchResult(any(), any()))
                .thenReturn(userResp, addrResp);

        RequestInfo requestInfo = RequestInfo.builder()
                .userInfo(User.builder().uuid("citizen-1").type("CITIZEN").build())
                .build();
        CNDApplicationDetail detail = CNDApplicationDetail.builder()
                .tenantId("pb.amritsar")
                .userUuid("citizen-1")
                .addressId(99L)
                .build();

        CustomException ex = assertThrows(CustomException.class,
                () -> service.resolveAndValidateUserAndAddress(requestInfo, detail));
        assertEquals("INVALID_ADDRESS_OWNERSHIP", ex.getCode());
    }
}
