package org.upyog.sv.user.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import digit.models.coremodels.CreateUserRequest;
import digit.models.coremodels.UserDetailResponse;
import digit.models.coremodels.UserSearchRequest;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.egov.common.contract.request.RequestInfo;
import org.egov.common.contract.request.User;
import org.egov.tracer.model.CustomException;
import org.egov.tracer.model.ServiceCallException;
import org.springframework.stereotype.Service;
import org.springframework.util.CollectionUtils;
import org.springframework.web.client.HttpClientErrorException;
import org.upyog.sv.config.StreetVendingConfiguration;
import org.upyog.sv.constants.StreetVendingConstants;
import org.upyog.sv.repository.ServiceRequestRepository;
import org.upyog.sv.user.model.AddressRequest;
import org.upyog.sv.user.model.AddressResponse;
import org.upyog.sv.user.model.AddressSearchRequest;
import org.upyog.sv.user.model.AddressV2;
import org.upyog.sv.util.UserUtil;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Self-contained service for resolving, creating, and enriching citizen identities
 * and addresses via {@code egov-user} for {@code street-vending}.
 */
@Service
@Slf4j
public class UserIdentityResolutionService {

    /** HTTP client repository for calling {@code egov-user} endpoints. */
    private final ServiceRequestRepository serviceRequestRepository;
    /** Utility for {@code egov-user} user search, create, and default field population. */
    private final UserUtil userUtil;
    /** JSON mapper for converting {@code egov-user} request/response payloads. */
    private final ObjectMapper objectMapper;
    /** Service configuration holding {@code egov-user} host and endpoint paths. */
    private final StreetVendingConfiguration properties;

    /**
     * Constructs {@link UserIdentityResolutionService} with required HTTP, mapping, and config dependencies.
     *
     * @param serviceRequestRepository HTTP client repository for {@code egov-user} calls
     * @param userUtil                 utility for {@code egov-user} user search/create and default fields
     * @param objectMapper             JSON mapper for converting address and user payloads
     * @param properties               service configuration holding {@code egov-user} endpoints
     */
    public UserIdentityResolutionService(ServiceRequestRepository serviceRequestRepository,
                                         UserUtil userUtil,
                                         ObjectMapper objectMapper,
                                         StreetVendingConfiguration properties) {
        this.serviceRequestRepository = serviceRequestRepository;
        this.userUtil = userUtil;
        this.objectMapper = objectMapper;
        this.properties = properties;
    }

    /**
     * Resolves an existing {@code userUuid} or, when {@code autoCreateFlag} is {@code true}
     * and user details are provided, searches by mobile and creates the user if not found.
     *
     * @param requestInfo      standard UPYOG request metadata
     * @param existingUserUuid existing user UUID if already known
     * @param userInput        user identity fields (name, mobileNumber, emailId)
     * @param tenantId         tenant identifier
     * @param autoCreateFlag   whether to auto-create the user if not found
     * @return resolved or newly created {@code userUuid}
     */
    public String resolveOrCreateUserUuid(RequestInfo requestInfo,
                                          String existingUserUuid,
                                          User userInput,
                                          String tenantId,
                                          boolean autoCreateFlag) {
        return resolveOrCreateUserUuid(requestInfo, existingUserUuid, userInput, null, tenantId, autoCreateFlag);
    }

