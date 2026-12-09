package org.upyog.chb.user.service;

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
import org.upyog.chb.config.CommunityHallBookingConfiguration;
import org.upyog.chb.constants.CommunityHallBookingConstants;
import org.upyog.chb.repository.ServiceRequestRepository;
import org.upyog.chb.user.model.AddressRequest;
import org.upyog.chb.user.model.AddressResponse;
import org.upyog.chb.user.model.AddressSearchRequest;
import org.upyog.chb.user.model.AddressV2;
import org.upyog.chb.util.UserUtil;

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
 * Resolves a citizen and a personal address in egov-user before a community hall booking is stored.
 * A mobile-number match is reused only when the normalized name and the state tenant also match.
 */
@Service
@Slf4j
public class UserIdentityResolutionService {

    private final ServiceRequestRepository serviceRequestRepository;
    private final UserUtil userUtil;
    private final ObjectMapper objectMapper;
    private final CommunityHallBookingConfiguration properties;

    /**
     * @param serviceRequestRepository HTTP client used for address calls
     * @param userUtil                 existing egov-user search/create helper
     * @param objectMapper             mapper for address responses
     * @param properties               hosts and paths for egov-user
     */
    public UserIdentityResolutionService(ServiceRequestRepository serviceRequestRepository,
                                         UserUtil userUtil,
                                         ObjectMapper objectMapper,
                                         CommunityHallBookingConfiguration properties) {
        this.serviceRequestRepository = serviceRequestRepository;
        this.userUtil = userUtil;
        this.objectMapper = objectMapper;
        this.properties = properties;
    }

    /**
     * Searches egov-user by mobile number and state tenant. Reuses the user only when the
     * normalized name matches. A name or tenant mismatch is a business error and does not create
     * a second user. A client-supplied {@code existingUserUuid} is accepted only when it is the
     * uuid that was just resolved.
     *
     * @param requestInfo      caller context
     * @param existingUserUuid uuid sent by the client, if any
     * @param userInput        name, mobile and email from the booking
     * @param addressInput     optional address included on user create
     * @param tenantId         booking tenant (city or state)
     * @param autoCreateFlag   when true, creates the citizen if the mobile is new
     * @return resolved egov-user uuid
     */
    @SuppressWarnings("unchecked")
    public String resolveOrCreateUserUuid(RequestInfo requestInfo,
                                          String existingUserUuid,
                                          User userInput,
                                          AddressV2 addressInput,
                                          String tenantId,
                                          boolean autoCreateFlag) {
        if (userInput == null || StringUtils.isBlank(userInput.getMobileNumber()) || StringUtils.isBlank(tenantId)) {
            throw new CustomException(CommunityHallBookingConstants.USER_UUID_REQUIRED,
                    CommunityHallBookingConstants.USER_UUID_REQUIRED_MESSAGE);
        }

        String stateTenantId = toStateTenant(tenantId);
        List<User> matched = searchUsers(requestInfo, stateTenantId, userInput.getMobileNumber(), null, null);
        String resolvedUuid;
        if (!CollectionUtils.isEmpty(matched)) {
            User existing = pickMatchingUser(matched, userInput.getName(), stateTenantId);
            if (existing == null || StringUtils.isBlank(existing.getUuid())) {
                throw new CustomException(CommunityHallBookingConstants.USER_CREATE_FAILED,
                        CommunityHallBookingConstants.USER_CREATE_FAILED_MESSAGE);
            }
            resolvedUuid = existing.getUuid();
        } else if (!autoCreateFlag) {
            throw new CustomException(CommunityHallBookingConstants.USER_UUID_REQUIRED,
                    CommunityHallBookingConstants.USER_UUID_REQUIRED_MESSAGE);
        } else {
            resolvedUuid = createUser(requestInfo, userInput, addressInput, tenantId, stateTenantId);
        }

        if (StringUtils.isNotBlank(existingUserUuid) && !existingUserUuid.trim().equals(resolvedUuid)) {
            throw new CustomException(CommunityHallBookingConstants.INVALID_USER_UUID,
                    CommunityHallBookingConstants.INVALID_USER_UUID_MESSAGE);
        }
        return resolvedUuid;
    }

