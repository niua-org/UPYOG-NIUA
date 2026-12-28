package org.egov.garbageservice.service;

import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.egov.common.contract.request.RequestInfo;
import org.egov.common.contract.request.Role;
import org.egov.garbageservice.config.GarbageServiceConfig;
import org.egov.garbageservice.repository.ServiceRequestRepository;
import org.egov.garbageservice.util.GrbgConstants;
import org.egov.garbageservice.util.UserUtil;
import org.egov.garbageservice.web.models.garbage.ApplicantDetail;
import org.egov.garbageservice.web.models.garbage.AuditDetails;
import org.egov.garbageservice.web.models.garbage.GarbageApplication;
import org.egov.garbageservice.web.models.garbage.GarbageSearchCriteria;
import org.egov.garbageservice.web.models.user.CreateUserRequest;
import org.egov.garbageservice.web.models.user.User;
import org.egov.garbageservice.web.models.user.UserDetailResponse;
import org.egov.garbageservice.web.models.user.UserSearchRequest;
import org.egov.tracer.model.CustomException;
import org.springframework.stereotype.Service;
import org.springframework.util.CollectionUtils;
import org.springframework.util.ObjectUtils;

import java.util.*;
import java.util.stream.Collectors;

/**
 * Service managing user creation, lookup, and search enrichment via user v2.
 * Calls run only when {@code egov.user.v2.enabled} is true.
 */
@Service
@Slf4j
public class UserService {

    private final ServiceRequestRepository serviceRequestRepository;
    private final GarbageServiceConfig config;
    private final UserUtil userUtil;

    public UserService(ServiceRequestRepository serviceRequestRepository,
                       GarbageServiceConfig config, UserUtil userUtil) {
        this.serviceRequestRepository = serviceRequestRepository;
        this.config = config;
        this.userUtil = userUtil;
    }

    /**
     * Retrieves an existing user for the given applicant details, or null if not found.
     *
     * @param tenantId ULB tenant
     * @param applicantDetail applicant details containing mobile number
     * @param requestInfo request context
     * @return User object or null
     */
    public User fetchExistingUser(String tenantId, ApplicantDetail applicantDetail, RequestInfo requestInfo) {
        if (applicantDetail == null || StringUtils.isBlank(applicantDetail.getMobileNumber())) {
            return null;
        }
        return fetchExistingUserByMobile(tenantId, applicantDetail.getMobileNumber(), requestInfo);
    }

    /**
     * Retrieves an existing user for a given mobile number.
     *
     * @param tenantId ULB tenant
     * @param mobileNumber mobile number to look up
     * @param requestInfo request context
     * @return User object or null
     */
    public User fetchExistingUserByMobile(String tenantId, String mobileNumber, RequestInfo requestInfo) {
        if (!userV2Enabled() || StringUtils.isBlank(mobileNumber)) {
            return null;
        }

        UserSearchRequest userSearchRequest = getBaseUserSearchRequest(UserUtil.getStateLevelTenant(tenantId), requestInfo);
        userSearchRequest.setMobileNumber(mobileNumber);
        userSearchRequest.setUserType(GrbgConstants.USER_TYPE_CITIZEN);

        StringBuilder uri = userV2Uri(config.getUserV2SearchPath());

        UserDetailResponse userDetailResponse = userUtil.userCall(userSearchRequest, uri);
        if (userDetailResponse == null || CollectionUtils.isEmpty(userDetailResponse.getUser())) {
            log.info("No existing user found for the supplied mobile number");
            return null;
        }
        return userDetailResponse.getUser().get(0);
    }

    /**
     * Creates a new citizen user in user registry and returns the generated User details.
     *
     * @param requestInfo request context
     * @param applicantDetail applicant details
     * @param tenantId ULB tenant
     * @return created User
     */
    public User createUserHandler(RequestInfo requestInfo, ApplicantDetail applicantDetail, String tenantId) {
        if (!userV2Enabled()) {
            log.info("User v2 is disabled. Skipping user create");
            return null;
        }
        String stateTenantId = UserUtil.getStateLevelTenant(tenantId);
        Role role = userUtil.getCitizenRole();
        role.setTenantId(stateTenantId);
        User user = convertApplicantToUserRequest(applicantDetail, role, stateTenantId);
        // Citizen username is the mobile number for login and lookup.
        user.setMobileNumber(applicantDetail.getMobileNumber());
        user.setUserName(applicantDetail.getMobileNumber());

        StringBuilder uri = userV2Uri(config.getUserV2CreatePath());

        CreateUserRequest userRequest = CreateUserRequest.builder()
                .requestInfo(requestInfo)
                .user(user)
                .build();

        UserDetailResponse userDetailResponse = userUtil.userCall(userRequest, uri);

        if (ObjectUtils.isEmpty(userDetailResponse) || CollectionUtils.isEmpty(userDetailResponse.getUser())) {
            throw new CustomException(GrbgConstants.ERROR_INVALID_USER_RESPONSE,
                    "User creation failed for mobile number: " + applicantDetail.getMobileNumber());
        }
        User createdUser = userDetailResponse.getUser().get(0);
        log.info("Created new user with uuid: {}", createdUser.getUuid());
        return createdUser;
    }

