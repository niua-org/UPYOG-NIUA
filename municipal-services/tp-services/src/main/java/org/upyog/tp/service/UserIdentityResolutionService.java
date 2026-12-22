package org.upyog.tp.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.egov.common.contract.request.RequestInfo;
import org.egov.common.contract.request.Role;
import org.egov.common.contract.request.User;
import org.egov.tracer.model.CustomException;
import org.springframework.stereotype.Service;
import org.springframework.util.CollectionUtils;
import org.springframework.util.StringUtils;
import org.upyog.tp.config.TreePruningConfiguration;
import org.upyog.tp.constant.TreePruningConstants;
import org.upyog.tp.repository.ServiceRequestRepository;
import org.upyog.tp.web.models.Address;
import org.upyog.tp.web.models.ApplicantDetail;
import org.upyog.tp.web.models.treePruning.TreePruningBookingDetail;
import org.upyog.tp.web.models.user.AddressRequestV2;
import org.upyog.tp.web.models.user.AddressResponseV2;
import org.upyog.tp.web.models.user.AddressV2;
import org.upyog.tp.web.models.user.CreateUserRequest;
import org.upyog.tp.web.models.user.UserDetailResponse;
import org.upyog.tp.web.models.user.UserSearchRequest;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.stream.Collectors;

/**
 * Resolves and validates citizen identity and address references against {@code egov-user}.
 */