    /**
     * Resolves an existing {@code userUuid} or, when {@code autoCreateFlag} is {@code true}
     * and user details are provided, searches by mobile and creates the user (with optional
     * {@code correspondenceAddress}) if not found.
     *
     * @param requestInfo      standard UPYOG request metadata
     * @param existingUserUuid existing user UUID if already known
     * @param userInput        user identity fields (name, mobileNumber, emailId)
     * @param addressInput     optional correspondence address to include on user creation
     * @param tenantId         tenant identifier
     * @param autoCreateFlag   whether to auto-create the user if not found
     * @return resolved or newly created {@code userUuid}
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
            throw new CustomException(StreetVendingConstants.USER_UUID_REQUIRED,
                    "userUuid is required when autoCreateUser is disabled or user details are missing");
        }

        String stateTenantId = toStateTenant(tenantId);
        List<User> matched = searchUsers(requestInfo, stateTenantId, userInput.getMobileNumber(), null, userInput.getName());
        if (!CollectionUtils.isEmpty(matched)) {
            User existing = pickMatchingUser(matched, userInput.getName());
            if (existing != null && StringUtils.isNotBlank(existing.getUuid())) {
                return existing.getUuid();
            }
        }

        userUtil.addUserDefaultFields(userInput.getMobileNumber(), stateTenantId, userInput);
        StringBuilder createUri = new StringBuilder(properties.getUserHost())
                .append(properties.getUserContextPath())
                .append(properties.getUserCreateEndpoint());
        Object createPayload;
        if (addressInput != null) {
            if (StringUtils.isBlank(addressInput.getTenantId())) {
                addressInput.setTenantId(tenantId);
            }
            Map<String, Object> userMap = objectMapper.convertValue(userInput, Map.class);
            userMap.put("correspondenceAddress", addressInput);
            Map<String, Object> requestMap = new LinkedHashMap<>();
            requestMap.put("RequestInfo", requestInfo);
            requestMap.put("user", userMap);
            createPayload = requestMap;
        } else {
            createPayload = new CreateUserRequest(requestInfo, userInput);
        }
        UserDetailResponse response = userUtil.userCall(createPayload, createUri);
        if (response == null || CollectionUtils.isEmpty(response.getUser())
                || StringUtils.isBlank(response.getUser().get(0).getUuid())) {
            throw new CustomException(StreetVendingConstants.USER_UUID_REQUIRED,
                    "Failed to create citizen user in egov-user");
        }
        return response.getUser().get(0).getUuid();
    }

    /**
     * Searches {@code egov-user} by tenant, mobile number, UUIDs, or name.
     *
     * @param requestInfo  standard UPYOG request metadata
     * @param tenantId     state-level or ULB-level tenant identifier
     * @param mobileNumber optional mobile number filter
     * @param uuids        optional list of user UUIDs to fetch
     * @param name         optional user name filter
     * @return list of matching {@link User} records (empty list if none found)
     */
    public List<User> searchUsers(RequestInfo requestInfo,
                                  String tenantId,
                                  String mobileNumber,
                                  List<String> uuids,
                                  String name) {
        UserSearchRequest searchRequest = new UserSearchRequest();
        searchRequest.setRequestInfo(requestInfo);
        searchRequest.setTenantId(toStateTenant(tenantId));
        if (StringUtils.isNotBlank(mobileNumber)) {
            searchRequest.setMobileNumber(mobileNumber);
        }
        if (!CollectionUtils.isEmpty(uuids)) {
            searchRequest.setUuid(uuids);
        }
        if (StringUtils.isNotBlank(name)) {
            searchRequest.setName(name);
        }
        StringBuilder uri = new StringBuilder(properties.getUserHost())
                .append(properties.getUserContextPath())
                .append(properties.getUserSearchEndpoint());
        UserDetailResponse response = userUtil.userCall(searchRequest, uri);
        if (response == null || CollectionUtils.isEmpty(response.getUser())) {
            return Collections.emptyList();
        }
        return response.getUser();
    }

    /**
     * Batch-fetches users by UUID and returns a map keyed by {@code userUuid}.
     *
     * @param requestInfo standard UPYOG request metadata
     * @param uuids       collection of user UUIDs to look up
     * @param tenantId    tenant identifier
     * @return map of {@code userUuid -> User}
     */
    public Map<String, User> fetchUsersByUuids(RequestInfo requestInfo, Collection<String> uuids, String tenantId) {
        if (CollectionUtils.isEmpty(uuids)) {
            return Collections.emptyMap();
        }
        List<String> distinctUuids = uuids.stream()
                .filter(StringUtils::isNotBlank)
                .distinct()
                .collect(Collectors.toList());
        if (distinctUuids.isEmpty()) {
            return Collections.emptyMap();
        }
        List<User> users = searchUsers(requestInfo, tenantId, null, distinctUuids, null);
        return users.stream()
                .filter(u -> StringUtils.isNotBlank(u.getUuid()))
                .collect(Collectors.toMap(User::getUuid, Function.identity(), (a, b) -> a));
    }

