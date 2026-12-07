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
    private ServiceRequestRepository serviceRequestRepository;

    private FamilyConfiguration configuration;
    private UserClientImpl userClient;
    private RequestInfo requestInfo;

    @BeforeEach
    void setUp() {
        configuration = FamilyConfiguration.builder()
                .userHost("http://localhost:8181")
                .userSearchPath("/user/profile/_search")
                .userAadhaarSearchPath("/user/profile/aadhaar/_search")
                .userLoginV2Path("/user/users/v2/_login")
                .userCreatePath("/user/profile/_create")
                .userUpdatePath("/user/profile/_update")
                .build();

        userClient = new UserClientImpl(serviceRequestRepository, configuration);
        requestInfo = RequestInfo.builder().apiId("rainmaker").build();
    }

    @Test
    @DisplayName("searchFullProfilesByUuids queries only /user/profile/_search with uuids and include flags")
    @SuppressWarnings("unchecked")
    void searchFullProfilesByUuids_EnrichesProfilesAndDocuments() {
        when(serviceRequestRepository.fetchResult(
                eq("http://localhost:8181/user/profile/_search"),
                any(HttpEntity.class)))
                .thenReturn(Map.of("user", List.of(Map.ofEntries(
                        Map.entry("id", 101L),
                        Map.entry("uuid", "u-1"),
                        Map.entry("userName", "9876543210"),
                        Map.entry("name", "Rajesh Kumar"),
                        Map.entry("mobileNumber", "9876543210"),
                        Map.entry("aadhaarNumber", "XXXXXXXX1234"),
                        Map.entry("pan", "ABCDE1234F"),
                        Map.entry("salutation", "Mr"),
                        Map.entry("altContactNumber", "01122334455"),
                        Map.entry("bloodGroup", "O+"),
                        Map.entry("locale", "en_IN"),
                        Map.entry("identificationMark", "Mole"),
                        Map.entry("signature", "sig-1"),
                        Map.entry("digilockerid", "dl-1"),
                        Map.entry("lastResyncDate", 1700000000000L),
                        Map.entry("edittedCount", 2),
                        Map.entry("lastLoginMethod", "OTP"),
                        Map.entry("familyId", "FAM-2026-0001"),
                        Map.entry("isIdentityVerified", true),
                        Map.entry("active", true),
                        Map.entry("tenantId", "pg.citya"),
                        Map.entry("addresses", List.of(Map.of("city", "citya"))),
                        Map.entry("documents", List.of(Map.of(
                                "id", "doc-1",
                                "uuid", "u-1",
                                "documentType", "AADHAAR",
                                "filestoreId", "fs-1"
                        )))
                ))));

        Map<String, CitizenProfile> result = userClient.searchFullProfilesByUuids(
                List.of("u-1"), "pg.citya", requestInfo);

        assertEquals(1, result.size());
        CitizenProfile profile = result.get("u-1");
        assertNotNull(profile);
        assertEquals(101L, profile.getId());
        assertEquals("Rajesh Kumar", profile.getName());
        assertEquals("XXXXXXXX1234", profile.getAadhaarNumber());
        assertEquals("ABCDE1234F", profile.getPan());
        assertEquals("Mr", profile.getSalutation());
        assertEquals("01122334455", profile.getAltContactNumber());
        assertEquals("O+", profile.getBloodGroup());
        assertEquals("en_IN", profile.getLocale());
        assertEquals("Mole", profile.getIdentificationMark());
        assertEquals("sig-1", profile.getSignature());
        assertEquals("dl-1", profile.getDigilockerid());
        assertEquals(1700000000000L, profile.getLastResyncDate());
        assertEquals(2, profile.getEdittedCount());
        assertEquals("OTP", profile.getLastLoginMethod());
        assertEquals("FAM-2026-0001", profile.getFamilyId());
        assertNotNull(profile.getAddresses());
        assertEquals(1, profile.getDocuments().size());
        assertEquals("fs-1", profile.getDocuments().get(0).getFilestoreId());

        ArgumentCaptor<HttpEntity<Map<String, Object>>> captor = ArgumentCaptor.forClass(HttpEntity.class);
        verify(serviceRequestRepository).fetchResult(
                eq("http://localhost:8181/user/profile/_search"),
                captor.capture());
        assertEquals(List.of("u-1"), captor.getValue().getBody().get("uuids"));
        assertEquals(List.of("PROFILE", "ADDRESS", "DOCUMENT"), captor.getValue().getBody().get("include"));
    }

    @Test
    @DisplayName("searchUserByAadhaar sends inter-service headers without x-pass-through-gateway")
    @SuppressWarnings("unchecked")
    void searchUserByAadhaar_StripsGatewayHeaderAndParsesProfile() {
        when(serviceRequestRepository.fetchResult(
                eq("http://localhost:8181/user/profile/aadhaar/_search"),
                any(HttpEntity.class)))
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
        verify(serviceRequestRepository).fetchResult(
                eq("http://localhost:8181/user/profile/aadhaar/_search"),
                captor.capture());
        assertFalse(captor.getValue().getHeaders().containsKey("x-pass-through-gateway"));
        assertEquals("123456789012", captor.getValue().getBody().get("aadhaarNumber"));
    }

    @Test
    @DisplayName("searchUserByAadhaar returns null when no user matches")
    void searchUserByAadhaar_NoMatch_ReturnsNull() {
        when(serviceRequestRepository.fetchResult(
                eq("http://localhost:8181/user/profile/aadhaar/_search"),
                any(HttpEntity.class)))
                .thenReturn(Map.of("user", List.of()));

        assertNull(userClient.searchUserByAadhaar("123456789012", "pg.citya", requestInfo));
    }

    @Test
    @DisplayName("loginV2 forwards payload to /user/users/v2/_login")
    @SuppressWarnings("unchecked")
    void loginV2_ForwardsToUserService() {
        Map<String, Object> req = Map.of("loginMethod", "FAMILY_ID", "stateFamilyId", "PPP-123");
        when(serviceRequestRepository.fetchResult(
                eq("http://localhost:8181/user/users/v2/_login"),
                any(HttpEntity.class)))
                .thenReturn(Map.of("access_token", "tok-123"));

        Map<String, Object> res = userClient.loginV2(req);
        assertEquals("tok-123", res.get("access_token"));
    }

    @Test
    @DisplayName("searchUsersByUuids queries /user/profile/_search with uuids and parses formatted dates")
    @SuppressWarnings("unchecked")
    void searchUsersByUuids_ParsesFormattedDobStringToEpochMillis() {
        when(serviceRequestRepository.fetchResult(
                eq("http://localhost:8181/user/profile/_search"),
                any(HttpEntity.class)))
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

        ArgumentCaptor<HttpEntity<Map<String, Object>>> captor = ArgumentCaptor.forClass(HttpEntity.class);
        verify(serviceRequestRepository).fetchResult(
                eq("http://localhost:8181/user/profile/_search"),
                captor.capture());
        assertEquals(List.of("u-dob-1"), captor.getValue().getBody().get("uuids"));
    }

    @Test
    @DisplayName("validatePropertyConsentToken fails closed when UrbanPropertyService bean is unavailable")
    void validatePropertyConsentToken_UnavailableService_ReturnsFalse() {
        assertFalse(userClient.validatePropertyConsentToken("PG-PT-1013-037468", "token-123", requestInfo));
    }

    @Test
    @DisplayName("updateCitizenProfile sends inter-service headers and profile payload to /user/profile/_update")
    @SuppressWarnings("unchecked")
    void updateCitizenProfile_SendsEmailAndDemographicsViaInterServiceCall() {
        CitizenProfile input = CitizenProfile.builder()
                .uuid("u-upd-1")
                .emailId("rahul@example.com")
                .fatherName("Mahesh Singh")
                .caste("OBC")
                .pan("ABCDE1234F")
                .isSpeciallyAbled(false)
                .guardian("Mahesh Singh")
                .guardianRelation("FATHER")
                .alternateMobileNumber("9876543211")
                .build();

        when(serviceRequestRepository.fetchResult(
                eq("http://localhost:8181/user/profile/_update"),
                any(HttpEntity.class)))
                .thenReturn(Map.of("user", List.of(Map.of(
                        "uuid", "u-upd-1",
                        "emailId", "rahul@example.com",
                        "fatherName", "Mahesh Singh",
                        "caste", "OBC",
                        "isSpeciallyAbled", false,
                        "tenantId", "pg"
                ))));

        CitizenProfile updated = userClient.updateCitizenProfile(input, "pg", requestInfo);

        assertNotNull(updated);
        assertEquals("u-upd-1", updated.getUuid());
        assertEquals("rahul@example.com", updated.getEmailId());
        assertEquals("OBC", updated.getCaste());

        ArgumentCaptor<HttpEntity<Map<String, Object>>> captor = ArgumentCaptor.forClass(HttpEntity.class);
        verify(serviceRequestRepository).fetchResult(
                eq("http://localhost:8181/user/profile/_update"),
                captor.capture());
        assertFalse(captor.getValue().getHeaders().containsKey("x-pass-through-gateway"));
        Map<String, Object> profileMap = (Map<String, Object>) captor.getValue().getBody().get("profile");
        assertNotNull(profileMap);
        assertEquals("u-upd-1", profileMap.get("uuid"));
        assertEquals("rahul@example.com", profileMap.get("emailId"));
        assertEquals("Mahesh Singh", profileMap.get("fatherName"));
        assertEquals("Mahesh Singh", profileMap.get("fatherOrHusbandName"));
        assertEquals("FATHER", profileMap.get("relationship"));
        assertEquals("OBC", profileMap.get("caste"));
        assertEquals("ABCDE1234F", profileMap.get("pan"));
        assertEquals(false, profileMap.get("isSpeciallyAbled"));
    }

    @Test
    @DisplayName("updateCitizenProfile skips remote call when no updatable profile details exist")
    void updateCitizenProfile_NoUpdatableDetails_SkipsRemoteCall() {
        CitizenProfile minimal = CitizenProfile.builder().uuid("u-min").build();
        assertNull(userClient.updateCitizenProfile(minimal, "pg", requestInfo));
    }

    @Test
    @DisplayName("createCitizenProfile sends full ProfileCreateRequest payload to /user/profile/_create")
    @SuppressWarnings("unchecked")
    void createCitizenProfile_SendsFullProfilePayload() {
        CitizenProfile input = CitizenProfile.builder()
                .tenantId("pg.citya")
                .name("Sita Devi")
                .fatherName("Ram Lal")
                .motherName("Gita Devi")
                .mobileNumber("9876543219")
                .dob(946684800000L)
                .emailId("sita@example.com")
                .gender("FEMALE")
                .caste("GENERAL")
                .pan("PQRST5678L")
                .aadhaarNumber("999988887777")
                .isSpeciallyAbled(false)
                .addresses(List.of(Map.of("city", "CityA", "addressType", "PERMANENT")))
                .build();

        when(serviceRequestRepository.fetchResult(
                eq("http://localhost:8181/user/profile/_create"),
                any(HttpEntity.class)))
                .thenReturn(Map.of("user", List.of(Map.of(
                        "uuid", "u-created-1",
                        "name", "Sita Devi",
                        "mobileNumber", "9876543219",
                        "tenantId", "pg"
                ))));

        CitizenProfile created = userClient.createCitizenProfile(input, requestInfo);

        assertNotNull(created);
        assertEquals("u-created-1", created.getUuid());

        ArgumentCaptor<HttpEntity<Map<String, Object>>> captor = ArgumentCaptor.forClass(HttpEntity.class);
        verify(serviceRequestRepository).fetchResult(
                eq("http://localhost:8181/user/profile/_create"),
                captor.capture());
        assertFalse(captor.getValue().getHeaders().containsKey("x-pass-through-gateway"));
        Map<String, Object> body = captor.getValue().getBody();
        assertEquals("pg.citya", body.get("tenantId"));
        assertEquals("Sita Devi", body.get("name"));
        assertEquals("Ram Lal", body.get("fatherName"));
        assertEquals("Gita Devi", body.get("motherName"));
        assertEquals("sita@example.com", body.get("emailId"));
        assertEquals("GENERAL", body.get("caste"));
        assertEquals("PQRST5678L", body.get("pan"));
        assertEquals("999988887777", body.get("aadhaarNumber"));
        assertEquals(false, body.get("isSpeciallyAbled"));
        assertNotNull(body.get("addresses"));
    }
}
