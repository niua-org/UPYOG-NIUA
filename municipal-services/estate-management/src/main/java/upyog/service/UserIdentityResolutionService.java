package upyog.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import org.egov.common.contract.request.RequestInfo;
import org.egov.common.contract.request.Role;
import org.egov.tracer.model.CustomException;
import org.springframework.stereotype.Service;
import org.springframework.util.CollectionUtils;
import org.springframework.util.StringUtils;
import upyog.config.EstateConfiguration;
import upyog.config.ServiceConstants;
import upyog.repository.ServiceRequestRepository;
import upyog.web.models.Allotment;
import upyog.web.models.ApplicantDetail;
import upyog.web.models.User;
import upyog.web.models.user.CreateUserRequestV2;
import upyog.web.models.user.UserDetailResponseV2;
import upyog.web.models.user.UserSearchRequestV2;

import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Resolves and validates citizen identity ({@code userUuid}) against {@code egov-user}.
 */
@Service
@RequiredArgsConstructor
public class UserIdentityResolutionService {

    private final EstateConfiguration config;
    private final ServiceRequestRepository serviceRequestRepository;
    private final ObjectMapper objectMapper;

    /**
     * Resolves and authorizes the citizen {@code userUuid} for an allotment request.
     *
     * @param requestInfo the incoming request info
     * @param allotment   the allotment being created
     */
    public void resolveAndAuthorize(RequestInfo requestInfo, Allotment allotment) {
        if (requestInfo == null || requestInfo.getUserInfo() == null) {
            throw new CustomException(ServiceConstants.UNAUTHORIZED, "User information is missing in RequestInfo");
        }
        var caller = requestInfo.getUserInfo();
        String tenantId = allotment.getTenantId();
        boolean isCitizen = ServiceConstants.CITIZEN.equalsIgnoreCase(caller.getType());
        boolean isEmployee = ServiceConstants.EMPLOYEE.equalsIgnoreCase(caller.getType());
        boolean isOnBehalfEmployee = isEmployee && hasOnBehalfRole(caller.getRoles(), tenantId);

        if (!isCitizen && !isOnBehalfEmployee) {
            throw new CustomException(ServiceConstants.UNAUTHORIZED_ROLE,
                    "Caller is not authorized to create an allotment on behalf of a citizen");
        }

        String resolvedUuid = resolveUserUuid(requestInfo, allotment, caller.getUuid(), isCitizen, tenantId);
        allotment.setUserUuid(resolvedUuid);
    }

    /**
     * Fetches a single user by UUID from {@code egov-user}, throwing {@code USER_NOT_FOUND} when absent.
     *
     * @param requestInfo the request info
     * @param userUuid    the user UUID
     * @return the resolved {@link User}
     */
    public User fetchUserByUuid(RequestInfo requestInfo, String userUuid) {
        if (!StringUtils.hasText(userUuid)) {
            throw new CustomException(ServiceConstants.INVALID_USER_UUID, "userUuid is required");
        }
        UserSearchRequestV2 searchRequest = UserSearchRequestV2.builder()
                .requestInfo(requestInfo)
                .uuid(Collections.singleton(userUuid))
                .tenantId(config.getStateLevelTenantId())
                .build();
        UserDetailResponseV2 response = callUserSearch(searchRequest);
        if (response == null || CollectionUtils.isEmpty(response.getUser())) {
            throw new CustomException(ServiceConstants.USER_NOT_FOUND,
                    "User not found for the supplied userUuid");
        }
        return response.getUser().get(0);
    }

    /**
     * Searches {@code egov-user} by mobile number and returns matching user UUIDs.
     *
     * @param requestInfo  the request info
     * @param mobileNumber the mobile number to search
     * @param tenantId     the tenant ID
     * @return list of matching user UUIDs
     */
    public List<String> searchUserUuidsByMobile(RequestInfo requestInfo, String mobileNumber, String tenantId) {
        if (!StringUtils.hasText(mobileNumber)) {
            return Collections.emptyList();
        }
        UserSearchRequestV2 searchRequest = UserSearchRequestV2.builder()
                .requestInfo(requestInfo)
                .mobileNumber(mobileNumber)
                .tenantId(config.getStateLevelTenantId())
                .userType(ServiceConstants.CITIZEN)
                .active(true)
                .build();
        UserDetailResponseV2 response = callUserSearch(searchRequest);
        if (response == null || CollectionUtils.isEmpty(response.getUser())) {
            return Collections.emptyList();
        }
        return response.getUser().stream()
                .map(User::getUuid)
                .filter(StringUtils::hasText)
                .distinct()
                .collect(Collectors.toList());
    }

