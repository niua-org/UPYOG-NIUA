package org.upyog.cdwm.service;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

import org.egov.common.contract.request.RequestInfo;
import org.egov.common.contract.request.Role;
import org.egov.common.contract.request.User;
import org.egov.tracer.model.CustomException;
import org.springframework.stereotype.Service;
import org.springframework.util.CollectionUtils;
import org.springframework.util.StringUtils;
import org.upyog.cdwm.config.CNDConfiguration;
import org.upyog.cdwm.constants.CNDConstants;
import org.upyog.cdwm.repository.ServiceRequestRepository;
import org.upyog.cdwm.web.models.CNDAddressDetail;
import org.upyog.cdwm.web.models.CNDApplicantDetail;
import org.upyog.cdwm.web.models.CNDApplicationDetail;
import org.upyog.cdwm.web.models.user.AddressRequestV2;
import org.upyog.cdwm.web.models.user.AddressResponseV2;
import org.upyog.cdwm.web.models.user.AddressV2;
import org.upyog.cdwm.web.models.user.UserDetailResponseV2;
import org.upyog.cdwm.web.models.user.UserSearchRequestV2;

import com.fasterxml.jackson.databind.ObjectMapper;

import lombok.extern.slf4j.Slf4j;

/**
 * Service for resolving and authorizing citizen identity and address references against {@code egov-user}.
 */
@Slf4j
@Service
public class UserIdentityResolutionService {

    private final CNDConfiguration config;
    private final ServiceRequestRepository serviceRequestRepository;
    private final ObjectMapper objectMapper;
    private final UserService userService;
    private final UserAddressMapper userAddressMapper;

    /**
     * Constructs a {@link UserIdentityResolutionService}.
     *
     * @param config                   CND configuration.
     * @param serviceRequestRepository Repository for HTTP calls.
     * @param objectMapper             JSON object mapper.
     * @param userService              Legacy user service for user creation/lookup.
     * @param userAddressMapper        Mapper between CND and {@code egov-user} models.
     */
    public UserIdentityResolutionService(CNDConfiguration config,
                                         ServiceRequestRepository serviceRequestRepository,
                                         ObjectMapper objectMapper,
                                         UserService userService,
                                         UserAddressMapper userAddressMapper) {
        this.config = config;
        this.serviceRequestRepository = serviceRequestRepository;
        this.objectMapper = objectMapper;
        this.userService = userService;
        this.userAddressMapper = userAddressMapper;
    }

    /**
     * Resolves and validates the citizen {@code userUuid} and {@code addressId} for an application.
     *
     * @param requestInfo The request info containing caller identity and roles.
     * @param detail      The CND application detail to resolve and enrich.
     */
    public void resolveAndValidateUserAndAddress(RequestInfo requestInfo, CNDApplicationDetail detail) {
        if (requestInfo == null || requestInfo.getUserInfo() == null) {
            throw new CustomException("UNAUTHORIZED", "UserInfo is required in RequestInfo");
        }
        User caller = requestInfo.getUserInfo();
        String callerType = caller.getType();
        String tenantId = detail.getTenantId();
        String stateLevelTenant = extractStateLevelTenant(tenantId);

        org.upyog.cdwm.web.models.user.User resolvedUser = resolveUser(requestInfo, caller, callerType, detail, stateLevelTenant);
        detail.setUserUuid(resolvedUser.getUuid());
        detail.setApplicantDetailId(resolvedUser.getUuid());

        if (detail.getAddressId() == null && StringUtils.hasText(detail.getAddressDetailId())) {
            try {
                detail.setAddressId(Long.valueOf(detail.getAddressDetailId().trim()));
            } catch (NumberFormatException ex) {
                throw new CustomException("INVALID_ADDRESS_ID", "Invalid addressDetailId: " + detail.getAddressDetailId());
            }
        }
        if (detail.getAddressId() != null) {
            AddressV2 address = fetchAddressById(requestInfo, detail.getAddressId(), resolvedUser.getUuid(), stateLevelTenant);
            if (address.getUserId() != null && resolvedUser.getId() != null
                    && !Objects.equals(address.getUserId(), resolvedUser.getId())) {
                throw new CustomException("INVALID_ADDRESS_OWNERSHIP",
                        "Address does not belong to the resolved user");
            }
        } else if (detail.getAddressDetail() != null && resolvedUser.getUuid() != null) {
            AddressV2 created = createAddressForUser(requestInfo, detail.getAddressDetail(),
                    resolvedUser.getUuid(), stateLevelTenant);
            if (created != null && created.getId() != null) {
                detail.setAddressId(created.getId());
            }
        }
    }

