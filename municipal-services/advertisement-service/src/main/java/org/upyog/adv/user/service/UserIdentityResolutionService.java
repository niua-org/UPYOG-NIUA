package org.upyog.adv.user.service;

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
import org.upyog.adv.config.BookingConfiguration;
import org.upyog.adv.constants.BookingConstants;
import org.upyog.adv.repository.ServiceRequestRepository;
import org.upyog.adv.user.model.AddressRequest;
import org.upyog.adv.user.model.AddressResponse;
import org.upyog.adv.user.model.AddressSearchRequest;
import digit.models.coremodels.user.AddressV2;
import org.upyog.adv.util.UserUtil;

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
 * and addresses via {@code egov-user}. Designed to be copy-pasted across services
 * with no module-specific dependencies.
 */
@Service
@Slf4j
public class UserIdentityResolutionService {

    private final ServiceRequestRepository serviceRequestRepository;
    private final UserUtil userUtil;
    private final ObjectMapper objectMapper;
    private final BookingConfiguration properties;

    /**
     * Constructs {@link UserIdentityResolutionService} with required HTTP, mapping, and config dependencies.
     *
     * @param serviceRequestRepository HTTP client repository for {@code egov-user} calls
     * @param userUtil                 utility for {@code egov-user} user search/create and date parsing
     * @param objectMapper             JSON mapper for converting address responses
     * @param properties               service configuration holding {@code egov-user} endpoints
     */
    public UserIdentityResolutionService(ServiceRequestRepository serviceRequestRepository,
                                         UserUtil userUtil,
                                         ObjectMapper objectMapper,
                                         BookingConfiguration properties) {
        this.serviceRequestRepository = serviceRequestRepository;
        this.userUtil = userUtil;
        this.objectMapper = objectMapper;
        this.properties = properties;
    }

    /**
     * Resolves an existing {@code userUuid} or, when {@code autoCreateFlag} is {@code true}
     * and user details are provided, searches by mobile and creates via {@code _createnovalidate}
     * if not found.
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
     * and user details are provided, searches by mobile and creates via {@code v2/_create}
     * (including {@code correspondenceAddress} when {@code addressInput} is provided).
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
            throw new CustomException(BookingConstants.USER_UUID_REQUIRED,
                    "userUuid is required when autoCreateUser is disabled or user details are missing");
        }

        String stateTenantId = toStateTenant(tenantId);
        List<User> matched = searchUsers(requestInfo, stateTenantId, userInput.getMobileNumber(), null, null);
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
            userMap.put("addresses", List.of(addressInput));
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
            throw new CustomException(BookingConstants.USER_CREATE_FAILED, "Failed to create citizen user in egov-user");
        }
        return response.getUser().get(0).getUuid();
    }

    /**
     * Resolves an existing {@code addressId} or, when {@code autoCreateFlag} is {@code true}
     * and address details are provided, creates the address via {@code /address/_create}.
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
            throw new CustomException(BookingConstants.ADDRESS_ID_REQUIRED,
                    "addressId is required when autoCreateAddress is disabled or address details are missing");
        }

        if (StringUtils.isBlank(addressInput.getTenantId())) {
            addressInput.setTenantId(tenantId);
        }
        if (StringUtils.isBlank(addressInput.getUuid())) {
            addressInput.setUuid(userUuid);
        }

        StringBuilder uri = new StringBuilder(properties.getUserHost())
                .append(properties.getAddressCreateEndpoint());
        AddressRequest request = AddressRequest.builder()
                .requestInfo(requestInfo)
                .uuid(userUuid)
                .address(addressInput)
                .build();

        Object raw;
        try {
            raw = serviceRequestRepository.fetchResult(uri, request);
        } catch (ServiceCallException ex) {
            if (ex.getError() != null && ex.getError().contains("DUPLICATE_ADDRESS")) {
                Long existingId = findExistingAddressId(requestInfo, userUuid, addressInput.getTenantId(), addressInput);
                if (existingId != null) {
                    return existingId;
                }
            }
            throw ex;
        } catch (HttpClientErrorException ex) {
            if (ex.getResponseBodyAsString().contains("DUPLICATE_ADDRESS")) {
                Long existingId = findExistingAddressId(requestInfo, userUuid, addressInput.getTenantId(), addressInput);
                if (existingId != null) {
                    return existingId;
                }
            }
            throw ex;
        }
        AddressResponse response = objectMapper.convertValue(raw, AddressResponse.class);
        if (response == null || CollectionUtils.isEmpty(response.getAddress())
                || response.getAddress().get(0).getId() == null) {
            throw new CustomException(BookingConstants.ADDRESS_CREATE_FAILED, "Failed to create address in egov-user");
        }
        return response.getAddress().get(0).getId();
    }

    private void verifyAddressOwnership(RequestInfo requestInfo,
                                        String userUuid,
                                        String tenantId,
                                        Long addressId) {
        if (StringUtils.isBlank(userUuid)) {
            return;
        }
        StringBuilder uri = new StringBuilder(properties.getUserHost())
                .append(properties.getAddressSearchEndpoint());
        AddressSearchRequest searchRequest = AddressSearchRequest.builder()
                .requestInfo(requestInfo)
                .uuid(userUuid)
                .tenantId(tenantId)
                .build();
        Object raw = serviceRequestRepository.fetchResult(uri, searchRequest);
        AddressResponse response = raw != null ? objectMapper.convertValue(raw, AddressResponse.class) : null;
        boolean owned = response != null && !CollectionUtils.isEmpty(response.getAddress())
                && response.getAddress().stream().anyMatch(addr -> addressId.equals(addr.getId()));
        if (!owned) {
            throw new CustomException(BookingConstants.INVALID_ADDRESS_ID,
                    "addressId does not belong to the resolved user");
        }
    }

    /**
     * Looks up an existing active address for {@code userUuid} when {@code /address/_create}
     * reports {@code DUPLICATE_ADDRESS}.
     */
    private Long findExistingAddressId(RequestInfo requestInfo,
                                       String userUuid,
                                       String tenantId,
                                       AddressV2 addressInput) {
        StringBuilder uri = new StringBuilder(properties.getUserHost())
                .append(properties.getAddressSearchEndpoint());
        AddressSearchRequest searchRequest = AddressSearchRequest.builder()
                .requestInfo(requestInfo)
                .uuid(userUuid)
                .tenantId(tenantId)
                .build();
        Object raw = serviceRequestRepository.fetchResult(uri, searchRequest);
        if (raw == null) {
            return null;
        }
        AddressResponse response = objectMapper.convertValue(raw, AddressResponse.class);
        if (response == null || CollectionUtils.isEmpty(response.getAddress())) {
            return null;
        }
        for (AddressV2 existing : response.getAddress()) {
            if (existing.getId() != null
                    && StringUtils.equalsIgnoreCase(StringUtils.trimToEmpty(existing.getAddress()),
                            StringUtils.trimToEmpty(addressInput.getAddress()))
                    && StringUtils.equalsIgnoreCase(StringUtils.trimToEmpty(existing.getCity()),
                            StringUtils.trimToEmpty(addressInput.getCity()))
                    && StringUtils.equalsIgnoreCase(StringUtils.trimToEmpty(existing.getPinCode()),
                            StringUtils.trimToEmpty(addressInput.getPinCode()))) {
                return existing.getId();
            }
        }
        return null;
    }