    /**
     * Batch-fetches raw user maps from {@code egov-user} {@code /v2/_search} by UUID
     * so extended fields ({@code fatherOrHusbandName}, {@code dob}, {@code gender}, {@code userCategory})
     * can be read without being dropped by {@code org.egov.common.contract.request.User}.
     *
     * @param requestInfo standard UPYOG request metadata
     * @param uuids       collection of user UUIDs to look up
     * @param tenantId    tenant identifier
     * @return map of {@code userUuid -> raw user attribute map}
     */
    @SuppressWarnings("unchecked")
    public Map<String, Map<String, Object>> fetchRawUsersByUuids(RequestInfo requestInfo,
                                                                 Collection<String> uuids,
                                                                 String tenantId) {
        if (CollectionUtils.isEmpty(uuids)) {
            return Collections.emptyMap();
        }
        List<String> distinctUuids = uuids.stream()
                .filter(StringUtils::isNotBlank)
                .distinct()
                .collect(Collectors.toList());
        if (distinctUuids.isEmpty()) {
            return Collections.emptyMap();
        }
        UserSearchRequest searchRequest = new UserSearchRequest();
        searchRequest.setRequestInfo(requestInfo);
        searchRequest.setTenantId(toStateTenant(tenantId));
        searchRequest.setUuid(distinctUuids);

        StringBuilder uri = new StringBuilder(properties.getUserHost())
                .append(properties.getUserContextPath())
                .append(properties.getUserSearchEndpoint());
        Object raw = serviceRequestRepository.fetchResult(uri, searchRequest);
        if (!(raw instanceof Map)) {
            log.warn("Unexpected non-map response from egov-user _search for uuids");
            return Collections.emptyMap();
        }
        Object userListObj = ((Map<String, Object>) raw).get("user");
        if (!(userListObj instanceof List)) {
            log.warn("Unexpected missing 'user' list in egov-user _search response");
            return Collections.emptyMap();
        }
        Map<String, Map<String, Object>> result = new LinkedHashMap<>();
        for (Object item : (List<?>) userListObj) {
            if (item instanceof Map) {
                Map<String, Object> userMap = (Map<String, Object>) item;
                Object uuidObj = userMap.get("uuid");
                if (uuidObj != null && StringUtils.isNotBlank(uuidObj.toString())) {
                    result.putIfAbsent(uuidObj.toString(), userMap);
                }
            }
        }
        return result;
    }

    /**
     * Creates an address in {@code egov-user} via {@code /address/_create} and returns its numeric ID.
     *
     * @param requestInfo standard UPYOG request metadata
     * @param userUuid    UUID of the citizen owning the address
     * @param address     address payload to create
     * @return numeric ID of the created {@code eg_user_address} record
     */
    public Long createAddress(RequestInfo requestInfo, String userUuid, AddressV2 address) {
        if (StringUtils.isBlank(userUuid) || address == null) {
            throw new CustomException(StreetVendingConstants.ADDRESS_CREATION_FAILED,
                    "userUuid and address are required to create an address in egov-user");
        }
        AddressRequest request = AddressRequest.builder()
                .requestInfo(requestInfo)
                .uuid(userUuid)
                .address(address)
                .build();
        String uri = properties.getUserHost() + properties.getUserAddressCreateEndpoint();
        try {
            Object raw = serviceRequestRepository.fetchResult(new StringBuilder(uri), request);
            AddressResponse response = objectMapper.convertValue(raw, AddressResponse.class);
            if (response == null || CollectionUtils.isEmpty(response.getAddress())
                    || response.getAddress().get(0).getId() == null) {
                throw new CustomException(StreetVendingConstants.ADDRESS_CREATION_FAILED,
                        "Failed to create address in egov-user");
            }
            return response.getAddress().get(0).getId();
        } catch (HttpClientErrorException e) {
            if (e.getResponseBodyAsString().contains("DUPLICATE_ADDRESS")) {
                Long existingId = findExistingAddressId(requestInfo, userUuid, address);
                if (existingId != null) {
                    return existingId;
                }
            }
            log.error("Error calling egov-user /address/_create", e);
            throw new CustomException(StreetVendingConstants.ADDRESS_CREATION_FAILED,
                    "Error creating address in egov-user: " + e.getMessage());
        } catch (ServiceCallException e) {
            if (e.getMessage() != null && e.getMessage().contains("DUPLICATE_ADDRESS")) {
                Long existingId = findExistingAddressId(requestInfo, userUuid, address);
                if (existingId != null) {
                    return existingId;
                }
            }
            log.error("Error calling egov-user /address/_create", e);
            throw new CustomException(StreetVendingConstants.ADDRESS_CREATION_FAILED,
                    "Error creating address in egov-user: " + e.getMessage());
        }
    }

