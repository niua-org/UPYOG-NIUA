package org.upyog.family.persistence.repository;

import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.egov.common.contract.request.RequestInfo;
import org.egov.tracer.model.CustomException;
import org.upyog.family.config.FamilyConfiguration;
import org.upyog.family.util.FamilyConstants;
import org.upyog.family.util.MaskUtils;
import org.upyog.family.web.contract.CitizenProfile;
import org.upyog.family.web.contract.UserDocument;
import org.upyog.family.domain.service.asset.UrbanPropertyService;
import org.upyog.family.web.contract.property.UrbanPropertyConsentValidateRequest;
import org.upyog.family.web.contract.property.UrbanPropertyConsentValidateResponse;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Implementation of {@link UserClient} communicating with UPYOG user services to validate and enrich citizen profiles.
 *
 * @author UPYOG Team
 * @since 1.0.0
 */
@Repository
@Slf4j
public class UserClientImpl implements UserClient {

    private final ServiceRequestRepository serviceRequestRepository;
    private final FamilyConfiguration configuration;
    private final ObjectProvider<UrbanPropertyService> urbanPropertyServiceProvider;

    /**
     * Constructs a UserClientImpl with the given ServiceRequestRepository and configuration.
     *
     * @param serviceRequestRepository     HTTP request repository for remote calls to the user service
     * @param configuration                family service configuration containing user endpoints
     * @param urbanPropertyServiceProvider lazy provider for local urban property consent validation
     */
    @Autowired
    public UserClientImpl(ServiceRequestRepository serviceRequestRepository,
                          FamilyConfiguration configuration,
                          ObjectProvider<UrbanPropertyService> urbanPropertyServiceProvider) {
        this.serviceRequestRepository = serviceRequestRepository;
        this.configuration = configuration;
        this.urbanPropertyServiceProvider = urbanPropertyServiceProvider;
    }

    /**
     * Backward-compatible constructor for unit tests.
     *
     * @param serviceRequestRepository HTTP request repository
     * @param configuration            FamilyConfiguration
     */
    public UserClientImpl(ServiceRequestRepository serviceRequestRepository, FamilyConfiguration configuration) {
        this(serviceRequestRepository, configuration, null);
    }

    /**
     * Queries the UPYOG user service profile search endpoint to retrieve citizen profiles by UUIDs.
     *
     * @param uuids list of citizen user UUIDs
     * @param requestInfo UPYOG request context envelope
     * @return map of citizen UUID to CitizenProfile object
     */
    @Override
    public Map<String, CitizenProfile> searchUsersByUuids(List<String> uuids, RequestInfo requestInfo) {
        if (uuids == null || uuids.isEmpty()) {
            return Collections.emptyMap();
        }

        String url = resolveUserSearchUrl();
        log.debug("[UPYOG-USER-CLIENT] Querying profile search for {} UUIDs at: {}", uuids.size(), url);

        Map<String, Object> requestBody = new HashMap<>();
        requestBody.put(FamilyConstants.JSON_KEY_REQUEST_INFO, requestInfo);
        requestBody.put(FamilyConstants.JSON_KEY_UUIDS, uuids);
        requestBody.put(FamilyConstants.JSON_KEY_INCLUDE, List.of(FamilyConstants.PROFILE_INCLUDE_PROFILE));

        List<CitizenProfile> profiles = executeProfileSearch(url, requestBody, "profile UUID search");
        return profiles.stream()
                .filter(p -> StringUtils.isNotBlank(p.getUuid()))
                .collect(Collectors.toMap(CitizenProfile::getUuid, p -> p, (existing, replacement) -> existing));
    }

    /**
     * Searches citizen profiles in the UPYOG user registry by 10-digit mobile number and tenant.
     *
     * @param mobileNumber citizen mobile number
     * @param tenantId tenant identifier
     * @param requestInfo UPYOG request context envelope
     * @return list of matching CitizenProfile objects
     */
    @Override
    public List<CitizenProfile> searchUsersByMobile(String mobileNumber, String tenantId, RequestInfo requestInfo) {
        if (StringUtils.isBlank(mobileNumber)) {
            return Collections.emptyList();
        }

        String url = resolveUserSearchUrl();
        log.debug("[UPYOG-USER-CLIENT] Querying profile search for mobile: {} at: {}", MaskUtils.maskMobile(mobileNumber), url);

        Map<String, Object> requestBody = new HashMap<>();
        requestBody.put(FamilyConstants.JSON_KEY_REQUEST_INFO, requestInfo);
        requestBody.put(FamilyConstants.JSON_KEY_MOBILE_NUMBER, mobileNumber);
        if (StringUtils.isNotBlank(tenantId)) {
            requestBody.put(FamilyConstants.PARAM_TENANT_ID, tenantId);
        }
        requestBody.put(FamilyConstants.JSON_KEY_INCLUDE, List.of(FamilyConstants.PROFILE_INCLUDE_PROFILE));

        return executeProfileSearch(url, requestBody, "profile mobile search");
    }

