package org.egov.ewst.user.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.egov.common.contract.request.RequestInfo;
import org.egov.common.contract.request.Role;
import org.egov.ewst.config.EwasteConfiguration;
import org.egov.ewst.models.user.CreateUserRequest;
import org.egov.ewst.models.user.User;
import org.egov.ewst.models.user.UserDetailResponse;
import org.egov.ewst.models.user.UserSearchRequest;
import org.egov.ewst.repository.ServiceRequestRepository;
import org.egov.ewst.user.model.AddressRequest;
import org.egov.ewst.user.model.AddressResponse;
import org.egov.ewst.user.model.AddressSearchRequest;
import digit.models.coremodels.user.AddressV2;
import org.egov.ewst.util.EwasteConstants;
import org.egov.tracer.model.CustomException;
import org.egov.tracer.model.ServiceCallException;
import org.springframework.stereotype.Service;
import org.springframework.util.CollectionUtils;
import org.springframework.web.client.HttpClientErrorException;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.HashSet;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Service for resolving, creating, and enriching citizen identities and addresses
 * via {@code egov-user} v2 APIs.
 */
@Service
@Slf4j
public class UserIdentityResolutionService {

    private final ServiceRequestRepository serviceRequestRepository;
    private final ObjectMapper objectMapper;
    private final EwasteConfiguration config;

    /**
     * Constructs {@link UserIdentityResolutionService} with required HTTP, mapping, and config dependencies.
     *
     * @param serviceRequestRepository HTTP client repository for {@code egov-user} calls
     * @param objectMapper             JSON mapper for converting responses
     * @param config                   service configuration holding {@code egov-user} endpoints
     */
    public UserIdentityResolutionService(ServiceRequestRepository serviceRequestRepository,
                                         ObjectMapper objectMapper,
                                         EwasteConfiguration config) {
        this.serviceRequestRepository = serviceRequestRepository;
        this.objectMapper = objectMapper;
        this.config = config;
    }

    /**
     * Validates caller authorization for creating or updating an ewaste request.
     *
     * @param requestInfo      request metadata containing caller info
     * @param requestedUuid    explicit {@code userUuid} if provided
     * @param mobileNumber     applicant mobile number
     * @param applicantName    applicant name
     * @return authorized {@code userUuid} for CITIZEN callers, or {@code requestedUuid} for EMPLOYEE callers
     */
    public String validateCallerAuthorization(RequestInfo requestInfo,
                                              String requestedUuid,
                                              String mobileNumber,
                                              String applicantName) {
        return validateCallerAuthorization(requestInfo, requestedUuid, mobileNumber, applicantName, null);
    }