    /**
     * Batch-fetches users by UUID in a single {@code /user/_search} call.
     *
     * @param requestInfo the request info
     * @param uuids       the user UUIDs to fetch
     * @return map of user UUID to {@link User}
     */
    public Map<String, User> fetchUsersMap(RequestInfo requestInfo, Collection<String> uuids) {
        if (CollectionUtils.isEmpty(uuids)) {
            return Collections.emptyMap();
        }
        Set<String> distinctUuids = uuids.stream()
                .filter(StringUtils::hasText)
                .collect(Collectors.toCollection(LinkedHashSet::new));
        if (distinctUuids.isEmpty()) {
            return Collections.emptyMap();
        }
        UserSearchRequestV2 searchRequest = UserSearchRequestV2.builder()
                .requestInfo(requestInfo)
                .uuid(distinctUuids)
                .tenantId(config.getStateLevelTenantId())
                .active(true)
                .build();
        UserDetailResponseV2 response = callUserSearch(searchRequest);
        if (response == null || CollectionUtils.isEmpty(response.getUser())) {
            return Collections.emptyMap();
        }
        return response.getUser().stream()
                .filter(u -> StringUtils.hasText(u.getUuid()))
                .collect(Collectors.toMap(
                        User::getUuid,
                        Function.identity(),
                        (a, b) -> a,
                        LinkedHashMap::new));
    }

    /**
     * Creates a new citizen user in {@code egov-user} and returns the generated user UUID.
     *
     * @param requestInfo the request info
     * @param applicant   the applicant details
     * @param tenantId    the tenant ID
     * @return the created user's UUID
     */
    public String createCitizenUser(RequestInfo requestInfo, ApplicantDetail applicant, String tenantId) {
        String stateTenantId = StringUtils.hasText(config.getStateLevelTenantId())
                ? config.getStateLevelTenantId()
                : extractStateTenant(tenantId);
        User userToCreate = new User();
        userToCreate.setUserName(applicant.getMobileNumber());
        userToCreate.setName(applicant.getName());
        userToCreate.setMobileNumber(applicant.getMobileNumber());
        userToCreate.setEmailId(applicant.getEmailId());
        userToCreate.setTenantId(stateTenantId);
        userToCreate.setType(ServiceConstants.CITIZEN);
        userToCreate.setActive(true);
        userToCreate.setRoles(Collections.singletonList(
                upyog.web.models.Role.builder()
                        .code(ServiceConstants.CITIZEN)
                        .name("Citizen")
                        .tenantId(stateTenantId)
                        .build()));

        CreateUserRequestV2 createRequest = CreateUserRequestV2.builder()
                .requestInfo(requestInfo)
                .user(userToCreate)
                .build();

        StringBuilder uri = buildUri(config.getUserHost(), config.getUserCreateEndpointV2());
        Object response = serviceRequestRepository.fetchResult(uri, createRequest);
        UserDetailResponseV2 userResponse = objectMapper.convertValue(response, UserDetailResponseV2.class);
        if (userResponse == null || CollectionUtils.isEmpty(userResponse.getUser())
                || !StringUtils.hasText(userResponse.getUser().get(0).getUuid())) {
            throw new CustomException(ServiceConstants.USER_CREATE_ERROR,
                    "Failed to create citizen user in egov-user");
        }
        return userResponse.getUser().get(0).getUuid();
    }