    /**
     * Provisions a new citizen profile in the UPYOG user registry for a newly added family member.
     *
     * @param profile citizen profile attributes
     * @param requestInfo UPYOG request context envelope
     * @return created or local CitizenProfile instance with populated UUID
     */
    @Override
    @SuppressWarnings("unchecked")
    public CitizenProfile createCitizenProfile(CitizenProfile profile, RequestInfo requestInfo) {
        if (profile == null) {
            return null;
        }

        if (configuration == null || StringUtils.isBlank(configuration.getUserHost())) {
            throw new CustomException(FamilyConstants.ERROR_INVALID_REQUEST, FamilyConstants.MSG_USER_HOST_NOT_CONFIGURED);
        }
        if (StringUtils.isBlank(configuration.getUserCreatePath())) {
            throw new CustomException(FamilyConstants.ERROR_INVALID_REQUEST, FamilyConstants.MSG_USER_CREATE_PATH_NOT_CONFIGURED);
        }
        String url = buildUrl(configuration.getUserHost(), configuration.getUserCreatePath());
        log.info("[UPYOG-USER-CLIENT] Auto-creating citizen profile for mobile: {} at: {}", MaskUtils.maskMobile(profile.getMobileNumber()), url);

        HttpEntity<Map<String, Object>> entity = new HttpEntity<>(
                buildCreateCitizenRequestBody(profile, requestInfo), createInterServiceHeaders());

        try {
            Map<String, Object> response = (Map<String, Object>) serviceRequestRepository.fetchResult(url, entity);
            if (response != null && response.containsKey(FamilyConstants.JSON_KEY_USER)) {
                List<Map<String, Object>> userList = (List<Map<String, Object>>) response.get(FamilyConstants.JSON_KEY_USER);
                if (userList != null && !userList.isEmpty()) {
                    return mapToCitizenProfile(userList.get(0));
                }
            }
        } catch (Exception e) {
            log.warn("[UPYOG-USER-CLIENT] Remote citizen profile creation failed: {}. Provisioning local UUID.", e.getMessage());
        }

        return CitizenProfile.builder()
                .uuid(UUID.randomUUID().toString())
                .name(profile.getName())
                .mobileNumber(profile.getMobileNumber())
                .gender(profile.getGender())
                .build();
    }

    private Map<String, Object> buildCreateCitizenRequestBody(CitizenProfile profile, RequestInfo requestInfo) {
        Map<String, Object> requestBody = new HashMap<>();
        requestBody.put(FamilyConstants.JSON_KEY_REQUEST_INFO, requestInfo != null ? requestInfo : new RequestInfo());
        putIfNotBlank(requestBody, FamilyConstants.PARAM_TENANT_ID, profile.getTenantId());
        requestBody.put(FamilyConstants.JSON_KEY_NAME, StringUtils.isNotBlank(profile.getName())
                ? profile.getName().trim() : FamilyConstants.DEFAULT_CITIZEN_NAME);
        putIfNotBlank(requestBody, FamilyConstants.JSON_KEY_MOBILE_NUMBER, profile.getMobileNumber());
        requestBody.put(FamilyConstants.JSON_KEY_GENDER, StringUtils.isNotBlank(profile.getGender())
                ? profile.getGender().trim() : FamilyConstants.GENDER_OTHERS);
        requestBody.put(FamilyConstants.JSON_KEY_TYPE, StringUtils.isNotBlank(profile.getType())
                ? profile.getType().trim() : FamilyConstants.USER_TYPE_CITIZEN);
        putCreateCitizenOptionalFields(requestBody, profile);
        return requestBody;
    }