    /**
     * Validates caller authorization and optionally verifies an employee-supplied {@code requestedUuid}
     * against {@code egov-user} and {@code ewaste.booking.onbehalf.roles}.
     *
     * @param requestInfo   request metadata containing caller info
     * @param requestedUuid explicit {@code userUuid} if provided
     * @param mobileNumber  applicant mobile number
     * @param applicantName applicant name
     * @param tenantId      tenant identifier for {@code egov-user} verification
     * @return authorized {@code userUuid} for CITIZEN callers, or verified {@code requestedUuid} for EMPLOYEE callers
     */
    public String validateCallerAuthorization(RequestInfo requestInfo,
                                              String requestedUuid,
                                              String mobileNumber,
                                              String applicantName,
                                              String tenantId) {
        if (requestInfo == null || requestInfo.getUserInfo() == null) {
            throw new CustomException(EwasteConstants.CALLER_UNAUTHORIZED, "Caller userInfo is required");
        }
        org.egov.common.contract.request.User caller = requestInfo.getUserInfo();
        String userType = caller.getType();

        if (EwasteConstants.USER_TYPE_CITIZEN.equalsIgnoreCase(userType)) {
            if (StringUtils.isNotBlank(requestedUuid) && !requestedUuid.trim().equals(caller.getUuid())) {
                throw new CustomException(EwasteConstants.CALLER_UNAUTHORIZED,
                        "Citizen caller cannot create request for another userUuid");
            }
            if (StringUtils.isNotBlank(mobileNumber) && StringUtils.isNotBlank(caller.getMobileNumber())
                    && !mobileNumber.trim().equals(caller.getMobileNumber().trim())) {
                throw new CustomException(EwasteConstants.CALLER_UNAUTHORIZED,
                        "Citizen caller mobileNumber does not match authenticated user");
            }
            if (StringUtils.isNotBlank(applicantName) && StringUtils.isNotBlank(caller.getName())
                    && !normalizeName(applicantName).equals(normalizeName(caller.getName()))) {
                throw new CustomException(EwasteConstants.CALLER_UNAUTHORIZED,
                        "Citizen caller name does not match authenticated user");
            }
            return caller.getUuid();
        }

        if (EwasteConstants.USER_TYPE_EMPLOYEE.equalsIgnoreCase(userType)) {
            validateEmployeeOnBehalfRole(caller.getRoles());
            if (StringUtils.isNotBlank(requestedUuid)) {
                String trimmedUuid = requestedUuid.trim();
                String lookupTenant = StringUtils.isNotBlank(tenantId) ? tenantId : caller.getTenantId();
                if (StringUtils.isNotBlank(lookupTenant)) {
                    Map<String, User> resolved = fetchUsersByUuids(
                            requestInfo, Collections.singleton(trimmedUuid), lookupTenant);
                    if (!resolved.containsKey(trimmedUuid)) {
                        throw new CustomException(EwasteConstants.CALLER_UNAUTHORIZED,
                                "Provided userUuid does not exist in egov-user");
                    }
                }
                return trimmedUuid;
            }
            return null;
        }

        throw new CustomException(EwasteConstants.CALLER_UNAUTHORIZED, "Unsupported caller type");
    }

    /**
     * Validates that an {@code EMPLOYEE} caller holds at least one role configured in
     * {@code ewaste.booking.onbehalf.roles} when creating requests on behalf of citizens.
     *
     * @param callerRoles the authenticated employee's assigned roles
     */
    private void validateEmployeeOnBehalfRole(List<Role> callerRoles) {
        String configuredRoles = config.getOnBehalfRoles();
        if (StringUtils.isBlank(configuredRoles)) {
            return;
        }
        Set<String> allowedRoles = Arrays.stream(configuredRoles.split(","))
                .map(String::trim)
                .filter(StringUtils::isNotBlank)
                .collect(Collectors.toSet());
        if (allowedRoles.isEmpty()) {
            return;
        }
        boolean hasAllowedRole = callerRoles != null && callerRoles.stream()
                .map(Role::getCode)
                .filter(StringUtils::isNotBlank)
                .anyMatch(allowedRoles::contains);
        if (!hasAllowedRole) {
            throw new CustomException(EwasteConstants.CALLER_UNAUTHORIZED,
                    "Employee does not have permission to create request on behalf of citizen");
        }
    }