    /**
     * Reuses {@code existingAddressId} after checking it belongs to {@code userUuid}, or creates
     * the address in egov-user.
     *
     * @param requestInfo       caller context
     * @param existingAddressId address id sent by the client, if any
     * @param userUuid          citizen the address must belong to
     * @param addressInput      personal address from the booking
     * @param tenantId          booking tenant
     * @param autoCreateFlag    when true, creates the address if no id was supplied
     * @return egov-user address id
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
            throw new CustomException(CommunityHallBookingConstants.ADDRESS_ID_REQUIRED,
                    CommunityHallBookingConstants.ADDRESS_ID_REQUIRED_MESSAGE);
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
            throw new CustomException(CommunityHallBookingConstants.ADDRESS_CREATE_FAILED,
                    CommunityHallBookingConstants.ADDRESS_CREATE_FAILED_MESSAGE);
        }
        return response.getAddress().get(0).getId();
    }

    /**
     * Resolves a mobile number to citizen uuids for booking search. One egov-user call.
     *
     * @param requestInfo  caller context
     * @param tenantId     booking tenant; narrowed to the state tenant before search
     * @param mobileNumber plaintext mobile number
     * @param name         optional name filter
     * @return distinct uuids, possibly empty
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
     * Loads every requested citizen in a single {@code /user/_search} call.
     *
     * @param requestInfo caller context
     * @param uuids       citizen uuids from the current page
     * @return users keyed by uuid
     */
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
                .filter(user -> StringUtils.isNotBlank(user.getUuid()))
                .collect(Collectors.toMap(User::getUuid, Function.identity(), (left, right) -> left, LinkedHashMap::new));
    }

    /**
     * Loads active addresses for each distinct citizen and indexes them by address id.
     * One {@code /address/_search} call per distinct citizen, not per booking row.
     *
     * @param requestInfo caller context
     * @param userUuids   distinct citizen uuids on the page
     * @return addresses keyed by id
     */
    public Map<Long, AddressV2> fetchAddressesMap(RequestInfo requestInfo, List<String> userUuids) {
        Map<Long, AddressV2> addressesMap = new LinkedHashMap<>();
        if (CollectionUtils.isEmpty(userUuids)) {
            return addressesMap;
        }
        StringBuilder uri = new StringBuilder(properties.getUserHost()).append(properties.getAddressSearchEndpoint());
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

    private String createUser(RequestInfo requestInfo,
                              User userInput,
                              AddressV2 addressInput,
                              String tenantId,
                              String stateTenantId) {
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
            throw new CustomException(CommunityHallBookingConstants.USER_CREATE_FAILED,
                    CommunityHallBookingConstants.USER_CREATE_FAILED_MESSAGE);
        }
        return response.getUser().get(0).getUuid();
    }

    private void verifyAddressOwnership(RequestInfo requestInfo, String userUuid, String tenantId, Long addressId) {
        if (StringUtils.isBlank(userUuid)) {
            throw new CustomException(CommunityHallBookingConstants.INVALID_ADDRESS_ID,
                    CommunityHallBookingConstants.INVALID_ADDRESS_ID_MESSAGE);
        }
        StringBuilder uri = new StringBuilder(properties.getUserHost()).append(properties.getAddressSearchEndpoint());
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
            throw new CustomException(CommunityHallBookingConstants.INVALID_ADDRESS_ID,
                    CommunityHallBookingConstants.INVALID_ADDRESS_ID_MESSAGE);
        }
    }

    private Long findExistingAddressId(RequestInfo requestInfo, String userUuid, String tenantId, AddressV2 addressInput) {
        StringBuilder uri = new StringBuilder(properties.getUserHost()).append(properties.getAddressSearchEndpoint());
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
        searchRequest.setUserType(CommunityHallBookingConstants.CITIZEN);
        if (!CollectionUtils.isEmpty(uuids)) {
            searchRequest.setUuid(new ArrayList<>(uuids));
        }

        StringBuilder uri = new StringBuilder(properties.getUserHost()).append(properties.getUserSearchEndpoint());
        UserDetailResponse response = userUtil.userCall(searchRequest, uri);
        return response != null && response.getUser() != null ? response.getUser() : Collections.emptyList();
    }

    /**
     * Mobile number alone is not enough. The normalized name and the state tenant must match.
     * A mismatch is not merged and is not turned into a second user.
     */
    private User pickMatchingUser(List<User> candidates, String requestedName, String stateTenantId) {
        if (StringUtils.isBlank(requestedName)) {
            log.warn("Citizen mobile matched an existing user but the request has no name; refusing to reuse");
            throw new CustomException(CommunityHallBookingConstants.USER_IDENTITY_CONFLICT,
                    CommunityHallBookingConstants.USER_IDENTITY_CONFLICT_MESSAGE);
        }
        String normalizedTarget = normalizeName(requestedName);
        for (User candidate : candidates) {
            if (!Objects.equals(normalizedTarget, normalizeName(candidate.getName()))) {
                continue;
            }
            if (!tenantMatches(candidate.getTenantId(), stateTenantId)) {
                log.warn("Citizen name matched but tenant did not; refusing to reuse userUuid={}", candidate.getUuid());
                throw new CustomException(CommunityHallBookingConstants.USER_TENANT_MISMATCH,
                        CommunityHallBookingConstants.USER_TENANT_MISMATCH_MESSAGE);
            }
            return candidate;
        }
        log.warn("Citizen mobile matched an existing user whose name did not; refusing to reuse or create");
        throw new CustomException(CommunityHallBookingConstants.USER_IDENTITY_CONFLICT,
                CommunityHallBookingConstants.USER_IDENTITY_CONFLICT_MESSAGE);
    }

    private boolean tenantMatches(String userTenantId, String stateTenantId) {
        if (StringUtils.isBlank(userTenantId)) {
            return true;
        }
        if (StringUtils.isBlank(stateTenantId)) {
            return false;
        }
        return userTenantId.equals(stateTenantId) || userTenantId.startsWith(stateTenantId + ".");
    }

    private String normalizeName(String name) {
        if (name == null) {
            return "";
        }
        return name.trim().toLowerCase().replaceAll("\\s+", " ");
    }

    private String toStateTenant(String tenantId) {
        if (StringUtils.isBlank(tenantId)) {
            return null;
        }
        return tenantId.split("\\.")[0];
    }
}