    private void putCreateCitizenOptionalFields(Map<String, Object> requestBody, CitizenProfile profile) {
        putIfNotBlank(requestBody, FamilyConstants.JSON_KEY_FATHER_NAME, profile.getFatherName());
        putIfNotBlank(requestBody, FamilyConstants.JSON_KEY_MOTHER_NAME, profile.getMotherName());
        putIfNotBlank(requestBody, FamilyConstants.JSON_KEY_SPOUSE_NAME, profile.getSpouseName());
        putIfNotBlank(requestBody, FamilyConstants.JSON_KEY_GUARDIAN, profile.getGuardian());
        putIfNotBlank(requestBody, FamilyConstants.JSON_KEY_GUARDIAN_RELATION, profile.getGuardianRelation());
        putIfNotBlank(requestBody, FamilyConstants.JSON_KEY_ALTERNATE_MOBILE_NUMBER, profile.getAlternateMobileNumber());
        putIfNotBlank(requestBody, FamilyConstants.JSON_KEY_EMAIL_ID, profile.getEmailId());
        putIfNotBlank(requestBody, FamilyConstants.JSON_KEY_PHOTO, profile.getPhoto());
        putIfNotBlank(requestBody, FamilyConstants.JSON_KEY_CASTE, profile.getCaste());
        putIfNotBlank(requestBody, FamilyConstants.JSON_KEY_AADHAAR_NUMBER, profile.getAadhaarNumber());
        putIfNotBlank(requestBody, FamilyConstants.JSON_KEY_PAN, profile.getPan());
        if (profile.getDob() != null) {
            requestBody.put(FamilyConstants.JSON_KEY_DOB, profile.getDob());
        }
        if (profile.getIsSpeciallyAbled() != null) {
            requestBody.put(FamilyConstants.JSON_KEY_IS_SPECIALLY_ABLED, profile.getIsSpeciallyAbled());
        }
        if (profile.getIsIdentityVerified() != null) {
            requestBody.put(FamilyConstants.JSON_KEY_IS_IDENTITY_VERIFIED, profile.getIsIdentityVerified());
        }
        if (profile.getAddresses() != null) {
            requestBody.put(FamilyConstants.JSON_KEY_ADDRESSES, profile.getAddresses());
        }
        if (profile.getDocuments() != null && !profile.getDocuments().isEmpty()) {
            requestBody.put(FamilyConstants.JSON_KEY_DOCUMENTS, profile.getDocuments());
        }
    }

    /**
     * {@inheritDoc}
     */
    @Override
    @SuppressWarnings("unchecked")
    public CitizenProfile updateCitizenProfile(CitizenProfile profile, String tenantId, RequestInfo requestInfo) {
        if (profile == null || StringUtils.isBlank(profile.getUuid()) || !hasUpdatableProfileDetails(profile)) {
            return null;
        }
        if (configuration == null || StringUtils.isBlank(configuration.getUserHost())
                || StringUtils.isBlank(configuration.getUserUpdatePath())) {
            log.debug("[UPYOG-USER-CLIENT] Skipping profile update for UUID {}: egov.user.update.path is not configured",
                    profile.getUuid());
            return null;
        }

        String url = buildUrl(configuration.getUserHost(), configuration.getUserUpdatePath());
        Map<String, Object> profileMap = new HashMap<>();
        profileMap.put(FamilyConstants.JSON_KEY_UUID, profile.getUuid().trim());
        String effectiveTenant = StringUtils.isNotBlank(profile.getTenantId()) ? profile.getTenantId() : tenantId;
        if (StringUtils.isNotBlank(effectiveTenant)) {
            profileMap.put(FamilyConstants.PARAM_TENANT_ID, effectiveTenant.trim());
        }
        putIfNotBlank(profileMap, FamilyConstants.JSON_KEY_EMAIL_ID, profile.getEmailId());
        putIfNotBlank(profileMap, FamilyConstants.JSON_KEY_ALTERNATE_MOBILE_NUMBER, profile.getAlternateMobileNumber());
        putIfNotBlank(profileMap, FamilyConstants.JSON_KEY_FATHER_NAME, profile.getFatherName());
        putIfNotBlank(profileMap, FamilyConstants.JSON_KEY_MOTHER_NAME, profile.getMotherName());
        putIfNotBlank(profileMap, FamilyConstants.JSON_KEY_SPOUSE_NAME, profile.getSpouseName());
        putIfNotBlank(profileMap, FamilyConstants.JSON_KEY_FATHER_OR_HUSBAND_NAME, profile.getGuardian());
        putIfNotBlank(profileMap, FamilyConstants.JSON_KEY_RELATIONSHIP, profile.getGuardianRelation());
        putIfNotBlank(profileMap, FamilyConstants.JSON_KEY_CASTE, profile.getCaste());
        putIfNotBlank(profileMap, FamilyConstants.JSON_KEY_PAN, profile.getPan());
        putIfNotBlank(profileMap, FamilyConstants.JSON_KEY_PHOTO, profile.getPhoto());
        if (profile.getIsSpeciallyAbled() != null) {
            profileMap.put(FamilyConstants.JSON_KEY_IS_SPECIALLY_ABLED, profile.getIsSpeciallyAbled());
        }

        Map<String, Object> requestBody = new HashMap<>();
        requestBody.put(FamilyConstants.JSON_KEY_REQUEST_INFO, requestInfo != null ? requestInfo : new RequestInfo());
        requestBody.put(FamilyConstants.JSON_KEY_PROFILE, profileMap);

        try {
            Map<String, Object> response = (Map<String, Object>) serviceRequestRepository.fetchResult(
                    url, new HttpEntity<>(requestBody, createInterServiceHeaders()));
            if (response != null && response.get(FamilyConstants.JSON_KEY_USER) instanceof List<?> userList && !userList.isEmpty()) {
                Object first = userList.get(0);
                if (first instanceof Map<?, ?> map) {
                    return mapToCitizenProfile((Map<String, Object>) map);
                }
            }
        } catch (Exception e) {
            log.warn("[UPYOG-USER-CLIENT] Failed to update citizen profile for UUID {} at {}: {}",
                    profile.getUuid(), url, e.getMessage());
        }
        return null;
    }

