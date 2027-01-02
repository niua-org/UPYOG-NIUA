package org.upyog.family.domain.service;

import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.egov.common.contract.request.RequestInfo;
import org.egov.common.contract.response.ResponseInfo;
import org.egov.tracer.model.CustomException;
import org.upyog.family.domain.model.MemberStatus;
import org.upyog.family.domain.service.asset.FamilyMemberAssetService;
import org.upyog.family.persistence.repository.FamilyRepository;
import org.upyog.family.persistence.repository.UserClient;
import org.upyog.family.util.CitizenProfileEnricher;
import org.upyog.family.util.FamilyConstants;
import org.upyog.family.util.ResponseInfoFactory;
import org.upyog.family.web.contract.CitizenProfile;
import org.upyog.family.web.contract.Family;
import org.upyog.family.web.contract.FamilyDashboardMetrics;
import org.upyog.family.web.contract.FamilyDashboardResponse;
import org.upyog.family.web.contract.FamilyLineage;
import org.upyog.family.web.contract.FamilyMember;
import org.upyog.family.web.contract.UserIncomeDetail;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Domain service implementation compiling family dashboard metrics and lineage insights in UPYOG.
 *
 * <p>Implements {@link FamilyDashboardService} by aggregating real-time demographic distributions,
 * identity verification ratios, document proof attachments, and genealogical lineage records.</p>
 *
 * @author UPYOG Team
 * @since 1.0.0
 */
@Service
@Slf4j
public class FamilyDashboardServiceImpl implements FamilyDashboardService {

    private final FamilyRepository familyRepository;
    private final UserClient userClient;
    private final ResponseInfoFactory responseInfoFactory;
    private final FamilyMemberAssetService memberAssetService;

    /**
     * Constructs {@link FamilyDashboardServiceImpl} without optional asset service.
     *
     * @param familyRepository    data repository for family lookups and lineage queries
     * @param userClient          client querying {@code egov-user} for citizen profiles
     * @param responseInfoFactory utility creating standard UPYOG {@link ResponseInfo} headers
     */
    public FamilyDashboardServiceImpl(FamilyRepository familyRepository,
                                     UserClient userClient,
                                     ResponseInfoFactory responseInfoFactory) {
        this(familyRepository, userClient, responseInfoFactory, null);
    }

    /**
     * Constructs {@link FamilyDashboardServiceImpl} with required repository, client, and optional asset service.
     *
     * @param familyRepository    data repository for family lookups and lineage queries
     * @param userClient          client querying {@code egov-user} for citizen profiles
     * @param responseInfoFactory utility creating standard UPYOG {@link ResponseInfo} headers
     * @param memberAssetService  optional service enriching member assets (properties, income, vehicles)
     */
    @Autowired
    public FamilyDashboardServiceImpl(FamilyRepository familyRepository,
                                     UserClient userClient,
                                     ResponseInfoFactory responseInfoFactory,
                                     @Autowired(required = false) FamilyMemberAssetService memberAssetService) {
        this.familyRepository = familyRepository;
        this.userClient = userClient;
        this.responseInfoFactory = responseInfoFactory;
        this.memberAssetService = memberAssetService;
    }