@Service
@Slf4j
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
            throw new CustomException("UNAUTHORIZED", "User information is missing in RequestInfo");
        }
        User caller = requestInfo.getUserInfo();
        String tenantId = detail.getTenantId();
        boolean isCitizen = TreePruningConstants.CITIZEN.equalsIgnoreCase(caller.getType());
        boolean isOnBehalfEmployee = !isCitizen && hasOnBehalfRole(caller);

        if (!isCitizen && !isOnBehalfEmployee) {
            throw new CustomException("UNAUTHORIZED_ROLE", "Caller is not authorized to create a booking");
        }

        String resolvedUuid = resolveUserUuid(requestInfo, detail, caller, isCitizen, tenantId);
        detail.setApplicantUuid(resolvedUuid);

        if (StringUtils.hasText(detail.getAddressDetailId())) {
            verifyAddressOwnership(requestInfo, resolvedUuid, Long.valueOf(detail.getAddressDetailId()), tenantId);
        } else if (detail.getAddress() != null) {
            Long createdAddressId = createAddressForUser(requestInfo, resolvedUuid, detail.getAddress(), tenantId);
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
                .map(org.upyog.tp.web.models.user.User::getUuid)
                .filter(StringUtils::hasText)
                .distinct()
                .collect(Collectors.toList());
    }

    /**
     * Fetches an address by ID for a given user UUID from {@code egov-user}.
     *
     * @param requestInfo the request info
     * @param userUuid    the user UUID
     * @param addressId   the address ID
     * @param tenantId    the tenant ID
     * @return the mapped {@link Address}, or {@code null} if not found
     */
    public Address fetchAddressById(RequestInfo requestInfo, String userUuid, Long addressId, String tenantId) {
        if (!StringUtils.hasText(userUuid) || addressId == null) {
            return null;
        }
        List<AddressV2> addresses = searchAddresses(requestInfo, userUuid, tenantId);
        return addresses.stream()
                .filter(a -> Objects.equals(a.getId(), addressId))
                .findFirst()
                .map(userAddressMapper::toAddress)
                .orElse(null);
    }

    private String resolveUserUuid(RequestInfo requestInfo, TreePruningBookingDetail detail, User caller,
                                   boolean isCitizen, String tenantId) {
        String requestedUuid = detail.getApplicantUuid();
        if (isCitizen) {
            if (StringUtils.hasText(requestedUuid) && !requestedUuid.equals(caller.getUuid())) {
                throw new CustomException("UNAUTHORIZED_USER_UUID",
                        "Citizen cannot create booking for another userUuid");
            }
            return caller.getUuid();
        }

        if (StringUtils.hasText(requestedUuid)) {
            verifyUserExists(requestInfo, requestedUuid, tenantId);
            return requestedUuid;
        }

        ApplicantDetail applicant = detail.getApplicantDetail();
        if (applicant == null || !StringUtils.hasText(applicant.getMobileNumber())) {
            throw new CustomException("INVALID_APPLICANT",
                    "Either userUuid or applicantDetail with mobileNumber is required");
        }

        List<String> existingUuids = searchUserUuidsByMobile(requestInfo, applicant.getMobileNumber(), tenantId);
        if (!existingUuids.isEmpty()) {
            return existingUuids.get(0);
        }

        return createCitizenUser(requestInfo, applicant, tenantId);
    }

    private boolean hasOnBehalfRole(User caller) {
        if (CollectionUtils.isEmpty(caller.getRoles()) || CollectionUtils.isEmpty(config.getOnBehalfRoles())) {
            return false;
        }
        return caller.getRoles().stream()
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
            throw new CustomException("INVALID_USER_UUID", "No user found for userUuid: " + userUuid);
        }
    }

    private String createCitizenUser(RequestInfo requestInfo, ApplicantDetail applicant, String tenantId) {
        org.upyog.tp.web.models.user.User userToCreate = new org.upyog.tp.web.models.user.User();
        userToCreate.setUserName(applicant.getMobileNumber());
        userToCreate.setName(applicant.getName());
        userToCreate.setMobileNumber(applicant.getMobileNumber());
        userToCreate.setEmailId(applicant.getEmailId());
        userToCreate.setTenantId(tenantId);
        userToCreate.setType(TreePruningConstants.CITIZEN);
        userToCreate.setActive(true);
        userToCreate.setRoles(Collections.singletonList(
                Role.builder().code(TreePruningConstants.CITIZEN).tenantId(tenantId).build()));

        CreateUserRequest createRequest = CreateUserRequest.builder()
                .requestInfo(requestInfo)
                .user(userToCreate)
                .build();

        StringBuilder uri = new StringBuilder(config.getUserHost()).append(config.getUserCreateEndpointV2());
        Object response = serviceRequestRepository.fetchResult(uri, createRequest);
        UserDetailResponse userResponse = objectMapper.convertValue(response, UserDetailResponse.class);
        if (userResponse == null || CollectionUtils.isEmpty(userResponse.getUser())
                || !StringUtils.hasText(userResponse.getUser().get(0).getUuid())) {
            throw new CustomException("USER_CREATE_ERROR", "Failed to create citizen user in egov-user");
        }
        return userResponse.getUser().get(0).getUuid();
    }

    private void verifyAddressOwnership(RequestInfo requestInfo, String userUuid, Long addressId, String tenantId) {
        List<AddressV2> addresses = searchAddresses(requestInfo, userUuid, tenantId);
        Optional<AddressV2> match = addresses.stream()
                .filter(a -> Objects.equals(a.getId(), addressId))
                .findFirst();
        if (match.isEmpty()) {
            throw new CustomException("INVALID_ADDRESS_ID",
                    "Address ID " + addressId + " does not belong to user " + userUuid);
        }
    }

    private Long createAddressForUser(RequestInfo requestInfo, String userUuid, Address address, String tenantId) {
        AddressV2 addressV2 = userAddressMapper.toAddressV2(address, tenantId);
        AddressRequestV2 addressRequest = AddressRequestV2.builder()
                .requestInfo(requestInfo)
                .userUuid(userUuid)
                .address(addressV2)
                .build();

        StringBuilder uri = new StringBuilder(config.getUserHost()).append(config.getUserCreateAddressEndpointV2());
        Object response = serviceRequestRepository.fetchResult(uri, addressRequest);
        AddressResponseV2 addressResponse = objectMapper.convertValue(response, AddressResponseV2.class);
        if (addressResponse == null || CollectionUtils.isEmpty(addressResponse.getAddress())
                || addressResponse.getAddress().get(0).getId() == null) {
            throw new CustomException("ADDRESS_CREATE_ERROR", "Failed to create address in egov-user");
        }
        return addressResponse.getAddress().get(0).getId();
    }

    public List<AddressV2> searchAddresses(RequestInfo requestInfo, String userUuid, String tenantId) {
        Map<String, Object> requestBody = new LinkedHashMap<>();
        requestBody.put("RequestInfo", requestInfo);
        requestBody.put("requestInfo", requestInfo);
        requestBody.put("userUuid", userUuid);
        requestBody.put("uuid", userUuid);
        requestBody.put("tenantId", tenantId);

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
