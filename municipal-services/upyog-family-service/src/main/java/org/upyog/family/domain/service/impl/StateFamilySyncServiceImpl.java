
package org.upyog.family.domain.service.impl;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.egov.common.contract.request.RequestInfo;
import org.egov.common.contract.response.ResponseInfo;
import org.egov.tracer.model.CustomException;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.CollectionUtils;
import org.upyog.family.domain.model.FamilyStatus;
import org.upyog.family.domain.model.MemberStatus;
import org.upyog.family.domain.service.StateFamilySyncService;
import org.upyog.family.domain.service.config.FamilyConfigurationService;
import org.upyog.family.persistence.repository.FamilyRepository;
import org.upyog.family.persistence.repository.StateFamilySyncRepository;
import org.upyog.family.util.FamilyConstants;
import org.upyog.family.util.MaskUtils;
import org.upyog.family.util.ResponseInfoFactory;
import org.upyog.family.web.contract.AuditDetails;
import org.upyog.family.web.contract.Family;
import org.upyog.family.web.contract.FamilyMember;
import org.upyog.family.web.contract.FamilySearchCriteria;
import org.upyog.family.web.contract.state.StateFamily;
import org.upyog.family.web.contract.state.StateFamilyJitProvisionRequest;
import org.upyog.family.web.contract.state.StateFamilyMember;
import org.upyog.family.web.contract.state.StateFamilySyncRequest;
import org.upyog.family.web.contract.state.StateFamilySyncResponse;
import org.upyog.family.config.FamilyConfiguration;
import org.upyog.family.util.KafkaProducer;
import org.upyog.family.web.contract.FamilyRequest;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Implementation of {@link StateFamilySyncService} managing UC2 State Family Registry workflows.
 *
 * @author UPYOG Team
 * @since 1.0.0
 */
@Service
@Slf4j
public class StateFamilySyncServiceImpl implements StateFamilySyncService {

    private final StateFamilySyncRepository stateFamilySyncRepository;
    private final FamilyRepository familyRepository;
    private final ResponseInfoFactory responseInfoFactory;
    private final ObjectMapper objectMapper;
    private final FamilyConfigurationService familyConfigurationService;

    /**
     * Constructs a StateFamilySyncServiceImpl with default Jackson ObjectMapper.
     *
     * @param stateFamilySyncRepository repository for staging state family registry payloads
     * @param familyRepository repository for UPYOG family persistence and exclusivity queries
     * @param responseInfoFactory factory creating standard UPYOG response headers
     */
    public StateFamilySyncServiceImpl(StateFamilySyncRepository stateFamilySyncRepository,
                                      FamilyRepository familyRepository,
                                      ResponseInfoFactory responseInfoFactory) {
        this(stateFamilySyncRepository, familyRepository, responseInfoFactory, new ObjectMapper(), null);
    }

    /**
     * Constructs a StateFamilySyncServiceImpl with explicit ObjectMapper and repository dependencies.
     *
     * @param stateFamilySyncRepository repository for staging state family registry payloads
     * @param familyRepository repository for UPYOG family persistence and exclusivity queries
     * @param responseInfoFactory factory creating standard UPYOG response headers
     * @param objectMapper Jackson ObjectMapper for JSON mapping
     */
    public StateFamilySyncServiceImpl(StateFamilySyncRepository stateFamilySyncRepository,
                                      FamilyRepository familyRepository,
                                      ResponseInfoFactory responseInfoFactory,
                                      ObjectMapper objectMapper) {
        this(stateFamilySyncRepository, familyRepository, responseInfoFactory, objectMapper, null);
    }

    /**
     * Constructs a StateFamilySyncServiceImpl with all dependencies including FamilyConfigurationService.
     *
     * @param stateFamilySyncRepository repository for staging state family registry payloads
     * @param familyRepository repository for UPYOG family persistence and exclusivity queries
     * @param responseInfoFactory factory creating standard UPYOG response headers
     * @param objectMapper Jackson ObjectMapper for JSON mapping
     * @param familyConfigurationService service validating state family configuration policy
     */
    @Autowired
    public StateFamilySyncServiceImpl(StateFamilySyncRepository stateFamilySyncRepository,
                                      FamilyRepository familyRepository,
                                      ResponseInfoFactory responseInfoFactory,
                                      ObjectMapper objectMapper,
                                      @Autowired(required = false) FamilyConfigurationService familyConfigurationService) {
        this.stateFamilySyncRepository = stateFamilySyncRepository;
        this.familyRepository = familyRepository;
        this.responseInfoFactory = responseInfoFactory;
        this.objectMapper = objectMapper != null ? objectMapper : new ObjectMapper();
        this.familyConfigurationService = familyConfigurationService;
    }

