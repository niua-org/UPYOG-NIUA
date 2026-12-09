package org.upyog.chb.user.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import digit.models.coremodels.UserDetailResponse;
import org.egov.common.contract.request.RequestInfo;
import org.egov.common.contract.request.User;
import org.egov.tracer.model.CustomException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.upyog.chb.config.CommunityHallBookingConfiguration;
import org.upyog.chb.constants.CommunityHallBookingConstants;
import org.upyog.chb.repository.ServiceRequestRepository;
import org.upyog.chb.user.model.AddressResponse;
import org.upyog.chb.user.model.AddressV2;
import org.upyog.chb.util.UserUtil;

import java.util.Collections;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Unit tests for citizen resolution against egov-user.
 */
@ExtendWith(MockitoExtension.class)
class UserIdentityResolutionServiceTest {

    @Mock
    private ServiceRequestRepository serviceRequestRepository;
    @Mock
    private UserUtil userUtil;

    private ObjectMapper objectMapper;
    private UserIdentityResolutionService service;

    @BeforeEach
    void setUp() {
        objectMapper = new ObjectMapper();
        CommunityHallBookingConfiguration properties = new CommunityHallBookingConfiguration();
        properties.setUserHost("http://egov-user:8080/");
        properties.setUserContextPath("user/users/");
        properties.setUserSearchEndpoint("user/_search");
        properties.setUserCreateEndpoint("v2/_create");
        properties.setAddressCreateEndpoint("user/address/_create");
        properties.setAddressSearchEndpoint("user/address/_search");
        service = new UserIdentityResolutionService(serviceRequestRepository, userUtil, objectMapper, properties);
    }

    /** Existing mobile and the same normalized name reuse that citizen. */
    @Test
    void resolveOrCreateUserUuid_matchingName_reusesUser() {
        User existing = User.builder().uuid("user-1").name("Alice  Kumar").tenantId("pg").build();
        User input = User.builder().mobileNumber("9876543210").name("alice kumar").build();
        when(userUtil.userCall(any(), any())).thenReturn(new UserDetailResponse(null, List.of(existing)));

        String result = service.resolveOrCreateUserUuid(
                RequestInfo.builder().build(), null, input, null, "pg.citya", true);

        assertThat(result).isEqualTo("user-1");
        verify(userUtil, times(1)).userCall(any(), any());
    }

    /** Mobile match with a different name is a conflict and does not create another user. */
    @Test
    void resolveOrCreateUserUuid_nameMismatch_throwsAndDoesNotCreate() {
        User existing = User.builder().uuid("user-1").name("Bob").tenantId("pg").build();
        User input = User.builder().mobileNumber("9876543210").name("Alice").build();
        when(userUtil.userCall(any(), any())).thenReturn(new UserDetailResponse(null, List.of(existing)));

        assertThatThrownBy(() -> service.resolveOrCreateUserUuid(
                RequestInfo.builder().build(), null, input, null, "pg.citya", true))
                .isInstanceOf(CustomException.class)
                .extracting(ex -> ((CustomException) ex).getCode())
                .isEqualTo(CommunityHallBookingConstants.USER_IDENTITY_CONFLICT);
        verify(userUtil, times(1)).userCall(any(), any());
    }

    /** A matching name in another state tenant is not reused. */
    @Test
    void resolveOrCreateUserUuid_tenantMismatch_throws() {
        User existing = User.builder().uuid("user-1").name("Alice").tenantId("hr").build();
        User input = User.builder().mobileNumber("9876543210").name("Alice").build();
        when(userUtil.userCall(any(), any())).thenReturn(new UserDetailResponse(null, List.of(existing)));

        assertThatThrownBy(() -> service.resolveOrCreateUserUuid(
                RequestInfo.builder().build(), null, input, null, "pg.citya", true))
                .isInstanceOf(CustomException.class)
                .extracting(ex -> ((CustomException) ex).getCode())
                .isEqualTo(CommunityHallBookingConstants.USER_TENANT_MISMATCH);
    }

    /** A new mobile number creates the citizen when auto-create is enabled. */
    @Test
    void resolveOrCreateUserUuid_notFound_createsUser() {
        User input = User.builder().mobileNumber("9876543210").name("Alice").build();
        User created = User.builder().uuid("new-uuid").name("Alice").mobileNumber("9876543210").build();
        when(userUtil.userCall(any(), any()))
                .thenReturn(new UserDetailResponse(null, Collections.emptyList()))
                .thenReturn(new UserDetailResponse(null, List.of(created)));

        String result = service.resolveOrCreateUserUuid(
                RequestInfo.builder().build(), null, input, null, "pg.citya", true);

        assertThat(result).isEqualTo("new-uuid");
    }

    /** A client-supplied uuid that is not the resolved citizen is rejected. */
    @Test
    void resolveOrCreateUserUuid_suppliedUuidMismatch_throws() {
        User existing = User.builder().uuid("user-1").name("Alice").tenantId("pg").build();
        User input = User.builder().mobileNumber("9876543210").name("Alice").build();
        when(userUtil.userCall(any(), any())).thenReturn(new UserDetailResponse(null, List.of(existing)));

        assertThatThrownBy(() -> service.resolveOrCreateUserUuid(
                RequestInfo.builder().build(), "someone-else", input, null, "pg.citya", true))
                .isInstanceOf(CustomException.class)
                .extracting(ex -> ((CustomException) ex).getCode())
                .isEqualTo(CommunityHallBookingConstants.INVALID_USER_UUID);
    }

    /** Missing address id creates the address when auto-create is enabled. */
    @Test
    void resolveOrCreateAddressId_createsAddress() {
        AddressV2 input = AddressV2.builder().city("Amritsar").pinCode("143001").build();
        AddressResponse response = AddressResponse.builder()
                .address(List.of(AddressV2.builder().id(501L).city("Amritsar").build()))
                .build();
        when(serviceRequestRepository.fetchResult(any(), any()))
                .thenReturn(objectMapper.convertValue(response, Map.class));

        Long result = service.resolveOrCreateAddressId(
                RequestInfo.builder().build(), null, "user-1", input, "pg.citya", true);

        assertThat(result).isEqualTo(501L);
    }

    /** Distinct citizens are loaded with a single user search. */
    @Test
    void fetchUsersMap_oneSearchForManyUuids() {
        User first = User.builder().uuid("user-1").name("Alice").build();
        User second = User.builder().uuid("user-2").name("Bob").build();
        when(userUtil.userCall(any(), any())).thenReturn(new UserDetailResponse(null, List.of(first, second)));

        Map<String, User> users = service.fetchUsersMap(RequestInfo.builder().build(), List.of("user-1", "user-2", "user-1"));

        assertThat(users).containsKeys("user-1", "user-2");
        verify(userUtil, times(1)).userCall(any(), any());
    }
}