    /**
     * Resolves or creates the citizen {@code userUuid} based on caller type, supplied UUID, or mobile number.
     */
    private String resolveUserUuid(RequestInfo requestInfo, Allotment allotment, String callerUuid,
                                   boolean isCitizen, String tenantId) {
        String requestedUuid = allotment.getUserUuid();

        if (isCitizen) {
            if (!StringUtils.hasText(callerUuid)) {
                throw new CustomException(ServiceConstants.INVALID_USER_UUID,
                        "Citizen user UUID is missing");
            }
            if (StringUtils.hasText(requestedUuid) && !requestedUuid.equals(callerUuid)) {
                throw new CustomException(ServiceConstants.UNAUTHORIZED_USER_UUID,
                        "Citizen cannot create allotment for another userUuid");
            }
            User profile = fetchUserByUuid(requestInfo, callerUuid);
            if (!ServiceConstants.CITIZEN.equalsIgnoreCase(profile.getType())
                    || !Boolean.TRUE.equals(profile.getActive())) {
                throw new CustomException(ServiceConstants.INVALID_USER_UUID,
                        "Citizen caller profile is inactive or invalid");
            }
            verifyProfileMatchesInput(profile, allotment.getAlloteeName(), allotment.getMobileNo(), allotment.getEmailId());
            return callerUuid;
        }

        if (StringUtils.hasText(requestedUuid)) {
            User profile = fetchUserByUuid(requestInfo, requestedUuid);
            if (!ServiceConstants.CITIZEN.equalsIgnoreCase(profile.getType())
                    || !Boolean.TRUE.equals(profile.getActive())) {
                throw new CustomException(ServiceConstants.INVALID_USER_UUID,
                        "Supplied userUuid must belong to an active CITIZEN user");
            }
            verifyProfileMatchesInput(profile, allotment.getAlloteeName(), allotment.getMobileNo(), allotment.getEmailId());
            return requestedUuid;
        }

        ApplicantDetail applicant = resolveApplicantInput(allotment);
        if (applicant == null || !StringUtils.hasText(applicant.getMobileNumber())) {
            throw new CustomException(ServiceConstants.INVALID_APPLICANT,
                    "Either userUuid or alloteeName and mobileNo are required");
        }

        List<User> candidates = searchUsersByMobile(requestInfo, applicant.getMobileNumber());
        if (candidates.size() > 1) {
            throw new CustomException(ServiceConstants.MULTIPLE_USERS_FOUND,
                    "Multiple users found for the supplied mobileNumber");
        }
        if (candidates.size() == 1) {
            User existing = candidates.get(0);
            // Reject ambiguous or mismatched mobile matches rather than silently merging distinct citizen accounts
            String normalizedIncoming = normalizeName(applicant.getName());
            String normalizedExisting = normalizeName(existing.getName());
            if (!StringUtils.hasText(normalizedIncoming) || !normalizedIncoming.equals(normalizedExisting)) {
                throw new CustomException(ServiceConstants.USER_NAME_MISMATCH,
                        "Applicant name does not match existing user for the supplied mobileNumber");
            }
            if (!StringUtils.hasText(existing.getUuid())) {
                throw new CustomException(ServiceConstants.USER_NOT_FOUND,
                        "Resolved user has no UUID");
            }
            return existing.getUuid();
        }

        return createCitizenUser(requestInfo, applicant, tenantId);
    }

    /**
     * Extracts {@link ApplicantDetail} from top-level {@link Allotment} fields.
     */
    private ApplicantDetail resolveApplicantInput(Allotment allotment) {
        if (StringUtils.hasText(allotment.getMobileNo()) || StringUtils.hasText(allotment.getAlloteeName())) {
            return ApplicantDetail.builder()
                    .name(allotment.getAlloteeName())
                    .mobileNumber(allotment.getMobileNo())
                    .alternateMobileNumber(allotment.getAlternateMobileNo())
                    .emailId(allotment.getEmailId())
                    .build();
        }
        return null;
    }