    /**
     * Ingests and stages external State Family Registry data into UPYOG.
     * Generates a unique referenceId and stages the family unit for the "Family Found" UI screen.
     *
     * @param request state family sync request containing external state registry payload
     * @return StateFamilySyncResponse containing referenceId and masked member profiles
     * @throws CustomException if stateFamily, stateFamilyId, tenantId, or members are invalid
     */
    @Override
    public StateFamilySyncResponse syncStateFamily(StateFamilySyncRequest request) {
        log.info("[STATE-FAMILY-SYNC-SVC] Received State Family Sync request from State Wrapper");

        if (request == null || request.getStateFamily() == null) {
            throw new CustomException(FamilyConstants.ERROR_INVALID_STATE_FAMILY_REQUEST, "StateFamily payload cannot be null");
        }

        StateFamily stateFamily = request.getStateFamily();
        if (StringUtils.isBlank(stateFamily.getStateFamilyId())) {
            throw new CustomException(FamilyConstants.ERROR_INVALID_STATE_FAMILY_ID, "stateFamilyId is mandatory from State Registry");
        }
        if (StringUtils.isBlank(stateFamily.getTenantId())) {
            throw new CustomException(FamilyConstants.ERROR_INVALID_TENANT_ID, "tenantId is mandatory for state family sync");
        }
        if (CollectionUtils.isEmpty(stateFamily.getMembers())) {
            throw new CustomException(FamilyConstants.ERROR_INVALID_MEMBERS_LIST, "State Family must contain at least one member");
        }

        // Validate state family configuration policy
        if (familyConfigurationService != null) {
            familyConfigurationService.validateStateRegistryFamily(request.getRequestInfo(), stateFamily.getTenantId());
        }

        // Generate unique reference ID for UPYOG UI ingestion and session binding
        String referenceId = FamilyConstants.PREFIX_REF + UUID.randomUUID().toString();
        log.info("[STATE-FAMILY-SYNC-SVC] Staging state family: stateFamilyId={}, refId={}, membersCount={}",
                stateFamily.getStateFamilyId(), MaskUtils.maskIdentifier(referenceId), stateFamily.getMembers().size());

        // Assign memberIds if absent
        int memberIndex = 1;
        for (StateFamilyMember member : stateFamily.getMembers()) {
            if (StringUtils.isBlank(member.getMemberId())) {
                member.setMemberId(FamilyConstants.PREFIX_MEM + memberIndex++);
            }
        }

        // Persist original payload in staging repository
        stateFamilySyncRepository.save(referenceId, stateFamily);

        // Build sanitized masked copy for "Family Found" UI response
        StateFamily maskedCopy = buildMaskedCopy(stateFamily);

        ResponseInfo responseInfo = responseInfoFactory.createResponseInfoFromRequestInfo(request.getRequestInfo(), true);
        return StateFamilySyncResponse.builder()
                .responseInfo(responseInfo)
                .referenceId(referenceId)
                .stateFamily(maskedCopy)
                .status(FamilyConstants.STATUS_STAGED)
                .message("State Family successfully staged in UPYOG. Ready for Member Selection.")
                .build();
    }

