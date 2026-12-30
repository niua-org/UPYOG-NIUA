package org.upyog.chb.user.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.egov.common.contract.request.RequestInfo;
import org.egov.common.contract.request.Role;
import org.egov.common.contract.request.User;
import org.egov.tracer.model.CustomException;
import org.egov.tracer.model.ServiceCallException;
import org.springframework.stereotype.Service;
import org.springframework.util.CollectionUtils;
import org.springframework.web.client.HttpClientErrorException;
import org.upyog.chb.config.CommunityHallBookingConfiguration;
import org.upyog.chb.constants.CommunityHallBookingConstants;
import org.upyog.chb.repository.ServiceRequestRepository;
import org.upyog.chb.user.model.AddressRequest;
import org.upyog.chb.user.model.AddressResponse;
import org.upyog.chb.user.model.AddressSearchRequest;
import digit.models.coremodels.user.AddressV2;
import org.upyog.chb.user.model.CreateUserV2Request;
import org.upyog.chb.user.model.UserV2;
import org.upyog.chb.user.model.UserV2DetailResponse;
import org.upyog.chb.web.models.UserSearchRequest;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Service for resolving, creating, and batch-enriching citizen identities and addresses
 * via {@code egov-user} v2 APIs (mirroring {@code ewaste-services}).
 */
@Service
@Slf4j
public class UserIdentityResolutionService {

    private final ServiceRequestRepository serviceRequestRepository;
    private final ObjectMapper objectMapper;
    private final CommunityHallBookingConfiguration config;

    public UserIdentityResolutionService(ServiceRequestRepository serviceRequestRepository,
                                         ObjectMapper objectMapper,
                                         CommunityHallBookingConfiguration config) {
        this.serviceRequestRepository = serviceRequestRepository;
        this.objectMapper = objectMapper;
        this.config = config;
    }

    /**
     * Validates caller authorization for creating a booking request.
     * Citizens can only book for themselves; employees with allowed on-behalf roles may supply another {@code userUuid}.
     */
    public String validateCallerAuthorization(RequestInfo requestInfo,
                                              String requestedUuid,
                                              String mobileNumber,
                                              String applicantName,
                                              String tenantId) {
        if (requestInfo == null || requestInfo.getUserInfo() == null) {
            throw new CustomException(CommunityHallBookingConstants.CALLER_UNAUTHORIZED,
                    CommunityHallBookingConstants.CALLER_USER_INFO_REQUIRED_MESSAGE);
        }
        User caller = requestInfo.getUserInfo();
        String userType = caller.getType();

        if (CommunityHallBookingConstants.CITIZEN.equalsIgnoreCase(userType)) {
            if (StringUtils.isBlank(caller.getUuid())) {
                throw new CustomException(CommunityHallBookingConstants.CALLER_UNAUTHORIZED,
                        CommunityHallBookingConstants.CALLER_USER_INFO_REQUIRED_MESSAGE);
            }
            if (StringUtils.isNotBlank(requestedUuid) && !requestedUuid.trim().equals(caller.getUuid())) {
                throw new CustomException(CommunityHallBookingConstants.CALLER_UNAUTHORIZED,
                        CommunityHallBookingConstants.CITIZEN_USER_UUID_MISMATCH_MESSAGE);
            }
            if (StringUtils.isNotBlank(mobileNumber) && StringUtils.isNotBlank(caller.getMobileNumber())
                    && !mobileNumber.trim().equals(caller.getMobileNumber().trim())) {
                throw new CustomException(CommunityHallBookingConstants.CALLER_UNAUTHORIZED,
                        CommunityHallBookingConstants.CITIZEN_MOBILE_MISMATCH_MESSAGE);
            }
            if (StringUtils.isNotBlank(applicantName) && StringUtils.isNotBlank(caller.getName())
                    && !normalizeName(applicantName).equals(normalizeName(caller.getName()))) {
                throw new CustomException(CommunityHallBookingConstants.CALLER_UNAUTHORIZED,
                        CommunityHallBookingConstants.CITIZEN_NAME_MISMATCH_MESSAGE);
            }
            return caller.getUuid();
        }

        if (CommunityHallBookingConstants.EMPLOYEE.equalsIgnoreCase(userType)) {
            validateEmployeeOnBehalfRole(caller.getRoles());
            if (StringUtils.isNotBlank(requestedUuid)) {
                String trimmedUuid = requestedUuid.trim();
                String lookupTenant = StringUtils.isNotBlank(tenantId) ? tenantId : caller.getTenantId();
                if (StringUtils.isNotBlank(lookupTenant)) {
                    Map<String, UserV2> resolved = fetchUsersByUuids(
                            requestInfo, Collections.singleton(trimmedUuid), lookupTenant);
                    if (!resolved.containsKey(trimmedUuid)) {
                        throw new CustomException(CommunityHallBookingConstants.CALLER_UNAUTHORIZED,
                                CommunityHallBookingConstants.EMPLOYEE_USER_UUID_NOT_FOUND_MESSAGE);
                    }
                }
                return trimmedUuid;
            }
            return null;
        }

        throw new CustomException(CommunityHallBookingConstants.CALLER_UNAUTHORIZED,
                CommunityHallBookingConstants.UNSUPPORTED_CALLER_TYPE_MESSAGE);
    }

