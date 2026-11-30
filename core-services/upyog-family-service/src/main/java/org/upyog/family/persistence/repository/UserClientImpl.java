package org.upyog.family.persistence.repository;

import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.egov.common.contract.request.RequestInfo;
import org.egov.tracer.model.CustomException;
import org.upyog.family.config.FamilyConfiguration;
import org.upyog.family.util.FamilyConstants;
import org.upyog.family.util.MaskUtils;
import org.upyog.family.web.contract.CitizenProfile;
import org.upyog.family.web.contract.FamilyMember;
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
import org.springframework.web.client.RestTemplate;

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

    private final RestTemplate restTemplate;
    private final FamilyConfiguration configuration;
    private final ObjectProvider<UrbanPropertyService> urbanPropertyServiceProvider;

    /**
     * Constructs a UserClientImpl with the given RestTemplate and configuration.
     *
     * @param restTemplate Spring RestTemplate for remote HTTP calls to the user service
     * @param configuration family service configuration containing user endpoints
     * @param urbanPropertyServiceProvider lazy provider for local urban property consent validation
     */
    @Autowired
    public UserClientImpl(RestTemplate restTemplate,
                          FamilyConfiguration configuration,
                          ObjectProvider<UrbanPropertyService> urbanPropertyServiceProvider) {
        this.restTemplate = restTemplate;
        this.configuration = configuration;
        this.urbanPropertyServiceProvider = urbanPropertyServiceProvider;
    }

    /**
     * Backward-compatible constructor for unit tests.
     *
     * @param restTemplate Spring RestTemplate
     * @param configuration FamilyConfiguration
     */
    public UserClientImpl(RestTemplate restTemplate, FamilyConfiguration configuration) {
        this(restTemplate, configuration, null);
    }

    /**
     * Queries the UPYOG user service to retrieve citizen profiles by a list of citizen UUIDs.
     *
     * @param uuids list of citizen user UUIDs
     * @param requestInfo UPYOG request context envelope
     * @return map of citizen UUID to CitizenProfile object
     */
    @Override
    @SuppressWarnings("unchecked")
    public Map<String, CitizenProfile> searchUsersByUuids(List<String> uuids, RequestInfo requestInfo) {
        if (uuids == null || uuids.isEmpty()) {
            return Collections.emptyMap();
        }

        if (configuration == null || StringUtils.isBlank(configuration.getUserHost())) {
            throw new CustomException(FamilyConstants.ERROR_INVALID_REQUEST, FamilyConstants.MSG_USER_HOST_NOT_CONFIGURED);
        }
        if (StringUtils.isBlank(configuration.getUserSearchPath())) {
            throw new CustomException(FamilyConstants.ERROR_INVALID_REQUEST, FamilyConstants.MSG_USER_SEARCH_PATH_NOT_CONFIGURED);
        }
        String url = buildUrl(configuration.getUserHost(), configuration.getUserSearchPath());
        log.debug("[UPYOG-USER-CLIENT] Querying user service for {} UUIDs from: {}", uuids.size(), url);

        Map<String, Object> requestBody = new HashMap<>();
        requestBody.put(FamilyConstants.JSON_KEY_REQUEST_INFO, requestInfo);
        requestBody.put(FamilyConstants.JSON_KEY_UUID, uuids);

        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        // Explicitly ensure inter-service context by omitting or removing gateway pass-through header
        headers.remove("x-pass-through-gateway");
        HttpEntity<Map<String, Object>> entity = new HttpEntity<>(requestBody, headers);

        try {
            Map<String, Object> response = restTemplate.postForObject(url, entity, Map.class);
            if (response != null && response.containsKey(FamilyConstants.JSON_KEY_USER)) {
                List<Map<String, Object>> userList = (List<Map<String, Object>>) response.get(FamilyConstants.JSON_KEY_USER);
                if (userList != null) {
                    return userList.stream()
                            .map(this::mapToCitizenProfile)
                            .filter(p -> StringUtils.isNotBlank(p.getUuid()))
                            .collect(Collectors.toMap(CitizenProfile::getUuid, p -> p, (existing, replacement) -> existing));
                }
            }
        } catch (Exception e) {
            log.warn("[UPYOG-USER-CLIENT] UPYOG user search failed or unreachable: {}", e.getMessage());
        }

        return Collections.emptyMap();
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
    @SuppressWarnings("unchecked")
    public List<CitizenProfile> searchUsersByMobile(String mobileNumber, String tenantId, RequestInfo requestInfo) {
        if (StringUtils.isBlank(mobileNumber)) {
            return Collections.emptyList();
        }

        if (configuration == null || StringUtils.isBlank(configuration.getUserHost())) {
            throw new CustomException(FamilyConstants.ERROR_INVALID_REQUEST, FamilyConstants.MSG_USER_HOST_NOT_CONFIGURED);
        }
        if (StringUtils.isBlank(configuration.getUserSearchPath())) {
            throw new CustomException(FamilyConstants.ERROR_INVALID_REQUEST, FamilyConstants.MSG_USER_SEARCH_PATH_NOT_CONFIGURED);
        }
        String url = buildUrl(configuration.getUserHost(), configuration.getUserSearchPath());
        log.debug("[UPYOG-USER-CLIENT] Querying user service for mobile: {} from: {}", MaskUtils.maskMobile(mobileNumber), url);

        Map<String, Object> requestBody = new HashMap<>();
        requestBody.put(FamilyConstants.JSON_KEY_REQUEST_INFO, requestInfo);
        requestBody.put(FamilyConstants.JSON_KEY_MOBILE_NUMBER, mobileNumber);
        if (StringUtils.isNotBlank(tenantId)) {
            requestBody.put(FamilyConstants.PARAM_TENANT_ID, tenantId);
        }

        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        // Explicitly ensure inter-service context by omitting or removing gateway pass-through header
        headers.remove("x-pass-through-gateway");
        HttpEntity<Map<String, Object>> entity = new HttpEntity<>(requestBody, headers);

        try {
            Map<String, Object> response = restTemplate.postForObject(url, entity, Map.class);
            if (response != null && response.containsKey(FamilyConstants.JSON_KEY_USER)) {
                List<Map<String, Object>> userList = (List<Map<String, Object>>) response.get(FamilyConstants.JSON_KEY_USER);
                if (userList != null) {
                    return userList.stream()
                            .map(this::mapToCitizenProfile)
                            .collect(Collectors.toList());
                }
            }
        } catch (Exception e) {
            log.warn("[UPYOG-USER-CLIENT] UPYOG user mobile search failed or unreachable: {}", e.getMessage());
        }

        return Collections.emptyList();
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
        log.info("[UPYOG-USER-CLIENT] Auto-creating citizen user for mobile: {} at: {}", MaskUtils.maskMobile(profile.getMobileNumber()), url);

        Map<String, Object> requestBody = new HashMap<>();
        requestBody.put(FamilyConstants.JSON_KEY_REQUEST_INFO, requestInfo);

        Map<String, Object> userMap = new HashMap<>();
        userMap.put(FamilyConstants.JSON_KEY_NAME, StringUtils.isNotBlank(profile.getName()) ? profile.getName() : FamilyConstants.DEFAULT_CITIZEN_NAME);
        userMap.put(FamilyConstants.JSON_KEY_USER_NAME, profile.getMobileNumber());
        userMap.put(FamilyConstants.JSON_KEY_MOBILE_NUMBER, profile.getMobileNumber());
        userMap.put(FamilyConstants.JSON_KEY_GENDER, StringUtils.isNotBlank(profile.getGender()) ? profile.getGender() : FamilyConstants.GENDER_OTHERS);
        userMap.put(FamilyConstants.JSON_KEY_TYPE, FamilyConstants.USER_TYPE_CITIZEN);
        userMap.put(FamilyConstants.JSON_KEY_ACTIVE, true);

        requestBody.put(FamilyConstants.JSON_KEY_USER, userMap);

        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        // Explicitly ensure inter-service context by omitting or removing gateway pass-through header
        headers.remove("x-pass-through-gateway");
        HttpEntity<Map<String, Object>> entity = new HttpEntity<>(requestBody, headers);

        try {
            Map<String, Object> response = restTemplate.postForObject(url, entity, Map.class);
            if (response != null && response.containsKey(FamilyConstants.JSON_KEY_USER)) {
                List<Map<String, Object>> userList = (List<Map<String, Object>>) response.get(FamilyConstants.JSON_KEY_USER);
                if (userList != null && !userList.isEmpty()) {
                    return mapToCitizenProfile(userList.get(0));
                }
            }
        } catch (Exception e) {
            log.warn("[UPYOG-USER-CLIENT] Remote citizen creation failed: {}. Provisioning local UUID.", e.getMessage());
        }

        return CitizenProfile.builder()
                .uuid(UUID.randomUUID().toString())
                .name(profile.getName())
                .mobileNumber(profile.getMobileNumber())
                .gender(profile.getGender())
                .build();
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
     * Synchronizes family member demographic profiles and asset declarations (properties, income,
     * vehicles, attached documents) to the core UPYOG registry in {@code egov-user}.
     *
     * @param members list of family members with asset declarations
     * @param tenantId tenant identifier
     * @param requestInfo UPYOG request context envelope
     * @return true if synchronization succeeded, false otherwise
     */
    @Override
    public boolean syncMemberAssets(List<FamilyMember> members, String tenantId, RequestInfo requestInfo) {
        if (members == null || members.isEmpty()) {
            return false;
        }

        if (configuration == null || StringUtils.isBlank(configuration.getUserHost())) {
            log.warn("[UPYOG-USER-CLIENT] egov.user.host is not configured; skipping member asset synchronization");
            return false;
        }

        String syncPath = configuration.getUserMemberAssetSyncPath();
        if (StringUtils.isBlank(syncPath)) {
            log.error("[UPYOG-USER-CLIENT] egov.user.member.asset.sync.path is not configured; skipping member asset synchronization");
            return false;
        }
        String url = buildUrl(configuration.getUserHost(), syncPath);

        log.info("[UPYOG-USER-CLIENT] Synchronizing assets for {} member(s) to egov-user at: {}", members.size(), url);

        List<Map<String, Object>> memberPayloadList = new ArrayList<>();
        for (FamilyMember m : members) {
            if (m == null || StringUtils.isBlank(m.getUserUuid())) {
                continue;
            }

            Map<String, Object> memberMap = new HashMap<>();
            memberMap.put(FamilyConstants.JSON_KEY_USER_UUID, m.getUserUuid());
            memberMap.put(FamilyConstants.PARAM_TENANT_ID, StringUtils.isNotBlank(m.getTenantId()) ? m.getTenantId() : tenantId);
            if (StringUtils.isNotBlank(m.getFamilyId())) {
                memberMap.put(FamilyConstants.JSON_KEY_FAMILY_ID, m.getFamilyId());
            }

            // Demographics & Documents from citizenDetails if present
            if (m.getCitizenDetails() != null) {
                CitizenProfile cp = m.getCitizenDetails();
                if (StringUtils.isNotBlank(cp.getCaste())) {
                    memberMap.put(FamilyConstants.JSON_KEY_CASTE, cp.getCaste());
                }
                if (cp.getIsSpeciallyAbled() != null) {
                    memberMap.put(FamilyConstants.JSON_KEY_IS_SPECIALLY_ABLED, cp.getIsSpeciallyAbled());
                }
                if (cp.getDocuments() != null && !cp.getDocuments().isEmpty()) {
                    memberMap.put(FamilyConstants.JSON_KEY_DOCUMENTS, cp.getDocuments());
                }
            }

            // Directly declared properties, income, vehicles on member
            if (m.getProperties() != null && !m.getProperties().isEmpty()) {
                memberMap.put(FamilyConstants.JSON_KEY_PROPERTIES, m.getProperties());
            }
            if (m.getIncome() != null) {
                memberMap.put(FamilyConstants.JSON_KEY_INCOME, m.getIncome());
            }
            if (m.getVehicles() != null && !m.getVehicles().isEmpty()) {
                memberMap.put(FamilyConstants.JSON_KEY_VEHICLES, m.getVehicles());
            }

            memberPayloadList.add(memberMap);
        }

        if (memberPayloadList.isEmpty()) {
            return false;
        }

        Map<String, Object> requestBody = new HashMap<>();
        requestBody.put(FamilyConstants.JSON_KEY_REQUEST_INFO, requestInfo);
        requestBody.put(FamilyConstants.JSON_KEY_MEMBERS, memberPayloadList);

        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        // Explicitly ensure inter-service context by omitting or removing gateway pass-through header
        headers.remove("x-pass-through-gateway");
        HttpEntity<Map<String, Object>> entity = new HttpEntity<>(requestBody, headers);

        try {
            Map<?, ?> response = restTemplate.postForObject(url, entity, Map.class);
            Object statusObj = response != null ? response.get(FamilyConstants.JSON_KEY_STATUS) : null;
            String status = statusObj != null ? String.valueOf(statusObj) : null;
            log.info("[UPYOG-USER-CLIENT] Synchronized member assets with egov-user. Response status: {}", status);
            return FamilyConstants.STATUS_SUCCESS.equalsIgnoreCase(status);
        } catch (Exception e) {
            log.warn("[UPYOG-USER-CLIENT] Member asset synchronization to egov-user failed or unreachable: {}", e.getMessage());
            return false;
        }
    }

    /**
     * Maps a raw user map returned by the user service into a strongly-typed CitizenProfile object.
     *
     * @param map raw user attributes map
     * @return populated CitizenProfile instance
     */
    private CitizenProfile mapToCitizenProfile(Map<String, Object> map) {
        Long dob = parseEpochMillis(map.get(FamilyConstants.JSON_KEY_DOB));

        Boolean isIdentityVerified = null;
        Object idVerifiedObj = map.get(FamilyConstants.JSON_KEY_IS_IDENTITY_VERIFIED);
        if (idVerifiedObj instanceof Boolean) {
            isIdentityVerified = (Boolean) idVerifiedObj;
        } else if (idVerifiedObj != null) {
            isIdentityVerified = Boolean.valueOf(String.valueOf(idVerifiedObj));
        }

        Boolean isSpeciallyAbled = null;
        Object speciallyAbledObj = map.get(FamilyConstants.JSON_KEY_IS_SPECIALLY_ABLED);
        if (speciallyAbledObj instanceof Boolean) {
            isSpeciallyAbled = (Boolean) speciallyAbledObj;
        } else if (speciallyAbledObj != null) {
            isSpeciallyAbled = Boolean.valueOf(String.valueOf(speciallyAbledObj));
        }

        String altMobile = (String) map.get(FamilyConstants.JSON_KEY_ALTERNATE_MOBILE_NUMBER);
        if (StringUtils.isBlank(altMobile)) {
            altMobile = (String) map.get("alternatemobilenumber");
        }

        String guardian = (String) map.get(FamilyConstants.JSON_KEY_GUARDIAN);
        if (StringUtils.isBlank(guardian)) {
            guardian = (String) map.get("fatherOrHusbandName");
        }

        String guardianRelation = (String) map.get(FamilyConstants.JSON_KEY_GUARDIAN_RELATION);
        if (StringUtils.isBlank(guardianRelation)) {
            guardianRelation = (String) map.get("relationship");
        }

        Long id = map.get("id") instanceof Number n ? n.longValue() : null;
        Long idVerifiedDate = parseEpochMillis(map.get("identityVerifiedDate"));
        Boolean active = map.get("active") instanceof Boolean b ? b
                : (map.get("active") != null ? Boolean.valueOf(String.valueOf(map.get("active"))) : null);

        return CitizenProfile.builder()
                .id(id)
                .uuid((String) map.get(FamilyConstants.JSON_KEY_UUID))
                .userName((String) map.get(FamilyConstants.JSON_KEY_USER_NAME))
                .name((String) map.get(FamilyConstants.JSON_KEY_NAME))
                .mobileNumber((String) map.get(FamilyConstants.JSON_KEY_MOBILE_NUMBER))
                .gender((String) map.get(FamilyConstants.JSON_KEY_GENDER))
                .dob(dob)
                .photo((String) map.get(FamilyConstants.JSON_KEY_PHOTO))
                .emailId((String) map.get(FamilyConstants.JSON_KEY_EMAIL_ID))
                .alternateMobileNumber(altMobile)
                .fatherName((String) map.get(FamilyConstants.JSON_KEY_FATHER_NAME))
                .motherName((String) map.get(FamilyConstants.JSON_KEY_MOTHER_NAME))
                .spouseName((String) map.get(FamilyConstants.JSON_KEY_SPOUSE_NAME))
                .guardian(guardian)
                .guardianRelation(guardianRelation)
                .caste((String) map.get(FamilyConstants.JSON_KEY_CASTE))
                .isSpeciallyAbled(isSpeciallyAbled)
                .isIdentityVerified(isIdentityVerified)
                .identityVerifiedDate(idVerifiedDate)
                .identityVerifiedSource((String) map.get("identityVerifiedSource"))
                .active(active)
                .type((String) map.get("type"))
                .tenantId((String) map.get(FamilyConstants.PARAM_TENANT_ID))
                .addresses(map.get("addresses"))
                .build();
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
        return true;
    }

    /**
     * {@inheritDoc}
     */
    @Override
    @SuppressWarnings("unchecked")
    public UserDocument createDocument(UserDocument document, String userUuid, String tenantId, RequestInfo requestInfo) {
        if (document == null || StringUtils.isBlank(document.getFilestoreId())) {
            return null;
        }
        if (configuration == null || StringUtils.isBlank(configuration.getUserHost())
                || StringUtils.isBlank(configuration.getUserDocumentCreatePath())) {
            return null;
        }
        String url = buildUrl(configuration.getUserHost(), configuration.getUserDocumentCreatePath());
        Map<String, Object> body = new HashMap<>();
        body.put(FamilyConstants.JSON_KEY_REQUEST_INFO, requestInfo);
        body.put(FamilyConstants.JSON_KEY_UUID, userUuid);
        body.put(FamilyConstants.PARAM_TENANT_ID, tenantId);
        body.put(FamilyConstants.JSON_KEY_DOCUMENTS, Collections.singletonList(document));

        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        headers.remove("x-pass-through-gateway");

        try {
            Map<String, Object> response = restTemplate.postForObject(url, new HttpEntity<>(body, headers), Map.class);
            if (response != null && response.get(FamilyConstants.JSON_KEY_DOCUMENTS) instanceof List<?> list && !list.isEmpty()) {
                Object first = list.get(0);
                if (first instanceof Map<?, ?> map) {
                    Object id = map.get("id");
                    if (id != null && StringUtils.isBlank(document.getId())) {
                        document.setId(String.valueOf(id));
                    }
                    return document;
                }
            }
        } catch (Exception e) {
            log.warn("[UPYOG-USER-CLIENT] Failed to persist document via egov-user at {}: {}", url, e.getMessage());
        }
        return document;
    }

    /**
     * {@inheritDoc}
     */
    @Override
    @SuppressWarnings("unchecked")
    public Map<String, UserDocument> searchDocumentsByIds(List<String> documentIds, String tenantId, RequestInfo requestInfo) {
        if (documentIds == null || documentIds.isEmpty()) {
            return Collections.emptyMap();
        }
        if (configuration == null || StringUtils.isBlank(configuration.getUserHost())
                || StringUtils.isBlank(configuration.getUserDocumentSearchPath())) {
            return Collections.emptyMap();
        }
        String url = buildUrl(configuration.getUserHost(), configuration.getUserDocumentSearchPath());
        Map<String, Object> body = new HashMap<>();
        body.put(FamilyConstants.JSON_KEY_REQUEST_INFO, requestInfo);
        body.put("ids", documentIds);
        if (StringUtils.isNotBlank(tenantId)) {
            body.put(FamilyConstants.PARAM_TENANT_ID, tenantId);
        }

        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        headers.remove("x-pass-through-gateway");

        try {
            Map<String, Object> response = restTemplate.postForObject(url, new HttpEntity<>(body, headers), Map.class);
            if (response != null && response.get(FamilyConstants.JSON_KEY_DOCUMENTS) instanceof List<?> list) {
                Map<String, UserDocument> result = new HashMap<>();
                for (Object item : list) {
                    if (item instanceof Map<?, ?> map && map.get("id") != null) {
                        String id = String.valueOf(map.get("id"));
                        result.put(id, UserDocument.builder()
                                .id(id)
                                .documentType(map.get("documentType") != null ? String.valueOf(map.get("documentType")) : null)
                                .filestoreId(map.get("filestoreId") != null ? String.valueOf(map.get("filestoreId")) : null)
                                .documentUid(map.get("documentUid") != null ? String.valueOf(map.get("documentUid")) : null)
                                .fileName(map.get("fileName") != null ? String.valueOf(map.get("fileName")) : null)
                                .isVerified(map.get("isVerified") instanceof Boolean b ? b : null)
                                .build());
                    }
                }
                return result;
            }
        } catch (Exception e) {
            log.warn("[UPYOG-USER-CLIENT] Failed to fetch documents via egov-user at {}: {}", url, e.getMessage());
        }
        return Collections.emptyMap();
    }

    /**
     * {@inheritDoc}
     */
    @Override
    @SuppressWarnings("unchecked")
    public Map<String, CitizenProfile> searchFullProfilesByUuids(List<String> uuids, String tenantId, RequestInfo requestInfo) {
        if (uuids == null || uuids.isEmpty() || configuration == null || StringUtils.isBlank(configuration.getUserHost())) {
            return Collections.emptyMap();
        }
        String searchPath = StringUtils.isNotBlank(configuration.getUserSearchV2Path())
                ? configuration.getUserSearchV2Path()
                : configuration.getUserSearchPath();
        if (StringUtils.isBlank(searchPath)) {
            return Collections.emptyMap();
        }

        String url = buildUrl(configuration.getUserHost(), searchPath);
        Map<String, Object> body = new HashMap<>();
        body.put(FamilyConstants.JSON_KEY_REQUEST_INFO, requestInfo);
        body.put(FamilyConstants.JSON_KEY_UUID, uuids);
        if (StringUtils.isNotBlank(tenantId)) {
            body.put(FamilyConstants.PARAM_TENANT_ID, tenantId);
        }
        body.put("type", "CITIZEN");

        Map<String, CitizenProfile> profileMap = new HashMap<>();
        try {
            Map<String, Object> response = restTemplate.postForObject(url, new HttpEntity<>(body, createInterServiceHeaders()), Map.class);
            if (response != null && response.get(FamilyConstants.JSON_KEY_USER) instanceof List<?> userList) {
                for (Object item : userList) {
                    if (item instanceof Map<?, ?> map) {
                        CitizenProfile profile = mapToCitizenProfile((Map<String, Object>) map);
                        if (StringUtils.isNotBlank(profile.getUuid())) {
                            profileMap.put(profile.getUuid(), profile);
                        }
                    }
                }
            }
        } catch (Exception e) {
            log.warn("[UPYOG-USER-CLIENT] Batch V2 user search failed at {}: {}", url, e.getMessage());
        }

        if (profileMap.isEmpty()) {
            profileMap.putAll(searchUsersByUuids(uuids, requestInfo));
        }

        enrichDocumentsForUsers(profileMap, uuids, tenantId, requestInfo);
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
            Map<String, Object> response = restTemplate.postForObject(
                    url, new HttpEntity<>(body, createInterServiceHeaders()), Map.class);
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
        Map<String, Object> response = restTemplate.postForObject(
                url, new HttpEntity<>(loginRequest, createInterServiceHeaders()), Map.class);
        return response != null ? response : Collections.emptyMap();
    }

    @SuppressWarnings("unchecked")
    private void enrichDocumentsForUsers(Map<String, CitizenProfile> profileMap,
                                         List<String> uuids,
                                         String tenantId,
                                         RequestInfo requestInfo) {
        if (profileMap.isEmpty() || uuids.isEmpty() || configuration == null
                || StringUtils.isBlank(configuration.getUserHost())
                || StringUtils.isBlank(configuration.getUserDocumentSearchPath())) {
            return;
        }
        String docUrl = buildUrl(configuration.getUserHost(), configuration.getUserDocumentSearchPath());
        Map<String, Object> body = new HashMap<>();
        body.put(FamilyConstants.JSON_KEY_REQUEST_INFO, requestInfo);
        body.put("userUuids", uuids);
        if (StringUtils.isNotBlank(tenantId)) {
            body.put(FamilyConstants.PARAM_TENANT_ID, tenantId);
        }
        body.put("active", Boolean.TRUE);

        try {
            Map<String, Object> response = restTemplate.postForObject(
                    docUrl, new HttpEntity<>(body, createInterServiceHeaders()), Map.class);
            if (response != null && response.get(FamilyConstants.JSON_KEY_DOCUMENTS) instanceof List<?> list) {
                Map<String, List<UserDocument>> docsByUser = new HashMap<>();
                for (Object item : list) {
                    if (item instanceof Map<?, ?> map) {
                        UserDocument doc = mapToUserDocument((Map<String, Object>) map);
                        if (StringUtils.isNotBlank(doc.getUserUuid())) {
                            docsByUser.computeIfAbsent(doc.getUserUuid(), k -> new ArrayList<>()).add(doc);
                        }
                    }
                }
                for (Map.Entry<String, List<UserDocument>> entry : docsByUser.entrySet()) {
                    CitizenProfile p = profileMap.get(entry.getKey());
                    if (p != null) {
                        p.setDocuments(entry.getValue());
                    }
                }
            }
        } catch (Exception e) {
            log.warn("[UPYOG-USER-CLIENT] Non-blocking document enrichment failed at {}: {}", docUrl, e.getMessage());
        }
    }

    private UserDocument mapToUserDocument(Map<String, Object> map) {
        return UserDocument.builder()
                .id(map.get("id") != null ? String.valueOf(map.get("id")) : null)
                .userUuid(map.get("uuid") != null ? String.valueOf(map.get("uuid"))
                        : (map.get("userUuid") != null ? String.valueOf(map.get("userUuid")) : null))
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
        }
        for (DateTimeFormatter fmt : new DateTimeFormatter[]{DateTimeFormatter.ISO_LOCAL_DATE, DMY_DATE_FORMAT}) {
            try {
                return LocalDate.parse(text, fmt).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli();
            } catch (Exception ignored) {
            }
        }
        for (DateTimeFormatter fmt : new DateTimeFormatter[]{DMY_DATETIME_FORMAT, YMD_DATETIME_FORMAT}) {
            try {
                return LocalDateTime.parse(text, fmt).toInstant(ZoneOffset.UTC).toEpochMilli();
            } catch (Exception ignored) {
            }
        }
        try {
            return Instant.parse(text).toEpochMilli();
        } catch (Exception ignored) {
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