    /**
     * Verifies that any caller-supplied name, mobile number, or email matches the resolved {@code egov-user} profile.
     */
    private void verifyProfileMatchesInput(User profile, String suppliedName, String suppliedMobile, String suppliedEmail) {
        if (StringUtils.hasText(suppliedName)
                && !normalizeName(suppliedName).equals(normalizeName(profile.getName()))) {
            throw new CustomException(ServiceConstants.USER_NAME_MISMATCH,
                    "Supplied name does not match the egov-user profile");
        }
        if (StringUtils.hasText(suppliedMobile)
                && !suppliedMobile.trim().equals(profile.getMobileNumber())) {
            throw new CustomException(ServiceConstants.INVALID_APPLICANT,
                    "Supplied mobileNumber does not match the egov-user profile");
        }
        if (StringUtils.hasText(suppliedEmail) && StringUtils.hasText(profile.getEmailId())
                && !suppliedEmail.trim().equalsIgnoreCase(profile.getEmailId().trim())) {
            throw new CustomException(ServiceConstants.USER_NAME_MISMATCH,
                    "Supplied emailId does not match the egov-user profile");
        }
    }

    /**
     * Searches {@code egov-user} for citizen accounts matching the given mobile number at state-level tenant.
     * Intentionally omits {@code name} so mismatched-name or duplicate-user cases are never masked.
     */
    private List<User> searchUsersByMobile(RequestInfo requestInfo, String mobileNumber) {
        UserSearchRequestV2 searchRequest = UserSearchRequestV2.builder()
                .requestInfo(requestInfo)
                .mobileNumber(mobileNumber)
                .tenantId(config.getStateLevelTenantId())
                .userType(ServiceConstants.CITIZEN)
                .active(true)
                .build();
        UserDetailResponseV2 response = callUserSearch(searchRequest);
        if (response == null || CollectionUtils.isEmpty(response.getUser())) {
            return Collections.emptyList();
        }
        return response.getUser();
    }

    /**
     * Normalizes a person's name by trimming, collapsing internal whitespace, and lowercasing for comparison.
     */
    private String normalizeName(String name) {
        if (!StringUtils.hasText(name)) {
            return "";
        }
        return name.trim().replaceAll("\\s+", " ").toLowerCase();
    }

    /**
     * Checks whether the caller holds any configured on-behalf creation role for the target tenant
     * (or at the state level).
     */
    private boolean hasOnBehalfRole(List<Role> roles, String tenantId) {
        if (CollectionUtils.isEmpty(roles) || CollectionUtils.isEmpty(config.getOnBehalfRoles())) {
            return false;
        }
        String stateTenant = config.getStateLevelTenantId();
        return roles.stream().anyMatch(role ->
                StringUtils.hasText(role.getCode())
                        && config.getOnBehalfRoles().contains(role.getCode())
                        && (!StringUtils.hasText(tenantId)
                            || tenantId.equals(role.getTenantId())
                            || (StringUtils.hasText(stateTenant) && stateTenant.equals(role.getTenantId()))));
    }

    /**
     * Executes a synchronous {@code /user/_search} POST call and converts the response to {@link UserDetailResponseV2}.
     */
    private UserDetailResponseV2 callUserSearch(UserSearchRequestV2 searchRequest) {
        StringBuilder uri = buildUri(config.getUserHost(), config.getUserSearchEndpoint());
        Object response = serviceRequestRepository.fetchResult(uri, searchRequest);
        return response != null ? objectMapper.convertValue(response, UserDetailResponseV2.class) : null;
    }

    /**
     * Joins a base host URL and endpoint path without producing double slashes.
     */
    private StringBuilder buildUri(String host, String endpoint) {
        String normalizedHost = host != null && host.endsWith("/") ? host.substring(0, host.length() - 1) : host;
        String normalizedEndpoint = endpoint != null && endpoint.startsWith("/") ? endpoint.substring(1) : endpoint;
        return new StringBuilder(normalizedHost).append('/').append(normalizedEndpoint);
    }

    /**
     * Extracts the state-level tenant prefix before the first dot (e.g. {@code pg.citya} -> {@code pg}).
     */
    private String extractStateTenant(String tenantId) {
        if (!StringUtils.hasText(tenantId)) {
            return tenantId;
        }
        int dotIdx = tenantId.indexOf('.');
        return dotIdx > 0 ? tenantId.substring(0, dotIdx) : tenantId;
    }
}