    /**
     * Fetches user details by UUID from {@code egov-user}.
     *
     * @param requestInfo The request info.
     * @param uuid        The user UUID.
     * @param tenantId    The tenant ID.
     * @return The matching {@link org.upyog.cdwm.web.models.user.User}, or {@code null} if not found.
     */
    public org.upyog.cdwm.web.models.user.User fetchUserByUuid(RequestInfo requestInfo, String uuid, String tenantId) {
        if (!StringUtils.hasText(uuid)) {
            return null;
        }
        UserSearchRequestV2 searchRequest = UserSearchRequestV2.builder()
                .requestInfo(requestInfo)
                .tenantId(extractStateLevelTenant(tenantId))
                .uuid(Collections.singletonList(uuid))
                .build();
        String uri = config.getUserHost() + config.getUserV2SearchEndpoint();
        Object response = serviceRequestRepository.fetchResult(new StringBuilder(uri), searchRequest);
        UserDetailResponseV2 detailResponse = (response instanceof UserDetailResponseV2)
                ? (UserDetailResponseV2) response
                : objectMapper.convertValue(response, UserDetailResponseV2.class);
        if (detailResponse == null || CollectionUtils.isEmpty(detailResponse.getUser())) {
            return null;
        }
        return detailResponse.getUser().get(0);
    }

    /**
     * Fetches user UUIDs matching a mobile number from {@code egov-user}.
     *
     * @param requestInfo  The request info.
     * @param mobileNumber The mobile number to search.
     * @param tenantId     The tenant ID.
     * @return List of matching user UUIDs.
     */
    public List<String> fetchUserUuidsByMobile(RequestInfo requestInfo, String mobileNumber, String tenantId) {
        if (!StringUtils.hasText(mobileNumber)) {
            return Collections.emptyList();
        }
        UserSearchRequestV2 searchRequest = UserSearchRequestV2.builder()
                .requestInfo(requestInfo)
                .tenantId(extractStateLevelTenant(tenantId))
                .mobileNumber(mobileNumber)
                .userType(CNDConstants.CITIZEN)
                .build();
        String uri = config.getUserHost() + config.getUserV2SearchEndpoint();
        Object response = serviceRequestRepository.fetchResult(new StringBuilder(uri), searchRequest);
        UserDetailResponseV2 detailResponse = (response instanceof UserDetailResponseV2)
                ? (UserDetailResponseV2) response
                : objectMapper.convertValue(response, UserDetailResponseV2.class);
        if (detailResponse == null || CollectionUtils.isEmpty(detailResponse.getUser())) {
            return Collections.emptyList();
        }
        return detailResponse.getUser().stream()
                .map(org.upyog.cdwm.web.models.user.User::getUuid)
                .filter(StringUtils::hasText)
                .collect(Collectors.toList());
    }

    /**
     * Fetches an address by ID from {@code egov-user}.
     *
     * @param requestInfo The request info.
     * @param addressId   The address ID.
     * @param tenantId    The tenant ID.
     * @return The {@link AddressV2} object.
     */
    public AddressV2 fetchAddressById(RequestInfo requestInfo, Long addressId, String userUuid, String tenantId) {
        AddressV2 addressFilter = AddressV2.builder().id(addressId).tenantId(extractStateLevelTenant(tenantId)).build();
        AddressRequestV2 request = AddressRequestV2.builder()
                .requestInfo(requestInfo)
                .userUuid(userUuid)
                .uuid(userUuid)
                .address(addressFilter)
                .build();
        String uri = config.getUserHost() + config.getUserSearchAddressEndpointV2();
        Object response = serviceRequestRepository.fetchResult(new StringBuilder(uri), request);
        AddressResponseV2 addressResponse = (response instanceof AddressResponseV2)
                ? (AddressResponseV2) response
                : objectMapper.convertValue(response, AddressResponseV2.class);
        if (addressResponse == null || CollectionUtils.isEmpty(addressResponse.getAddress())) {
            throw new CustomException("INVALID_ADDRESS_ID", "No address found for addressId: " + addressId);
        }
        return addressResponse.getAddress().stream()
                .filter(a -> addressId.equals(a.getId()))
                .findFirst()
                .orElseThrow(() -> new CustomException("INVALID_ADDRESS_ID",
                        "No address found for addressId: " + addressId));
    }