    /**
     * Searches active addresses for {@code userUuid} and returns the ID of the matching address.
     *
     * @param requestInfo standard UPYOG request metadata
     * @param userUuid    UUID of the citizen owning the address
     * @param target      address payload to match against
     * @return matching address ID, or {@code null} if not found
     */
    private Long findExistingAddressId(RequestInfo requestInfo, String userUuid, AddressV2 target) {
        String uri = properties.getUserHost() + properties.getUserAddressSearchEndpoint();
        AddressSearchRequest searchRequest = AddressSearchRequest.builder()
                .requestInfo(requestInfo)
                .uuid(userUuid)
                .tenantId(target.getTenantId())
                .status(StreetVendingConstants.STATUS_ACTIVE)
                .build();
        try {
            Object raw = serviceRequestRepository.fetchResult(new StringBuilder(uri), searchRequest);
            AddressResponse response = objectMapper.convertValue(raw, AddressResponse.class);
            if (response != null && !CollectionUtils.isEmpty(response.getAddress())) {
                for (AddressV2 existing : response.getAddress()) {
                    if (existing.getId() != null
                            && Objects.equals(existing.getType(), target.getType())
                            && Objects.equals(existing.getPinCode(), target.getPinCode())) {
                        return existing.getId();
                    }
                }
            }
        } catch (Exception ex) {
            log.warn("Failed to look up existing address for userUuid {}: {}", userUuid, ex.getMessage());
        }
        return null;
    }

    /**
     * Batch-fetches addresses by their numeric IDs from {@code egov-user} {@code /address/_search}.
     *
     * @param requestInfo standard UPYOG request metadata
     * @param addressIds  collection of numeric address IDs
     * @param tenantId    tenant identifier
     * @return map of {@code addressId -> AddressV2}
     */
    public Map<Long, AddressV2> fetchAddressesByIds(RequestInfo requestInfo, Collection<Long> addressIds, String tenantId) {
        if (CollectionUtils.isEmpty(addressIds)) {
            return Collections.emptyMap();
        }
        List<Long> distinctIds = addressIds.stream()
                .filter(Objects::nonNull)
                .distinct()
                .collect(Collectors.toList());
        if (distinctIds.isEmpty()) {
            return Collections.emptyMap();
        }
        Map<Long, AddressV2> result = new LinkedHashMap<>();
        String uri = properties.getUserHost() + properties.getUserAddressSearchEndpoint();
        for (Long id : distinctIds) {
            AddressSearchRequest searchRequest = AddressSearchRequest.builder()
                    .requestInfo(requestInfo)
                    .id(id)
                    .tenantId(tenantId)
                    .build();
            try {
                Object raw = serviceRequestRepository.fetchResult(new StringBuilder(uri), searchRequest);
                AddressResponse response = objectMapper.convertValue(raw, AddressResponse.class);
                if (response != null && !CollectionUtils.isEmpty(response.getAddress())) {
                    AddressV2 addr = response.getAddress().get(0);
                    if (addr != null && addr.getId() != null) {
                        result.put(addr.getId(), addr);
                    }
                }
            } catch (Exception e) {
                log.warn("Failed to fetch address id {} from egov-user: {}", id, e.getMessage());
            }
        }
        return result;
    }

    /**
     * Picks the best matching user from a list of candidates by comparing normalized names.
     *
     * @param candidates list of candidate users returned by {@code egov-user}
     * @param targetName expected user name
     * @return matching {@link User}, or the first candidate if no exact name match is found
     */
    private User pickMatchingUser(List<User> candidates, String targetName) {
        if (CollectionUtils.isEmpty(candidates)) {
            return null;
        }
        if (StringUtils.isNotBlank(targetName)) {
            String normalizedTarget = targetName.trim().toLowerCase();
            for (User candidate : candidates) {
                if (candidate.getName() != null && candidate.getName().trim().toLowerCase().equals(normalizedTarget)) {
                    return candidate;
                }
            }
            throw new CustomException("USER_NAME_MISMATCH",
                    "Existing user found for mobile number but name does not match");
        }
        return candidates.get(0);
    }

    /**
     * Extracts the state-level tenant ID (first segment before {@code .}) for {@code egov-user} calls.
     *
     * @param tenantId full or state-level tenant identifier
     * @return state-level tenant identifier
     */
    private String toStateTenant(String tenantId) {
        if (StringUtils.isBlank(tenantId)) {
            return tenantId;
        }
        int dotIdx = tenantId.indexOf('.');
        return dotIdx > 0 ? tenantId.substring(0, dotIdx) : tenantId;
    }
}