    /**
     * Resolves an existing {@code userUuid} or, when {@code autoCreateFlag} is {@code true}
     * and user details are provided, searches by mobile and creates via {@code v2/_create}
     * (including {@code addresses} when {@code addressInput} is provided).
     *
     * @param requestInfo      the request metadata
     * @param existingUserUuid an already-known user UUID, if any
     * @param userInput        the user details to search or create
     * @param addressInput     optional address to attach when creating a new user
     * @param tenantId         the tenant identifier
     * @param autoCreateFlag   whether to auto-create the user if not found
     * @return the resolved or newly created user UUID, or {@code null} if not resolved and auto-create is disabled
     */
    @SuppressWarnings("unchecked")
    public String resolveOrCreateUserUuid(RequestInfo requestInfo,
                                          String existingUserUuid,
                                          User userInput,
                                          AddressV2 addressInput,
                                          String tenantId,
                                          boolean autoCreateFlag) {
        if (StringUtils.isNotBlank(existingUserUuid)) {
            return existingUserUuid.trim();
        }
        if (!autoCreateFlag || userInput == null || StringUtils.isBlank(userInput.getMobileNumber())) {
            throw new CustomException(EwasteConstants.USER_UUID_REQUIRED,
                    "userUuid is required when autoCreateUser is disabled or user details are missing");
        }

        String stateTenantId = toStateTenant(tenantId);
        List<User> matched = searchUsers(requestInfo, stateTenantId, userInput.getMobileNumber(), null, null);
        if (!CollectionUtils.isEmpty(matched)) {
            User existing = pickMatchingUser(matched, userInput.getName(), stateTenantId);
            if (existing != null && StringUtils.isNotBlank(existing.getUuid())) {
                return existing.getUuid();
            }
        }

        addUserDefaultFields(userInput.getMobileNumber(), stateTenantId, userInput);
        StringBuilder createUri = new StringBuilder(config.getUserHost())
                .append(config.getUserContextPath())
                .append(config.getUserCreateEndpoint());

        Object createPayload;
        if (addressInput != null) {
            if (StringUtils.isBlank(addressInput.getTenantId())) {
                addressInput.setTenantId(tenantId);
            }
            Map<String, Object> userMap = objectMapper.convertValue(userInput, Map.class);
            userMap.put("addresses", List.of(addressInput));
            Map<String, Object> requestMap = new LinkedHashMap<>();
            requestMap.put("RequestInfo", requestInfo);
            requestMap.put("user", userMap);
            createPayload = requestMap;
        } else {
            CreateUserRequest createUserRequest = new CreateUserRequest();
            createUserRequest.setRequestInfo(requestInfo);
            createUserRequest.setUser(userInput);
            createPayload = createUserRequest;
        }

        UserDetailResponse response = callUserService(createPayload, createUri);
        if (response == null || CollectionUtils.isEmpty(response.getUser())
                || StringUtils.isBlank(response.getUser().get(0).getUuid())) {
            throw new CustomException(EwasteConstants.USER_CREATE_FAILED, "Failed to create citizen user in egov-user");
        }
        return response.getUser().get(0).getUuid();
    }

    /**
     * Resolves an existing {@code addressId} or, when {@code autoCreateFlag} is {@code true}
     * and address details are provided, creates the address via {@code /address/_create}.
     *
     * @param requestInfo       the request metadata
     * @param existingAddressId an already-known address ID, if any
     * @param userUuid          the owning user's UUID
     * @param addressInput      the address details to create
     * @param tenantId          the tenant identifier
     * @param autoCreateFlag    whether to auto-create the address if {@code existingAddressId} is null
     * @return the resolved or newly created address ID, or {@code null} if not resolved
     */
    public Long resolveOrCreateAddressId(RequestInfo requestInfo,
                                         Long existingAddressId,
                                         String userUuid,
                                         AddressV2 addressInput,
                                         String tenantId,
                                         boolean autoCreateFlag) {
        if (existingAddressId != null) {
            verifyAddressOwnership(requestInfo, userUuid, tenantId, existingAddressId);
            return existingAddressId;
        }
        if (!autoCreateFlag || addressInput == null || StringUtils.isBlank(userUuid)) {
            return null;
        }

        if (StringUtils.isBlank(addressInput.getTenantId())) {
            addressInput.setTenantId(tenantId);
        }
        if (StringUtils.isBlank(addressInput.getAddressType())) {
            addressInput.setType(digit.models.coremodels.user.enums.AddressType.fromValue(EwasteConstants.ADDRESS_TYPE_OTHER));
        }
        if (StringUtils.isBlank(addressInput.getAddressType())) {
            addressInput.setAddressType(EwasteConstants.ADDRESS_TYPE_OTHER);
        }

        AddressRequest request = AddressRequest.builder()
                .requestInfo(requestInfo)
                .uuid(userUuid)
                .address(addressInput)
                .build();

        StringBuilder uri = new StringBuilder(config.getUserHost())
                .append(config.getUserAddressCreateEndpoint());
        try {
            Object raw = unwrapOptional(serviceRequestRepository.fetchResult(uri, request));
            AddressResponse response = raw == null ? null : objectMapper.convertValue(raw, AddressResponse.class);
            if (response == null || CollectionUtils.isEmpty(response.getAddress())
                    || response.getAddress().get(0).getId() == null) {
                throw new CustomException(EwasteConstants.ADDRESS_CREATE_FAILED,
                        "Failed to create citizen address in egov-user");
            }
            return response.getAddress().get(0).getId();
        } catch (ServiceCallException ex) {
            if ((ex.getError() != null && ex.getError().contains(EwasteConstants.DUPLICATE_ADDRESS_CODE))
                    || (ex.getMessage() != null && ex.getMessage().contains(EwasteConstants.DUPLICATE_ADDRESS_CODE))) {
                return findMatchingAddressId(requestInfo, userUuid, tenantId, addressInput);
            }
            throw ex;
        } catch (HttpClientErrorException ex) {
            if (ex.getMessage() != null && ex.getMessage().contains(EwasteConstants.DUPLICATE_ADDRESS_CODE)) {
                return findMatchingAddressId(requestInfo, userUuid, tenantId, addressInput);
            }
            throw ex;
        }
    }