    /**
     * Retrieves a staged StateFamily record by referenceId or stateFamilyId for UPYOG UI rendering.
     *
     * @param referenceId staging reference ID generated during sync
     * @param stateFamilyId state-assigned external family identifier
     * @param requestInfo UPYOG request context envelope
     * @return StateFamilySyncResponse containing staged state family with masked PII
     * @throws CustomException if state family is not found in staging repository
     */
    @Override
    public StateFamilySyncResponse getStateFamily(String referenceId, String stateFamilyId, RequestInfo requestInfo) {
        log.info("[STATE-FAMILY-SYNC-SVC] Fetching State Family for UI: refId={}, stateFamilyId={}",
                MaskUtils.maskIdentifier(referenceId), stateFamilyId);

        StateFamily stateFamily = null;
        if (StringUtils.isNotBlank(referenceId)) {
            stateFamily = stateFamilySyncRepository.findByReferenceId(referenceId);
        }
        if (stateFamily == null && StringUtils.isNotBlank(stateFamilyId)) {
            stateFamily = stateFamilySyncRepository.findByStateFamilyId(stateFamilyId);
        }

        if (stateFamily == null) {
            log.error("[STATE-FAMILY-SYNC-SVC] State Family not found for refId: {}, stateFamilyId: {}",
                    MaskUtils.maskIdentifier(referenceId), stateFamilyId);
            throw new CustomException(FamilyConstants.ERROR_STATE_FAMILY_NOT_FOUND, "State Family record not found in UPYOG staging");
        }

        StateFamily maskedCopy = buildMaskedCopy(stateFamily);
        ResponseInfo responseInfo = responseInfoFactory.createResponseInfoFromRequestInfo(requestInfo, true);

        return StateFamilySyncResponse.builder()
                .responseInfo(responseInfo)
                .referenceId(referenceId)
                .stateFamily(maskedCopy)
                .status("FOUND")
                .message("State Family details retrieved successfully")
                .build();
    }

    /**
     * Executes Just-In-Time (JIT) check and provisioning of a Family aggregate and its members upon citizen selection.
     * Enforces multi-family exclusivity and idempotently provisions the family if not previously created.
     *
     * @param request JIT provision request containing member selection and state family references
     * @return provisioned or updated Family domain aggregate
     * @throws CustomException if exclusivity constraints are violated or state family is not found
     */
    private static final String DETAIL_MEMBER_ID = "memberId";
    private static final String DETAIL_MOBILE_NUMBER = "mobileNumber";
    private static final String DETAIL_MASKED_AADHAAR = "maskedAadhaar";
    private static final String DETAIL_GENDER = "gender";
    private static final String DETAIL_NAME = "name";
    private static final String DETAIL_AADHAAR_NUMBER = "aadhaarNumber";

    @Override
    @Transactional
    public Family jitProvisionFamilyAndMember(StateFamilyJitProvisionRequest request) {
        String stateFamilyId = request.getStateFamilyId();
        String tenantId = request.getTenantId();
        String userUuid = request.getUserUuid();

        log.info("[STATE-FAMILY-SYNC-SVC] Executing JIT check & provision: stateFamilyId={}, userUuid={}, tenant={}",
                stateFamilyId, userUuid, tenantId);

        if (familyConfigurationService != null) {
            familyConfigurationService.validateStateRegistryFamily(request.getRequestInfo(), tenantId);
        }
        enforceMultiFamilyExclusivity(userUuid, stateFamilyId);

        List<Family> existingFamilies = familyRepository.search(FamilySearchCriteria.builder()
                .familyId(stateFamilyId)
                .tenantId(tenantId)
                .build());
        long now = System.currentTimeMillis();
        if (!CollectionUtils.isEmpty(existingFamilies)) {
            return provisionExistingFamily(request, existingFamilies.get(0), stateFamilyId, tenantId, userUuid, now);
        }
        return createFamilyFromStaged(request, stateFamilyId, tenantId, userUuid, now);
    }

    private void enforceMultiFamilyExclusivity(String userUuid, String stateFamilyId) {
        if (StringUtils.isBlank(userUuid)) {
            return;
        }
        List<String> activeFamilyIds = familyRepository.findActiveFamilyIdsByMemberUuid(userUuid);
        if (CollectionUtils.isEmpty(activeFamilyIds)) {
            return;
        }
        for (String activeFamId : activeFamilyIds) {
            if (!activeFamId.equalsIgnoreCase(stateFamilyId)) {
                log.error("[STATE-FAMILY-SYNC-SVC] Multi-family exclusivity violation: Citizen {} is already an active member of family: {}",
                        userUuid, activeFamId);
                throw new CustomException(
                        FamilyConstants.ERROR_MEMBER_ALREADY_EXISTS,
                        "Citizen profile " + userUuid + " is already an active member of family: " + activeFamId + ". A citizen can only belong to one family."
                );
            }
        }
    }

