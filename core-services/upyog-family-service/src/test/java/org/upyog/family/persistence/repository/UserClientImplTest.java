package org.upyog.family.persistence.repository;

import org.egov.common.contract.request.RequestInfo;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpEntity;
import org.springframework.web.client.RestTemplate;
import org.upyog.family.config.FamilyConfiguration;
import org.upyog.family.web.contract.CitizenProfile;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Unit tests for {@link UserClientImpl} verifying {@code egov-user} V2 profile enrichment,
 * document hydration, Aadhaar lookup, and V2 login forwarding.
 */
@ExtendWith(MockitoExtension.class)
class UserClientImplTest {

    @Mock
    private RestTemplate restTemplate;

    private FamilyConfiguration configuration;
    private UserClientImpl userClient;
    private RequestInfo requestInfo;

    @BeforeEach
    void setUp() {
        configuration = FamilyConfiguration.builder()
                .userHost("http://localhost:8181")
                .userSearchPath("/user/_search")
                .userSearchV2Path("/user/users/v2/_search")
                .userDocumentSearchPath("/user/document/_search")
                .userAadhaarSearchPath("/user/profile/aadhaar/_search")
                .userLoginV2Path("/user/users/v2/_login")
                .build();

        userClient = new UserClientImpl(restTemplate, configuration);
        requestInfo = RequestInfo.builder().apiId("rainmaker").build();
    }

    @Test
    @DisplayName("searchFullProfilesByUuids queries /user/users/v2/_search and hydrates user documents")
    @SuppressWarnings("unchecked")
    void searchFullProfilesByUuids_EnrichesProfilesAndDocuments() {
        when(restTemplate.postForObject(
                eq("http://localhost:8181/user/users/v2/_search"),
                any(HttpEntity.class),
                eq(Map.class)))
                .thenReturn(Map.of("user", List.of(Map.of(
                        "id", 101L,
                        "uuid", "u-1",
                        "userName", "9876543210",
                        "name", "Rajesh Kumar",
                        "mobileNumber", "9876543210",
                        "isIdentityVerified", true,
                        "active", true,
                        "tenantId", "pg.citya",
                        "addresses", List.of(Map.of("city", "citya"))
                ))));

        when(restTemplate.postForObject(
                eq("http://localhost:8181/user/document/_search"),
                any(HttpEntity.class),
                eq(Map.class)))
                .thenReturn(Map.of("documents", List.of(Map.of(
                        "id", "doc-1",
                        "uuid", "u-1",
                        "documentType", "AADHAAR",
                        "filestoreId", "fs-1"
                ))));

        Map<String, CitizenProfile> result = userClient.searchFullProfilesByUuids(
                List.of("u-1"), "pg.citya", requestInfo);

        assertEquals(1, result.size());
        CitizenProfile profile = result.get("u-1");
        assertNotNull(profile);
        assertEquals(101L, profile.getId());
        assertEquals("Rajesh Kumar", profile.getName());
        assertNotNull(profile.getAddresses());
        assertEquals(1, profile.getDocuments().size());
        assertEquals("fs-1", profile.getDocuments().get(0).getFilestoreId());
    }

    @Test
    @DisplayName("searchUserByAadhaar sends inter-service headers without x-pass-through-gateway")
    @SuppressWarnings("unchecked")
    void searchUserByAadhaar_StripsGatewayHeaderAndParsesProfile() {
        when(restTemplate.postForObject(
                eq("http://localhost:8181/user/profile/aadhaar/_search"),
                any(HttpEntity.class),
                eq(Map.class)))
                .thenReturn(Map.of("user", List.of(Map.of(
                        "uuid", "u-aadhaar",
                        "name", "Asha Devi",
                        "tenantId", "pg.citya",
                        "active", true
                ))));

        CitizenProfile result = userClient.searchUserByAadhaar("123456789012", "pg.citya", requestInfo);

        assertNotNull(result);
        assertEquals("u-aadhaar", result.getUuid());
        assertEquals("Asha Devi", result.getName());

        ArgumentCaptor<HttpEntity<Map<String, Object>>> captor = ArgumentCaptor.forClass(HttpEntity.class);
        verify(restTemplate).postForObject(
                eq("http://localhost:8181/user/profile/aadhaar/_search"),
                captor.capture(),
                eq(Map.class));
        assertFalse(captor.getValue().getHeaders().containsKey("x-pass-through-gateway"));
        assertEquals("123456789012", captor.getValue().getBody().get("aadhaarNumber"));
    }

    @Test
    @DisplayName("searchUserByAadhaar returns null when no user matches")
    void searchUserByAadhaar_NoMatch_ReturnsNull() {
        when(restTemplate.postForObject(
                eq("http://localhost:8181/user/profile/aadhaar/_search"),
                any(HttpEntity.class),
                eq(Map.class)))
                .thenReturn(Map.of("user", List.of()));

        assertNull(userClient.searchUserByAadhaar("123456789012", "pg.citya", requestInfo));
    }

    @Test
    @DisplayName("loginV2 forwards payload to /user/users/v2/_login")
    @SuppressWarnings("unchecked")
    void loginV2_ForwardsToUserService() {
        Map<String, Object> req = Map.of("loginMethod", "FAMILY_ID", "stateFamilyId", "PPP-123");
        when(restTemplate.postForObject(
                eq("http://localhost:8181/user/users/v2/_login"),
                any(HttpEntity.class),
                eq(Map.class)))
                .thenReturn(Map.of("access_token", "tok-123"));

        Map<String, Object> res = userClient.loginV2(req);
        assertEquals("tok-123", res.get("access_token"));
    }

    @Test
    @DisplayName("searchUsersByUuids parses formatted yyyy-MM-dd dob and dd-MM-yyyy HH:mm:ss identityVerifiedDate from egov-user")
    @SuppressWarnings("unchecked")
    void searchUsersByUuids_ParsesFormattedDobStringToEpochMillis() {
        when(restTemplate.postForObject(
                eq("http://localhost:8181/user/_search"),
                any(HttpEntity.class),
                eq(Map.class)))
                .thenReturn(Map.of("user", List.of(Map.of(
                        "uuid", "u-dob-1",
                        "name", "Aarav Sharma",
                        "dob", "1972-01-24",
                        "identityVerifiedDate", "20-11-2026 10:15:30",
                        "active", true
                ))));

        Map<String, CitizenProfile> result = userClient.searchUsersByUuids(List.of("u-dob-1"), requestInfo);

        CitizenProfile profile = result.get("u-dob-1");
        assertNotNull(profile);
        assertEquals(65059200000L, profile.getDob());
        assertNotNull(profile.getIdentityVerifiedDate());
    }

    @Test
    @DisplayName("validatePropertyConsentToken fails closed when UrbanPropertyService bean is unavailable")
    void validatePropertyConsentToken_UnavailableService_ReturnsFalse() {
        assertFalse(userClient.validatePropertyConsentToken("PG-PT-1013-037468", "token-123", requestInfo));
    }
}