    /**
     * Batch-fetches {@code egov-user} records for a collection of {@code userUuid}s in a single call.
     *
     * @param requestInfo the request metadata
     * @param userUuids   the collection of user UUIDs to fetch
     * @param tenantId    the tenant identifier
     * @return a map of user UUID to {@link User}
     */
    public Map<String, User> fetchUsersByUuids(RequestInfo requestInfo,
                                               Collection<String> userUuids,
                                               String tenantId) {
        if (CollectionUtils.isEmpty(userUuids)) {
            return Collections.emptyMap();
        }
        List<String> distinct = userUuids.stream()
                .filter(StringUtils::isNotBlank)
                .distinct()
                .collect(Collectors.toList());
        if (distinct.isEmpty()) {
            return Collections.emptyMap();
        }
        List<User> users = searchUsers(requestInfo, toStateTenant(tenantId), null, distinct, null);
        if (CollectionUtils.isEmpty(users)) {
            return Collections.emptyMap();
        }
        return users.stream()
                .filter(u -> StringUtils.isNotBlank(u.getUuid()))
                .collect(Collectors.toMap(User::getUuid, Function.identity(), (a, b) -> a));
    }

    /**
     * Batch-fetches addresses for distinct {@code userUuid}s.
     *
     * @param requestInfo the request metadata
     * @param userUuids   the collection of user UUIDs whose addresses to fetch
     * @param tenantId    the tenant identifier
     * @return a map of address ID to {@link AddressV2}
     */
    public Map<Long, AddressV2> fetchAddressesByUuids(RequestInfo requestInfo,
                                                      Collection<String> userUuids,
                                                      String tenantId) {
        if (CollectionUtils.isEmpty(userUuids)) {
            return Collections.emptyMap();
        }
        Map<Long, AddressV2> result = new LinkedHashMap<>();
        List<String> distinct = userUuids.stream()
                .filter(StringUtils::isNotBlank)
                .distinct()
                .collect(Collectors.toList());
        for (String uuid : distinct) {
            List<AddressV2> addresses = searchAddresses(requestInfo, null, uuid, tenantId, null);
            for (AddressV2 addr : addresses) {
                if (addr.getId() != null) {
                    result.putIfAbsent(addr.getId(), addr);
                }
            }
        }
        return result;
    }

    /**
     * Fetches a single address by its ID (including inactive SCD Type 2 versions).
     *
     * @param requestInfo the request metadata
     * @param addressId   the address ID to fetch
     * @param tenantId    the tenant identifier
     * @return the matching {@link AddressV2}, or {@code null} if not found
     */
    public AddressV2 fetchAddressById(RequestInfo requestInfo, Long addressId, String tenantId) {
        if (addressId == null) {
            return null;
        }
        List<AddressV2> active = searchAddresses(requestInfo, addressId, null, tenantId, EwasteConstants.ADDRESS_STATUS_ACTIVE);
        if (!CollectionUtils.isEmpty(active)) {
            return active.get(0);
        }
        List<AddressV2> inactive = searchAddresses(requestInfo, addressId, null, tenantId, EwasteConstants.ADDRESS_STATUS_INACTIVE);
        return CollectionUtils.isEmpty(inactive) ? null : inactive.get(0);
    }