    private Family provisionExistingFamily(StateFamilyJitProvisionRequest request, Family existingFamily,
                                           String stateFamilyId, String tenantId, String userUuid, long now) {
        log.info("[STATE-FAMILY-SYNC-SVC] Family EXISTS in UPYOG (familyId: {}). Checking member mapping for userUuid: {}",
                stateFamilyId, userUuid);
        if (isAlreadyActiveMember(existingFamily, userUuid)) {
            log.info("[STATE-FAMILY-SYNC-SVC] User {} is already an active member of family {}.",
                    userUuid, stateFamilyId);
            return existingFamily;
        }

        StateFamily stagedStateFamily = findStagedStateFamily(request, stateFamilyId);
        StateFamilyMember stagedMember = findStagedMember(request, stagedStateFamily);
        String targetMemberId = firstNonNull(request.getSelectedMemberId(), stagedMember != null ? stagedMember.getMemberId() : null);
        String targetMobile = firstNonNull(request.getMobileNumber(), stagedMember != null ? stagedMember.getMobileNumber() : null);
        String targetAadhaar = firstNonNull(request.getAadhaarNumber(), stagedMember != null ? stagedMember.getAadhaarNumber() : null);
        FamilyMember matchedMember = matchPlaceholderMember(existingFamily, targetMemberId, targetMobile, targetAadhaar);
        MemberMappingContext mapping = new MemberMappingContext(stagedMember, userUuid, now,
                targetMemberId, targetMobile, targetAadhaar);
        if (matchedMember != null) {
            linkPlaceholderMember(matchedMember, existingFamily, mapping);
        } else {
            addNewMappedMember(existingFamily, tenantId, mapping);
        }
        if (existingFamily.getAuditDetails() != null) {
            existingFamily.getAuditDetails().setLastModifiedBy(userUuid);
            existingFamily.getAuditDetails().setLastModifiedTime(now);
        }
        return familyRepository.update(existingFamily);
    }

    private boolean isAlreadyActiveMember(Family existingFamily, String userUuid) {
        return existingFamily.getMembers() != null && existingFamily.getMembers().stream()
                .anyMatch(m -> Boolean.TRUE.equals(m.getActive()) && userUuid.equals(m.getUserUuid()));
    }

    private StateFamily findStagedStateFamily(StateFamilyJitProvisionRequest request, String stateFamilyId) {
        StateFamily stagedStateFamily = null;
        if (StringUtils.isNotBlank(request.getReferenceId())) {
            stagedStateFamily = stateFamilySyncRepository.findByReferenceId(request.getReferenceId());
        }
        if (stagedStateFamily == null) {
            stagedStateFamily = stateFamilySyncRepository.findByStateFamilyId(stateFamilyId);
        }
        return stagedStateFamily;
    }

    private StateFamilyMember findStagedMember(StateFamilyJitProvisionRequest request, StateFamily stagedStateFamily) {
        if (stagedStateFamily == null || CollectionUtils.isEmpty(stagedStateFamily.getMembers())) {
            return null;
        }
        for (StateFamilyMember sm : stagedStateFamily.getMembers()) {
            if (matchesSelectedMember(request, sm)) {
                return sm;
            }
        }
        return null;
    }

    private boolean matchesSelectedMember(StateFamilyJitProvisionRequest request, StateFamilyMember sm) {
        return (StringUtils.isNotBlank(request.getSelectedMemberId()) && request.getSelectedMemberId().equals(sm.getMemberId()))
                || (StringUtils.isNotBlank(request.getMobileNumber()) && request.getMobileNumber().equals(sm.getMobileNumber()))
                || (StringUtils.isNotBlank(request.getAadhaarNumber()) && request.getAadhaarNumber().equals(sm.getAadhaarNumber()));
    }

    private String firstNonNull(String primary, String fallback) {
        return primary != null ? primary : fallback;
    }