    /**
     * Updates an existing citizen through /user/users/v2/_update.
     *
     * @param requestInfo request context
     * @param existing user already registered for this mobile number
     * @param applicantDetail name and email captured on the garbage application
     * @param tenantId ULB tenant
     * @return updated user
     */
    public User updateUserHandler(RequestInfo requestInfo, User existing, ApplicantDetail applicantDetail, String tenantId) {
        if (existing == null) {
            return null;
        }
        if (!userV2Enabled()) {
            log.info("User v2 is disabled. Skipping user update");
            return existing;
        }
        String stateTenantId = UserUtil.getStateLevelTenant(tenantId);
        // egov-user /v2/_update rejects changes to email, name, mobile, dob, gender without Aadhaar re-sync.
        // Only apply fields that profile validation treats as editable.
        if (applicantDetail != null && StringUtils.isNotBlank(applicantDetail.getGuardianName())) {
            existing.setFatherOrHusbandName(applicantDetail.getGuardianName().trim());
        }
        if (applicantDetail != null && StringUtils.isNotBlank(applicantDetail.getRelationShipType())) {
            existing.setRelationship(applicantDetail.getRelationShipType().trim());
        }
        if (applicantDetail != null && StringUtils.isNotBlank(applicantDetail.getPermanentAddress())) {
            existing.setPermanentAddress(applicantDetail.getPermanentAddress().trim());
        }
        if (applicantDetail != null && StringUtils.isNotBlank(applicantDetail.getAlternateNumber())) {
            existing.setAltContactNumber(applicantDetail.getAlternateNumber().trim());
            existing.setAlternatemobilenumber(applicantDetail.getAlternateNumber().trim());
        }
        if (StringUtils.isNotBlank(existing.getMobileNumber())) {
            existing.setUserName(existing.getMobileNumber());
        }
        if (StringUtils.isBlank(existing.getTenantId())) {
            existing.setTenantId(stateTenantId);
        }
        if (existing.getActive() == null) {
            existing.setActive(true);
        }
        if (StringUtils.isBlank(existing.getType())) {
            existing.setType(GrbgConstants.USER_TYPE_CITIZEN);
        }
        if (CollectionUtils.isEmpty(existing.getRoles())) {
            Role role = userUtil.getCitizenRole();
            role.setTenantId(stateTenantId);
            existing.setRoles(Collections.singletonList(role));
        }

        StringBuilder uri = userV2Uri(config.getUserV2UpdatePath());

        // /v2/_update requires RequestInfo.userInfo uuid/id to match the user being updated.
        CreateUserRequest userRequest = CreateUserRequest.builder()
                .requestInfo(requestInfoMatchingUser(requestInfo, existing))
                .user(existing)
                .build();

        UserDetailResponse userDetailResponse = userUtil.userCall(userRequest, uri);
        if (ObjectUtils.isEmpty(userDetailResponse) || CollectionUtils.isEmpty(userDetailResponse.getUser())) {
            throw new CustomException(GrbgConstants.ERROR_INVALID_USER_RESPONSE,
                    "User update failed for mobile number: " + existing.getMobileNumber());
        }
        User updatedUser = userDetailResponse.getUser().get(0);
        log.info("Updated user with uuid: {}", updatedUser.getUuid());
        return updatedUser;
    }