    /** Verifies that {@code addressId} belongs to {@code userUuid} in {@code egov-user}. */
    private void verifyAddressOwnership(RequestInfo requestInfo, String userUuid, String tenantId, Long addressId) {
        if (StringUtils.isBlank(userUuid)) {
            return;
        }
        List<AddressV2> addresses = searchAddresses(requestInfo, addressId, userUuid, toStateTenant(tenantId), null);
        if (CollectionUtils.isEmpty(addresses)) {
            throw new CustomException(EwasteConstants.ADDRESS_OWNERSHIP_ERROR,
                    "Provided addressId does not belong to the resolved userUuid");
        }
    }

    /** Finds an existing matching address ID for {@code userUuid} or returns {@code null}. */
    private Long findMatchingAddressId(RequestInfo requestInfo, String userUuid, String tenantId, AddressV2 input) {
        List<AddressV2> existing = searchAddresses(requestInfo, null, userUuid, tenantId, EwasteConstants.ADDRESS_STATUS_ACTIVE);
        for (AddressV2 addr : existing) {
            if (Objects.equals(normalizeStr(addr.getAddress()), normalizeStr(input.getAddress()))
                    && Objects.equals(normalizeStr(addr.getCity()), normalizeStr(input.getCity()))
                    && Objects.equals(normalizeStr(addr.getPinCode()), normalizeStr(input.getPinCode()))) {
                return addr.getId();
            }
        }
        return null;
    }

    /** Searches addresses in {@code egov-user} by id, user uuid, tenantId, and status. */
    private List<AddressV2> searchAddresses(RequestInfo requestInfo, Long id, String uuid, String tenantId, String status) {
        AddressSearchRequest searchRequest = AddressSearchRequest.builder()
                .requestInfo(requestInfo)
                .id(id)
                .uuid(uuid)
                .tenantId(tenantId)
                .status(status)
                .build();
        StringBuilder uri = new StringBuilder(config.getUserHost())
                .append(config.getUserAddressSearchEndpoint());
        try {
            Object raw = unwrapOptional(serviceRequestRepository.fetchResult(uri, searchRequest));
            AddressResponse response = raw == null ? null : objectMapper.convertValue(raw, AddressResponse.class);
            return response != null && response.getAddress() != null ? response.getAddress() : Collections.emptyList();
        } catch (Exception ex) {
            log.warn("AddressV2 search failed for addressId={}: {}", id, ex.getMessage());
            return Collections.emptyList();
        }
    }

    /**
     * Resolves all {@code egov-user} UUIDs matching {@code mobileNumber} in the state-level tenant.
     *
     * @param requestInfo  request metadata
     * @param mobileNumber citizen mobile number
     * @param tenantId     tenant identifier
     * @return list of matching user UUIDs (empty if none found)
     */
    public List<String> findUserUuidsByMobile(RequestInfo requestInfo, String mobileNumber, String tenantId) {
        if (StringUtils.isBlank(mobileNumber)) {
            return Collections.emptyList();
        }
        String stateTenantId = toStateTenant(tenantId);
        List<User> users = searchUsers(requestInfo, stateTenantId, mobileNumber, null, null);
        if (users == null || users.isEmpty()) {
            return Collections.emptyList();
        }
        List<String> uuids = new ArrayList<>();
        for (User u : users) {
            if (u != null && StringUtils.isNotBlank(u.getUuid())) {
                uuids.add(u.getUuid());
            }
        }
        return uuids;
    }

    /** Searches users in {@code egov-user} by mobile number, uuid, and tenantId. */
    private List<User> searchUsers(RequestInfo requestInfo,
                                   String stateTenantId,
                                   String mobileNumber,
                                   List<String> uuids,
                                   String userName) {
        UserSearchRequest searchRequest = new UserSearchRequest();
        searchRequest.setRequestInfo(requestInfo);
        searchRequest.setTenantId(stateTenantId);
        searchRequest.setMobileNumber(mobileNumber);
        searchRequest.setUuid(uuids != null ? new HashSet<>(uuids) : null);
        searchRequest.setUserName(userName);
        searchRequest.setUserType(EwasteConstants.USER_TYPE_CITIZEN);

        StringBuilder uri = new StringBuilder(config.getUserHost())
                .append(config.getUserSearchEndpoint());
        UserDetailResponse response = callUserService(searchRequest, uri);
        return response != null && response.getUser() != null ? response.getUser() : new ArrayList<>();
    }

