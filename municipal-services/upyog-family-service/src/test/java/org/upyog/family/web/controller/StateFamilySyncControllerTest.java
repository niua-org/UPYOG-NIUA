package org.upyog.family.web.controller;

import org.egov.common.contract.request.RequestInfo;
import org.egov.common.contract.response.ResponseInfo;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.upyog.family.domain.service.StateFamilySyncService;
import org.upyog.family.persistence.repository.UserClient;
import org.upyog.family.util.ResponseInfoFactory;
import org.upyog.family.web.contract.Family;
import org.upyog.family.web.contract.FamilyResponse;
import org.upyog.family.web.contract.state.StateFamilyJitProvisionRequest;
import org.upyog.family.web.contract.state.StateFamilySyncRequest;
import org.upyog.family.web.contract.state.StateFamilySyncResponse;

import java.util.LinkedHashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class StateFamilySyncControllerTest {

    @Mock
    private StateFamilySyncService stateFamilySyncService;

    @Mock
    private ResponseInfoFactory responseInfoFactory;

    @Mock
    private UserClient userClient;

    private StateFamilySyncController controller;

    @BeforeEach
    void setUp() {
        controller = new StateFamilySyncController(stateFamilySyncService, responseInfoFactory, userClient);
    }

    @Test
    @DisplayName("syncStateFamily delegates to service")
    void syncStateFamily_Delegates() {
        StateFamilySyncRequest request = new StateFamilySyncRequest();
        StateFamilySyncResponse expected = StateFamilySyncResponse.builder().referenceId("ref-1").build();
        when(stateFamilySyncService.syncStateFamily(request)).thenReturn(expected);

        ResponseEntity<StateFamilySyncResponse> response = controller.syncStateFamily(request);
        assertEquals(HttpStatus.OK, response.getStatusCode());
        assertEquals("ref-1", response.getBody().getReferenceId());
    }

    @Test
    @DisplayName("search and details endpoints return staged family payload")
    void searchAndDetails_Delegate() {
        StateFamilySyncResponse expected = StateFamilySyncResponse.builder().referenceId("ref-2").build();
        lenient().when(stateFamilySyncService.getStateFamily(eq("ref-2"), eq("SF-1"), isNull())).thenReturn(expected);
        lenient().when(stateFamilySyncService.getStateFamily(eq("ref-2"), eq("SF-1"), any(RequestInfo.class))).thenReturn(expected);

        assertEquals("ref-2", controller.searchStateFamily("ref-2", "SF-1", new RequestInfo()).getBody().getReferenceId());
        assertEquals("ref-2", controller.getStateFamilyDetails("ref-2", "SF-1").getBody().getReferenceId());
    }

    @Test
    @DisplayName("jitProvision wraps active family in FamilyResponse")
    void jitProvision_WrapsFamily() {
        RequestInfo requestInfo = RequestInfo.builder().apiId("api").build();
        StateFamilyJitProvisionRequest request = StateFamilyJitProvisionRequest.builder()
                .requestInfo(requestInfo)
                .stateFamilyId("SF-9")
                .userUuid("user-9")
                .build();
        Family family = Family.builder().familyId("FAM-9").build();
        when(stateFamilySyncService.jitProvisionFamilyAndMember(request)).thenReturn(family);
        when(responseInfoFactory.createResponseInfoFromRequestInfo(requestInfo, true))
                .thenReturn(ResponseInfo.builder().status("successful").build());

        ResponseEntity<FamilyResponse> response = controller.jitProvision(request);
        assertEquals(HttpStatus.OK, response.getStatusCode());
        assertEquals(1, response.getBody().getFamilies().size());
        assertEquals("FAM-9", response.getBody().getFamilies().get(0).getFamilyId());
    }

    @Test
    @DisplayName("loginAndProvision enriches auth response when userClient and stateFamilyId present")
    void loginAndProvision_EnrichesResponse() {
        Map<String, Object> loginRequest = new LinkedHashMap<>();
        loginRequest.put("stateFamilyId", "SF-LOGIN");
        loginRequest.put("tenantId", "pg.citya");
        loginRequest.put("referenceId", "ref-login");
        loginRequest.put("selectedMemberId", "mem-1");
        loginRequest.put("mobileNumber", "9999999999");

        Map<String, Object> authResponse = new LinkedHashMap<>();
        Map<String, Object> user = new LinkedHashMap<>();
        user.put("uuid", "user-login");
        user.put("tenantId", "pg.citya");
        authResponse.put("user", user);

        when(userClient.loginV2(loginRequest)).thenReturn(authResponse);
        when(stateFamilySyncService.jitProvisionFamilyAndMember(any(StateFamilyJitProvisionRequest.class)))
                .thenReturn(Family.builder().familyId("FAM-LOGIN").build());

        ResponseEntity<Map<String, Object>> response = controller.loginAndProvision(loginRequest);
        assertEquals(HttpStatus.OK, response.getStatusCode());
        assertEquals("FAM-LOGIN", response.getBody().get("familyId"));
        Map<?, ?> enrichedUser = (Map<?, ?>) response.getBody().get("user");
        assertEquals("FAM-LOGIN", enrichedUser.get("familyId"));
        verify(stateFamilySyncService).jitProvisionFamilyAndMember(any(StateFamilyJitProvisionRequest.class));
    }

    @Test
    @DisplayName("loginAndProvision without userClient returns empty map")
    void loginAndProvision_NoUserClient() {
        StateFamilySyncController withoutClient =
                new StateFamilySyncController(stateFamilySyncService, responseInfoFactory);
        ResponseEntity<Map<String, Object>> response = withoutClient.loginAndProvision(Map.of("username", "x"));
        assertNotNull(response.getBody());
        assertEquals(0, response.getBody().size());
    }

    @Test
    @DisplayName("loginAndProvision skips JIT when user uuid missing")
    void loginAndProvision_SkipsJitWhenUserMissing() {
        when(userClient.loginV2(any())).thenReturn(Map.of("user", Map.of("tenantId", "pg.citya")));
        Map<String, Object> request = Map.of("stateFamilyId", "SF-1");
        ResponseEntity<Map<String, Object>> response = controller.loginAndProvision(request);
        assertEquals(HttpStatus.OK, response.getStatusCode());
        verify(stateFamilySyncService, never()).jitProvisionFamilyAndMember(any());
    }
}