    private boolean hasUpdatableProfileDetails(CitizenProfile profile) {
        return StringUtils.isNotBlank(profile.getEmailId())
                || StringUtils.isNotBlank(profile.getAlternateMobileNumber())
                || StringUtils.isNotBlank(profile.getFatherName())
                || StringUtils.isNotBlank(profile.getMotherName())
                || StringUtils.isNotBlank(profile.getSpouseName())
                || StringUtils.isNotBlank(profile.getGuardian())
                || StringUtils.isNotBlank(profile.getGuardianRelation())
                || StringUtils.isNotBlank(profile.getCaste())
                || StringUtils.isNotBlank(profile.getPan())
                || StringUtils.isNotBlank(profile.getPhoto())
                || profile.getIsSpeciallyAbled() != null;
    }

    private void putIfNotBlank(Map<String, Object> target, String key, String value) {
        if (StringUtils.isNotBlank(value)) {
            target.put(key, value.trim());
        }
    }

    /**
     * Validates that the authenticated caller is identity-verified in the user database.
     * Bypasses internal system users (e.g. SYSTEM_USER) and official employees.
     *
     * @param requestInfo UPYOG request context envelope
     * @return caller's CitizenProfile if verified, or null if system/employee caller
     * @throws CustomException if caller identity is unverified or caller info is missing
     */
    @Override
    public CitizenProfile validateCallerIsVerified(RequestInfo requestInfo) {
        if (requestInfo == null || requestInfo.getUserInfo() == null || StringUtils.isBlank(requestInfo.getUserInfo().getUuid())) {
            throw new CustomException(FamilyConstants.ERROR_INVALID_REQUEST,
                    FamilyConstants.MSG_CALLER_INFO_REQUIRED_VERIFY);
        }

        String callerUuid = requestInfo.getUserInfo().getUuid().trim();
        // Allow internal system users to proceed
        if (FamilyConstants.SYSTEM_USER.equalsIgnoreCase(callerUuid)) {
            return null;
        }

        // Allow official employees to proceed
        String userType = requestInfo.getUserInfo().getType();
        if (FamilyConstants.USER_TYPE_EMPLOYEE.equalsIgnoreCase(userType)) {
            return null;
        }

        return validateUserIsVerified(callerUuid, requestInfo);
    }