    /** Unwraps {@link Optional} values returned by repository/client calls. */
    private Object unwrapOptional(Object raw) {
        if (raw instanceof Optional<?> opt) {
            return opt.orElse(null);
        }
        return raw;
    }

    /** Calls {@code egov-user} and normalizes date fields before deserializing {@link UserDetailResponse}. */
    private UserDetailResponse callUserService(Object request, StringBuilder uri) {
        Object raw = unwrapOptional(serviceRequestRepository.fetchResult(uri, request));
        if (raw == null) {
            return null;
        }
        if (raw instanceof Map<?, ?> map && map.get("user") instanceof List<?> users) {
            for (Object item : users) {
                if (item instanceof Map<?, ?> userMap) {
                    normalizeDateField((Map<String, Object>) userMap, "createdDate");
                    normalizeDateField((Map<String, Object>) userMap, "lastModifiedDate");
                    normalizeDateField((Map<String, Object>) userMap, "pwdExpiryDate");
                    normalizeDateField((Map<String, Object>) userMap, "dob");
                }
            }
        }
        return objectMapper.convertValue(raw, UserDetailResponse.class);
    }

    /** Normalizes formatted date strings in {@code userMap} to epoch milliseconds for Jackson deserialization. */
    private void normalizeDateField(Map<String, Object> userMap, String key) {
        Object val = userMap.get(key);
        if (val instanceof String str && !str.isBlank()) {
            for (String pattern : new String[]{"dd-MM-yyyy HH:mm:ss", "yyyy-MM-dd"}) {
                try {
                    java.text.SimpleDateFormat sdf = new java.text.SimpleDateFormat(pattern);
                    userMap.put(key, sdf.parse(str).getTime());
                    return;
                } catch (Exception ignored) {
                }
            }
            userMap.put(key, null);
        }
    }

    /**
     * Never auto-merge on mobileNumber alone: if mobileNumber matches but normalized name
     * does not match, throw a conflict error without logging PII.
     */
    private User pickMatchingUser(List<User> matched, String requestedName, String stateTenantId) {
        String normRequested = normalizeName(requestedName);
        for (User candidate : matched) {
            if (StringUtils.isNotBlank(candidate.getTenantId())
                    && !candidate.getTenantId().equalsIgnoreCase(stateTenantId)) {
                continue;
            }
            if (StringUtils.isBlank(normRequested)
                    || normRequested.equals(normalizeName(candidate.getName()))) {
                return candidate;
            }
        }
        log.warn("User mobile number matched existing record(s) in egov-user but name did not match");
        throw new CustomException(EwasteConstants.USER_NAME_CONFLICT,
                "Existing user found for mobile number with a different name");
    }

    /** Populates default citizen role, username, and active flag on a new {@link User} payload. */
    private void addUserDefaultFields(String mobileNumber, String stateTenantId, User user) {
        user.setUserName(mobileNumber);
        user.setTenantId(stateTenantId);
        user.setType(EwasteConstants.USER_TYPE_CITIZEN);
        user.setActive(true);
    }

    /** Extracts the state-level tenantId (e.g. {@code pg} from {@code pg.citya}). */
    private String toStateTenant(String tenantId) {
        if (StringUtils.isBlank(tenantId)) {
            return tenantId;
        }
        int dotIdx = tenantId.indexOf('.');
        return dotIdx > 0 ? tenantId.substring(0, dotIdx) : tenantId;
    }

    /** Normalizes a person name for case-insensitive, whitespace-collapsed comparison. */
    private String normalizeName(String name) {
        if (name == null) {
            return "";
        }
        return name.trim().replaceAll("\\s+", " ").toLowerCase();
    }

    /** Normalizes a string by trimming and collapsing whitespace, or returning empty string if null. */
    private String normalizeStr(String value) {
        return value == null ? "" : value.trim().toLowerCase();
    }
}