    /**
     * Checks whether the caller has any of the configured on-behalf roles.
     *
     * @param caller The caller user info.
     * @return {@code true} if the caller has an on-behalf role.
     */
    public boolean hasOnBehalfRole(User caller) {
        if (caller == null || CollectionUtils.isEmpty(caller.getRoles())) {
            return false;
        }
        Set<String> allowedRoles = Arrays.stream(config.getOnBehalfRoles().split(","))
                .map(String::trim)
                .filter(StringUtils::hasText)
                .collect(Collectors.toSet());
        return caller.getRoles().stream()
                .map(Role::getCode)
                .filter(StringUtils::hasText)
                .anyMatch(allowedRoles::contains);
    }

    private org.upyog.cdwm.web.models.user.User resolveUser(RequestInfo requestInfo, User caller,
                                                            String callerType, CNDApplicationDetail detail,
                                                            String stateLevelTenant) {
        String requestedUuid = detail.getUserUuid();
        if (CNDConstants.CITIZEN.equalsIgnoreCase(callerType)) {
            if (StringUtils.hasText(requestedUuid) && !requestedUuid.equals(caller.getUuid())) {
                throw new CustomException("UNAUTHORIZED_USER_UUID",
                        "Citizen cannot create application for another userUuid");
            }
            String targetUuid = StringUtils.hasText(requestedUuid) ? requestedUuid : caller.getUuid();
            org.upyog.cdwm.web.models.user.User user = fetchUserByUuid(requestInfo, targetUuid, stateLevelTenant);
            if (user == null) {
                throw new CustomException("USER_NOT_FOUND", "Citizen user not found for uuid: " + targetUuid);
            }
            return user;
        }

        if (!hasOnBehalfRole(caller)) {
            throw new CustomException("UNAUTHORIZED_ONBEHALF",
                    "Caller does not have an authorized on-behalf role");
        }

        if (StringUtils.hasText(requestedUuid)) {
            org.upyog.cdwm.web.models.user.User user = fetchUserByUuid(requestInfo, requestedUuid, stateLevelTenant);
            if (user == null) {
                throw new CustomException("USER_NOT_FOUND", "User not found for userUuid: " + requestedUuid);
            }
            return user;
        }

        CNDApplicantDetail applicant = detail.getApplicantDetail();
        if (applicant == null || !StringUtils.hasText(applicant.getMobileNumber())) {
            throw new CustomException("INVALID_APPLICANT",
                    "Either userUuid or applicantDetail with mobileNumber is required");
        }
        List<String> existingUuids = fetchUserUuidsByMobile(requestInfo, applicant.getMobileNumber(), stateLevelTenant);
        if (existingUuids.size() > 1) {
            throw new CustomException("MULTIPLE_USERS_FOUND",
                    "Multiple users found for mobileNumber; please specify userUuid");
        }
        if (existingUuids.size() == 1) {
            org.upyog.cdwm.web.models.user.User existing = fetchUserByUuid(requestInfo, existingUuids.get(0), stateLevelTenant);
            if (existing == null) {
                throw new CustomException("USER_NOT_FOUND", "User not found for uuid: " + existingUuids.get(0));
            }
            if (!StringUtils.hasText(applicant.getNameOfApplicant())
                    || !normalizeName(applicant.getNameOfApplicant()).equals(normalizeName(existing.getName()))) {
                throw new CustomException("USER_NAME_MISMATCH",
                        "Existing user name does not match applicant name for the given mobileNumber");
            }
            return existing;
        }
        return userService.createUserHandler(requestInfo, applicant, detail.getAddressDetail(), stateLevelTenant);
    }

