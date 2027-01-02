package org.upyog.family.persistence.repository;

import org.egov.common.contract.request.RequestInfo;
import org.egov.common.contract.request.User;
import org.egov.tracer.model.CustomException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.test.util.ReflectionTestUtils;
import org.upyog.family.config.FamilyConfiguration;
import org.upyog.family.util.FamilyConstants;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.http.HttpEntity;
import org.upyog.family.domain.service.asset.UrbanPropertyService;
import org.upyog.family.web.contract.CitizenProfile;
import org.upyog.family.web.contract.property.UrbanPropertyConsentValidateResponse;

import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import org.upyog.family.testsupport.CustomExceptionTestSupport;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class UserClientImplBranchCoverageTest {

  @Mock
  private ServiceRequestRepository serviceRequestRepository;

  @Mock
  private ObjectProvider<UrbanPropertyService> urbanPropertyServiceProvider;

  @Mock
  private UrbanPropertyService urbanPropertyService;

  private UserClientImpl userClient;

  private FamilyConfiguration fullConfiguration() {
    return FamilyConfiguration.builder()
        .userHost("http://localhost:8181")
        .userSearchPath("/user/_search")
        .userCreatePath("/user/_create")
        .userUpdatePath("/user/_update")
        .userAadhaarSearchPath("/user/aadhaar/_search")
        .userLoginV2Path("/user/login/v2")
        .build();
  }

  @BeforeEach
  void setUp() {
    org.mockito.Mockito.when(urbanPropertyServiceProvider.getIfAvailable()).thenReturn(urbanPropertyService);
    userClient = new UserClientImpl(serviceRequestRepository, fullConfiguration(), urbanPropertyServiceProvider);
  }

  @Test
  void parseEpochMillis_supportsMultipleFormats() {
    assertNull(ReflectionTestUtils.invokeMethod(userClient, "parseEpochMillis", new Object[]{null}));
    Long fromNumber = ReflectionTestUtils.invokeMethod(userClient, "parseEpochMillis", 1_700_000_000_000L);
    assertEquals(Long.valueOf(1_700_000_000_000L), fromNumber);
    Long fromString = ReflectionTestUtils.invokeMethod(userClient, "parseEpochMillis", "1700000000000");
    assertEquals(Long.valueOf(1_700_000_000_000L), fromString);
    Long fromIsoDate = ReflectionTestUtils.invokeMethod(userClient, "parseEpochMillis", "2024-01-01");
    assertEquals(Long.valueOf(1_704_067_200_000L), fromIsoDate);
    Long fromDmyDate = ReflectionTestUtils.invokeMethod(userClient, "parseEpochMillis", "01-01-2024");
    assertEquals(Long.valueOf(1_704_067_200_000L), fromDmyDate);
    Long parsed = ReflectionTestUtils.invokeMethod(userClient, "parseEpochMillis", "not-a-date");
    assertNull(parsed);
  }

  @Test
  void buildUrl_normalizesSlashes() {
    String url = ReflectionTestUtils.invokeMethod(userClient, "buildUrl", "http://host", "/path");
    assertEquals("http://host/path", url);
  }

  @Test
  void parseEpochMillis_datetimeAndInstantPatterns() {
    Long dmyTime = ReflectionTestUtils.invokeMethod(userClient, "parseEpochMillis", "01-01-2024 10:00:00");
    assertNotNull(dmyTime);
    Long ymdTime = ReflectionTestUtils.invokeMethod(userClient, "parseEpochMillis", "2024-01-01 10:00:00");
    assertNotNull(ymdTime);
  }

  @Test
  void searchUsersByUuids_emptyInputReturnsEmptyMap() {
    assertTrue(userClient.searchUsersByUuids(null, new RequestInfo()).isEmpty());
    assertTrue(userClient.searchUsersByUuids(Collections.emptyList(), new RequestInfo()).isEmpty());
  }

  @Test
  void validateCallerIsVerified_systemAndEmployeeBypass() {
    RequestInfo system = RequestInfo.builder()
        .userInfo(User.builder().uuid(FamilyConstants.SYSTEM_USER).build())
        .build();
    assertNull(userClient.validateCallerIsVerified(system));

    RequestInfo employee = RequestInfo.builder()
        .userInfo(User.builder().uuid("emp").type(FamilyConstants.USER_TYPE_EMPLOYEE).build())
        .build();
    assertNull(userClient.validateCallerIsVerified(employee));
  }

  @Test
  void validateCallerIsVerified_missingUserThrows() {
    RequestInfo emptyRequestInfo = new RequestInfo();
    CustomExceptionTestSupport.assertThrows( () -> userClient.validateCallerIsVerified(emptyRequestInfo));
  }

  @Test
  void validateUserIsVerified_notFoundThrows() {
    FamilyConfiguration configuration = FamilyConfiguration.builder()
        .userHost("http://localhost:8181")
        .userSearchPath("/user/_search")
        .build();
    userClient = new UserClientImpl(serviceRequestRepository, configuration);
    when(serviceRequestRepository.fetchResult(org.mockito.ArgumentMatchers.<String>any(), any())).thenReturn(Collections.emptyMap());
    RequestInfo ri = RequestInfo.builder().build();
    CustomExceptionTestSupport.assertThrows( () -> userClient.validateUserIsVerified("missing-uuid", ri));
  }

  @Test
  void validatePropertyConsentToken_blankOrNoService() {
    assertFalse(userClient.validatePropertyConsentToken("", "tok", new RequestInfo()));
    assertFalse(userClient.validatePropertyConsentToken("PT-1", "tok", new RequestInfo()));
  }

  @Test
  void mapToCitizenProfile_coversAlternateFieldNames() {
    Map<String, Object> map = new HashMap<>();
    map.put("uuid", "u1");
    map.put("name", "Name");
    map.put("mobileNumber", "9999999999");
    map.put("dob", "2024-01-01");
    map.put("isIdentityVerified", "true");
    map.put("isSpeciallyAbled", "false");
    map.put("alternatemobilenumber", "8888888888");
    map.put("fatherOrHusbandName", "Guardian");
    map.put("relationship", "FATHER");
    map.put("active", "true");
    map.put("id", 42);
    CitizenProfile profile = ReflectionTestUtils.invokeMethod(userClient, "mapToCitizenProfile", map);
    assertEquals("u1", profile.getUuid());
    assertEquals("8888888888", profile.getAlternateMobileNumber());
    assertEquals("Guardian", profile.getGuardian());
    assertTrue(profile.getIsIdentityVerified());
  }

  @Test
  void firstNonBlankString_usesFallbackWhenPrimaryBlank() {
    assertEquals("fallback", ReflectionTestUtils.invokeMethod(userClient, "firstNonBlankString", "  ", "fallback"));
    assertEquals("primary", ReflectionTestUtils.invokeMethod(userClient, "firstNonBlankString", "primary", "fallback"));
    assertNull(ReflectionTestUtils.invokeMethod(userClient, "firstNonBlankString", null, null));
  }

  @Test
  void hasUpdatableProfileDetails_branches() {
    assertNotEquals(Boolean.TRUE, ReflectionTestUtils.invokeMethod(userClient, "hasUpdatableProfileDetails",
        CitizenProfile.builder().uuid("u").build()));
    assertEquals(Boolean.TRUE, ReflectionTestUtils.invokeMethod(userClient, "hasUpdatableProfileDetails",
        CitizenProfile.builder().uuid("u").emailId("a@b.com").build()));
  }

  @Test
  void searchUsersByMobile_blankReturnsEmpty() {
    assertEquals(0, userClient.searchUsersByMobile("  ", "pg.citya", new RequestInfo()).size());
  }

  @Test
  void searchUsersByUuids_andMobile_happyPathAndFailures() {
    Map<String, Object> profile = profileMap("u1", true);
    Map<String, Object> response = Map.of(FamilyConstants.JSON_KEY_USER, List.of(profile));
    when(serviceRequestRepository.fetchResult(org.mockito.ArgumentMatchers.anyString(), org.mockito.ArgumentMatchers.any()))
        .thenReturn(response, response)
        .thenThrow(new RuntimeException("down"));

    assertEquals("u1", userClient.searchUsersByUuids(List.of("u1"), new RequestInfo()).get("u1").getUuid());
    assertEquals(1, userClient.searchUsersByMobile("9999999999", "pg.citya", new RequestInfo()).size());
    assertTrue(userClient.searchUsersByMobile("8888888888", null, new RequestInfo()).isEmpty());
  }

  @Test
  void createCitizenProfile_branches() {
    assertNull(userClient.createCitizenProfile(null, new RequestInfo()));

    UserClientImpl bareHost = new UserClientImpl(serviceRequestRepository,
        FamilyConfiguration.builder().build());
    CitizenProfile seed = CitizenProfile.builder().mobileNumber("9999999999").build();
    RequestInfo requestInfo = new RequestInfo();
    CustomExceptionTestSupport.assertThrows( () -> bareHost.createCitizenProfile(seed, requestInfo));

    UserClientImpl noCreatePath = new UserClientImpl(serviceRequestRepository,
        FamilyConfiguration.builder().userHost("http://localhost").build());
    CustomExceptionTestSupport.assertThrows( () -> noCreatePath.createCitizenProfile(seed, requestInfo));
  }

  @Test
  void createCitizenProfile_remoteAndFallback() {
    CitizenProfile rich = CitizenProfile.builder()
        .name("  N  ")
        .mobileNumber("9999999999")
        .tenantId("pg.citya")
        .dob(1L)
        .isSpeciallyAbled(true)
        .isIdentityVerified(false)
        .addresses(List.of())
        .documents(List.of())
        .build();

    when(serviceRequestRepository.fetchResult(org.mockito.ArgumentMatchers.anyString(), org.mockito.ArgumentMatchers.any(HttpEntity.class)))
        .thenReturn(Map.of(FamilyConstants.JSON_KEY_USER, List.of(profileMap("remote", true))))
        .thenThrow(new RuntimeException("offline"));

    CitizenProfile created = userClient.createCitizenProfile(rich, null);
    assertEquals("remote", created.getUuid());
    CitizenProfile fallback = userClient.createCitizenProfile(
        CitizenProfile.builder().name(null).mobileNumber("8888888888").build(), new RequestInfo());
    assertNotNull(fallback.getUuid());
  }

  @Test
  void updateCitizenProfile_branches() {
    assertNull(userClient.updateCitizenProfile(null, "pg", new RequestInfo()));
    assertNull(userClient.updateCitizenProfile(CitizenProfile.builder().uuid("u").build(), "pg", new RequestInfo()));

    CitizenProfile updatable = CitizenProfile.builder()
        .uuid("u1")
        .tenantId("pg.citya")
        .emailId("a@b.com")
        .isSpeciallyAbled(false)
        .build();
    when(serviceRequestRepository.fetchResult(org.mockito.ArgumentMatchers.anyString(), org.mockito.ArgumentMatchers.any(HttpEntity.class)))
        .thenReturn(Map.of(FamilyConstants.JSON_KEY_USER, List.of(profileMap("u1", true))))
        .thenThrow(new RuntimeException("fail"));

    assertEquals("u1", userClient.updateCitizenProfile(updatable, null, new RequestInfo()).getUuid());
    assertNull(userClient.updateCitizenProfile(updatable, "pg", new RequestInfo()));

    UserClientImpl noUpdate = new UserClientImpl(serviceRequestRepository,
        FamilyConfiguration.builder().userHost("http://localhost:8181").build(),
        urbanPropertyServiceProvider);
    assertNull(noUpdate.updateCitizenProfile(updatable, "pg", new RequestInfo()));
  }

  @Test
  void validateUserIsVerified_andPropertyConsent() {
    RequestInfo requestInfo = new RequestInfo();
    CustomExceptionTestSupport.assertThrows( () -> userClient.validateUserIsVerified("  ", requestInfo));
    assertNull(userClient.validateUserIsVerified(FamilyConstants.SYSTEM_USER, new RequestInfo()));

    when(serviceRequestRepository.fetchResult(org.mockito.ArgumentMatchers.anyString(), org.mockito.ArgumentMatchers.any(HttpEntity.class)))
        .thenReturn(Map.of(FamilyConstants.JSON_KEY_USER, List.of(profileMap("verified-u", true))));
    assertEquals("verified-u", userClient.validateUserIsVerified("verified-u", new RequestInfo()).getUuid());

    when(urbanPropertyService.validateConsentToken(any())).thenReturn(
        UrbanPropertyConsentValidateResponse.builder().valid(true).build());
    assertTrue(userClient.validatePropertyConsentToken("PT-1", "token", new RequestInfo()));
  }

  @Test
  void searchFullProfilesByAadhaar_andLoginV2() {
    when(serviceRequestRepository.fetchResult(org.mockito.ArgumentMatchers.anyString(), org.mockito.ArgumentMatchers.any(HttpEntity.class)))
        .thenReturn(Map.of(FamilyConstants.JSON_KEY_USER, List.of(profileMap("u2", true))));

    assertEquals(1, userClient.searchFullProfilesByUuids(List.of("u2"), "pg", new RequestInfo()).size());
    assertTrue(userClient.searchFullProfilesByUuids(Collections.emptyList(), "pg", new RequestInfo()).isEmpty());

    assertEquals("u2", userClient.searchUserByAadhaar("1234", "pg", new RequestInfo()).getUuid());
    assertNull(userClient.searchUserByAadhaar("", "pg", new RequestInfo()));

    Map<String, Object> loginBody = Map.of("username", "x");
    when(serviceRequestRepository.fetchResult(org.mockito.ArgumentMatchers.contains("/login"), org.mockito.ArgumentMatchers.any(HttpEntity.class)))
        .thenReturn(Map.of("token", "t"));
    assertEquals("t", userClient.loginV2(loginBody).get("token"));

    CustomExceptionTestSupport.assertThrows( () -> userClient.loginV2(null));
  }

  @Test
  void mapToCitizenProfile_documentsAndInstantTimestamp() {
    Map<String, Object> doc = new HashMap<>();
    doc.put("id", 1);
    doc.put("uuid", "u1");
    doc.put("documentType", "AADHAAR");
    doc.put("isVerified", true);

    Map<String, Object> map = profileMap("full", true);
    map.put(FamilyConstants.JSON_KEY_DOCUMENTS, List.of(doc));
    map.put(FamilyConstants.JSON_KEY_DOB, "2024-01-01T00:00:00Z");
    map.put(FamilyConstants.JSON_KEY_IS_SPECIALLY_ABLED, Boolean.FALSE);
    map.put(FamilyConstants.JSON_KEY_ALTERNATE_MOBILE_NUMBER, "7777777777");

    CitizenProfile profile = ReflectionTestUtils.invokeMethod(userClient, "mapToCitizenProfile", map);
    assertEquals("full", profile.getUuid());
    assertNotNull(profile.getDocuments());
    assertNotNull(profile.getDob());
  }

  @Test
  void resolveUserSearchUrl_missingConfiguration() {
    UserClientImpl partial = new UserClientImpl(serviceRequestRepository,
        FamilyConfiguration.builder().userHost("http://h").build());
    CustomExceptionTestSupport.assertThrows(() -> invokeResolveUserSearchUrl(partial));
  }

  private static void invokeResolveUserSearchUrl(UserClientImpl client) {
    ReflectionTestUtils.invokeMethod(client, "resolveUserSearchUrl");
  }

  private static Map<String, Object> profileMap(String uuid, Boolean verified) {
    Map<String, Object> map = new HashMap<>();
    map.put(FamilyConstants.JSON_KEY_UUID, uuid);
    map.put(FamilyConstants.JSON_KEY_NAME, "Citizen");
    map.put(FamilyConstants.JSON_KEY_MOBILE_NUMBER, "9999999999");
    if (verified != null) {
      map.put(FamilyConstants.JSON_KEY_IS_IDENTITY_VERIFIED, verified);
    }
    return map;
  }
}