    private FamilyMember matchPlaceholderMember(Family existingFamily, String targetMemberId,
                                                String targetMobile, String targetAadhaar) {
        List<FamilyMember> placeholderMembers = existingFamily.getMembers() != null ? existingFamily.getMembers().stream()
                .filter(m -> Boolean.TRUE.equals(m.getActive()) && (m.getUserUuid() == null || m.getUserUuid().startsWith(FamilyConstants.PREFIX_EXT)))
                .toList() : new ArrayList<>();
        FamilyMember matchedMember = null;
        if (StringUtils.isNotBlank(targetMemberId)) {
            matchedMember = placeholderMembers.stream()
                    .filter(m -> targetMemberId.equals(extractFieldFromAdditionalDetails(m.getAdditionalDetails(), DETAIL_MEMBER_ID)))
                    .findFirst().orElse(null);
        }
        if (matchedMember == null && StringUtils.isNotBlank(targetMobile)) {
            matchedMember = placeholderMembers.stream()
                    .filter(m -> targetMobile.equals(m.getMobileNumber())
                            || targetMobile.equals(extractFieldFromAdditionalDetails(m.getAdditionalDetails(), DETAIL_MOBILE_NUMBER)))
                    .findFirst().orElse(null);
        }
        if (matchedMember == null && StringUtils.isNotBlank(targetAadhaar)) {
            matchedMember = placeholderMembers.stream()
                    .filter(m -> targetAadhaar.equals(extractFieldFromAdditionalDetails(m.getAdditionalDetails(), DETAIL_AADHAAR_NUMBER))
                            || MaskUtils.maskAadhaar(targetAadhaar).equals(extractFieldFromAdditionalDetails(m.getAdditionalDetails(), DETAIL_MASKED_AADHAAR)))
                    .findFirst().orElse(null);
        }
        return matchedMember;
    }

    private void linkPlaceholderMember(FamilyMember matchedMember, Family existingFamily, MemberMappingContext mapping) {
        log.info("[STATE-FAMILY-SYNC-SVC] Updating existing placeholder member (id={}, oldUuid={}) to userUuid={}",
                matchedMember.getId(), matchedMember.getUserUuid(), mapping.userUuid());
        matchedMember.setUserUuid(mapping.userUuid());
        matchedMember.setIsVerified(true);
        matchedMember.setActive(true);
        matchedMember.setStatus(MemberStatus.ACTIVE);
        if (matchedMember.getAuditDetails() == null) {
            matchedMember.setAuditDetails(AuditDetails.builder().createdBy(mapping.userUuid()).createdTime(mapping.now()).build());
        }
        matchedMember.getAuditDetails().setLastModifiedBy(mapping.userUuid());
        matchedMember.getAuditDetails().setLastModifiedTime(mapping.now());
        matchedMember.setAdditionalDetails(buildLinkedMemberDetails(matchedMember.getAdditionalDetails(), mapping.stagedMember(),
                mapping.targetMemberId(), mapping.targetMobile(), mapping.targetAadhaar(), false));
        if (Boolean.TRUE.equals(matchedMember.getIsHead())
                || (existingFamily.getHeadUserUuid() != null && existingFamily.getHeadUserUuid().startsWith(FamilyConstants.PREFIX_EXT))) {
            existingFamily.setHeadUserUuid(mapping.userUuid());
        }
    }

