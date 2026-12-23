package org.upyog.rs.service;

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
import org.upyog.rs.config.RequestServiceConfiguration;
import org.upyog.rs.repository.ServiceRequestRepository;
import org.upyog.rs.web.models.user.AddressV2;
import org.upyog.rs.web.models.user.UserDetailResponse;

import com.fasterxml.jackson.databind.ObjectMapper;

@ExtendWith(MockitoExtension.class)
class UserIdentityResolutionServiceTest {

    @Mock
    private RequestServiceConfiguration config;

    @Mock
    private ServiceRequestRepository serviceRequestRepository;

    @Mock
    private UserService userService;

    private UserIdentityResolutionService service;

    @BeforeEach
    void setUp() {
        service = new UserIdentityResolutionService(
                config, serviceRequestRepository, new ObjectMapper(), new UserAddressMapper(), userService);
    }

    @Test
    void resolveUserUuid_citizenCaller_returnsOwnUuid() {
        RequestInfo info = RequestInfo.builder()
                .userInfo(User.builder().uuid("cit-1").type("CITIZEN").build())
                .build();

        String resolved = service.resolveUserUuid(info, "pg.citya", null, null);
        assertEquals("cit-1", resolved);
    }

    @Test
    void resolveUserUuid_citizenCallerWithOtherUuid_throwsCustomException() {
        RequestInfo info = RequestInfo.builder()
                .userInfo(User.builder().uuid("cit-1").type("CITIZEN").build())
                .build();

        assertThrows(CustomException.class,
                () -> service.resolveUserUuid(info, "pg.citya", "cit-2", null));
    }

    @Test
    void resolveUserUuid_employeeWithoutOnBehalfRole_throwsCustomException() {
        when(config.getOnBehalfRoles()).thenReturn(Collections.singletonList("RS_CEMP"));
        RequestInfo info = RequestInfo.builder()
                .userInfo(User.builder().uuid("emp-1").type("EMPLOYEE")
                        .roles(Collections.singletonList(Role.builder().code("OTHER").build()))
                        .build())
                .build();

        assertThrows(CustomException.class,
                () -> service.resolveUserUuid(info, "pg.citya", "cit-2", null));
    }

    @Test
    void resolveAddressId_ownedAddress_returnsAddressId() {
        when(config.getUserHost()).thenReturn("http://egov-user:8080/");
        when(config.getUserSearchEndpoint()).thenReturn("user/_search");

        org.upyog.rs.web.models.user.User user = new org.upyog.rs.web.models.user.User();
        user.setUuid("cit-1");
        user.setAddresses(Collections.singletonList(AddressV2.builder().id(101L).build()));
        UserDetailResponse response = new UserDetailResponse(null, Collections.singletonList(user));

        when(serviceRequestRepository.fetchResult(any(), any())).thenReturn(response);

        Long resolved = service.resolveAddressId(new RequestInfo(), "pg.citya", "cit-1", 101L, null);
        assertEquals(101L, resolved);
    }
}