    private void validateEmployeeOnBehalfRole(List<Role> callerRoles) {
        String configuredRoles = config.getOnBehalfRoles();
        if (StringUtils.isBlank(configuredRoles)) {
            throw new CustomException(CommunityHallBookingConstants.CALLER_UNAUTHORIZED,
                    CommunityHallBookingConstants.EMPLOYEE_ON_BEHALF_UNAUTHORIZED_MESSAGE);
        }
        Set<String> allowedRoles = Arrays.stream(configuredRoles.split(","))
                .map(String::trim)
                .filter(StringUtils::isNotBlank)
                .collect(Collectors.toSet());
        if (allowedRoles.isEmpty()) {
            throw new CustomException(CommunityHallBookingConstants.CALLER_UNAUTHORIZED,
                    CommunityHallBookingConstants.EMPLOYEE_ON_BEHALF_UNAUTHORIZED_MESSAGE);
        }
        boolean hasAllowedRole = callerRoles != null && callerRoles.stream()
                .map(Role::getCode)
                .filter(StringUtils::isNotBlank)
                .anyMatch(allowedRoles::contains);
        if (!hasAllowedRole) {
            throw new CustomException(CommunityHallBookingConstants.CALLER_UNAUTHORIZED,
                    CommunityHallBookingConstants.EMPLOYEE_ON_BEHALF_UNAUTHORIZED_MESSAGE);
        }
    }

    /**
     * Resolves an existing {@code userUuid} or searches/creates via {@code egov-user} {@code v2/_create}.
     */
    @SuppressWarnings("unchecked")
    public String resolveOrCreateUserUuid(RequestInfo requestInfo,
                                          String existingUserUuid,
                                          UserV2 userInput,
                                          AddressV2 addressInput,
                                          String tenantId,
                                          boolean autoCreateFlag) {
        if (StringUtils.isNotBlank(existingUserUuid)) {
            return existingUserUuid.trim();
        }
        if (!autoCreateFlag || userInput == null || StringUtils.isBlank(userInput.getMobileNumber())) {
            throw new CustomException(CommunityHallBookingConstants.USER_UUID_REQUIRED,
                    CommunityHallBookingConstants.USER_UUID_REQUIRED_MESSAGE);
        }

        String stateTenantId = toStateTenant(tenantId);
        List<UserV2> matched = searchUsers(requestInfo, stateTenantId, userInput.getMobileNumber(), null, null);
        if (!CollectionUtils.isEmpty(matched)) {
            UserV2 existing = pickMatchingUser(matched, userInput.getName(), stateTenantId);
            if (existing != null && StringUtils.isNotBlank(existing.getUuid())) {
                return existing.getUuid();
            }
        }

        addUserDefaultFields(userInput.getMobileNumber(), stateTenantId, userInput);
        StringBuilder createUri = new StringBuilder(config.getUserHost())
                .append(config.getUserContextPath())
                .append(config.getUserV2CreateEndpoint());

        // Omit addresses from v2/_create so resolveOrCreateAddressId creates the address once
        // and handles DUPLICATE_ADDRESS deterministically.
        CreateUserV2Request createPayload = CreateUserV2Request.builder()
                .requestInfo(requestInfo)
                .user(userInput)
                .build();

        UserV2DetailResponse response = callUserService(createPayload, createUri);
        if (response == null || CollectionUtils.isEmpty(response.getUser())
                || StringUtils.isBlank(response.getUser().get(0).getUuid())) {
            throw new CustomException(CommunityHallBookingConstants.USER_CREATE_FAILED,
                    CommunityHallBookingConstants.USER_CREATE_FAILED_MESSAGE);
        }
        return response.getUser().get(0).getUuid();
    }