    /**
     * Validates that a specific citizen user is identity-verified (via Aadhaar/e-KYC) in the database.
     *
     * @param userUuid citizen user UUID
     * @param requestInfo UPYOG request context envelope
     * @return CitizenProfile if verified, or null if system user
     * @throws CustomException if user is not found or isIdentityVerified is not true
     */
    @Override
    public CitizenProfile validateUserIsVerified(String userUuid, RequestInfo requestInfo) {
        if (StringUtils.isBlank(userUuid)) {
            throw new CustomException(FamilyConstants.ERROR_INVALID_REQUEST,
                    FamilyConstants.MSG_USER_UUID_REQUIRED_VERIFY);
        }

        if (FamilyConstants.SYSTEM_USER.equalsIgnoreCase(userUuid)) {
            return null;
        }

        Map<String, CitizenProfile> profileMap = searchUsersByUuids(Collections.singletonList(userUuid), requestInfo);
        CitizenProfile profile = profileMap != null ? profileMap.get(userUuid) : null;
        if (profile == null) {
            log.error("[UPYOG-USER-CLIENT] User not found in database for UUID: {}", userUuid);
            throw new CustomException(FamilyConstants.ERROR_USER_NOT_FOUND,
                    FamilyConstants.MSG_CITIZEN_NOT_FOUND_REGISTRY_PREFIX + userUuid);
        }

        if (!Boolean.TRUE.equals(profile.getIsIdentityVerified())) {
            log.error("[UPYOG-USER-CLIENT] User identity not verified in database for UUID: {}", userUuid);
            throw new CustomException(FamilyConstants.ERROR_USER_NOT_VERIFIED,
                    FamilyConstants.MSG_USER_NOT_VERIFIED);
        }

        return profile;
    }

    /**
     * Maps a raw user map returned by the user service into a strongly-typed CitizenProfile object.
     *
     * @param map raw user attributes map
     * @return populated CitizenProfile instance
     */
    private CitizenProfile mapToCitizenProfile(Map<String, Object> map) {
        Long dob = parseEpochMillis(map.get(FamilyConstants.JSON_KEY_DOB));

        Boolean isIdentityVerified = parseBoolean(map.get(FamilyConstants.JSON_KEY_IS_IDENTITY_VERIFIED)).orElse(null);
        Boolean isSpeciallyAbled = parseBoolean(map.get(FamilyConstants.JSON_KEY_IS_SPECIALLY_ABLED)).orElse(null);
        String altMobile = firstNonBlankString(map.get(FamilyConstants.JSON_KEY_ALTERNATE_MOBILE_NUMBER),
                map.get("alternatemobilenumber"));
        String guardian = firstNonBlankString(map.get(FamilyConstants.JSON_KEY_GUARDIAN),
                map.get("fatherOrHusbandName"));
        String guardianRelation = firstNonBlankString(map.get(FamilyConstants.JSON_KEY_GUARDIAN_RELATION),
                map.get("relationship"));

        Long id = map.get("id") instanceof Number n ? n.longValue() : null;
        Long idVerifiedDate = parseEpochMillis(map.get("identityVerifiedDate"));
        Long lastResyncDate = parseEpochMillis(map.get(FamilyConstants.JSON_KEY_LAST_RESYNC_DATE));
        Integer edittedCount = map.get(FamilyConstants.JSON_KEY_EDITTED_COUNT) instanceof Number n ? n.intValue() : null;
        Boolean active = parseBoolean(map.get(FamilyConstants.JSON_KEY_ACTIVE)).orElse(null);

        return CitizenProfile.builder()
                .id(id)
                .uuid(asString(map.get(FamilyConstants.JSON_KEY_UUID)))
                .userName(asString(map.get(FamilyConstants.JSON_KEY_USER_NAME)))
                .name(asString(map.get(FamilyConstants.JSON_KEY_NAME)))
                .mobileNumber(asString(map.get(FamilyConstants.JSON_KEY_MOBILE_NUMBER)))
                .gender(asString(map.get(FamilyConstants.JSON_KEY_GENDER)))
                .aadhaarNumber(asString(map.get(FamilyConstants.JSON_KEY_AADHAAR_NUMBER)))
                .pan(asString(map.get(FamilyConstants.JSON_KEY_PAN)))
                .salutation(asString(map.get(FamilyConstants.JSON_KEY_SALUTATION)))
                .altContactNumber(asString(map.get(FamilyConstants.JSON_KEY_ALT_CONTACT_NUMBER)))
                .bloodGroup(asString(map.get(FamilyConstants.JSON_KEY_BLOOD_GROUP)))
                .locale(asString(map.get(FamilyConstants.JSON_KEY_LOCALE)))
                .identificationMark(asString(map.get(FamilyConstants.JSON_KEY_IDENTIFICATION_MARK)))
                .signature(asString(map.get(FamilyConstants.JSON_KEY_SIGNATURE)))
                .digilockerid(asString(map.get(FamilyConstants.JSON_KEY_DIGILOCKER_ID)))
                .dob(dob)
                .photo(asString(map.get(FamilyConstants.JSON_KEY_PHOTO)))
                .emailId(asString(map.get(FamilyConstants.JSON_KEY_EMAIL_ID)))
                .alternateMobileNumber(altMobile)
                .fatherName(asString(map.get(FamilyConstants.JSON_KEY_FATHER_NAME)))
                .motherName(asString(map.get(FamilyConstants.JSON_KEY_MOTHER_NAME)))
                .spouseName(asString(map.get(FamilyConstants.JSON_KEY_SPOUSE_NAME)))
                .guardian(guardian)
                .guardianRelation(guardianRelation)
                .caste(asString(map.get(FamilyConstants.JSON_KEY_CASTE)))
                .isSpeciallyAbled(isSpeciallyAbled)
                .isIdentityVerified(isIdentityVerified)
                .identityVerifiedDate(idVerifiedDate)
                .identityVerifiedSource(asString(map.get("identityVerifiedSource")))
                .lastResyncDate(lastResyncDate)
                .edittedCount(edittedCount)
                .lastLoginMethod(asString(map.get(FamilyConstants.JSON_KEY_LAST_LOGIN_METHOD)))
                .active(active)
                .type(asString(map.get("type")))
                .tenantId(asString(map.get(FamilyConstants.PARAM_TENANT_ID)))
                .familyId(asString(map.get(FamilyConstants.JSON_KEY_FAMILY_ID)))
                .addresses(map.get("addresses"))
                .documents(parseProfileDocuments(map.get(FamilyConstants.JSON_KEY_DOCUMENTS)))
                .build();
    }

