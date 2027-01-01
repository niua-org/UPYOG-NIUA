package org.upyog.chb.user.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.egov.common.contract.request.RequestInfo;
import org.egov.common.contract.request.Role;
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
import digit.models.coremodels.user.AddressV2;
import org.upyog.chb.user.model.UserV2;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class UserIdentityResolutionServiceTest {

    @Mock
    private ServiceRequestRepository serviceRequestRepository;

    private CommunityHallBookingConfiguration config;
    private UserIdentityResolutionService service;
    private RequestInfo citizenInfo;

    @BeforeEach
    void setUp() {
        config = CommunityHallBookingConfiguration.builder()
                .userHost("http://egov-user:8080/")
                .userContextPath("user/users/")
                .userSearchEndpoint("user/_search")
                .userV2CreateEndpoint("v2/_create")
                .userAddressCreateEndpoint("user/address/_create")
                .userAddressSearchEndpoint("user/address/_search")
                .onBehalfRoles("EMPLOYEE")
                .build();
        service = new UserIdentityResolutionService(serviceRequestRepository, new ObjectMapper(), config);
        citizenInfo = RequestInfo.builder()
                .userInfo(User.builder()
                        .uuid("citizen-1")
                        .type(CommunityHallBookingConstants.CITIZEN)
                        .mobileNumber("9876543210")
                        .name("Alice Smith")
                        .tenantId("pg")
                        .build())
                .build();
    }

    @Test
    void validateCallerAuthorization_citizenReturnsOwnUuid() {
        String uuid = service.validateCallerAuthorization(citizenInfo, null, "9876543210", "alice smith", "pg.citya");
        assertEquals("citizen-1", uuid);
    }

    @Test
    void validateCallerAuthorization_citizenCannotImpersonateOtherUuid() {
        CustomException ex = assertThrows(CustomException.class,
                () -> service.validateCallerAuthorization(citizenInfo, "other-uuid", "9876543210", "Alice Smith", "pg.citya"));
        assertEquals(CommunityHallBookingConstants.CALLER_UNAUTHORIZED, ex.getCode());
    }

    @Test
    void validateCallerAuthorization_employeeWithoutRoleRejected() {
        RequestInfo empInfo = RequestInfo.builder()
                .userInfo(User.builder()
                        .uuid("emp-1")
                        .type(CommunityHallBookingConstants.EMPLOYEE)
                        .roles(List.of(Role.builder().code("OTHER_ROLE").build()))
                        .build())
                .build();

        CustomException ex = assertThrows(CustomException.class,
                () -> service.validateCallerAuthorization(empInfo, null, "9876543210", "Alice", "pg.citya"));
        assertEquals(CommunityHallBookingConstants.CALLER_UNAUTHORIZED, ex.getCode());
    }

    @Test
    void validateCallerAuthorization_employeeRejectedWhenOnBehalfRolesBlank() {
        config.setOnBehalfRoles("");
        RequestInfo empInfo = RequestInfo.builder()
                .userInfo(User.builder()
                        .uuid("emp-1")
                        .type(CommunityHallBookingConstants.EMPLOYEE)
                        .roles(List.of(Role.builder().code("CHB_CEMP").build()))
                        .build())
                .build();

        CustomException ex = assertThrows(CustomException.class,
                () -> service.validateCallerAuthorization(empInfo, null, "9876543210", "Alice", "pg.citya"));
        assertEquals(CommunityHallBookingConstants.CALLER_UNAUTHORIZED, ex.getCode());
    }

    @Test
    void validateCallerAuthorization_citizenWithBlankUuidRejected() {
        RequestInfo blankCitizen = RequestInfo.builder()
                .userInfo(User.builder()
                        .uuid("   ")
                        .type(CommunityHallBookingConstants.CITIZEN)
                        .build())
                .build();

        CustomException ex = assertThrows(CustomException.class,
                () -> service.validateCallerAuthorization(blankCitizen, null, "9876543210", "Alice", "pg.citya"));
        assertEquals(CommunityHallBookingConstants.CALLER_UNAUTHORIZED, ex.getCode());
    }

    @Test
    void resolveOrCreateUserUuid_returnsExistingUuidDirectly() {
        String result = service.resolveOrCreateUserUuid(citizenInfo, " uuid-123 ", null, null, "pg.citya", false);
        assertEquals("uuid-123", result);
    }

    @Test
    void resolveOrCreateUserUuid_throwsWhenAutoCreateDisabledAndNoUuid() {
        UserV2 userInput = UserV2.builder().name("Alice").mobileNumber("9876543210").build();
        CustomException ex = assertThrows(CustomException.class,
                () -> service.resolveOrCreateUserUuid(citizenInfo, null, userInput, null, "pg.citya", false));
        assertEquals(CommunityHallBookingConstants.USER_UUID_REQUIRED, ex.getCode());
    }

    @Test
    void fetchUsersByUuids_returnsEmptyMapWhenEmptyInput() {
        assertTrue(service.fetchUsersByUuids(citizenInfo, Set.of(), "pg.citya").isEmpty());
    }

    @Test
    void fetchUsersByUuids_mapsReturnedUsersByUuid() {
        Map<String, Object> userMap = new HashMap<>();
        userMap.put("uuid", "u-1");
        userMap.put("name", "Alice");
        userMap.put("mobileNumber", "9876543210");
        userMap.put("createdDate", "24-12-2026 10:00:00");
        when(serviceRequestRepository.fetchResult(any(), any())).thenReturn(Map.of(
                "user", List.of(userMap)
        ));

        Map<String, UserV2> result = service.fetchUsersByUuids(citizenInfo, Set.of("u-1"), "pg.citya");

        assertEquals(1, result.size());
        assertEquals("Alice", result.get("u-1").getName());
    }

    @Test
    void resolveOrCreateAddressId_verifiesOwnershipForExistingAddressId() {
        when(serviceRequestRepository.fetchResult(any(), any())).thenReturn(Map.of(
                "address", List.of(Map.of("id", 99L, "uuid", "citizen-1"))
        ));

        Long id = service.resolveOrCreateAddressId(citizenInfo, 99L, "citizen-1", null, "pg.citya", true);
        assertEquals(99L, id);
    }

    @Test
    void resolveOrCreateAddressId_throwsWhenAddressNotOwnedByUser() {
        when(serviceRequestRepository.fetchResult(any(), any())).thenReturn(Map.of("address", List.of()));

        CustomException ex = assertThrows(CustomException.class,
                () -> service.resolveOrCreateAddressId(citizenInfo, 99L, "citizen-1", null, "pg.citya", true));
        assertEquals(CommunityHallBookingConstants.ADDRESS_OWNERSHIP_ERROR, ex.getCode());
    }

    @Test
    void findUserUuidsByMobile_returnsMatchingUuids() {
        when(serviceRequestRepository.fetchResult(any(), any())).thenReturn(Map.of(
                "user", List.of(new HashMap<>(Map.of("uuid", "u-1")), new HashMap<>(Map.of("uuid", "u-2")))
        ));

        List<String> uuids = service.findUserUuidsByMobile(citizenInfo, "9876543210", "pg.citya");
        assertEquals(List.of("u-1", "u-2"), uuids);
    }

    @Test
    void fetchAddressById_fallsBackToInactiveWhenActiveEmpty() {
        when(serviceRequestRepository.fetchResult(any(), any()))
                .thenReturn(Map.of("address", List.of()))
                .thenReturn(Map.of("address", List.of(Map.of("id", 55L, "city", "Mohali"))));

        AddressV2 addr = service.fetchAddressById(citizenInfo, 55L, "pg.citya");
        assertEquals(55L, addr.getId());
        assertEquals("Mohali", addr.getCity());
    }
}
