package org.upyog.tp.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import org.egov.common.contract.request.RequestInfo;
import org.egov.common.contract.request.Role;
import org.egov.tracer.model.CustomException;
import org.egov.tracer.model.ServiceCallException;
import org.springframework.stereotype.Service;
import org.springframework.util.CollectionUtils;
import org.springframework.util.StringUtils;
import org.upyog.tp.config.TreePruningConfiguration;
import org.upyog.tp.constant.TreePruningConstants;
import org.upyog.tp.repository.ServiceRequestRepository;
import org.upyog.tp.util.UserUtil;
import digit.models.coremodels.user.AddressV2;
import org.upyog.tp.web.models.ApplicantDetail;
import org.upyog.tp.web.models.treePruning.TreePruningBookingDetail;
import org.upyog.tp.web.models.user.AddressRequestV2;
import org.upyog.tp.web.models.user.AddressResponseV2;
import digit.models.coremodels.user.AddressV2;
import org.upyog.tp.web.models.user.CreateUserRequest;
import org.upyog.tp.web.models.user.User;
import org.upyog.tp.web.models.user.UserDetailResponse;
import org.upyog.tp.web.models.user.UserSearchRequest;

import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Resolves and validates citizen identity and address references against {@code egov-user}.
 */
@Service
@RequiredArgsConstructor
public class UserIdentityResolutionService {

    private final TreePruningConfiguration config;
    private final ServiceRequestRepository serviceRequestRepository;
    private final UserAddressMapper userAddressMapper;
    private final ObjectMapper objectMapper;

