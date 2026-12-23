package org.upyog.family.domain.service;

import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.egov.common.contract.request.RequestInfo;
import org.egov.common.contract.request.Role;
import org.egov.common.contract.request.User;
import org.egov.common.contract.response.ResponseInfo;
import org.egov.tracer.model.CustomException;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.util.CollectionUtils;
import org.upyog.family.config.FamilyConfiguration;
import org.upyog.family.domain.model.FamilyStatus;
import org.upyog.family.domain.model.MemberStatus;
import org.upyog.family.domain.service.asset.AssetAuthorizationService;
import org.upyog.family.domain.service.asset.FamilyMemberAssetService;
import org.upyog.family.persistence.repository.FamilyRepository;
import org.upyog.family.persistence.repository.UserClient;
import org.upyog.family.util.AadhaarNumberUtils;
import org.upyog.family.util.AssetConstants;
import org.upyog.family.util.FamilyConstants;
import org.upyog.family.util.MaskUtils;
import org.upyog.family.util.ResponseInfoFactory;
import org.upyog.family.web.contract.AadhaarHofCheckRequest;
import org.upyog.family.web.contract.AadhaarHofCheckResponse;
import org.upyog.family.web.contract.CitizenProfile;
import org.upyog.family.web.contract.Family;
import org.upyog.family.web.contract.FamilyMember;
import org.upyog.family.web.contract.FamilySearchCriteria;
import org.upyog.family.web.contract.family.FamilyDetail;
import org.upyog.family.web.contract.family.FamilyMemberDetail;
import org.upyog.family.web.contract.family.FamilyProfileResponse;
import org.upyog.family.web.contract.family.FamilyProfileSearchRequest;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Orchestrates family profile aggregation and Aadhaar Head of Family (HoF) verification inside
 * {@code upyog-family-service}, fetching citizen demographics, documents, and Aadhaar profiles
 * from {@code egov-user} via {@link UserClient}.
 */
@Service
@Slf4j
public class FamilyProfileServiceImpl implements FamilyProfileService {

    private final FamilyRepository familyRepository;
    private final UserClient userClient;
    private final FamilyMemberAssetService familyMemberAssetService;
    private final AssetAuthorizationService assetAuthorizationService;
    private final FamilyConfiguration configuration;
    private final ResponseInfoFactory responseInfoFactory;