    /**
     * Computes and returns aggregated household analytics for a family unit in UPYOG.
     *
     * <p>Loads the family aggregate, enriches member profiles with citizen identity details, computes active
     * vs inactive counts, calculates verification ratio, counts attached documents, and compiles lineage history.</p>
     *
     * @param familyId unique family identifier; must not be blank.
     * @param tenantId tenant identifier; must not be blank.
     * @param requestInfo UPYOG request context envelope containing auth tokens.
     * @return {@link FamilyDashboardResponse} containing computed metrics and demographic breakdowns.
     * @throws CustomException if the family is not found (Code: {@code FAMILY_NOT_FOUND}).
     */
    @Override
    public FamilyDashboardResponse getFamilyDashboard(String familyId, String tenantId, RequestInfo requestInfo) {
        log.info("[UPYOG-DASHBOARD-SERVICE] Aggregating dashboard for family: {}, tenant: {}", familyId, tenantId);

        Family family = familyRepository.findByFamilyIdAndTenantId(familyId, tenantId)
                .orElseThrow(() -> new CustomException(FamilyConstants.ERROR_FAMILY_NOT_FOUND,
                        FamilyConstants.MSG_FAMILY_ID_PREFIX + familyId + FamilyConstants.MSG_NOT_FOUND_SUFFIX));
        enrichCitizenDemographics(Collections.singletonList(family), requestInfo);

        List<FamilyMember> members = ensureHeadInMemberRoster(family, tenantId, requestInfo);
        enrichMemberAssetsIfAvailable(family, requestInfo);

        FamilyDashboardMetrics metrics = buildDashboardMetrics(family, members, familyId);
        ResponseInfo responseInfo = responseInfoFactory.createResponseInfoFromRequestInfo(requestInfo, true);
        return FamilyDashboardResponse.builder()
                .responseInfo(responseInfo)
                .dashboard(metrics)
                .build();
    }

    private List<FamilyMember> ensureHeadInMemberRoster(Family family, String tenantId, RequestInfo requestInfo) {
        List<FamilyMember> members = family.getMembers() != null ? new ArrayList<>(family.getMembers()) : new ArrayList<>();
        boolean headPresentInMembers = members.stream()
                .anyMatch(m -> StringUtils.isNotBlank(family.getHeadUserUuid()) && family.getHeadUserUuid().equals(m.getUserUuid()));
        if (headPresentInMembers || StringUtils.isBlank(family.getHeadUserUuid())) {
            return members;
        }
        Map<String, CitizenProfile> headProfileMap = CitizenProfileEnricher.resolveProfilesByUuids(
                userClient, Collections.singletonList(family.getHeadUserUuid()), tenantId, requestInfo, true);
        CitizenProfile headProfile = headProfileMap != null ? headProfileMap.get(family.getHeadUserUuid()) : null;
        FamilyMember headMember = buildSyntheticHeadMember(family, headProfile);
        members.add(0, headMember);
        family.setMembers(members);
        if (headProfile != null && StringUtils.isNotBlank(headProfile.getName())) {
            family.setHeadName(headProfile.getName());
        }
        return members;
    }

    private FamilyMember buildSyntheticHeadMember(Family family, CitizenProfile headProfile) {
        return FamilyMember.builder()
                .id(null)
                .familyId(family.getFamilyId())
                .tenantId(family.getTenantId())
                .userUuid(family.getHeadUserUuid())
                .relationshipWithHead(FamilyConstants.RELATIONSHIP_SELF)
                .isHead(true)
                .isVerified(headProfile != null && Boolean.TRUE.equals(headProfile.getIsIdentityVerified()))
                .active(true)
                .status(MemberStatus.ACTIVE)
                .name(headProfile != null ? headProfile.getName() : null)
                .mobileNumber(headProfile != null ? headProfile.getMobileNumber() : null)
                .gender(headProfile != null ? headProfile.getGender() : null)
                .photo(headProfile != null ? headProfile.getPhoto() : null)
                .dob(headProfile != null ? headProfile.getDob() : null)
                .citizenDetails(headProfile)
                .build();
    }

    private void enrichMemberAssetsIfAvailable(Family family, RequestInfo requestInfo) {
        if (memberAssetService != null) {
            memberAssetService.enrichFamilyMemberAssets(Collections.singletonList(family), requestInfo);
        }
    }

