package org.egov.ewst.user.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.egov.common.contract.request.RequestInfo;
import org.egov.ewst.config.EwasteConfiguration;
import org.egov.ewst.models.user.User;
import org.egov.ewst.repository.ServiceRequestRepository;
import org.egov.ewst.util.EwasteConstants;
import org.egov.tracer.model.CustomException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.when;

/**
 * Unit tests for {@link UserIdentityResolutionService}.
 */
@ExtendWith(MockitoExtension.class)
class UserIdentityResolutionServiceTest {

    @Mock
    private ServiceRequestRepository serviceRequestRepository;

    @Mock
    private EwasteConfiguration config;

    private UserIdentityResolutionService service;

    /** Initializes mocks and the service under test before each test case. */
    @BeforeEach
    void setUp() {
        lenient().when(config.getUserHost()).thenReturn("http://egov-user:8080/");
        lenient().when(config.getUserContextPath()).thenReturn("user/users/");
        lenient().when(config.getUserSearchEndpoint()).thenReturn("user/_search");
        lenient().when(config.getUserCreateEndpoint()).thenReturn("v2/_create");
        service = new UserIdentityResolutionService(serviceRequestRepository, new ObjectMapper(), config);
    }

    /** Verifies that an existing user with matching normalized name reuses the existing UUID. */
    @Test
    void resolveOrCreateUserUuid_existingMatchingName_reusesUuid() {
        Map<String, Object> existing = new LinkedHashMap<>();
        existing.put("uuid", "uuid-1");
        existing.put("name", "Rahul Sharma");
        existing.put("tenantId", "pg");
        Map<String, Object> searchResp = new LinkedHashMap<>();
        searchResp.put("user", Collections.singletonList(existing));
        when(serviceRequestRepository.fetchResult(any(), any())).thenReturn(Optional.of(searchResp));

        User input = new User();
        input.setName("  rahul   sharma ");
        input.setMobileNumber("9999999999");
        String result = service.resolveOrCreateUserUuid(new RequestInfo(), null, input, null, "pg.citya", true);
        assertEquals("uuid-1", result);
    }

    /** Verifies that a mobile number match with a different name throws a conflict error. */
    @Test
    void resolveOrCreateUserUuid_existingNonMatchingName_throwsConflict() {
        Map<String, Object> existing = new LinkedHashMap<>();
        existing.put("uuid", "uuid-1");
        existing.put("name", "Rahul Sharma");
        existing.put("tenantId", "pg");
        Map<String, Object> searchResp = new LinkedHashMap<>();
        searchResp.put("user", Collections.singletonList(existing));
        when(serviceRequestRepository.fetchResult(any(), any())).thenReturn(Optional.of(searchResp));

        User input = new User();
        input.setName("Amit Verma");
        input.setMobileNumber("9999999999");
        CustomException ex = assertThrows(CustomException.class,
                () -> service.resolveOrCreateUserUuid(new RequestInfo(), null, input, null, "pg.citya", true));
        assertEquals(EwasteConstants.USER_NAME_CONFLICT, ex.getCode());
    }

    /** Verifies that a new user is created when no existing user matches the mobile number. */
    @Test
    void resolveOrCreateUserUuid_notFound_createsUser() {
        Map<String, Object> emptyResp = new LinkedHashMap<>();
        emptyResp.put("user", Collections.emptyList());

        Map<String, Object> createdUser = new LinkedHashMap<>();
        createdUser.put("uuid", "new-uuid-1");
        Map<String, Object> createResp = new LinkedHashMap<>();
        createResp.put("user", Collections.singletonList(createdUser));

        when(serviceRequestRepository.fetchResult(any(), any()))
                .thenReturn(Optional.of(emptyResp))
                .thenReturn(Optional.of(createResp));

        User input = new User();
        input.setName("New Citizen");
        input.setMobileNumber("8888888888");
        String result = service.resolveOrCreateUserUuid(new RequestInfo(), null, input, null, "pg.citya", true);
        assertEquals("new-uuid-1", result);
    }

    /** Verifies that a CITIZEN caller attempting to act for another userUuid is rejected. */
    @Test
    void validateCallerAuthorization_citizenMismatch_throwsUnauthorized() {
        org.egov.common.contract.request.User caller = org.egov.common.contract.request.User.builder()
                .uuid("citizen-1")
                .type("CITIZEN")
                .mobileNumber("9999999999")
                .name("Citizen One")
                .build();
        RequestInfo requestInfo = RequestInfo.builder().userInfo(caller).build();

        CustomException ex = assertThrows(CustomException.class,
                () -> service.validateCallerAuthorization(requestInfo, "other-uuid", "9999999999", "Citizen One"));
        assertEquals(EwasteConstants.CALLER_UNAUTHORIZED, ex.getCode());
    }
}