    /**
     * Pre-resolves {@code mobileNumber} and/or {@code name} search filters into matching user UUIDs.
     */
    public List<String> searchUserUuids(RequestInfo requestInfo,
                                        String tenantId,
                                        String mobileNumber,
                                        String name) {
        if (StringUtils.isBlank(mobileNumber) && StringUtils.isBlank(name)) {
            return Collections.emptyList();
        }
        List<User> users = searchUsers(requestInfo, toStateTenant(tenantId), mobileNumber, name, null);
        if (CollectionUtils.isEmpty(users)) {
            return Collections.emptyList();
        }
        return users.stream()
                .map(User::getUuid)
                .filter(StringUtils::isNotBlank)
                .distinct()
                .collect(Collectors.toList());
    }

    /**
     * Batch-fetches users by UUID in a single {@code /user/_search} call.
     */
    // Batch-fetches users in a single /user/_search call to avoid N+1 HTTP calls
    public Map<String, User> fetchUsersMap(RequestInfo requestInfo, Collection<String> uuids) {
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
        List<User> users = searchUsers(requestInfo, null, null, null, distinctUuids);
        if (CollectionUtils.isEmpty(users)) {
            return Collections.emptyMap();
        }
        return users.stream()
                .filter(u -> StringUtils.isNotBlank(u.getUuid()))
                .collect(Collectors.toMap(User::getUuid, Function.identity(), (a, b) -> a, LinkedHashMap::new));
    }