    private String asString(Object value) {
        return value != null ? String.valueOf(value) : null;
    }

    private String firstNonBlankString(Object primary, Object fallback) {
        String first = asString(primary);
        if (StringUtils.isNotBlank(first)) {
            return first;
        }
        String second = asString(fallback);
        return StringUtils.isNotBlank(second) ? second : first;
    }

    private String resolveUserSearchUrl() {
        if (configuration == null || StringUtils.isBlank(configuration.getUserHost())) {
            throw new CustomException(FamilyConstants.ERROR_INVALID_REQUEST, FamilyConstants.MSG_USER_HOST_NOT_CONFIGURED);
        }
        if (StringUtils.isBlank(configuration.getUserSearchPath())) {
            throw new CustomException(FamilyConstants.ERROR_INVALID_REQUEST, FamilyConstants.MSG_USER_SEARCH_PATH_NOT_CONFIGURED);
        }
        return buildUrl(configuration.getUserHost(), configuration.getUserSearchPath());
    }

    @SuppressWarnings("unchecked")
    private List<CitizenProfile> executeProfileSearch(String url, Map<String, Object> requestBody, String operationLabel) {
        HttpEntity<Map<String, Object>> entity = new HttpEntity<>(requestBody, createInterServiceHeaders());
        try {
            Map<String, Object> response = (Map<String, Object>) serviceRequestRepository.fetchResult(url, entity);
            if (response != null && response.get(FamilyConstants.JSON_KEY_USER) instanceof List<?> userList) {
                List<CitizenProfile> results = new ArrayList<>(userList.size());
                for (Object item : userList) {
                    if (item instanceof Map<?, ?> map) {
                        results.add(mapToCitizenProfile((Map<String, Object>) map));
                    }
                }
                return results;
            }
        } catch (Exception e) {
            log.warn("[UPYOG-USER-CLIENT] {} failed or unreachable at {}: {}", operationLabel, url, e.getMessage());
        }
        return Collections.emptyList();
    }

    @SuppressWarnings("unchecked")
    private List<UserDocument> parseProfileDocuments(Object rawDocuments) {
        if (!(rawDocuments instanceof List<?> docList)) {
            return Collections.emptyList();
        }
        List<UserDocument> parsed = new ArrayList<>(docList.size());
        for (Object item : docList) {
            if (item instanceof Map<?, ?> map) {
                parsed.add(mapToUserDocument((Map<String, Object>) map));
            }
        }
        return parsed;
    }