    private void addNewMappedMember(Family existingFamily, String tenantId, MemberMappingContext mapping) {
        StateFamilyMember stagedMember = mapping.stagedMember();
        log.info("[STATE-FAMILY-SYNC-SVC] No placeholder slot found. Mapping user {} as new member to existing family {}",
                mapping.userUuid(), existingFamily.getFamilyId());
        FamilyMember newMember = FamilyMember.builder()
                .id(UUID.randomUUID().toString())
                .memberId(StringUtils.isNotBlank(mapping.targetMemberId()) ? mapping.targetMemberId() : UUID.randomUUID().toString())
                .familyId(existingFamily.getFamilyId())
                .tenantId(tenantId)
                .userUuid(mapping.userUuid())
                .relationshipWithHead(stagedMember != null && StringUtils.isNotBlank(stagedMember.getRelationshipWithHead())
                        ? stagedMember.getRelationshipWithHead() : FamilyConstants.RELATIONSHIP_MEMBER)
                .isHead(stagedMember != null && Boolean.TRUE.equals(stagedMember.getIsHead()))
                .isVerified(true)
                .active(true)
                .status(MemberStatus.ACTIVE)
                .effectiveFrom(mapping.now())
                .additionalDetails(buildLinkedMemberDetails(null, stagedMember, mapping.targetMemberId(),
                        mapping.targetMobile(), mapping.targetAadhaar(), true))
                .auditDetails(AuditDetails.builder()
                        .createdBy(mapping.userUuid())
                        .createdTime(mapping.now())
                        .lastModifiedBy(mapping.userUuid())
                        .lastModifiedTime(mapping.now())
                        .build())
                .build();
        if (existingFamily.getMembers() == null) {
            existingFamily.setMembers(new ArrayList<>());
        }
        existingFamily.getMembers().add(newMember);
    }

    private Map<String, Object> buildLinkedMemberDetails(Object existingDetails, StateFamilyMember stagedMember,
                                                         String targetMemberId, String targetMobile, String targetAadhaar,
                                                         boolean overwriteNameAndGender) {
        Map<String, Object> memberDetailsMap = existingDetails == null ? new HashMap<>() : getOrConvertToMap(existingDetails);
        if (StringUtils.isNotBlank(targetMemberId)) {
            memberDetailsMap.put(DETAIL_MEMBER_ID, targetMemberId);
        }
        if (StringUtils.isNotBlank(targetMobile)) {
            memberDetailsMap.put(DETAIL_MOBILE_NUMBER, targetMobile);
        }
        if (StringUtils.isNotBlank(targetAadhaar)) {
            memberDetailsMap.put(DETAIL_MASKED_AADHAAR, MaskUtils.maskAadhaar(targetAadhaar));
        }
        if (stagedMember == null) {
            return memberDetailsMap;
        }
        if (StringUtils.isNotBlank(stagedMember.getName())) {
            if (overwriteNameAndGender) {
                memberDetailsMap.put(DETAIL_NAME, stagedMember.getName());
            } else {
                memberDetailsMap.computeIfAbsent(DETAIL_NAME, key -> stagedMember.getName());
            }
        }
        if (StringUtils.isNotBlank(stagedMember.getGender())) {
            if (overwriteNameAndGender) {
                memberDetailsMap.put(DETAIL_GENDER, stagedMember.getGender());
            } else {
                memberDetailsMap.computeIfAbsent(DETAIL_GENDER, key -> stagedMember.getGender());
            }
        }
        return memberDetailsMap;
    }

    private List<FamilyMember> buildMembersFromStaged(StateFamilyJitProvisionRequest request, StateFamily stagedStateFamily,
                                                      String stateFamilyId, String tenantId, String userUuid, long now) {
        List<FamilyMember> members = new ArrayList<>();
        if (stagedStateFamily == null || CollectionUtils.isEmpty(stagedStateFamily.getMembers())) {
            return members;
        }
        boolean headAssigned = false;
        for (StateFamilyMember sm : stagedStateFamily.getMembers()) {
            boolean isSelectedMember = matchesSelectedMember(request, sm);
            boolean isHead = Boolean.TRUE.equals(sm.getIsHead()) || (isSelectedMember && !headAssigned);
            if (isHead) {
                headAssigned = true;
            }
            members.add(toFamilyMemberFromStaged(sm, isSelectedMember, isHead, stateFamilyId, tenantId, userUuid, now));
        }
        return members;
    }