    /**
     * Constructs a {@link FamilyProfileServiceImpl} with required repositories and collaborators.
     *
     * @param familyRepository          local repository for family aggregates
     * @param userClient                client communicating with {@code egov-user}
     * @param familyMemberAssetService  optional local service enriching member assets
     * @param assetAuthorizationService centralized authorization helper
     * @param configuration             service configuration
     * @param responseInfoFactory       optional response header factory
     */
    @Autowired
    public FamilyProfileServiceImpl(FamilyRepository familyRepository,
                                    UserClient userClient,
                                    @Autowired(required = false) FamilyMemberAssetService familyMemberAssetService,
                                    AssetAuthorizationService assetAuthorizationService,
                                    FamilyConfiguration configuration,
                                    @Autowired(required = false) ResponseInfoFactory responseInfoFactory) {
        this.familyRepository = familyRepository;
        this.userClient = userClient;
        this.familyMemberAssetService = familyMemberAssetService;
        this.assetAuthorizationService = assetAuthorizationService;
        this.configuration = configuration;
        this.responseInfoFactory = responseInfoFactory;
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public FamilyProfileResponse searchFamilyProfile(FamilyProfileSearchRequest request) {
        if (request == null || StringUtils.isBlank(request.getFamilyId())) {
            throw new CustomException(FamilyConstants.ERROR_INVALID_REQUEST, FamilyConstants.MSG_FAMILY_ID_REQUIRED);
        }

        String familyId = request.getFamilyId().trim();
        RequestInfo requestInfo = request.getRequestInfo();
        String callerUuid = assetAuthorizationService.resolveCallerUuid(requestInfo);

        Family family = findFamily(familyId, request.getTenantId());
        boolean fullView = resolveAccessContext(family, callerUuid, requestInfo);

        if (familyMemberAssetService != null) {
            familyMemberAssetService.enrichFamilyMemberAssets(Collections.singletonList(family), requestInfo);
        }

        List<String> memberUuids = extractMemberUuids(family);
        String effectiveTenant = StringUtils.isNotBlank(family.getTenantId())
                ? family.getTenantId()
                : request.getTenantId();
        Map<String, CitizenProfile> profileMap = (userClient != null && !memberUuids.isEmpty())
                ? userClient.searchFullProfilesByUuids(memberUuids, effectiveTenant, requestInfo)
                : Collections.emptyMap();
        if (profileMap == null) {
            profileMap = Collections.emptyMap();
        }

        FamilyDetail familyDetail = buildFamilyDetail(family, profileMap, callerUuid, fullView);

        return FamilyProfileResponse.builder()
                .responseInfo(buildResponseInfo(requestInfo))
                .family(familyDetail)
                .build();
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public AadhaarHofCheckResponse checkAadhaarHof(AadhaarHofCheckRequest request) {
        if (request == null || StringUtils.isBlank(request.getAadhaarNumber())) {
            throw new CustomException(FamilyConstants.ERROR_INVALID_REQUEST, FamilyConstants.MSG_AADHAAR_NUMBER_MANDATORY);
        }

        RequestInfo requestInfo = request.getRequestInfo();
        String callerUuid = resolveCallerUuid(requestInfo);
        String normalizedAadhaar = requireNormalizedAadhaar(request.getAadhaarNumber());
        String stateTenant = resolveStateLevelTenant();
        String requestedTenant = resolveRequestedTenant(request.getTenantId(), stateTenant);

        CitizenProfile citizen = resolveActiveCitizenByAadhaar(normalizedAadhaar, requestedTenant, requestInfo);
        Family hofFamily = requireHofFamilyForCitizen(citizen.getUuid(), requestedTenant, stateTenant);

        boolean callerIsSelf = callerUuid.trim().equals(citizen.getUuid());
        rejectCallerAlreadyInActiveFamily(callerUuid, requestInfo, callerIsSelf);

        String effectiveTenant = resolveEffectiveTenant(hofFamily, citizen, requestedTenant);

        return AadhaarHofCheckResponse.builder()
                .responseInfo(buildResponseInfo(requestInfo))
                .isHof(true)
                .userUuid(callerIsSelf ? citizen.getUuid() : null)
                .userName(callerIsSelf ? citizen.getName() : null)
                .familyId(callerIsSelf ? hofFamily.getFamilyId() : null)
                .maskedAadhaar(MaskUtils.maskAadhaar(normalizedAadhaar, null))
                .tenantId(effectiveTenant)
                .message(FamilyConstants.MSG_CITIZEN_VERIFIED_AS_HOF)
                .build();
    }

    private String resolveCallerUuid(RequestInfo requestInfo) {
        String callerUuid = (requestInfo != null && requestInfo.getUserInfo() != null)
                ? requestInfo.getUserInfo().getUuid()
                : null;
        if (StringUtils.isBlank(callerUuid)) {
            throw new CustomException(FamilyConstants.ERROR_UNAUTHORIZED_ACCESS,
                    FamilyConstants.MSG_AUTHENTICATED_CALLER_REQUIRED);
        }
        return callerUuid;
    }

    private String requireNormalizedAadhaar(String aadhaarNumber) {
        String normalizedAadhaar = AadhaarNumberUtils.normalizeToTwelveDigits(aadhaarNumber);
        if (normalizedAadhaar == null) {
            throw new CustomException(FamilyConstants.ERROR_INVALID_REQUEST,
                    FamilyConstants.MSG_INVALID_AADHAAR_FORMAT);
        }
        return normalizedAadhaar;
    }

    private String resolveStateLevelTenant() {
        if (configuration != null && StringUtils.isNotBlank(configuration.getStateLevelTenantId())) {
            return configuration.getStateLevelTenantId().trim();
        }
        return FamilyConstants.DEFAULT_STATE_LEVEL_TENANT;
    }

    private String resolveRequestedTenant(String tenantId, String stateTenant) {
        if (StringUtils.isNotBlank(tenantId)) {
            return tenantId.trim();
        }
        return stateTenant;
    }

    private CitizenProfile resolveActiveCitizenByAadhaar(String normalizedAadhaar, String requestedTenant,
                                                         RequestInfo requestInfo) {
        CitizenProfile citizen = userClient != null
                ? userClient.searchUserByAadhaar(normalizedAadhaar, requestedTenant, requestInfo)
                : null;
        if (citizen == null || StringUtils.isBlank(citizen.getUuid())
                || Boolean.FALSE.equals(citizen.getActive())) {
            throw new CustomException(FamilyConstants.ERROR_NOT_HEAD_OF_FAMILY,
                    FamilyConstants.MSG_CITIZEN_NOT_HEAD_OF_FAMILY);
        }
        return citizen;
    }

    private Family requireHofFamilyForCitizen(String citizenUuid, String requestedTenant, String stateTenant) {
        Family hofFamily = findHofFamilyForCitizen(citizenUuid, requestedTenant, stateTenant);
        if (hofFamily == null) {
            throw new CustomException(FamilyConstants.ERROR_NOT_HEAD_OF_FAMILY,
                    FamilyConstants.MSG_CITIZEN_NOT_HEAD_OF_FAMILY);
        }
        return hofFamily;
    }

    private void rejectCallerAlreadyInActiveFamily(String callerUuid, RequestInfo requestInfo, boolean callerIsSelf) {
        if (callerIsSelf || isEmployeeOrSystem(requestInfo)) {
            return;
        }
        List<String> callerActiveFamilies = familyRepository.findActiveFamilyIdsByMemberUuid(callerUuid.trim());
        if (!CollectionUtils.isEmpty(callerActiveFamilies)) {
            throw new CustomException(FamilyConstants.ERROR_MEMBER_ALREADY_EXISTS,
                    FamilyConstants.MSG_APPLICANT_ALREADY_IN_ACTIVE_FAMILY_PREFIX + callerActiveFamilies.get(0));
        }
    }

    private static String resolveEffectiveTenant(Family hofFamily, CitizenProfile citizen, String requestedTenant) {
        if (StringUtils.isNotBlank(hofFamily.getTenantId())) {
            return hofFamily.getTenantId();
        }
        if (StringUtils.isNotBlank(citizen.getTenantId())) {
            return citizen.getTenantId();
        }
        return requestedTenant;
    }

    private Family findFamily(String familyId, String tenantId) {
        if (StringUtils.isNotBlank(tenantId)) {
            Optional<Family> byTenant = familyRepository.findByFamilyIdAndTenantId(familyId, tenantId.trim());
            if (byTenant.isPresent()) {
                return byTenant.get();
            }
        } else {
            List<Family> matches = familyRepository.search(FamilySearchCriteria.builder()
                    .familyId(familyId)
                    .limit(1)
                    .offset(0)
                    .build());
            if (!CollectionUtils.isEmpty(matches)) {
                return matches.get(0);
            }
        }
        throw new CustomException(FamilyConstants.ERROR_FAMILY_NOT_FOUND,
                FamilyConstants.MSG_FAMILY_NOT_FOUND_PREFIX + familyId);
    }

    private boolean resolveAccessContext(Family family, String callerUuid, RequestInfo requestInfo) {
        if (isEmployeeOrSystem(requestInfo)) {
            Set<String> allowedRoles = configuration != null
                    ? configuration.getFamilyPrivilegedRolesSet()
                    : Collections.emptySet();
            if (!hasAnyRole(requestInfo, allowedRoles)) {
                throw new CustomException(FamilyConstants.ERROR_UNAUTHORIZED_ACCESS,
                        "Caller does not possess privileged role required for family profile access");
            }
            if (!isTenantAllowed(requestInfo, family.getTenantId())) {
                throw new CustomException(FamilyConstants.ERROR_UNAUTHORIZED_ACCESS,
                        "Cross-tenant family profile access is not permitted");
            }
            return true;
        }

        List<FamilyMember> members = family.getMembers() != null ? family.getMembers() : Collections.emptyList();
        FamilyMember callerMember = members.stream()
                .filter(m -> callerUuid.equals(m.getUserUuid()))
                .filter(this::isActiveMember)
                .findFirst()
                .orElse(null);
        if (callerMember == null) {
            throw new CustomException(FamilyConstants.ERROR_UNAUTHORIZED_ACCESS,
                    "Unauthorized: Caller is not an active member of family " + family.getFamilyId());
        }

        return callerUuid.equals(family.getHeadUserUuid()) || Boolean.TRUE.equals(callerMember.getIsHead());
    }

    private boolean isEmployeeOrSystem(RequestInfo requestInfo) {
        if (requestInfo == null || requestInfo.getUserInfo() == null) {
            return false;
        }
        String type = requestInfo.getUserInfo().getType();
        return FamilyConstants.USER_TYPE_EMPLOYEE.equalsIgnoreCase(type)
                || AssetConstants.USER_TYPE_SYSTEM.equalsIgnoreCase(type);
    }

    private boolean hasAnyRole(RequestInfo requestInfo, Set<String> allowedRoles) {
        if (requestInfo == null || requestInfo.getUserInfo() == null
                || CollectionUtils.isEmpty(requestInfo.getUserInfo().getRoles())) {
            return false;
        }
        if (CollectionUtils.isEmpty(allowedRoles)) {
            return true;
        }
        for (Role role : requestInfo.getUserInfo().getRoles()) {
            if (role != null && StringUtils.isNotBlank(role.getCode())
                    && allowedRoles.contains(role.getCode().trim().toUpperCase())) {
                return true;
            }
        }
        return false;
    }

    private boolean isTenantAllowed(RequestInfo requestInfo, String familyTenantId) {
        if (StringUtils.isBlank(familyTenantId) || requestInfo == null || requestInfo.getUserInfo() == null) {
            return true;
        }
        User caller = requestInfo.getUserInfo();
        String callerTenant = caller.getTenantId();
        if (StringUtils.isBlank(callerTenant)) {
            return true;
        }
        String stateTenant = configuration != null && StringUtils.isNotBlank(configuration.getStateLevelTenantId())
                ? configuration.getStateLevelTenantId().trim()
                : "pg";
        return callerTenant.equalsIgnoreCase(familyTenantId) || stateTenant.equalsIgnoreCase(callerTenant);
    }

    private boolean isActiveMember(FamilyMember member) {
        if (member == null || Boolean.FALSE.equals(member.getActive())) {
            return false;
        }
        MemberStatus status = member.getStatus();
        return status == null || MemberStatus.ACTIVE.equals(status) || MemberStatus.JOINED.equals(status);
    }

    private List<String> extractMemberUuids(Family family) {
        if (family == null || CollectionUtils.isEmpty(family.getMembers())) {
            return Collections.emptyList();
        }
        return family.getMembers().stream()
                .map(FamilyMember::getUserUuid)
                .filter(StringUtils::isNotBlank)
                .distinct()
                .toList();
    }

    private FamilyDetail buildFamilyDetail(Family family,
                                           Map<String, CitizenProfile> profileMap,
                                           String callerUuid,
                                           boolean fullView) {
        String headName = family.getHeadName();
        if (StringUtils.isBlank(headName) && StringUtils.isNotBlank(family.getHeadUserUuid())) {
            CitizenProfile headProfile = profileMap.get(family.getHeadUserUuid());
            if (headProfile != null && StringUtils.isNotBlank(headProfile.getName())) {
                headName = headProfile.getName();
            }
        }

        List<FamilyMemberDetail> memberDetails = new ArrayList<>();
        if (family.getMembers() != null) {
            for (FamilyMember member : family.getMembers()) {
                memberDetails.add(toMemberDetail(member, profileMap, callerUuid, fullView));
            }
        }

        return FamilyDetail.builder()
                .id(family.getId())
                .familyId(family.getFamilyId())
                .tenantId(family.getTenantId())
                .headUserUuid(family.getHeadUserUuid())
                .headName(headName)
                .category(family.getCategory())
                .status(family.getStatus() != null ? family.getStatus().name() : null)
                .applicationStatus(family.getApplicationStatus())
                .applicationNo(family.getApplicationNo())
                .familyAddressPropertyId(family.getFamilyAddressPropertyId())
                .familySource(family.getFamilySource())
                .occupation(family.getOccupation())
                .addressDetails(fullView ? family.getAddressDetails() : null)
                .documents(fullView ? family.getDocuments() : null)
                .members(memberDetails)
                .auditDetails(family.getAuditDetails())
                .build();
    }

    private FamilyMemberDetail toMemberDetail(FamilyMember member,
                                              Map<String, CitizenProfile> profileMap,
                                              String callerUuid,
                                              boolean fullView) {
        boolean includeFullMemberData = fullView || (callerUuid != null && callerUuid.equals(member.getUserUuid()));
        CitizenProfile rawProfile = StringUtils.isNotBlank(member.getUserUuid())
                ? profileMap.get(member.getUserUuid())
                : null;
        CitizenProfile effectiveProfile = includeFullMemberData
                ? rawProfile
                : buildSummaryProfile(rawProfile, member);

        return FamilyMemberDetail.builder()
                .id(member.getId())
                .memberId(member.getMemberId())
                .familyId(member.getFamilyId())
                .tenantId(member.getTenantId())
                .userUuid(member.getUserUuid())
                .relationshipWithHead(member.getRelationshipWithHead())
                .isHead(member.getIsHead())
                .isVerified(member.getIsVerified())
                .active(member.getActive())
                .status(member.getStatus() != null ? member.getStatus().name() : null)
                .profile(effectiveProfile)
                .properties(includeFullMemberData ? member.getProperties() : null)
                .incomes(includeFullMemberData ? member.getIncomes() : null)
                .vehicles(includeFullMemberData ? member.getVehicles() : null)
                .residingInIndia(includeFullMemberData ? member.getResidingInIndia() : null)
                .maritalStatus(includeFullMemberData ? member.getMaritalStatus() : null)
                .isVoterInState(includeFullMemberData ? member.getIsVoterInState() : null)
                .voterIdNumber(includeFullMemberData ? member.getVoterIdNumber() : null)
                .voterIdDocFilestoreId(includeFullMemberData ? member.getVoterIdDocFilestoreId() : null)
                .voterIdIssueDate(includeFullMemberData ? member.getVoterIdIssueDate() : null)
                .voterElectoralRegistrationOfficer(includeFullMemberData ? member.getVoterElectoralRegistrationOfficer() : null)
                .isDivyang(includeFullMemberData ? member.getIsDivyang() : null)
                .divyangType(includeFullMemberData ? member.getDivyangType() : null)
                .divyangPercentage(includeFullMemberData ? member.getDivyangPercentage() : null)
                .divyangDocFilestoreId(includeFullMemberData ? member.getDivyangDocFilestoreId() : null)
                .divyangCertificateIssuedBy(includeFullMemberData ? member.getDivyangCertificateIssuedBy() : null)
                .divyangCertificateValidity(includeFullMemberData ? member.getDivyangCertificateValidity() : null)
                .bankDetails(includeFullMemberData ? member.getBankDetails() : null)
                .agricultureLandDetails(includeFullMemberData ? member.getAgricultureLandDetails() : null)
                .educationalDetails(includeFullMemberData ? member.getEducationalDetails() : null)
                .pobDetails(includeFullMemberData ? member.getPobDetails() : null)
                .relationDetails(includeFullMemberData ? member.getRelationDetails() : null)
                .documents(includeFullMemberData ? member.getDocuments() : null)
                .auditDetails(member.getAuditDetails())
                .build();
    }

    private CitizenProfile buildSummaryProfile(CitizenProfile fullProfile, FamilyMember member) {
        if (fullProfile == null && StringUtils.isBlank(member.getName())) {
            return null;
        }
        return CitizenProfile.builder()
                .uuid(fullProfile != null ? fullProfile.getUuid() : member.getUserUuid())
                .name(fullProfile != null && StringUtils.isNotBlank(fullProfile.getName())
                        ? fullProfile.getName()
                        : member.getName())
                .gender(fullProfile != null ? fullProfile.getGender() : member.getGender())
                .relationshipWithHead(member.getRelationshipWithHead())
                .isIdentityVerified(fullProfile != null ? fullProfile.getIsIdentityVerified() : member.getIsVerified())
                .active(fullProfile != null ? fullProfile.getActive() : member.getActive())
                .documents(null)
                .addresses(null)
                .build();
    }

    private Family findHofFamilyForCitizen(String userUuid, String requestedTenant, String stateTenant) {
        String searchTenant = (StringUtils.isNotBlank(requestedTenant)
                && !requestedTenant.equalsIgnoreCase(stateTenant))
                ? requestedTenant
                : null;
        List<Family> families = familyRepository.search(FamilySearchCriteria.builder()
                .memberUserUuid(userUuid)
                .tenantId(searchTenant)
                .build());
        if (CollectionUtils.isEmpty(families) && searchTenant != null) {
            families = familyRepository.search(FamilySearchCriteria.builder()
                    .memberUserUuid(userUuid)
                    .build());
        }
        if (CollectionUtils.isEmpty(families)) {
            return null;
        }
        for (Family family : families) {
            if (isFamilyActive(family) && isCitizenHofInFamily(family, userUuid)) {
                return family;
            }
        }
        return null;
    }

    private boolean isFamilyActive(Family family) {
        return family != null && (family.getStatus() == null || FamilyStatus.ACTIVE.equals(family.getStatus()));
    }

    private boolean isCitizenHofInFamily(Family family, String userUuid) {
        if (userUuid.equals(family.getHeadUserUuid())) {
            return true;
        }
        if (family.getMembers() != null) {
            for (FamilyMember member : family.getMembers()) {
                if (userUuid.equals(member.getUserUuid())
                        && Boolean.TRUE.equals(member.getIsHead())
                        && isActiveMember(member)) {
                    return true;
                }
            }
        }
        return false;
    }

    private ResponseInfo buildResponseInfo(RequestInfo requestInfo) {
        if (responseInfoFactory != null) {
            return responseInfoFactory.createResponseInfoFromRequestInfo(requestInfo, true);
        }
        return ResponseInfo.builder()
                .apiId(requestInfo != null ? requestInfo.getApiId() : null)
                .ver(requestInfo != null ? requestInfo.getVer() : null)
                .ts(requestInfo != null ? requestInfo.getTs() : System.currentTimeMillis())
                .msgId(requestInfo != null ? requestInfo.getMsgId() : null)
                .status("successful")
                .build();
    }
}