    /**
     * {@inheritDoc}
     */
    @Override
    @SuppressWarnings("unchecked")
    public boolean validatePropertyConsentToken(String propertyId, String consentToken, RequestInfo requestInfo) {
        if (StringUtils.isBlank(propertyId) || StringUtils.isBlank(consentToken)) {
            return false;
        }
        UrbanPropertyService urbanPropertyService = urbanPropertyServiceProvider != null
                ? urbanPropertyServiceProvider.getIfAvailable()
                : null;
        if (urbanPropertyService != null) {
            UrbanPropertyConsentValidateResponse response = urbanPropertyService.validateConsentToken(
                    UrbanPropertyConsentValidateRequest.builder()
                            .requestInfo(requestInfo)
                            .propertyId(propertyId.trim())
                            .consentToken(consentToken.trim())
                            .build());
            return response != null && Boolean.TRUE.equals(response.getValid());
        }
        log.warn("[UPYOG-USER-CLIENT] UrbanPropertyService unavailable to validate consent token for property: {}", propertyId);
        return false;
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public Map<String, CitizenProfile> searchFullProfilesByUuids(List<String> uuids, String tenantId, RequestInfo requestInfo) {
        if (uuids == null || uuids.isEmpty() || configuration == null || StringUtils.isBlank(configuration.getUserHost())
                || StringUtils.isBlank(configuration.getUserSearchPath())) {
            return Collections.emptyMap();
        }

        String url = buildUrl(configuration.getUserHost(), configuration.getUserSearchPath());
        Map<String, Object> body = new HashMap<>();
        body.put(FamilyConstants.JSON_KEY_REQUEST_INFO, requestInfo);
        body.put(FamilyConstants.JSON_KEY_UUIDS, uuids);
        if (StringUtils.isNotBlank(tenantId)) {
            body.put(FamilyConstants.PARAM_TENANT_ID, tenantId);
        }
        body.put(FamilyConstants.JSON_KEY_INCLUDE, List.of(
                FamilyConstants.PROFILE_INCLUDE_PROFILE,
                FamilyConstants.PROFILE_INCLUDE_ADDRESS,
                FamilyConstants.PROFILE_INCLUDE_DOCUMENT));

        Map<String, CitizenProfile> profileMap = new HashMap<>();
        for (CitizenProfile profile : executeProfileSearch(url, body, "Batch full profile search")) {
            if (StringUtils.isNotBlank(profile.getUuid())) {
                profileMap.put(profile.getUuid(), profile);
            }
        }
        return profileMap;
    }

    /**
     * {@inheritDoc}
     */
    @Override
    @SuppressWarnings("unchecked")
    public CitizenProfile searchUserByAadhaar(String aadhaarNumber, String tenantId, RequestInfo requestInfo) {
        if (StringUtils.isBlank(aadhaarNumber) || configuration == null
                || StringUtils.isBlank(configuration.getUserHost())
                || StringUtils.isBlank(configuration.getUserAadhaarSearchPath())) {
            return null;
        }
        String url = buildUrl(configuration.getUserHost(), configuration.getUserAadhaarSearchPath());
        Map<String, Object> body = new HashMap<>();
        body.put(FamilyConstants.JSON_KEY_REQUEST_INFO, requestInfo);
        body.put("aadhaarNumber", aadhaarNumber.trim());
        if (StringUtils.isNotBlank(tenantId)) {
            body.put(FamilyConstants.PARAM_TENANT_ID, tenantId.trim());
        }

        try {
            Map<String, Object> response = (Map<String, Object>) serviceRequestRepository.fetchResult(
                    url, new HttpEntity<>(body, createInterServiceHeaders()));
            if (response != null && response.get(FamilyConstants.JSON_KEY_USER) instanceof List<?> userList && !userList.isEmpty()) {
                Object first = userList.get(0);
                if (first instanceof Map<?, ?> map) {
                    return mapToCitizenProfile((Map<String, Object>) map);
                }
            }
        } catch (Exception e) {
            log.warn("[UPYOG-USER-CLIENT] Aadhaar user lookup failed at {}: {}", url, e.getMessage());
        }
        return null;
    }

    /**
     * {@inheritDoc}
     */
    @Override
    @SuppressWarnings("unchecked")
    public Map<String, Object> loginV2(Map<String, Object> loginRequest) {
        if (loginRequest == null || configuration == null
                || StringUtils.isBlank(configuration.getUserHost())
                || StringUtils.isBlank(configuration.getUserLoginV2Path())) {
            throw new CustomException(FamilyConstants.ERROR_INVALID_REQUEST,
                    "User login integration is not configured");
        }
        String url = buildUrl(configuration.getUserHost(), configuration.getUserLoginV2Path());
        Map<String, Object> response = (Map<String, Object>) serviceRequestRepository.fetchResult(
                url, new HttpEntity<>(loginRequest, createInterServiceHeaders()));
        return response != null ? response : Collections.emptyMap();
    }

    private UserDocument mapToUserDocument(Map<String, Object> map) {
        return UserDocument.builder()
                .id(map.get("id") != null ? String.valueOf(map.get("id")) : null)
                .userUuid(firstNonNullString(map.get("uuid"), map.get("userUuid")))
                .tenantId(map.get("tenantId") != null ? String.valueOf(map.get("tenantId")) : null)
                .documentType(map.get("documentType") != null ? String.valueOf(map.get("documentType")) : null)
                .filestoreId(map.get("filestoreId") != null ? String.valueOf(map.get("filestoreId")) : null)
                .documentUid(map.get("documentUid") != null ? String.valueOf(map.get("documentUid")) : null)
                .fileName(map.get("fileName") != null ? String.valueOf(map.get("fileName")) : null)
                .referenceType(map.get("referenceType") != null ? String.valueOf(map.get("referenceType")) : null)
                .referenceId(map.get("referenceId") != null ? String.valueOf(map.get("referenceId")) : null)
                .isVerified(map.get("isVerified") instanceof Boolean b ? b : null)
                .build();
    }

    private Optional<Boolean> parseBoolean(Object value) {
        if (value instanceof Boolean b) {
            return Optional.of(b);
        }
        if (value == null) {
            return Optional.empty();
        }
        return Optional.of(Boolean.valueOf(String.valueOf(value)));
    }

    private String firstNonNullString(Object primary, Object fallback) {
        if (primary != null) {
            return String.valueOf(primary);
        }
        return fallback != null ? String.valueOf(fallback) : null;
    }

    private HttpHeaders createInterServiceHeaders() {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        headers.remove("x-pass-through-gateway");
        return headers;
    }

    private static final DateTimeFormatter DMY_DATE_FORMAT = DateTimeFormatter.ofPattern("dd-MM-yyyy");
    private static final DateTimeFormatter DMY_DATETIME_FORMAT = DateTimeFormatter.ofPattern("dd-MM-yyyy HH:mm:ss");
    private static final DateTimeFormatter YMD_DATETIME_FORMAT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private Long parseEpochMillis(Object rawValue) {
        if (rawValue == null) {
            return null;
        }
        if (rawValue instanceof Number n) {
            return n.longValue();
        }
        String text = String.valueOf(rawValue).trim();
        if (text.isEmpty()) {
            return null;
        }
        try {
            return Long.parseLong(text);
        } catch (NumberFormatException ignored) {
            // not epoch millis; try date patterns below
        }
        for (DateTimeFormatter fmt : new DateTimeFormatter[]{DateTimeFormatter.ISO_LOCAL_DATE, DMY_DATE_FORMAT}) {
            try {
                return LocalDate.parse(text, fmt).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli();
            } catch (Exception ignored) {
                // try next supported date pattern
            }
        }
        for (DateTimeFormatter fmt : new DateTimeFormatter[]{DMY_DATETIME_FORMAT, YMD_DATETIME_FORMAT}) {
            try {
                return LocalDateTime.parse(text, fmt).toInstant(ZoneOffset.UTC).toEpochMilli();
            } catch (Exception ignored) {
                // try next supported datetime pattern
            }
        }
        try {
            return Instant.parse(text).toEpochMilli();
        } catch (Exception ignored) {
            // unparseable timestamp representation
            return null;
        }
    }

    /**
     * Builds an absolute URL from host and API path segment, normalizing trailing/leading slashes.
     *
     * @param host service host
     * @param path configured path
     * @return normalized absolute URL
     */
    private String buildUrl(String host, String path) {
        String cleanHost = host.trim().endsWith("/") ? host.trim() : host.trim() + "/";
        String cleanPath = path.trim().startsWith("/") ? path.trim().substring(1) : path.trim();
        return cleanHost + cleanPath;
    }
}