    private FamilyMember toFamilyMemberFromStaged(StateFamilyMember sm, boolean isSelectedMember, boolean isHead,
                                                  String stateFamilyId, String tenantId, String userUuid, long now) {
        String memberUserUuid = isSelectedMember ? userUuid : FamilyConstants.PREFIX_EXT + UUID.randomUUID().toString().substring(0, 16);
        Map<String, Object> memberAdditionalDetails = new HashMap<>();
        putIfNotBlank(memberAdditionalDetails, DETAIL_MEMBER_ID, sm.getMemberId());
        putIfNotBlank(memberAdditionalDetails, DETAIL_NAME, sm.getName());
        putIfNotBlank(memberAdditionalDetails, DETAIL_MOBILE_NUMBER, sm.getMobileNumber());
        putIfNotBlank(memberAdditionalDetails, DETAIL_GENDER, sm.getGender());
        putIfNotBlank(memberAdditionalDetails, DETAIL_AADHAAR_NUMBER, sm.getAadhaarNumber());
        return FamilyMember.builder()
                .id(UUID.randomUUID().toString())
                .memberId(StringUtils.isNotBlank(sm.getMemberId()) ? sm.getMemberId() : UUID.randomUUID().toString())
                .familyId(stateFamilyId)
                .tenantId(tenantId)
                .userUuid(memberUserUuid)
                .name(sm.getName())
                .mobileNumber(sm.getMobileNumber())
                .gender(sm.getGender())
                .relationshipWithHead(resolveStagedRelationship(sm, isHead))
                .isHead(isHead)
                .isVerified(isSelectedMember)
                .active(true)
                .status(MemberStatus.ACTIVE)
                .effectiveFrom(now)
                .additionalDetails(memberAdditionalDetails)
                .auditDetails(AuditDetails.builder()
                        .createdBy(userUuid)
                        .createdTime(now)
                        .lastModifiedBy(userUuid)
                        .lastModifiedTime(now)
                        .build())
                .build();
    }

    private String resolveStagedRelationship(StateFamilyMember sm, boolean isHead) {
        if (StringUtils.isNotBlank(sm.getRelationshipWithHead())
                && !FamilyConstants.LEGACY_RELATIONSHIP_HEAD.equalsIgnoreCase(sm.getRelationshipWithHead())) {
            return sm.getRelationshipWithHead();
        }
        return isHead ? FamilyConstants.RELATIONSHIP_SELF : FamilyConstants.RELATIONSHIP_MEMBER;
    }

    private void putIfNotBlank(Map<String, Object> details, String key, String value) {
        if (StringUtils.isNotBlank(value)) {
            details.put(key, value);
        }
    }

    private String resolveStagedCategory(StateFamily stagedStateFamily) {
        if (stagedStateFamily != null && StringUtils.isNotBlank(stagedStateFamily.getCategory())) {
            return stagedStateFamily.getCategory();
        }
        return FamilyConstants.CATEGORY_GENERAL;
    }

    private Family createFamilyFromStaged(StateFamilyJitProvisionRequest request, String stateFamilyId,
                                          String tenantId, String userUuid, long now) {
        log.info("[STATE-FAMILY-SYNC-SVC] Family DOES NOT exist in UPYOG. Creating new family unit for stateFamilyId: {}",
                stateFamilyId);
        StateFamily stagedStateFamily = findStagedStateFamily(request, stateFamilyId);
        Map<String, Object> additionalDetails = new HashMap<>();
        additionalDetails.put("source", FamilyConstants.SOURCE_STATE_REGISTRY_WRAPPER);
        if (stagedStateFamily != null) {
            additionalDetails.put("stateCode", stagedStateFamily.getStateCode());
            additionalDetails.put("familyName", stagedStateFamily.getFamilyName());
            additionalDetails.put("address", stagedStateFamily.getAddress());
        }
        List<FamilyMember> members = buildMembersFromStaged(request, stagedStateFamily, stateFamilyId, tenantId, userUuid, now);

        // If no members derived from staging, add the authenticated citizen as HoF
        if (members.isEmpty()) {
            FamilyMember hofMember = FamilyMember.builder()
                    .id(UUID.randomUUID().toString())
                    .memberId(UUID.randomUUID().toString())
                    .familyId(stateFamilyId)
                    .tenantId(tenantId)
                    .userUuid(userUuid)
                    .relationshipWithHead(FamilyConstants.RELATIONSHIP_SELF)
                    .isHead(true)
                    .isVerified(true)
                    .active(true)
                    .status(MemberStatus.ACTIVE)
                    .effectiveFrom(now)
                    .auditDetails(AuditDetails.builder()
                            .createdBy(userUuid)
                            .createdTime(now)
                            .lastModifiedBy(userUuid)
                            .lastModifiedTime(now)
                            .build())
                    .build();
            members.add(hofMember);
        }

        Family newFamily = Family.builder()
                .id(UUID.randomUUID().toString())
                .familyId(stateFamilyId)
                .tenantId(tenantId)
                .headUserUuid(userUuid)
                .category(resolveStagedCategory(stagedStateFamily))
                .status(FamilyStatus.ACTIVE)
                .familyType(FamilyConstants.TYPE_STATE_REGISTRY)
                .additionalDetails(additionalDetails)
                .members(members)
                .auditDetails(AuditDetails.builder()
                        .createdBy(userUuid)
                        .createdTime(now)
                        .lastModifiedBy(userUuid)
                        .lastModifiedTime(now)
                        .build())
                .build();

        Family savedFamily = familyRepository.save(newFamily);
        log.info("[STATE-FAMILY-SYNC-SVC] Successfully created Family unit and mapped user in UPYOG: familyId={}",
                savedFamily.getFamilyId());

        return savedFamily;
    }