    /**
     * Builds RequestInfo whose userInfo matches the target user so /v2/_update accepts owner-driven tenant updates.
     */
    private RequestInfo requestInfoMatchingUser(RequestInfo requestInfo, User existing) {
        if (requestInfo == null || existing == null || StringUtils.isBlank(existing.getUuid())) {
            return requestInfo;
        }
        org.egov.common.contract.request.User caller = requestInfo.getUserInfo();
        if (caller != null
                && existing.getUuid().equalsIgnoreCase(caller.getUuid())
                && (existing.getId() == null || existing.getId().equals(caller.getId()))) {
            return requestInfo;
        }
        org.egov.common.contract.request.User userInfo = org.egov.common.contract.request.User.builder()
                .uuid(existing.getUuid())
                .id(existing.getId())
                .userName(existing.getUserName())
                .name(existing.getName())
                .mobileNumber(existing.getMobileNumber())
                .emailId(existing.getEmailId())
                .type(StringUtils.defaultIfBlank(existing.getType(), GrbgConstants.USER_TYPE_CITIZEN))
                .tenantId(existing.getTenantId())
                .roles(existing.getRoles())
                .build();
        return RequestInfo.builder()
                .apiId(requestInfo.getApiId())
                .ver(requestInfo.getVer())
                .ts(requestInfo.getTs())
                .action(requestInfo.getAction())
                .did(requestInfo.getDid())
                .key(requestInfo.getKey())
                .msgId(requestInfo.getMsgId())
                .authToken(requestInfo.getAuthToken())
                .correlationId(requestInfo.getCorrelationId())
                .userInfo(userInfo)
                .build();
    }

    private User convertApplicantToUserRequest(ApplicantDetail applicant, Role role, String tenantId) {
        User user = new User();
        user.setName(applicant.getApplicantName());
        user.setUserName(applicant.getMobileNumber());
        user.setMobileNumber(applicant.getMobileNumber());
        user.setAltContactNumber(applicant.getAlternateNumber());
        user.setAlternatemobilenumber(applicant.getAlternateNumber());
        user.setEmailId(applicant.getEmailId());
        user.setGender(applicant.getGender());
        user.setFatherOrHusbandName(applicant.getGuardianName());
        user.setRelationship(applicant.getRelationShipType());
        user.setPermanentAddress(applicant.getPermanentAddress());
        if (StringUtils.isNotBlank(applicant.getDateOfBirth())) {
            Long dobEpoch = parseDateToEpoch(applicant.getDateOfBirth());
            if (dobEpoch != null) {
                user.setDob(dobEpoch);
            }
        }
        user.setActive(true);
        user.setTenantId(tenantId);
        user.setRoles(Collections.singletonList(role));
        user.setType(GrbgConstants.USER_TYPE_CITIZEN);
        return user;
    }

    private Long parseDateToEpoch(String dateStr) {
        if (StringUtils.isBlank(dateStr)) {
            return null;
        }
        String trimmed = dateStr.trim();
        if (StringUtils.isNumeric(trimmed)) {
            return Long.parseLong(trimmed);
        }
        for (String pattern : new String[]{"yyyy-MM-dd", "dd/MM/yyyy", "dd-MM-yyyy"}) {
            Long parsed = userUtil.dateToLong(trimmed, pattern);
            if (parsed != null) {
                return parsed;
            }
        }
        return null;
    }

    /**
     * Searches user registry using a generic UserSearchRequest.
     *
     * @param userSearchRequest criteria
     * @return UserDetailResponse
     */
    public UserDetailResponse searchUser(UserSearchRequest userSearchRequest) {
        if (!userV2Enabled()) {
            log.debug("User v2 is disabled. Skipping user search");
            return new UserDetailResponse();
        }
        if (userSearchRequest != null && !userSearchRequest.isExcludeAddressDetails()) {
            userSearchRequest.setExcludeAddressDetails(true);
        }
        StringBuilder uri = userV2Uri(config.getUserV2SearchPath());
        return userUtil.userCall(userSearchRequest, uri);
    }

    /**
     * Loads users for the given search request.
     *
     * @param userSearchRequest user search criteria
     * @return matching users
     */
    public UserDetailResponse getUser(UserSearchRequest userSearchRequest) {
        return searchUser(userSearchRequest);
    }

    /**
     * Searches user UUIDs for a given mobile number across a tenant.
     *
     * @param tenantId ULB tenant
     * @param mobileNumber mobile number
     * @param requestInfo request context
     * @return list of matching user UUIDs
     */
    public List<String> searchUserUuidsByMobile(String tenantId, String mobileNumber, RequestInfo requestInfo) {
        if (StringUtils.isBlank(mobileNumber)) {
            return Collections.emptyList();
        }
        UserSearchRequest userSearchRequest = getBaseUserSearchRequest(UserUtil.getStateLevelTenant(tenantId), requestInfo);
        userSearchRequest.setMobileNumber(mobileNumber);
        userSearchRequest.setUserType(GrbgConstants.USER_TYPE_CITIZEN);

        UserDetailResponse response = searchUser(userSearchRequest);
        if (response != null && !CollectionUtils.isEmpty(response.getUser())) {
            return response.getUser().stream().map(User::getUuid).filter(Objects::nonNull).collect(Collectors.toList());
        }
        return Collections.emptyList();
    }