    /**
     * Resolves an existing {@code addressId} (verifying ownership) or creates it via {@code /address/_create}.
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
            addressInput.setType(digit.models.coremodels.user.enums.AddressType.fromValue(CommunityHallBookingConstants.ADDRESS_TYPE_OTHER));
        }
        if (StringUtils.isBlank(addressInput.getAddressType())) {
            addressInput.setAddressType(CommunityHallBookingConstants.ADDRESS_TYPE_OTHER);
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
                throw new CustomException(CommunityHallBookingConstants.ADDRESS_CREATE_FAILED,
                        CommunityHallBookingConstants.ADDRESS_CREATE_FAILED_MESSAGE);
            }
            return response.getAddress().get(0).getId();
        } catch (ServiceCallException ex) {
            if ((ex.getError() != null && ex.getError().contains(CommunityHallBookingConstants.DUPLICATE_ADDRESS_CODE))
                    || (ex.getMessage() != null && ex.getMessage().contains(CommunityHallBookingConstants.DUPLICATE_ADDRESS_CODE))) {
                return findMatchingAddressId(requestInfo, userUuid, tenantId, addressInput);
            }
            throw ex;
        } catch (HttpClientErrorException ex) {
            if (ex.getMessage() != null && ex.getMessage().contains(CommunityHallBookingConstants.DUPLICATE_ADDRESS_CODE)) {
                return findMatchingAddressId(requestInfo, userUuid, tenantId, addressInput);
            }
            throw ex;
        }
    }

    /**
     * Batch-fetches {@code egov-user} records for a collection of {@code userUuid}s.
     */
    public Map<String, UserV2> fetchUsersByUuids(RequestInfo requestInfo,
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
        List<UserV2> users = searchUsers(requestInfo, toStateTenant(tenantId), null, distinct, null);
        if (CollectionUtils.isEmpty(users)) {
            return Collections.emptyMap();
        }
        return users.stream()
                .filter(u -> StringUtils.isNotBlank(u.getUuid()))
                .collect(Collectors.toMap(UserV2::getUuid, Function.identity(), (a, b) -> a));
    }

    /**
     * Batch-fetches addresses for distinct {@code userUuid}s.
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
     */
    public AddressV2 fetchAddressById(RequestInfo requestInfo, Long addressId, String tenantId) {
        if (addressId == null) {
            return null;
        }
        List<AddressV2> active = searchAddresses(requestInfo, addressId, null, tenantId,
                CommunityHallBookingConstants.ADDRESS_STATUS_ACTIVE);
        if (!CollectionUtils.isEmpty(active)) {
            return active.get(0);
        }
        List<AddressV2> inactive = searchAddresses(requestInfo, addressId, null, tenantId,
                CommunityHallBookingConstants.ADDRESS_STATUS_INACTIVE);
        return CollectionUtils.isEmpty(inactive) ? null : inactive.get(0);
    }

    /**
     * Resolves all {@code egov-user} UUIDs matching {@code mobileNumber} in the state-level tenant.
     */
    public List<String> findUserUuidsByMobile(RequestInfo requestInfo, String mobileNumber, String tenantId) {
        if (StringUtils.isBlank(mobileNumber)) {
            return Collections.emptyList();
        }
        String stateTenantId = toStateTenant(tenantId);
        List<UserV2> users = searchUsers(requestInfo, stateTenantId, mobileNumber, null, null);
        if (CollectionUtils.isEmpty(users)) {
            return Collections.emptyList();
        }
        List<String> uuids = new ArrayList<>();
        for (UserV2 u : users) {
            if (u != null && StringUtils.isNotBlank(u.getUuid())) {
                uuids.add(u.getUuid());
            }
        }
        return uuids;
    }