    /**
     * Fetches a single address by its numeric ID via {@code /address/_search}.
     */
    public AddressV2 fetchAddressById(RequestInfo requestInfo, Long addressId) {
        if (addressId == null) {
            return null;
        }
        StringBuilder uri = new StringBuilder(properties.getUserHost())
                .append(properties.getAddressSearchEndpoint());
        AddressSearchRequest request = AddressSearchRequest.builder()
                .requestInfo(requestInfo)
                .id(addressId)
                .build();
        Object raw = serviceRequestRepository.fetchResult(uri, request);
        AddressResponse response = raw != null ? objectMapper.convertValue(raw, AddressResponse.class) : null;
        if (response == null || CollectionUtils.isEmpty(response.getAddress())) {
            AddressSearchRequest inactiveRequest = AddressSearchRequest.builder()
                    .requestInfo(requestInfo)
                    .id(addressId)
                    .status("INACTIVE")
                    .build();
            Object inactiveRaw = serviceRequestRepository.fetchResult(uri, inactiveRequest);
            response = inactiveRaw != null ? objectMapper.convertValue(inactiveRaw, AddressResponse.class) : null;
        }
        if (response == null || CollectionUtils.isEmpty(response.getAddress())) {
            return null;
        }
        return response.getAddress().get(0);
    }

    /**
     * Fetches addresses for all distinct {@code userUuids} (including inactive SCD Type 2 versions)
     * and indexes them by {@code addressId}.
     */
    public Map<Long, AddressV2> fetchAddressesMap(RequestInfo requestInfo, List<String> userUuids) {
        Map<Long, AddressV2> addressesMap = new LinkedHashMap<>();
        if (CollectionUtils.isEmpty(userUuids)) {
            return addressesMap;
        }
        StringBuilder uri = new StringBuilder(properties.getUserHost())
                .append(properties.getAddressSearchEndpoint());
        for (String userUuid : userUuids) {
            if (StringUtils.isBlank(userUuid)) {
                continue;
            }
            AddressSearchRequest request = AddressSearchRequest.builder()
                    .requestInfo(requestInfo)
                    .uuid(userUuid)
                    .build();
            Object raw = serviceRequestRepository.fetchResult(uri, request);
            if (raw == null) {
                continue;
            }
            AddressResponse response = objectMapper.convertValue(raw, AddressResponse.class);
            if (response != null && !CollectionUtils.isEmpty(response.getAddress())) {
                for (AddressV2 addr : response.getAddress()) {
                    if (addr != null && addr.getId() != null) {
                        addressesMap.putIfAbsent(addr.getId(), addr);
                    }
                }
            }
        }
        return addressesMap;
    }

    /**
     * Executes a {@code POST /user/_search} call against {@code egov-user} for the given criteria.
     */
    private List<User> searchUsers(RequestInfo requestInfo,
                                   String tenantId,
                                   String mobileNumber,
                                   String name,
                                   List<String> uuids) {
        UserSearchRequest searchRequest = new UserSearchRequest();
        searchRequest.setRequestInfo(requestInfo);
        searchRequest.setTenantId(tenantId);
        searchRequest.setMobileNumber(StringUtils.trimToNull(mobileNumber));
        searchRequest.setName(StringUtils.trimToNull(name));
        searchRequest.setUserType(BookingConstants.CITIZEN);
        if (!CollectionUtils.isEmpty(uuids)) {
            searchRequest.setUuid(new ArrayList<>(uuids));
        }

        StringBuilder uri = new StringBuilder(properties.getUserHost())
                .append(properties.getUserSearchEndpoint());
        UserDetailResponse response = userUtil.userCall(searchRequest, uri);
        return response != null && response.getUser() != null ? response.getUser() : Collections.emptyList();
    }

    /**
     * Selects the best matching user from mobile-search candidates using normalized name comparison.
     *
     * <p>Mobile number is treated as the primary citizen identity in {@code egov-user}; if no
     * candidate name matches {@code requestedName}, this method logs the mismatch and falls back
     * to the first candidate on that mobile number.
     */
    private User pickMatchingUser(List<User> candidates, String requestedName) {
        if (StringUtils.isBlank(requestedName)) {
            return candidates.get(0);
        }
        String normalizedTarget = normalizeName(requestedName);
        for (User candidate : candidates) {
            if (Objects.equals(normalizedTarget, normalizeName(candidate.getName()))) {
                return candidate;
            }
        }
        User fallback = candidates.get(0);
        log.warn("No candidate name matched requested user; falling back to existing userUuid={} on mobile",
                fallback.getUuid());
        return fallback;
    }

    /**
     * Normalizes a person's name (trim, lowercase, collapse whitespace) for comparison.
     */
    private String normalizeName(String name) {
        if (name == null) {
            return "";
        }
        return name.trim().toLowerCase().replaceAll("\\s+", " ");
    }

    /**
     * Extracts the state-level tenant ID (e.g. {@code "pg"} from {@code "pg.citya"}) for {@code egov-user}.
     */
    private String toStateTenant(String tenantId) {
        if (StringUtils.isBlank(tenantId)) {
            return null;
        }
        return tenantId.split("\\.")[0];
    }
}