    private String normalizeName(String name) {
        if (!StringUtils.hasText(name)) {
            return "";
        }
        return name.trim().replaceAll("\\s+", " ").toLowerCase();
    }

    private AddressV2 createAddressForUser(RequestInfo requestInfo, CNDAddressDetail addressDetail,
                                           String userUuid, String stateLevelTenant) {
        AddressV2 addressV2 = userAddressMapper.toAddressV2(addressDetail, stateLevelTenant);
        AddressRequestV2 request = AddressRequestV2.builder()
                .requestInfo(requestInfo)
                .userUuid(userUuid)
                .uuid(userUuid)
                .address(addressV2)
                .build();
        String uri = config.getUserHost() + config.getUserCreateAddressEndpointV2();
        try {
            Object response = serviceRequestRepository.fetchResult(new StringBuilder(uri), request);
            AddressResponseV2 addressResponse = (response instanceof AddressResponseV2)
                    ? (AddressResponseV2) response
                    : objectMapper.convertValue(response, AddressResponseV2.class);
            if (addressResponse == null || CollectionUtils.isEmpty(addressResponse.getAddress())) {
                throw new CustomException("ADDRESS_CREATE_FAILED", "Failed to create address in egov-user");
            }
            return addressResponse.getAddress().get(0);
        } catch (Exception e) {
            String errText = e.getMessage() != null ? e.getMessage() : "";
            if (e instanceof org.egov.tracer.model.ServiceCallException) {
                String sce = ((org.egov.tracer.model.ServiceCallException) e).getError();
                if (sce != null) {
                    errText = errText + " " + sce;
                }
            }
            if (errText.contains("DUPLICATE_ADDRESS")) {
                log.info("Duplicate address detected in egov-user for userUuid {}, searching existing addresses", userUuid);
                AddressRequestV2 searchReq = AddressRequestV2.builder()
                        .requestInfo(requestInfo)
                        .userUuid(userUuid)
                        .uuid(userUuid)
                        .address(AddressV2.builder().tenantId(stateLevelTenant).build())
                        .build();
                String searchUri = config.getUserHost() + config.getUserSearchAddressEndpointV2();
                Object searchRes = serviceRequestRepository.fetchResult(new StringBuilder(searchUri), searchReq);
                if (searchRes != null) {
                    AddressResponseV2 addrRes = (searchRes instanceof AddressResponseV2)
                            ? (AddressResponseV2) searchRes
                            : objectMapper.convertValue(searchRes, AddressResponseV2.class);
                    if (addrRes != null && !CollectionUtils.isEmpty(addrRes.getAddress())) {
                        return addrRes.getAddress().stream()
                                .filter(a -> java.util.Objects.equals(addressV2.getType(), a.getType())
                                        && java.util.Objects.equals(addressV2.getHouseNumber(), a.getHouseNumber())
                                        && java.util.Objects.equals(addressV2.getAddress(), a.getAddress())
                                        && java.util.Objects.equals(addressV2.getAddress2(), a.getAddress2())
                                        && java.util.Objects.equals(addressV2.getStreetName(), a.getStreetName())
                                        && java.util.Objects.equals(addressV2.getLandmark(), a.getLandmark())
                                        && java.util.Objects.equals(addressV2.getLocality(), a.getLocality())
                                        && java.util.Objects.equals(addressV2.getCity(), a.getCity())
                                        && java.util.Objects.equals(addressV2.getPinCode(), a.getPinCode()))
                                .findFirst()
                                .orElseThrow(() -> new CustomException("ADDRESS_CREATE_FAILED",
                                        "Duplicate address reported by egov-user but no matching address found"));
                    }
                }
            }
            if (e instanceof CustomException ce) {
                throw ce;
            }
            throw new CustomException("ADDRESS_CREATE_FAILED", "Failed to create address in egov-user");
        }
    }

    private String extractStateLevelTenant(String tenantId) {
        if (!StringUtils.hasText(tenantId)) {
            return tenantId;
        }
        int dotIndex = tenantId.indexOf('.');
        return dotIndex > 0 ? tenantId.substring(0, dotIndex) : tenantId;
    }
}