    /**
     * Resolves and authorizes the citizen {@code userUuid} and {@code addressId} for a booking request.
     *
     * @param requestInfo the incoming request info
     * @param detail      the tree pruning booking detail
     */
    public void resolveAndAuthorize(RequestInfo requestInfo, TreePruningBookingDetail detail) {
        if (requestInfo == null || requestInfo.getUserInfo() == null) {
            throw new CustomException(TreePruningConstants.UNAUTHORIZED, "User information is missing in RequestInfo");
        }
        var caller = requestInfo.getUserInfo();
        String tenantId = detail.getTenantId();
        boolean isCitizen = TreePruningConstants.CITIZEN.equalsIgnoreCase(caller.getType());
        boolean isOnBehalfEmployee = !isCitizen && hasOnBehalfRole(caller.getRoles());

        if (!isCitizen && !isOnBehalfEmployee) {
            throw new CustomException(TreePruningConstants.UNAUTHORIZED_ROLE,
                    "Caller is not authorized to create a booking");
        }

        String resolvedUuid = resolveUserUuid(requestInfo, detail, caller.getUuid(), isCitizen, tenantId);
        detail.setApplicantUuid(resolvedUuid);

        if (StringUtils.hasText(detail.getAddressDetailId())) {
            Long addressId;
            try {
                // Reject non-numeric addressDetailId as a business error rather than letting NumberFormatException trigger a 500
                addressId = Long.valueOf(detail.getAddressDetailId().trim());
            } catch (NumberFormatException e) {
                throw new CustomException(TreePruningConstants.INVALID_ADDRESS_ID,
                        "addressDetailId must be a valid numeric ID");
            }
            verifyAddressOwnership(requestInfo, resolvedUuid, addressId, tenantId);
        } else if (detail.getAddress() != null) {
            Long createdAddressId = createAddressForUser(requestInfo, resolvedUuid, detail, tenantId);
            detail.setAddressDetailId(String.valueOf(createdAddressId));
        }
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
        UserSearchRequest searchRequest = UserSearchRequest.builder()
                .requestInfo(requestInfo)
                .mobileNumber(mobileNumber)
                .tenantId(config.getStateLevelTenantId())
                .userType(TreePruningConstants.CITIZEN)
                .build();
        UserDetailResponse response = callUserSearch(searchRequest);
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
     * @return map of user UUID to {@link org.upyog.tp.web.models.user.User}
     */
    public Map<String, User> fetchUsersMap(RequestInfo requestInfo,
                                           Collection<String> uuids) {
        if (CollectionUtils.isEmpty(uuids)) {
            return Collections.emptyMap();
        }
        Set<String> distinctUuids = uuids.stream()
                .filter(StringUtils::hasText)
                .collect(Collectors.toCollection(LinkedHashSet::new));
        if (distinctUuids.isEmpty()) {
            return Collections.emptyMap();
        }
        UserSearchRequest searchRequest = UserSearchRequest.builder()
                .requestInfo(requestInfo)
                .uuid(distinctUuids)
                .tenantId(config.getStateLevelTenantId())
                .build();
        UserDetailResponse response = callUserSearch(searchRequest);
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
     * Batch-fetches raw {@link AddressV2} entries for the given bookings (once per distinct {@code applicantUuid},
     * with an {@code INACTIVE} retry for missing {@code addressDetailId}s) and indexes them by address ID.
     *
     * @param requestInfo the request info
     * @param bookings    the bookings requiring address enrichment
     * @return map of numeric address ID to {@link AddressV2}
     */
    public Map<Long, AddressV2> fetchAddressV2Map(RequestInfo requestInfo,
                                                  Collection<TreePruningBookingDetail> bookings) {
        if (CollectionUtils.isEmpty(bookings)) {
            return Collections.emptyMap();
        }
        Map<String, String> tenantByUser = new LinkedHashMap<>();
        Map<String, Set<Long>> neededIdsByUser = new LinkedHashMap<>();
        for (TreePruningBookingDetail booking : bookings) {
            if (booking == null || !StringUtils.hasText(booking.getApplicantUuid())
                    || !StringUtils.hasText(booking.getAddressDetailId())) {
                continue;
            }
            Long addrId;
            try {
                addrId = Long.valueOf(booking.getAddressDetailId());
            } catch (NumberFormatException ignored) {
                continue;
            }
            tenantByUser.putIfAbsent(booking.getApplicantUuid(), booking.getTenantId());
            neededIdsByUser.computeIfAbsent(booking.getApplicantUuid(), k -> new LinkedHashSet<>()).add(addrId);
        }

        Map<Long, AddressV2> result = new LinkedHashMap<>();
        for (Map.Entry<String, Set<Long>> entry : neededIdsByUser.entrySet()) {
            String userUuid = entry.getKey();
            String tenantId = tenantByUser.get(userUuid);
            Set<Long> neededIds = entry.getValue();

            List<AddressV2> activeAddresses = searchAddresses(requestInfo, userUuid, tenantId);
            indexMatchingAddressV2(activeAddresses, neededIds, result);

            boolean hasMissing = neededIds.stream().anyMatch(id -> !result.containsKey(id));
            if (hasMissing) {
                List<AddressV2> inactiveAddresses = searchAddresses(
                        requestInfo, userUuid, tenantId, TreePruningConstants.STATUS_INACTIVE);
                indexMatchingAddressV2(inactiveAddresses, neededIds, result);
            }
        }
        return result;
    }

    /**
     * Converts an {@link AddressV2} to a Tree Pruning {@link AddressV2}.
     *
     * @param addressV2 the egov-user address
     * @return the mapped {@link AddressV2}, or {@code null} if input is {@code null}
     */
    public AddressV2 toAddress(AddressV2 addressV2) {
        return userAddressMapper.toAddress(addressV2);
    }

    private void indexMatchingAddressV2(List<AddressV2> addresses, Set<Long> neededIds, Map<Long, AddressV2> target) {
        if (CollectionUtils.isEmpty(addresses)) {
            return;
        }
        for (AddressV2 addr : addresses) {
            if (addr != null && addr.getId() != null && neededIds.contains(addr.getId())) {
                target.putIfAbsent(addr.getId(), addr);
            }
        }
    }

    /**
     * Fetches an address by ID for a given user UUID from {@code egov-user}, retrying with
     * {@code INACTIVE} status when not found in active addresses.
     *
     * @param requestInfo the request info
     * @param userUuid    the user UUID
     * @param addressId   the address ID
     * @param tenantId    the tenant ID
     * @return the mapped {@link AddressV2}, or {@code null} if not found
     */
    public AddressV2 fetchAddressById(RequestInfo requestInfo, String userUuid, Long addressId, String tenantId) {
        if (!StringUtils.hasText(userUuid) || addressId == null) {
            return null;
        }
        Optional<AddressV2> activeMatch = searchAddresses(requestInfo, userUuid, tenantId).stream()
                .filter(a -> Objects.equals(a.getId(), addressId))
                .findFirst()
                .map(userAddressMapper::toAddress);
        if (activeMatch.isPresent()) {
            return activeMatch.get();
        }
        return searchAddresses(requestInfo, userUuid, tenantId, TreePruningConstants.STATUS_INACTIVE).stream()
                .filter(a -> Objects.equals(a.getId(), addressId))
                .findFirst()
                .map(userAddressMapper::toAddress)
                .orElse(null);
    }

    private String resolveUserUuid(RequestInfo requestInfo, TreePruningBookingDetail detail, String callerUuid,
                                   boolean isCitizen, String tenantId) {
        String requestedUuid = detail.getApplicantUuid();
        if (isCitizen) {
            // Fail closed when the citizen caller's UUID is blank instead of propagating an empty applicantUuid
            if (!StringUtils.hasText(callerUuid)) {
                throw new CustomException(TreePruningConstants.INVALID_USER_UUID,
                        "Citizen user UUID is missing");
            }
            if (StringUtils.hasText(requestedUuid) && !requestedUuid.equals(callerUuid)) {
                throw new CustomException(TreePruningConstants.UNAUTHORIZED_USER_UUID,
                        "Citizen cannot create booking for another userUuid");
            }
            return callerUuid;
        }

        if (StringUtils.hasText(requestedUuid)) {
            verifyUserExists(requestInfo, requestedUuid, tenantId);
            return requestedUuid;
        }

        ApplicantDetail applicant = detail.getApplicantDetail();
        if (applicant == null || !StringUtils.hasText(applicant.getMobileNumber())) {
            throw new CustomException(TreePruningConstants.INVALID_APPLICANT,
                    "Either userUuid or applicantDetail with mobileNumber is required");
        }

        List<String> existingUuids = searchUserUuidsByMobile(requestInfo, applicant.getMobileNumber(), tenantId);
        if (!existingUuids.isEmpty()) {
            return existingUuids.get(0);
        }

        return createCitizenUser(requestInfo, applicant, tenantId);
    }

    private boolean hasOnBehalfRole(List<Role> roles) {
        if (CollectionUtils.isEmpty(roles) || CollectionUtils.isEmpty(config.getOnBehalfRoles())) {
            return false;
        }
        return roles.stream()
                .map(Role::getCode)
                .filter(StringUtils::hasText)
                .anyMatch(code -> config.getOnBehalfRoles().contains(code));
    }

    private void verifyUserExists(RequestInfo requestInfo, String userUuid, String tenantId) {
        UserSearchRequest searchRequest = UserSearchRequest.builder()
                .requestInfo(requestInfo)
                .uuid(Collections.singleton(userUuid))
                .tenantId(config.getStateLevelTenantId())
                .build();
        UserDetailResponse response = callUserSearch(searchRequest);
        if (response == null || CollectionUtils.isEmpty(response.getUser())) {
            throw new CustomException(TreePruningConstants.INVALID_USER_UUID,
                    "User not found for the supplied userUuid");
        }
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
        // Citizen accounts in egov-user are state-level so subsequent mobile/UUID searches find them consistently
        String stateTenantId = StringUtils.hasText(config.getStateLevelTenantId())
                ? config.getStateLevelTenantId()
                : UserUtil.getStateLevelTenant(tenantId);
        User userToCreate = new User();
        userToCreate.setUserName(applicant.getMobileNumber());
        userToCreate.setName(applicant.getName());
        userToCreate.setMobileNumber(applicant.getMobileNumber());
        userToCreate.setEmailId(applicant.getEmailId());
        userToCreate.setTenantId(stateTenantId);
        userToCreate.setType(TreePruningConstants.CITIZEN);
        userToCreate.setActive(true);
        userToCreate.setRoles(Collections.singletonList(
                Role.builder().code(TreePruningConstants.CITIZEN).tenantId(stateTenantId).build()));

        CreateUserRequest createRequest = CreateUserRequest.builder()
                .requestInfo(requestInfo)
                .user(userToCreate)
                .build();

        StringBuilder uri = new StringBuilder(config.getUserHost()).append(config.getUserCreateEndpointV2());
        Object response = serviceRequestRepository.fetchResult(uri, createRequest);
        UserDetailResponse userResponse = objectMapper.convertValue(response, UserDetailResponse.class);
        if (userResponse == null || CollectionUtils.isEmpty(userResponse.getUser())
                || !StringUtils.hasText(userResponse.getUser().get(0).getUuid())) {
            throw new CustomException(TreePruningConstants.USER_CREATE_ERROR,
                    "Failed to create citizen user in egov-user");
        }
        return userResponse.getUser().get(0).getUuid();
    }

    private void verifyAddressOwnership(RequestInfo requestInfo, String userUuid, Long addressId, String tenantId) {
        List<AddressV2> addresses = searchAddresses(requestInfo, userUuid, tenantId);
        Optional<AddressV2> match = addresses.stream()
                .filter(a -> Objects.equals(a.getId(), addressId))
                .findFirst();
        if (match.isEmpty()) {
            throw new CustomException(TreePruningConstants.INVALID_ADDRESS_ID,
                    "Supplied addressDetailId does not belong to the applicant");
        }
    }

    /**
     * Creates a new address in {@code egov-user} for the given user UUID and returns the generated address ID.
     *
     * @param requestInfo the request info
     * @param userUuid    the target user UUID
     * @param detail      booking detail containing address and optional coordinates
     * @param tenantId    the tenant ID
     * @return the created address ID
     */
    public Long createAddressForUser(RequestInfo requestInfo, String userUuid,
                                     TreePruningBookingDetail detail, String tenantId) {
        // Do not copy booking lat/long onto AddressV2; tree-site coordinates belong to the booking, not the citizen's profile address
        AddressV2 addressV2 = userAddressMapper.toAddressV2(detail.getAddress(), tenantId);
        AddressRequestV2 addressRequest = AddressRequestV2.builder()
                .requestInfo(requestInfo)
                .userUuid(userUuid)
                .uuid(userUuid)
                .address(addressV2)
                .build();

        StringBuilder uri = new StringBuilder(config.getUserHost()).append(config.getUserCreateAddressEndpointV2());
        try {
            Object response = serviceRequestRepository.fetchResult(uri, addressRequest);
            AddressResponseV2 addressResponse = objectMapper.convertValue(response, AddressResponseV2.class);
            if (addressResponse == null || CollectionUtils.isEmpty(addressResponse.getAddress())
                    || addressResponse.getAddress().get(0).getId() == null) {
                throw new CustomException(TreePruningConstants.ADDRESS_CREATE_ERROR,
                        "Failed to create address in egov-user");
            }
            return addressResponse.getAddress().get(0).getId();
        } catch (ServiceCallException ex) {
            // Reuse existing egov-user address ID when address creation reports DUPLICATE_ADDRESS
            if (isDuplicateAddressException(ex)) {
                return findExistingAddressId(requestInfo, userUuid, addressV2, tenantId);
            }
            throw ex;
        }
    }

    /**
     * Checks whether a {@link ServiceCallException} from {@code egov-user} indicates {@code DUPLICATE_ADDRESS}.
     */
    private boolean isDuplicateAddressException(ServiceCallException ex) {
        return (ex.getError() != null && ex.getError().contains(TreePruningConstants.DUPLICATE_ADDRESS))
                || (ex.getMessage() != null && ex.getMessage().contains(TreePruningConstants.DUPLICATE_ADDRESS));
    }

    /**
     * Searches existing addresses for the user and returns the matching (or first) address ID on duplicate creation.
     */
    private Long findExistingAddressId(RequestInfo requestInfo, String userUuid, AddressV2 target, String tenantId) {
        List<AddressV2> existing = searchAddresses(requestInfo, userUuid, tenantId);
        if (!CollectionUtils.isEmpty(existing)) {
            for (AddressV2 candidate : existing) {
                if (candidate != null && candidate.getId() != null && addressMatches(target, candidate)) {
                    return candidate.getId();
                }
            }
            if (existing.get(0) != null && existing.get(0).getId() != null) {
                return existing.get(0).getId();
            }
        }
        throw new CustomException(TreePruningConstants.ADDRESS_CREATE_ERROR,
                "Duplicate address reported by egov-user but no matching address found");
    }

    /**
     * Returns true when key address fields of a candidate {@link AddressV2} match the target payload.
     */
    private boolean addressMatches(AddressV2 target, AddressV2 candidate) {
        return Objects.equals(target.getHouseNumber(), candidate.getHouseNumber())
                && Objects.equals(target.getStreetName(), candidate.getStreetName())
                && Objects.equals(target.getAddress(), candidate.getAddress())
                && Objects.equals(target.getLocality(), candidate.getLocality())
                && Objects.equals(target.getPinCode(), candidate.getPinCode())
                && Objects.equals(target.getCity(), candidate.getCity());
    }

    /**
     * Searches active addresses for a user in {@code egov-user}.
     *
     * @param requestInfo the request info
     * @param userUuid    the user UUID
     * @param tenantId    the tenant ID
     * @return list of matching {@link AddressV2} entries
     */
    public List<AddressV2> searchAddresses(RequestInfo requestInfo, String userUuid, String tenantId) {
        return searchAddresses(requestInfo, userUuid, tenantId, null);
    }

    /**
     * Searches addresses for a user in {@code egov-user}, optionally filtering by address status (e.g. {@code INACTIVE}).
     *
     * @param requestInfo the request info
     * @param userUuid    the user UUID
     * @param tenantId    the tenant ID
     * @param status      optional address status filter
     * @return list of matching {@link AddressV2} entries
     */
    public List<AddressV2> searchAddresses(RequestInfo requestInfo, String userUuid, String tenantId, String status) {
        Map<String, Object> requestBody = new LinkedHashMap<>();
        requestBody.put("RequestInfo", requestInfo);
        requestBody.put("userUuid", userUuid);
        requestBody.put("uuid", userUuid);
        requestBody.put("tenantId", tenantId);
        if (StringUtils.hasText(status)) {
            requestBody.put("status", status);
        }

        StringBuilder uri = new StringBuilder(config.getUserHost()).append(config.getUserSearchAddressEndpointV2());
        Object response = serviceRequestRepository.fetchResult(uri, requestBody);
        if (response == null) {
            return Collections.emptyList();
        }
        AddressResponseV2 addressResponse = objectMapper.convertValue(response, AddressResponseV2.class);
        return addressResponse != null && addressResponse.getAddress() != null
                ? addressResponse.getAddress()
                : Collections.emptyList();
    }

    private UserDetailResponse callUserSearch(UserSearchRequest searchRequest) {
        StringBuilder uri = new StringBuilder(config.getUserHost())
                .append(config.getUserSearchEndpoint());
        Object response = serviceRequestRepository.fetchResult(uri, searchRequest);
        return response != null ? objectMapper.convertValue(response, UserDetailResponse.class) : null;
    }
}
