package org.upyog.rs.service;

import java.util.Collections;
import java.util.List;
import java.util.Objects;

import org.egov.common.contract.request.RequestInfo;
import org.egov.common.contract.request.Role;
import org.egov.common.contract.request.User;
import org.egov.tracer.model.CustomException;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.util.CollectionUtils;
import org.springframework.util.StringUtils;
import org.upyog.rs.config.RequestServiceConfiguration;
import org.upyog.rs.constant.RequestServiceConstants;
import org.upyog.rs.repository.ServiceRequestRepository;
import org.upyog.rs.util.UserUtil;
import digit.models.coremodels.user.AddressV2;
import org.upyog.rs.web.models.ApplicantDetail;
import org.upyog.rs.web.models.user.AddressRequestV2;
import org.upyog.rs.web.models.user.AddressResponseV2;
import digit.models.coremodels.user.AddressV2;
import org.upyog.rs.web.models.user.UserDetailResponse;
import org.upyog.rs.web.models.user.UserSearchRequest;

import com.fasterxml.jackson.databind.ObjectMapper;

import lombok.extern.slf4j.Slf4j;

/**
 * Service responsible for resolving citizen identity, verifying caller authorization,
 * and validating/creating {@code egov-user} address references.
 */
@Service
@Slf4j
public class UserIdentityResolutionService {

    private final RequestServiceConfiguration config;
    private final ServiceRequestRepository serviceRequestRepository;
    private final ObjectMapper objectMapper;
    private final UserAddressMapper addressMapper;
    private final UserService userService;

    /**
     * Constructs a {@link UserIdentityResolutionService}.
     *
     * @param config                   the service configuration
     * @param serviceRequestRepository repository for external HTTP calls
     * @param objectMapper             JSON object mapper
     * @param addressMapper            mapper between {@link AddressV2} and {@link AddressV2}
     * @param userService              existing user service for user create/search
     */
    @Autowired
    public UserIdentityResolutionService(RequestServiceConfiguration config,
                                         ServiceRequestRepository serviceRequestRepository,
                                         ObjectMapper objectMapper,
                                         UserAddressMapper addressMapper,
                                         UserService userService) {
        this.config = config;
        this.serviceRequestRepository = serviceRequestRepository;
        this.objectMapper = objectMapper;
        this.addressMapper = addressMapper;
        this.userService = userService;
    }

    /**
     * Resolves and validates the target citizen {@code userUuid} for a booking request.
     * For {@code CITIZEN} callers, only their own UUID is allowed.
     * For {@code EMPLOYEE} callers, at least one configured {@code onBehalfRoles} role is required.
     *
     * @param requestInfo     the request metadata containing caller user info
     * @param tenantId        the tenant ID
     * @param requestedUuid   optional explicit user UUID provided in the payload
     * @param applicantDetail optional applicant details used for lookup/creation
     * @return the resolved and verified citizen {@code userUuid}
     */
    public String resolveUserUuid(RequestInfo requestInfo, String tenantId, String requestedUuid,
                                  ApplicantDetail applicantDetail) {
        User caller = requestInfo != null ? requestInfo.getUserInfo() : null;
        if (caller == null || !StringUtils.hasText(caller.getType())) {
            throw new CustomException("INVALID_CALLER", "Caller user info is missing in RequestInfo");
        }

        if (RequestServiceConstants.CITIZEN.equalsIgnoreCase(caller.getType())) {
            if (StringUtils.hasText(requestedUuid) && !requestedUuid.equals(caller.getUuid())) {
                throw new CustomException("UNAUTHORIZED_USER_UUID",
                        "Citizen callers cannot create or modify bookings for another user");
            }
            return caller.getUuid();
        }

        if (!hasOnBehalfRole(caller)) {
            throw new CustomException("UNAUTHORIZED_ONBEHALF_ROLE",
                    "Caller does not have an authorized on-behalf role");
        }

        if (StringUtils.hasText(requestedUuid)) {
            org.upyog.rs.web.models.user.User verifiedUser = fetchUserByUuid(requestInfo, tenantId, requestedUuid);
            if (verifiedUser == null || !StringUtils.hasText(verifiedUser.getUuid())) {
                log.warn("USER_NOT_FOUND msgId={}", requestInfo.getMsgId());
                throw new CustomException("USER_NOT_FOUND",
                        "No egov-user found for the requested user");
            }
            return verifiedUser.getUuid();
        }

        if (applicantDetail != null && StringUtils.hasText(applicantDetail.getMobileNumber())) {
            org.upyog.rs.web.models.user.User existing = searchUserByMobile(requestInfo, tenantId,
                    applicantDetail.getMobileNumber());
            if (existing != null && StringUtils.hasText(existing.getUuid())) {
                return existing.getUuid();
            }
            org.upyog.rs.web.models.user.User created = userService.fetchExistingUser(tenantId, applicantDetail, requestInfo);
            if (created != null && StringUtils.hasText(created.getUuid())) {
                return created.getUuid();
            }
        }

        throw new CustomException("USER_RESOLUTION_FAILED",
                "Unable to resolve userUuid from request or applicant details");
    }