    private void verifyAddressOwnership(RequestInfo requestInfo, String userUuid, String tenantId, Long addressId) {
        if (StringUtils.isBlank(userUuid)) {
            return;
        }
        List<AddressV2> addresses = searchAddresses(requestInfo, addressId, userUuid, tenantId, null);
        if (CollectionUtils.isEmpty(addresses)) {
            throw new CustomException(CommunityHallBookingConstants.ADDRESS_OWNERSHIP_ERROR,
                    CommunityHallBookingConstants.ADDRESS_OWNERSHIP_ERROR_MESSAGE);
        }
    }

    private Long findMatchingAddressId(RequestInfo requestInfo, String userUuid, String tenantId, AddressV2 input) {
        List<AddressV2> existing = searchAddresses(requestInfo, null, userUuid, tenantId,
                CommunityHallBookingConstants.ADDRESS_STATUS_ACTIVE);
        for (AddressV2 addr : existing) {
            if (Objects.equals(normalizeStr(addr.getAddress()), normalizeStr(input.getAddress()))
                    && Objects.equals(normalizeStr(addr.getCity()), normalizeStr(input.getCity()))
                    && Objects.equals(normalizeStr(addr.getPinCode()), normalizeStr(input.getPinCode()))) {
                return addr.getId();
            }
        }
        throw new CustomException(CommunityHallBookingConstants.ADDRESS_CREATE_FAILED,
                CommunityHallBookingConstants.ADDRESS_CREATE_FAILED_MESSAGE);
    }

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

    private List<UserV2> searchUsers(RequestInfo requestInfo,
                                     String stateTenantId,
                                     String mobileNumber,
                                     List<String> uuids,
                                     String userName) {
        UserSearchRequest searchRequest = UserSearchRequest.builder()
                .requestInfo(requestInfo)
                .tenantId(stateTenantId)
                .mobileNumber(mobileNumber)
                .uuid(uuids != null ? new HashSet<>(uuids) : null)
                .userName(userName)
                .userType(CommunityHallBookingConstants.CITIZEN)
                .build();

        StringBuilder uri = new StringBuilder(config.getUserHost())
                .append(config.getUserSearchEndpoint());
        UserV2DetailResponse response = callUserService(searchRequest, uri);
        return response != null && response.getUser() != null ? response.getUser() : new ArrayList<>();
    }

    private Object unwrapOptional(Object raw) {
        if (raw instanceof Optional<?> opt) {
            return opt.orElse(null);
        }
        return raw;
    }

    @SuppressWarnings("unchecked")
    private UserV2DetailResponse callUserService(Object request, StringBuilder uri) {
        Object raw = unwrapOptional(serviceRequestRepository.fetchResult(uri, request));
        if (raw == null) {
            return null;
        }
        if (raw instanceof Map<?, ?> map && map.get("user") instanceof List<?> users) {
            for (Object item : users) {
                if (item instanceof Map<?, ?> userMap) {
                    // Strip date fields that egov-user returns in non-ISO string format
                    ((Map<String, Object>) userMap).remove("createdDate");
                    ((Map<String, Object>) userMap).remove("lastModifiedDate");
                    ((Map<String, Object>) userMap).remove("pwdExpiryDate");
                    ((Map<String, Object>) userMap).remove("dob");
                }
            }
        }
        return objectMapper.convertValue(raw, UserV2DetailResponse.class);
    }

    private UserV2 pickMatchingUser(List<UserV2> matched, String requestedName, String stateTenantId) {
        String normRequested = normalizeName(requestedName);
        for (UserV2 candidate : matched) {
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
        throw new CustomException(CommunityHallBookingConstants.USER_NAME_CONFLICT,
                CommunityHallBookingConstants.USER_NAME_CONFLICT_MESSAGE);
    }

    private void addUserDefaultFields(String mobileNumber, String stateTenantId, UserV2 user) {
        user.setUserName(mobileNumber);
        user.setTenantId(stateTenantId);
        user.setType(CommunityHallBookingConstants.CITIZEN);
        user.setActive(true);
    }

    private String toStateTenant(String tenantId) {
        if (StringUtils.isBlank(tenantId)) {
            return tenantId;
        }
        int dotIdx = tenantId.indexOf('.');
        return dotIdx > 0 ? tenantId.substring(0, dotIdx) : tenantId;
    }

    private String normalizeName(String name) {
        if (name == null) {
            return "";
        }
        return name.trim().replaceAll("\\s+", " ").toLowerCase();
    }

    private String normalizeStr(String value) {
        return value == null ? "" : value.trim().toLowerCase();
    }
}