    private FamilyDashboardMetrics buildDashboardMetrics(Family family, List<FamilyMember> members, String familyId) {
        int totalMembers = members.size();
        List<FamilyMember> activeMembers = members.stream()
                .filter(m -> Boolean.TRUE.equals(m.getActive()))
                .sorted((m1, m2) -> Boolean.compare(Boolean.TRUE.equals(m2.getIsHead()), Boolean.TRUE.equals(m1.getIsHead())))
                .toList();
        int verifiedCount = (int) members.stream()
                .filter(m -> Boolean.TRUE.equals(m.getIsVerified()))
                .count();
        int documentsCount = countActiveDocuments(family, members);
        int totalPropertiesCount = members.stream()
                .mapToInt(m -> m.getProperties() != null ? m.getProperties().size() : 0)
                .sum();
        int totalVehiclesCount = members.stream()
                .mapToInt(m -> m.getVehicles() != null ? m.getVehicles().size() : 0)
                .sum();
        BigDecimal totalAnnualIncome = members.stream()
                .filter(m -> m.getIncomes() != null)
                .flatMap(m -> m.getIncomes().stream())
                .filter(inc -> inc != null && inc.getAnnualIncome() != null)
                .map(UserIncomeDetail::getAnnualIncome)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        List<FamilyLineage> lineages = familyRepository.findLineageByFamilyId(familyId);
        String headName = resolveDashboardHeadName(family, members);
        return FamilyDashboardMetrics.builder()
                .id(family.getId())
                .familyId(family.getFamilyId())
                .tenantId(family.getTenantId())
                .familyStatus(family.getStatus() != null ? family.getStatus().name() : FamilyConstants.STATUS_ACTIVE)
                .applicationStatus(family.getApplicationStatus())
                .applicationNo(family.getApplicationNo())
                .approvedBy(family.getApprovedBy())
                .approvalDate(family.getApprovalDate())
                .familyCertificateId(family.getFamilyCertificateId())
                .familyAddressPropertyId(family.getFamilyAddressPropertyId())
                .familySource(family.getFamilySource())
                .familyType(family.getFamilyType())
                .category(family.getCategory())
                .headUserUuid(family.getHeadUserUuid())
                .headName(headName)
                .totalMembersCount(totalMembers)
                .activeMembersCount(activeMembers.size())
                .verifiedMembersCount(verifiedCount)
                .documentsCount(documentsCount)
                .lineageEventsCount(lineages.size())
                .totalPropertiesCount(totalPropertiesCount)
                .totalVehiclesCount(totalVehiclesCount)
                .totalAnnualIncome(totalAnnualIncome)
                .activeMembers(activeMembers)
                .members(members)
                .documents(family.getDocuments())
                .recentLineage(lineages)
                .additionalDetails(family.getAdditionalDetails())
                .auditDetails(family.getAuditDetails())
                .build();
    }

    private int countActiveDocuments(Family family, List<FamilyMember> members) {
        int familyDocs = family.getDocuments() != null
                ? (int) family.getDocuments().stream().filter(d -> Boolean.TRUE.equals(d.getActive())).count()
                : 0;
        int memberDocs = (int) members.stream()
                .filter(m -> m.getDocuments() != null)
                .flatMap(m -> m.getDocuments().stream())
                .filter(d -> Boolean.TRUE.equals(d.getActive()))
                .count();
        return familyDocs + memberDocs;
    }

    private String resolveDashboardHeadName(Family family, List<FamilyMember> members) {
        if (StringUtils.isNotBlank(family.getHeadName())) {
            return family.getHeadName();
        }
        if (StringUtils.isBlank(family.getHeadUserUuid())) {
            return null;
        }
        for (FamilyMember m : members) {
            if (family.getHeadUserUuid().equals(m.getUserUuid())) {
                if (StringUtils.isNotBlank(m.getName())) {
                    return m.getName();
                }
                if (m.getCitizenDetails() != null && StringUtils.isNotBlank(m.getCitizenDetails().getName())) {
                    return m.getCitizenDetails().getName();
                }
                break;
            }
        }
        return null;
    }

    /**
     * Enriches family members with live citizen demographic, address, and document data from egov-user.
     *
     * @param families    list of Family domain aggregates to enrich
     * @param requestInfo UPYOG request context envelope
     */
    private void enrichCitizenDemographics(List<Family> families, RequestInfo requestInfo) {
        CitizenProfileEnricher.enrichFamilies(families, userClient, null, requestInfo, true);
    }
}