    /**
     * Resolves and validates the {@code addressId} for the given {@code userUuid}.
     * If {@code requestedAddressId} is provided, verifies that it belongs to {@code userUuid}.
     * Otherwise creates a new address in {@code egov-user} from {@code address}.
     *
     * @param requestInfo        the request metadata
     * @param tenantId           the tenant ID
     * @param userUuid           the citizen user UUID
     * @param requestedAddressId optional existing address ID
     * @param address            optional address payload for creation
     * @return the verified or newly created {@code addressId}
     */
    public Long resolveAddressId(RequestInfo requestInfo, String tenantId, String userUuid,
                                 Long requestedAddressId, AddressV2 address) {
        if (requestedAddressId != null) {
            org.upyog.rs.web.models.user.User user = fetchUserByUuid(requestInfo, tenantId, userUuid);
            boolean owned = user != null && !CollectionUtils.isEmpty(user.getAddresses())
                    && user.getAddresses().stream()
                            .anyMatch(a -> Objects.equals(a.getId(), requestedAddressId));
            if (!owned) {
                log.warn("UNAUTHORIZED_ADDRESS_ID msgId={}", requestInfo.getMsgId());
                throw new CustomException("UNAUTHORIZED_ADDRESS_ID",
                        "Requested address does not belong to the user");
            }
            return requestedAddressId;
        }

        if (address == null) {
            throw new CustomException("INVALID_ADDRESS",
                    "Either addressId or address details must be provided");
        }

        AddressV2 addressV2 = addressMapper.toAddressV2(address);
        String url = config.getUserHost() + config.getUserCreateAddressEndpointV2();
        AddressRequestV2 request = AddressRequestV2.builder()
                .requestInfo(requestInfo)
                .userUuid(userUuid)
                .address(addressV2)
                .build();
        Object response = serviceRequestRepository.fetchResult(new StringBuilder(url), request);
        AddressResponseV2 addressResponse = objectMapper.convertValue(response, AddressResponseV2.class);
        if (addressResponse == null || CollectionUtils.isEmpty(addressResponse.getAddress())
                || addressResponse.getAddress().get(0).getId() == null) {
            throw new CustomException("ADDRESS_CREATE_FAILED",
                    "Failed to create address in egov-user for user " + userUuid);
        }
        return addressResponse.getAddress().get(0).getId();
    }

    /**
     * Resolves user UUIDs for a given mobile number via {@code egov-user}.
     *
     * @param requestInfo  the request metadata
     * @param tenantId     the tenant ID
     * @param mobileNumber the mobile number to search
     * @return list of matching user UUIDs (empty if none found)
     */
    public List<String> searchUserUuidsByMobile(RequestInfo requestInfo, String tenantId, String mobileNumber) {
        if (!StringUtils.hasText(mobileNumber)) {
            return Collections.emptyList();
        }
        org.upyog.rs.web.models.user.User user = searchUserByMobile(requestInfo, tenantId, mobileNumber);
        if (user != null && StringUtils.hasText(user.getUuid())) {
            return Collections.singletonList(user.getUuid());
        }
        return Collections.emptyList();
    }

    private boolean hasOnBehalfRole(User caller) {
        List<String> allowedRoles = config.getOnBehalfRoles();
        if (CollectionUtils.isEmpty(allowedRoles) || CollectionUtils.isEmpty(caller.getRoles())) {
            return false;
        }
        for (Role role : caller.getRoles()) {
            if (role != null && allowedRoles.contains(role.getCode())) {
                return true;
            }
        }
        return false;
    }

    private org.upyog.rs.web.models.user.User fetchUserByUuid(RequestInfo requestInfo, String tenantId, String uuid) {
        String url = config.getUserHost() + config.getUserSearchEndpoint();
        UserSearchRequest searchRequest = UserSearchRequest.builder()
                .requestInfo(requestInfo)
                .tenantId(UserUtil.getStateLevelTenant(tenantId))
                .uuid(Collections.singleton(uuid))
                .build();
        Object response = serviceRequestRepository.fetchResult(new StringBuilder(url), searchRequest);
        UserDetailResponse detailResponse = objectMapper.convertValue(response, UserDetailResponse.class);
        if (detailResponse != null && !CollectionUtils.isEmpty(detailResponse.getUser())) {
            return detailResponse.getUser().get(0);
        }
        return null;
    }

    private org.upyog.rs.web.models.user.User searchUserByMobile(RequestInfo requestInfo, String tenantId,
                                                                  String mobileNumber) {
        String url = config.getUserHost() + config.getUserSearchEndpoint();
        UserSearchRequest searchRequest = UserSearchRequest.builder()
                .requestInfo(requestInfo)
                .tenantId(UserUtil.getStateLevelTenant(tenantId))
                .mobileNumber(mobileNumber)
                .userType(RequestServiceConstants.CITIZEN)
                .build();
        Object response = serviceRequestRepository.fetchResult(new StringBuilder(url), searchRequest);
        UserDetailResponse detailResponse = objectMapper.convertValue(response, UserDetailResponse.class);
        if (detailResponse != null && !CollectionUtils.isEmpty(detailResponse.getUser())) {
            return detailResponse.getUser().get(0);
        }
        return null;
    }
}