    /**
     * Enriches a GarbageApplication with citizen contact details dynamically resolved from
     * the User Service via ownerUuid and tenantUuid (as name/mobile are not stored in DB columns).
     *
     * @param application the application to enrich
     * @param criteria search criteria
     */
    public void enrichApplicationWithUserDetails(GarbageApplication application, GarbageSearchCriteria criteria) {
        enrichApplicationWithUserDetails(application, criteria, null);
    }

    /**
     * Fills applicant name and contact from the user service.
     * Tenant applications use tenantUuid. Owner applications use ownerUuid.
     *
     * @param application application to enrich
     * @param criteria search criteria used for the tenant when the application has none
     * @param requestInfo caller context forwarded to the user service
     */
    public void enrichApplicationWithUserDetails(GarbageApplication application, GarbageSearchCriteria criteria, RequestInfo requestInfo) {
        Set<String> uuidsToFetch = new HashSet<>();
        if (StringUtils.isNotBlank(application.getTenantUuid())) {
            uuidsToFetch.add(application.getTenantUuid());
        }
        if (StringUtils.isNotBlank(application.getOwnerUuid())) {
            uuidsToFetch.add(application.getOwnerUuid());
        }

        if (!uuidsToFetch.isEmpty()) {
            String stateTenantId = UserUtil.getStateLevelTenant(
                    StringUtils.isNotBlank(application.getTenantId()) ? application.getTenantId()
                            : (criteria != null ? criteria.getTenantId() : null));

            UserSearchRequest userSearchRequest = UserSearchRequest.builder()
                    .requestInfo(requestInfo != null ? requestInfo : RequestInfo.builder().build())
                    .tenantId(stateTenantId)
                    .uuid(uuidsToFetch)
                    .build();

            UserDetailResponse userDetailResponse = getUser(userSearchRequest);
            if (userDetailResponse != null && !CollectionUtils.isEmpty(userDetailResponse.getUser())) {
                Map<String, User> userMap = userDetailResponse.getUser().stream()
                        .filter(u -> u != null && u.getUuid() != null)
                        .collect(Collectors.toMap(User::getUuid, (User u) -> u, (a, b) -> a));

                // If tenant application, primary applicant is tenant; otherwise owner
                String targetUuid = StringUtils.isNotBlank(application.getTenantUuid())
                        ? application.getTenantUuid()
                        : application.getOwnerUuid();

                User primaryUser = userMap.get(targetUuid);
                if (primaryUser != null) {
                    ApplicantDetail applicantDetail = convertUserToApplicantDetail(primaryUser, targetUuid,
                            application.getApplicationNo(), application.getAuditDetails());
                    application.setApplicantDetails(Collections.singletonList(applicantDetail));
                }
            }
        }
    }

    /**
     * Maps a user-service user onto the applicant shown with a garbage application.
     *
     * @param user user-service record
     * @param applicantUuid owner or tenant uuid
     * @param applicationNo garbage application number
     * @param auditDetails audit details carried with the applicant
     * @return applicant detail, or null when user is null
     */
    public ApplicantDetail convertUserToApplicantDetail(User user, String applicantUuid, String applicationNo, AuditDetails auditDetails) {
        if (user == null) {
            return null;
        }
        String dobStr = user.getDob() != null
                ? java.time.Instant.ofEpochMilli(user.getDob()).atZone(java.time.ZoneId.systemDefault()).toLocalDate().toString()
                : null;
        return ApplicantDetail.builder()
                .applicantName(user.getName())
                .emailId(user.getEmailId())
                .mobileNumber(user.getMobileNumber())
                .alternateNumber(user.getAltContactNumber())
                .gender(user.getGender())
                .dateOfBirth(dobStr)
                .guardianName(user.getFatherOrHusbandName())
                .relationShipType(user.getRelationship())
                .permanentAddress(user.getPermanentAddress())
                .build();
    }

    /**
     * Builds a citizen user search for one tenant.
     *
     * @param tenantId tenant id
     * @param requestInfo caller context
     * @return search request limited to active citizens
     */
    public UserSearchRequest getBaseUserSearchRequest(String tenantId, RequestInfo requestInfo) {
        return UserSearchRequest.builder()
                .requestInfo(requestInfo)
                .userType(GrbgConstants.USER_TYPE_CITIZEN)
                .tenantId(tenantId)
                .active(true)
                .excludeAddressDetails(true)
                .build();
    }

    private boolean userV2Enabled() {
        return config.isUserV2Enabled();
    }

    private StringBuilder userV2Uri(String path) {
        return new StringBuilder(config.getUserServiceHostUrl())
                .append(config.getUserContextPath())
                .append(path);
    }
}