    /**
     * Builds a sanitized copy of StateFamily with masked Mobile numbers and Aadhaar numbers for UI display.
     */
    private StateFamily buildMaskedCopy(StateFamily original) {
        List<StateFamilyMember> maskedMembers = new ArrayList<>();
        if (!CollectionUtils.isEmpty(original.getMembers())) {
            for (StateFamilyMember m : original.getMembers()) {
                StateFamilyMember copy = StateFamilyMember.builder()
                        .memberId(m.getMemberId())
                        .name(m.getName())
                        .relationshipWithHead(m.getRelationshipWithHead())
                        .isHead(m.getIsHead())
                        .gender(m.getGender())
                        .dob(m.getDob())
                        .isVerified(m.getIsVerified())
                        .userUuid(m.getUserUuid())
                        .maskedMobile(MaskUtils.maskMobile(m.getMobileNumber()))
                        .maskedAadhaar(MaskUtils.maskAadhaar(m.getAadhaarNumber()))
                        .build();
                maskedMembers.add(copy);
            }
        }

        return StateFamily.builder()
                .stateCode(original.getStateCode())
                .stateFamilyId(original.getStateFamilyId())
                .familyName(original.getFamilyName())
                .tenantId(original.getTenantId())
                .category(original.getCategory())
                .address(original.getAddress())
                .members(maskedMembers)
                .build();
    }

    /**
     * Extracts a string field value from an additionalDetails object (supporting JsonNode or Map).
     *
     * @param additionalDetails additionalDetails container object
     * @param fieldName target field name to extract
     * @return extracted string value or null if absent or null
     */
    private String extractFieldFromAdditionalDetails(Object additionalDetails, String fieldName) {
        if (additionalDetails == null) {
            return null;
        }
        if (additionalDetails instanceof JsonNode jsonNode) {
            JsonNode node = jsonNode.get(fieldName);
            return (node != null && !node.isNull()) ? node.asText() : null;
        }
        if (additionalDetails instanceof Map<?, ?> map) {
            Object val = map.get(fieldName);
            return val != null ? val.toString() : null;
        }
        return null;
    }

    /**
     * Converts an arbitrary additionalDetails object into a mutable Map of String to Object.
     *
     * @param additionalDetails additionalDetails container object
     * @return map of key-value attributes
     */
    @SuppressWarnings("unchecked")
    private Map<String, Object> getOrConvertToMap(Object additionalDetails) {
        if (additionalDetails == null) {
            return new HashMap<>();
        }
        if (additionalDetails instanceof Map<?, ?> map) {
            return new HashMap<>((Map<String, Object>) map);
        }
        if (additionalDetails instanceof JsonNode jsonNode) {
            try {
                return objectMapper.convertValue(jsonNode, Map.class);
            } catch (Exception e) {
                log.warn("[STATE-FAMILY-SYNC-SVC] Error converting JsonNode to Map: {}", e.getMessage());
            }
        }
        return new HashMap<>();
    }

    private record MemberMappingContext(
            StateFamilyMember stagedMember,
            String userUuid,
            long now,
            String targetMemberId,
            String targetMobile,
            String targetAadhaar) {
    }
}
