package org.upyog.family.domain.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.egov.common.contract.request.RequestInfo;
import org.upyog.family.config.FamilyConfiguration;
import org.upyog.family.domain.model.FamilyStatus;
import org.upyog.family.domain.model.LineageActionType;
import org.upyog.family.domain.service.asset.FamilyMemberAssetService;
import org.upyog.family.domain.validator.FamilyValidator;
import org.upyog.family.persistence.repository.FamilyRepository;
import org.upyog.family.persistence.repository.IdGenRepository;
import org.upyog.family.persistence.repository.UserClient;
import org.upyog.family.util.CitizenProfileEnricher;
import org.upyog.family.util.FamilyConstants;
import org.upyog.family.util.FamilyDetailEnricher;
import org.upyog.family.util.KafkaProducer;
import org.upyog.family.util.MaskUtils;
import org.upyog.family.web.contract.AuditDetails;
import org.upyog.family.web.contract.CitizenProfile;
import org.upyog.family.web.contract.Family;
import org.upyog.family.web.contract.FamilyDocument;
import org.upyog.family.web.contract.FamilyLineage;
import org.upyog.family.web.contract.FamilyMember;
import org.upyog.family.web.contract.FamilyMergeRequest;
import org.upyog.family.web.contract.FamilyRequest;
import org.upyog.family.web.contract.FamilySearchCriteria;
import org.upyog.family.web.contract.FamilySplitRequest;
import org.upyog.family.web.contract.UserProperty;
import org.upyog.family.web.contract.UserVehicleDetail;
import org.upyog.family.web.contract.Workflow;
import org.upyog.family.web.contract.workflow.State;
import org.egov.tracer.model.CustomException;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Core business orchestrator implementation for the UPYOG Family Registry.
 *
 * <p>Implements {@link FamilyService} managing all household lifecycle events including creation,
 * query resolution with citizen demographic enrichment, metadata and member updates, household split,
 * and household consolidation (merge). Adheres to transactional boundaries and coordinates asynchronous
 * database indexing via Kafka persister topics.</p>
 *
 * <p><b>Thread Safety &amp; Architecture:</b></p>
 * <ul>
 *   <li>Stateless Spring {@link Service} singleton with constructor-injected thread-safe components.</li>
 *   <li>Database write operations are demarcated with {@link Transactional} semantics to maintain local consistency
 *       prior to dispatching events to distributed Kafka topics.</li>
 * </ul>
 *
 * @author UPYOG Team
 * @since 1.0.0
 */
@Service
@Slf4j
public class FamilyServiceImpl implements FamilyService {

    private final FamilyRepository familyRepository;
    private final FamilyValidator familyValidator;
    private final IdGenRepository idGenRepository;
    private final UserClient userClient;
    private final KafkaProducer kafkaProducer;
    private final FamilyConfiguration configuration;
    private final WorkflowService workflowService;
    private final ObjectMapper objectMapper;
    private final FamilyMemberAssetService memberAssetService;
    private static Boolean cachedWorkflowEnabled;

    /**
     * Constructs a new {@code FamilyServiceImpl} with all required service dependencies,
     * optional workflow service integration, and JSON object mapper (without asset service,
     * preserved for backwards compatibility with unit tests).
     *
     * @param familyRepository repository for database persistence
     * @param familyValidator  domain validator component
     * @param idGenRepository  ID generation service repository
     * @param userClient       client for user registry service
     * @param kafkaProducer    Kafka message producer
     * @param configuration    family module application configuration
     * @param workflowService  optional workflow lifecycle integration service
     * @param objectMapper     optional Jackson object mapper instance
     */
    public FamilyServiceImpl(FamilyRepository familyRepository,
                             FamilyValidator familyValidator,
                             IdGenRepository idGenRepository,
                             UserClient userClient,
                             KafkaProducer kafkaProducer,
                             FamilyConfiguration configuration,
                             WorkflowService workflowService,
                             ObjectMapper objectMapper) {
        this(familyRepository, familyValidator, idGenRepository, userClient, kafkaProducer, configuration, workflowService, objectMapper, null);
    }

    /**
     * Constructs a new {@code FamilyServiceImpl} with all required service dependencies,
     * optional workflow service integration, JSON object mapper, and local member asset persistence service.
     *
     * @param familyRepository   repository for database persistence
     * @param familyValidator    domain validator component
     * @param idGenRepository    ID generation service repository
     * @param userClient         client for user registry service
     * @param kafkaProducer      Kafka message producer
     * @param configuration      family module application configuration
     * @param workflowService    optional workflow lifecycle integration service
     * @param objectMapper       optional Jackson object mapper instance
     * @param memberAssetService optional local member asset persistence and enrichment service
     */
    @Autowired
    public FamilyServiceImpl(FamilyRepository familyRepository,
                             FamilyValidator familyValidator,
                             IdGenRepository idGenRepository,
                             UserClient userClient,
                             KafkaProducer kafkaProducer,
                             FamilyConfiguration configuration,
                             @Autowired(required = false) WorkflowService workflowService,
                             @Autowired(required = false) ObjectMapper objectMapper,
                             @Autowired(required = false) FamilyMemberAssetService memberAssetService) {
        this.familyRepository = familyRepository;
        this.familyValidator = familyValidator;
        this.idGenRepository = idGenRepository;
        this.userClient = userClient;
        this.kafkaProducer = kafkaProducer;
        this.configuration = configuration;
        this.workflowService = workflowService;
        this.objectMapper = objectMapper != null ? objectMapper : new ObjectMapper();
        this.memberAssetService = memberAssetService;
    }

    /**
     * Creates a new household Family Unit in UPYOG with sequential ID and Application Number generation,
     * audit logging, member asset synchronization, workflow application status initialization, and Kafka persistence.
     *
     * <p>Executes the following operations sequentially:</p>
     * <ol>
     *   <li>Enforces statutory and domain validations via {@link FamilyValidator#validateCreate}.</li>
     *   <li>Generates a globally unique formatted {@code familyId} using {@link IdGenRepository#generateFamilyId}.</li>
     *   <li>Generates a unique sequential {@code applicationNo} using {@link IdGenRepository#generateApplicationNo}
     *       backed by IdGen format template {@code family.application.num}.</li>
     *   <li>Decorates household and all member/document sub-entities with system audit metadata and default {@link FamilyStatus#ACTIVE}.</li>
     *   <li>Persists declared member assets in {@code upyog-family-service} prior to Kafka persistence.</li>
     *   <li>Transitions workflow state via {@link WorkflowService#updateWorkflowStatus} to establish {@code applicationStatus}
     *       (e.g. {@code PENDING_FOR_APPROVAL}) without mutating the household operational status.</li>
     *   <li>Enqueues the complete creation command to the Kafka topic {@code configuration.getCreateFamilyTopic()}.</li>
     *   <li>Enriches the returned aggregate with live citizen profiles from {@code egov-user}.</li>
     * </ol>
     *
     * @param request the family creation request containing metadata, Head of Family, and members; must not be {@code null}.
     * @return the created {@link Family} aggregate populated with {@code familyId}, {@code applicationNo}, and enriched member profiles.
     * @throws CustomException if validation fails (e.g. invalid tenant, missing or multiple heads, duplicate member UUIDs,
     *                         or multi-family exclusivity violation) or if inter-service dependencies fail.
     */
    @Override
    @Transactional
    public Family createFamily(FamilyRequest request) {
        log.info("[UPYOG-FAMILY-SERVICE] Creating family for tenant: {}", request.getFamily().getTenantId());

        familyValidator.validateCreate(request);

        Family family = request.getFamily();
        RequestInfo requestInfo = request.getRequestInfo();
        String userUuid = resolveActorUuid(requestInfo);
        Long now = System.currentTimeMillis();

        initializeCreatedFamily(family, requestInfo, userUuid, now);
        persistCreatedMemberAssets(family, requestInfo);

        // 4. Workflow transition integration (executed only when is.workflow.enabled=true)
        handleWorkflowTransition(requestInfo, family, family.getWorkflow(), userUuid, now, false);

        // 5. Persist to Database via Kafka Persister (standard UPYOG pattern)
        kafkaProducer.push(configuration.getCreateFamilyTopic(), request);

        // 6. Sync demographic updates (e.g. emailId, parent/spouse names, caste) to egov-user
        CitizenProfileEnricher.syncMemberProfiles(family.getMembers(), userClient, family.getTenantId(), requestInfo);

        // 7. Enrich citizen demographics
        enrichCitizenDemographics(Collections.singletonList(family), requestInfo);

        log.info("[UPYOG-FAMILY-SERVICE] Successfully queued family creation to Kafka persister: {}", family.getFamilyId());
        return family;
    }

    /**
     * Searches Family Units based on query filters (family ID, member UUID, mobile, or tenant) and enriches results.
     *
     * <p>If {@code mobileNumber} is provided in the search criteria without a {@code memberUserUuid}, the service
     * first contacts {@code egov-user} via {@link UserClient#searchUsersByMobile} to resolve the citizen UUID.
     * Returns an empty list if no user matches the supplied mobile. Matched households from {@link FamilyRepository}
     * are subsequently decorated with citizen profiles via {@link #enrichCitizenDemographics}.</p>
     *
     * @param criteria query criteria containing filter attributes; must include valid {@code tenantId}.
     * @param requestInfo UPYOG request context envelope containing the authorization token for inter-service communication.
     * @return a {@link List} of matching {@link Family} aggregates with fully populated member demographics; never {@code null}.
     * @throws CustomException if {@code criteria} is {@code null} or {@code tenantId} is missing.
     */
    @Override
    public List<Family> searchFamilies(FamilySearchCriteria criteria, RequestInfo requestInfo) {
        log.info("[UPYOG-FAMILY-SERVICE] Searching families for tenant: {}, familyId: {}, member: {}",
                criteria.getTenantId(), criteria.getFamilyId(), criteria.getMemberUserUuid());

        // Resolve member UUID from mobile number if mobile is passed
        if (StringUtils.isNotBlank(criteria.getMobileNumber()) && StringUtils.isBlank(criteria.getMemberUserUuid())) {
            List<CitizenProfile> matchedProfiles = userClient.searchUsersByMobile(criteria.getMobileNumber(), criteria.getTenantId(), requestInfo);
            if (matchedProfiles != null && !matchedProfiles.isEmpty()) {
                criteria.setMemberUserUuid(matchedProfiles.get(0).getUuid());
            } else {
                log.info("[UPYOG-FAMILY-SERVICE] No citizen found for mobile: {}. Returning empty.", MaskUtils.maskMobile(criteria.getMobileNumber()));
                return Collections.emptyList();
            }
        }

        List<Family> families = familyRepository.search(criteria);
        if (families.isEmpty()) {
            return Collections.emptyList();
        }

        boolean detailedSearch = isDetailedSearch(criteria);
        enrichCitizenDemographics(families, criteria, requestInfo, detailedSearch);
        return families;
    }

    /**
     * Updates an existing Family Unit's metadata, active member roster, and workflow lifecycle status in UPYOG.
     *
     * <p>Executes the following operations atomically:</p>
     * <ol>
     *   <li>Retrieves the existing family record from database and enforces validations via {@link FamilyValidator#validateUpdate}.</li>
     *   <li>Stamps audit attributes (caller UUID and modification epoch timestamp).</li>
     *   <li>Merges modified attributes (category, Head of Family UUID, certificate ID, additionalDetails, members, documents).</li>
     *   <li>Selectively persists modified/new declared member assets in {@code upyog-family-service}.</li>
     *   <li>Transitions workflow state via {@link WorkflowService#updateWorkflowStatus} updating {@code applicationStatus}
     *       without altering the household operational {@code status}.</li>
     *   <li>If workflow action is {@code APPROVE}, stamps {@code approvedBy} with the approver UUID and {@code approvalDate}
     *       with the current epoch timestamp.</li>
     *   <li>Dispatches the updated aggregate to Kafka topic {@code configuration.getUpdateFamilyTopic()} for asynchronous persistence.</li>
     *   <li>Enriches returned member records with live demographic profiles from {@code egov-user}.</li>
     * </ol>
     *
     * @param request the family update request containing modified attributes and the active {@link RequestInfo}; must not be {@code null}.
     * @return the updated and enriched {@link Family} aggregate.
     * @throws CustomException if:
     *         <ul>
     *           <li>Target family is not found in database (Code: {@code FAMILY_NOT_FOUND})</li>
     *           <li>Caller does not have permission to mutate the family (Code: {@code UNAUTHORIZED_ACCESS})</li>
     *           <li>The updated member list lacks an active Head of Family (Code: {@code HEAD_OF_FAMILY_REQUIRED})</li>
     *           <li>Workflow transition or asset synchronization fails</li>
     *         </ul>
     */
    @Override
    @Transactional
    public Family updateFamily(FamilyRequest request) {
        Family updatePayload = request.getFamily();
        log.info("[UPYOG-FAMILY-SERVICE] Updating family: {}", updatePayload.getFamilyId());

        FamilySearchCriteria criteria = FamilySearchCriteria.builder()
                .familyId(updatePayload.getFamilyId())
                .tenantId(updatePayload.getTenantId())
                .build();

        List<Family> existingList = familyRepository.search(criteria);
        if (existingList.isEmpty()) {
            throw new CustomException(FamilyConstants.ERROR_FAMILY_NOT_FOUND, FamilyConstants.MSG_FAMILY_NOT_FOUND_PREFIX + updatePayload.getFamilyId());
        }

        Family existingFamily = existingList.get(0);
        familyValidator.validateUpdate(request, existingFamily);

        RequestInfo requestInfo = request.getRequestInfo();
        String userUuid = resolveActorUuid(requestInfo);
        Long now = System.currentTimeMillis();

        existingFamily.getAuditDetails().setLastModifiedBy(userUuid);
        existingFamily.getAuditDetails().setLastModifiedTime(now);

        applyFamilyFieldUpdates(existingFamily, updatePayload);

        List<FamilyMember> previousMembers = existingFamily.getMembers() != null
                ? new ArrayList<>(existingFamily.getMembers())
                : Collections.emptyList();

        mergeIncomingMembers(existingFamily, updatePayload, previousMembers, requestInfo, userUuid, now);
        mergeIncomingDocuments(existingFamily, updatePayload, userUuid, now);
        persistUpdatedMemberAssets(existingFamily, updatePayload, previousMembers, requestInfo);

        if (StringUtils.isNotBlank(updatePayload.getFamilyCertificateId())) {
            existingFamily.setFamilyCertificateId(updatePayload.getFamilyCertificateId());
        }

        // Workflow transition integration (executed only when is.workflow.enabled=true)
        handleWorkflowTransition(requestInfo, existingFamily, updatePayload.getWorkflow(), userUuid, now, true);

        // Asynchronously persist via Kafka Persister (standard UPYOG pattern)
        kafkaProducer.push(configuration.getUpdateFamilyTopic(), new FamilyRequest(requestInfo, existingFamily));

        CitizenProfileEnricher.syncMemberProfiles(updatePayload.getMembers(), userClient, existingFamily.getTenantId(), requestInfo);

        enrichCitizenDemographics(Collections.singletonList(existingFamily), requestInfo);
        return existingFamily;
    }

    /**
     * Splits an existing Family Unit into a child family in UPYOG, recording full genealogical lineage.
     *
     * <p>Executes the following operations atomically within a database transaction:</p>
     * <ol>
     *   <li>Retrieves and validates the parent family using {@link FamilyValidator#validateSplit}.</li>
     *   <li>Soft-deactivates splitting members from the parent family, setting {@code active = false} and {@code effectiveTo = now}.</li>
     *   <li>Generates a new sequential {@code familyId} for the child household unit via {@link IdGenRepository}.</li>
     *   <li>Assigns the designated {@code newFamilyHeadUserUuid} as the child unit's HoF.</li>
     *   <li>Appends an immutable genealogical audit record to the {@code ug_family_lineage} table.</li>
     *   <li>Pushes update events to Kafka topics for both parent and child units.</li>
     * </ol>
     *
     * @param request the family split request containing parent family ID, splitting member UUIDs, and new HoF UUID.
     * @return the newly formed child {@link Family} aggregate populated with migrated active members.
     * @throws CustomException if parent family is missing/inactive, splitting members are invalid, or new head is not part of the split.
     */
    @Override
    @Transactional
    public Family splitFamily(FamilySplitRequest request) {
        log.info("[UPYOG-FAMILY-SERVICE] Splitting family: parent={}", request.getParentFamilyId());

        Family parentFamily = familyRepository.findByFamilyIdAndTenantId(request.getParentFamilyId(), request.getTenantId())
                .orElseThrow(() -> new CustomException(FamilyConstants.ERROR_FAMILY_NOT_FOUND, FamilyConstants.MSG_PARENT_FAMILY_NOT_FOUND_PREFIX + request.getParentFamilyId()));
        familyValidator.validateSplit(request, parentFamily);

        RequestInfo requestInfo = request.getRequestInfo();
        String userUuid = resolveActorUuid(requestInfo);
        Long now = System.currentTimeMillis();

        List<FamilyMember> splittingMembers = deactivateAndCopySplittingMembers(request, parentFamily, userUuid, now);

        // Update parent family via Kafka persister
        parentFamily.getAuditDetails().setLastModifiedBy(userUuid);
        parentFamily.getAuditDetails().setLastModifiedTime(now);
        kafkaProducer.push(configuration.getUpdateFamilyTopic(), new FamilyRequest(requestInfo, parentFamily));

        // 2. Create new child family unit via Kafka persister
        String newFamilyId = idGenRepository.generateFamilyId(requestInfo, request.getTenantId());
        assignMemberIdentifiers(splittingMembers, requestInfo, request.getTenantId());
        Family childFamily = Family.builder()
                .id(UUID.randomUUID().toString())
                .familyId(newFamilyId)
                .tenantId(request.getTenantId())
                .headUserUuid(request.getNewFamilyHeadUserUuid())
                .status(FamilyStatus.ACTIVE)
                .familyType(parentFamily.getFamilyType() != null ? parentFamily.getFamilyType() : FamilyConstants.TYPE_UPYOG_INTERNAL)
                .category(parentFamily.getCategory())
                .members(splittingMembers)
                .documents(request.getDocuments() != null ? request.getDocuments() : new ArrayList<>())
                .auditDetails(AuditDetails.builder()
                        .createdBy(userUuid)
                        .createdTime(now)
                        .lastModifiedBy(userUuid)
                        .lastModifiedTime(now)
                        .build())
                .build();

        kafkaProducer.push(configuration.getCreateFamilyTopic(), new FamilyRequest(requestInfo, childFamily));

        // 3. Record lineage history
        FamilyLineage lineage = FamilyLineage.builder()
                .parentFamilyId(parentFamily.getFamilyId())
                .childFamilyId(newFamilyId)
                .actionType(LineageActionType.SPLIT)
                .reason(request.getReason())
                .createdTime(now)
                .build();
        familyRepository.saveLineage(lineage);

        kafkaProducer.push(configuration.getSplitFamilyTopic(), request);

        enrichCitizenDemographics(Collections.singletonList(childFamily), requestInfo);
        return childFamily;
    }

    /**
     * Merges two existing Family Units into a consolidated household unit in UPYOG.
     *
     * <p>Executes the following operations atomically within a database transaction:</p>
     * <ol>
     *   <li>Validates participating families via {@link FamilyValidator#validateMerge}.</li>
     *   <li>Deactivates members in the merging family and appends them as active members in the surviving family.</li>
     *   <li>Marks the merging family status as {@link FamilyStatus#MERGED}.</li>
     *   <li>Applies the {@code commonHeadUserUuid} across the consolidated surviving unit.</li>
     *   <li>Persists an immutable {@link FamilyLineage} record linking the two units with action type {@link LineageActionType#MERGE}.</li>
     *   <li>Dispatches Kafka events to persister topics for database synchronization.</li>
     *   <li>Enriches the surviving family's members with citizen identity details from {@code egov-user}.</li>
     * </ol>
     *
     * @param request the family merge request containing surviving and merging family IDs, common HoF UUID, and reason.
     * @return the consolidated surviving {@link Family} aggregate.
     * @throws CustomException if either family is missing or not active, tenants differ, or the common head is invalid.
     */
    @Override
    @Transactional
    public Family mergeFamily(FamilyMergeRequest request) {
        log.info("[UPYOG-FAMILY-SERVICE] Merging family: merging={} into surviving={}",
                request.getMergingFamilyId(), request.getSurvivingFamilyId());

        Family survivingFamily = familyRepository.findByFamilyIdAndTenantId(request.getSurvivingFamilyId(), request.getTenantId()).orElse(null);
        Family mergingFamily = familyRepository.findByFamilyIdAndTenantId(request.getMergingFamilyId(), request.getTenantId()).orElse(null);

        familyValidator.validateMerge(request, survivingFamily, mergingFamily);

        RequestInfo requestInfo = request.getRequestInfo();
        String userUuid = resolveActorUuid(requestInfo);
        Long now = System.currentTimeMillis();

        transferActiveMembersToSurvivor(request, mergingFamily, survivingFamily, userUuid, now);

        // Deactivate merging family via Kafka persister
        mergingFamily.setStatus(FamilyStatus.MERGED);
        mergingFamily.getAuditDetails().setLastModifiedBy(userUuid);
        mergingFamily.getAuditDetails().setLastModifiedTime(now);
        kafkaProducer.push(configuration.getUpdateFamilyTopic(), new FamilyRequest(requestInfo, mergingFamily));

        // Update surviving family with designated common HoF via Kafka persister
        if (StringUtils.isBlank(survivingFamily.getFamilyType())) {
            survivingFamily.setFamilyType(FamilyConstants.TYPE_UPYOG_INTERNAL);
        }
        survivingFamily.setHeadUserUuid(request.getCommonHeadUserUuid());
        assignMemberIdentifiers(survivingFamily.getMembers(), requestInfo, request.getTenantId());
        for (FamilyMember m : survivingFamily.getMembers()) {
            m.setIsHead(m.getUserUuid().equals(request.getCommonHeadUserUuid()));
        }
        survivingFamily.getAuditDetails().setLastModifiedBy(userUuid);
        survivingFamily.getAuditDetails().setLastModifiedTime(now);

        kafkaProducer.push(configuration.getUpdateFamilyTopic(), new FamilyRequest(requestInfo, survivingFamily));

        // 2. Record lineage
        FamilyLineage lineage = FamilyLineage.builder()
                .parentFamilyId(mergingFamily.getFamilyId())
                .childFamilyId(survivingFamily.getFamilyId())
                .actionType(LineageActionType.MERGE)
                .reason(request.getReason())
                .createdTime(now)
                .build();
        familyRepository.saveLineage(lineage);

        kafkaProducer.push(configuration.getMergeFamilyTopic(), request);

        enrichCitizenDemographics(Collections.singletonList(survivingFamily), requestInfo);
        return survivingFamily;
    }

    private List<FamilyMember> deactivateAndCopySplittingMembers(FamilySplitRequest request, Family parentFamily,
                                                                 String userUuid, Long now) {
        List<FamilyMember> splittingMembers = new ArrayList<>();
        for (FamilyMember member : parentFamily.getMembers()) {
            if (!request.getSplittingMemberUserUuids().contains(member.getUserUuid())) {
                continue;
            }
            deactivateMember(member, userUuid, now);
            splittingMembers.add(copyMemberToNewUnit(member, request.getTenantId(),
                    request.getNewFamilyHeadUserUuid(), now));
        }
        return splittingMembers;
    }

    private void transferActiveMembersToSurvivor(FamilyMergeRequest request, Family mergingFamily,
                                                 Family survivingFamily, String userUuid, Long now) {
        for (FamilyMember member : mergingFamily.getMembers()) {
            if (!Boolean.TRUE.equals(member.getActive())) {
                continue;
            }
            deactivateMember(member, userUuid, now);
            survivingFamily.getMembers().add(copyMemberForMerge(member, request.getTenantId(),
                    request.getCommonHeadUserUuid(), now));
        }
    }

    private void deactivateMember(FamilyMember member, String userUuid, Long now) {
        member.setActive(false);
        member.setEffectiveTo(now);
        if (member.getAuditDetails() == null) {
            member.setAuditDetails(AuditDetails.builder().createdBy(userUuid).createdTime(now).build());
        }
        member.getAuditDetails().setLastModifiedBy(userUuid);
        member.getAuditDetails().setLastModifiedTime(now);
    }

    private FamilyMember copyMemberToNewUnit(FamilyMember member, String tenantId, String newHeadUuid, Long now) {
        boolean isNewHead = member.getUserUuid().equals(newHeadUuid);
        return FamilyMember.builder()
                .userUuid(member.getUserUuid())
                .tenantId(tenantId)
                .relationshipWithHead(isNewHead ? FamilyConstants.RELATIONSHIP_SELF : member.getRelationshipWithHead())
                .isHead(isNewHead)
                .isVerified(member.getIsVerified())
                .active(true)
                .effectiveFrom(now)
                .additionalDetails(member.getAdditionalDetails())
                .build();
    }

    private FamilyMember copyMemberForMerge(FamilyMember member, String tenantId, String commonHeadUuid, Long now) {
        boolean isCommonHead = member.getUserUuid().equals(commonHeadUuid);
        return FamilyMember.builder()
                .id(UUID.randomUUID().toString())
                .memberId(member.getMemberId())
                .userUuid(member.getUserUuid())
                .tenantId(tenantId)
                .relationshipWithHead(isCommonHead ? FamilyConstants.RELATIONSHIP_SELF : member.getRelationshipWithHead())
                .isHead(isCommonHead)
                .isVerified(member.getIsVerified())
                .active(true)
                .effectiveFrom(now)
                .additionalDetails(member.getAdditionalDetails())
                .build();
    }

    private String resolveActorUuid(RequestInfo requestInfo) {
        if (requestInfo != null && requestInfo.getUserInfo() != null) {
            return requestInfo.getUserInfo().getUuid();
        }
        return FamilyConstants.SYSTEM_USER;
    }

    private void initializeCreatedFamily(Family family, RequestInfo requestInfo, String userUuid, Long now) {
        String familyId = idGenRepository.generateFamilyId(requestInfo, family.getTenantId());
        family.setFamilyId(familyId);
        family.setApplicationNo(idGenRepository.generateApplicationNo(requestInfo, family.getTenantId()));
        family.setStatus(FamilyStatus.ACTIVE);
        if (StringUtils.isBlank(family.getFamilySource())) {
            family.setFamilySource(FamilyConstants.SOURCE_CITIZEN_PORTAL);
        }
        if (StringUtils.isBlank(family.getFamilyType())) {
            family.setFamilyType(FamilyConstants.TYPE_UPYOG_INTERNAL);
        }
        AuditDetails auditDetails = AuditDetails.builder()
                .createdBy(userUuid)
                .createdTime(now)
                .lastModifiedBy(userUuid)
                .lastModifiedTime(now)
                .build();
        family.setAuditDetails(auditDetails);
        if (StringUtils.isBlank(family.getId())) {
            family.setId(UUID.randomUUID().toString());
        }
        FamilyDetailEnricher.enrichFamilyAddressDetails(family, familyId, auditDetails);
        enrichCreatedMembers(family, requestInfo, familyId, auditDetails, now);
        enrichCreatedDocuments(family, familyId, auditDetails);
    }

    private void enrichCreatedMembers(Family family, RequestInfo requestInfo, String familyId,
                                      AuditDetails auditDetails, Long now) {
        List<FamilyMember> members = family.getMembers();
        if (members == null || members.isEmpty()) {
            return;
        }
        assignMemberIdentifiers(members, requestInfo, family.getTenantId());
        for (FamilyMember member : members) {
            member.setFamilyId(familyId);
            member.setTenantId(family.getTenantId());
            if (member.getActive() == null) {
                member.setActive(true);
            }
            if (member.getEffectiveFrom() == null) {
                member.setEffectiveFrom(now);
            }
            member.setAuditDetails(auditDetails);
            FamilyDetailEnricher.enrichMemberChildLists(member, family.getTenantId(), auditDetails);
        }
    }

    private void enrichCreatedDocuments(Family family, String familyId, AuditDetails auditDetails) {
        if (family.getDocuments() == null) {
            return;
        }
        for (FamilyDocument doc : family.getDocuments()) {
            FamilyDetailEnricher.enrichDocument(doc, familyId, FamilyConstants.DOC_OWNER_FAMILY, family.getTenantId(), auditDetails);
        }
    }

    private void persistCreatedMemberAssets(Family family, RequestInfo requestInfo) {
        List<FamilyMember> members = family.getMembers();
        if (members == null || members.isEmpty()) {
            recordAssetSyncStatus(family, FamilyConstants.ASSET_SYNC_STATUS_NOT_APPLICABLE);
            return;
        }
        boolean hasAssets = hasDeclaredAssets(members);
        if (memberAssetService != null) {
            memberAssetService.persistMemberAssets(members, family.getTenantId(), requestInfo);
        }
        recordAssetSyncStatus(family, FamilyConstants.STATUS_SUCCESS);
        log.info("[UPYOG-FAMILY-SERVICE] Persisted member assets in family service for family: {}, hasDeclaredAssets: {}",
                family.getFamilyId(), hasAssets);
    }

    private void applyFamilyFieldUpdates(Family existingFamily, Family updatePayload) {
        if (StringUtils.isNotBlank(updatePayload.getCategory())) {
            existingFamily.setCategory(updatePayload.getCategory());
        }
        if (StringUtils.isNotBlank(updatePayload.getOccupation())) {
            existingFamily.setOccupation(updatePayload.getOccupation());
        }
        if (StringUtils.isNotBlank(updatePayload.getHeadUserUuid())) {
            existingFamily.setHeadUserUuid(updatePayload.getHeadUserUuid());
        }
        if (updatePayload.getAdditionalDetails() != null) {
            existingFamily.setAdditionalDetails(updatePayload.getAdditionalDetails());
        }
        if (updatePayload.getAddressDetails() != null) {
            existingFamily.setAddressDetails(updatePayload.getAddressDetails());
            FamilyDetailEnricher.enrichFamilyAddressDetails(existingFamily, existingFamily.getFamilyId(), existingFamily.getAuditDetails());
        }
    }

    private void mergeIncomingMembers(Family existingFamily, Family updatePayload, List<FamilyMember> previousMembers,
                                      RequestInfo requestInfo, String userUuid, Long now) {
        if (updatePayload.getMembers() == null) {
            return;
        }
        Map<String, FamilyMember> prevByUserUuid = new HashMap<>();
        for (FamilyMember pm : previousMembers) {
            if (StringUtils.isNotBlank(pm.getUserUuid())) {
                prevByUserUuid.putIfAbsent(pm.getUserUuid(), pm);
            }
        }
        existingFamily.setMembers(updatePayload.getMembers());
        for (FamilyMember member : existingFamily.getMembers()) {
            copyStableMemberIdentifiers(member, prevByUserUuid);
            member.setFamilyId(existingFamily.getFamilyId());
            member.setTenantId(existingFamily.getTenantId());
            if (member.getAuditDetails() == null) {
                member.setAuditDetails(existingFamily.getAuditDetails());
            } else {
                member.getAuditDetails().setLastModifiedBy(userUuid);
                member.getAuditDetails().setLastModifiedTime(now);
            }
        }
        assignMemberIdentifiers(existingFamily.getMembers(), requestInfo, existingFamily.getTenantId());
        for (FamilyMember member : existingFamily.getMembers()) {
            FamilyDetailEnricher.enrichMemberChildLists(member, existingFamily.getTenantId(), member.getAuditDetails());
        }
    }

    private void copyStableMemberIdentifiers(FamilyMember member, Map<String, FamilyMember> prevByUserUuid) {
        FamilyMember matchedPrev = StringUtils.isNotBlank(member.getUserUuid())
                ? prevByUserUuid.get(member.getUserUuid())
                : null;
        if (matchedPrev == null) {
            return;
        }
        if (StringUtils.isBlank(member.getId()) && StringUtils.isNotBlank(matchedPrev.getId())) {
            member.setId(matchedPrev.getId());
        }
        if (StringUtils.isBlank(member.getMemberId()) && StringUtils.isNotBlank(matchedPrev.getMemberId())) {
            member.setMemberId(matchedPrev.getMemberId());
        }
    }

    private void mergeIncomingDocuments(Family existingFamily, Family updatePayload, String userUuid, Long now) {
        if (updatePayload.getDocuments() == null) {
            return;
        }
        existingFamily.setDocuments(updatePayload.getDocuments());
        for (FamilyDocument document : existingFamily.getDocuments()) {
            AuditDetails docAudit = document.getAuditDetails() != null ? document.getAuditDetails() : existingFamily.getAuditDetails();
            if (document.getAuditDetails() != null) {
                docAudit.setLastModifiedBy(userUuid);
                docAudit.setLastModifiedTime(now);
            }
            FamilyDetailEnricher.enrichDocument(document, existingFamily.getFamilyId(), FamilyConstants.DOC_OWNER_FAMILY,
                    existingFamily.getTenantId(), docAudit);
        }
    }

    private void persistUpdatedMemberAssets(Family existingFamily, Family updatePayload,
                                            List<FamilyMember> previousMembers, RequestInfo requestInfo) {
        List<FamilyMember> membersToSync = getMembersRequiringAssetSync(updatePayload.getMembers(), previousMembers);
        if (membersToSync.isEmpty()) {
            recordAssetSyncStatus(existingFamily, FamilyConstants.ASSET_SYNC_STATUS_NOT_APPLICABLE);
            log.debug("[UPYOG-FAMILY-SERVICE] No modified members with declared assets to persist for family update: {}",
                    existingFamily.getFamilyId());
            return;
        }
        if (memberAssetService != null) {
            memberAssetService.persistMemberAssets(membersToSync, existingFamily.getTenantId(), requestInfo);
        }
        recordAssetSyncStatus(existingFamily, FamilyConstants.STATUS_SUCCESS);
        log.info("[UPYOG-FAMILY-SERVICE] Successfully persisted {} modified/new member(s) declared assets for family: {}",
                membersToSync.size(), existingFamily.getFamilyId());
    }

    /**
     * Assigns random UUID primary keys ({@code id}) and generated member business identifiers
     * ({@code memberId}) when missing on family members.
     */
    private void assignMemberIdentifiers(List<FamilyMember> members, RequestInfo requestInfo, String tenantId) {
        if (members == null || members.isEmpty()) {
            return;
        }
        List<String> generatedMemberIds = generateMissingMemberIds(members, requestInfo, tenantId);
        int memberIdIdx = 0;
        for (FamilyMember member : members) {
            if (StringUtils.isBlank(member.getId())) {
                member.setId(UUID.randomUUID().toString());
            }
            if (StringUtils.isBlank(member.getMemberId())) {
                member.setMemberId(nextGeneratedMemberId(generatedMemberIds, memberIdIdx));
                if (memberIdIdx < generatedMemberIds.size()
                        && StringUtils.isNotBlank(generatedMemberIds.get(memberIdIdx))) {
                    memberIdIdx++;
                }
            }
        }
    }

    private List<String> generateMissingMemberIds(List<FamilyMember> members, RequestInfo requestInfo, String tenantId) {
        int unassignedCount = (int) members.stream()
                .filter(m -> StringUtils.isBlank(m.getMemberId()))
                .count();
        if (unassignedCount <= 0 || idGenRepository == null) {
            return Collections.emptyList();
        }
        try {
            List<String> generated = idGenRepository.generateMemberIds(requestInfo, tenantId, unassignedCount);
            return generated != null ? generated : Collections.emptyList();
        } catch (Exception e) {
            log.warn("[UPYOG-FAMILY-SERVICE] IdGen failed to generate member IDs, falling back to UUID: {}", e.getMessage());
            return Collections.emptyList();
        }
    }

    private String nextGeneratedMemberId(List<String> generatedMemberIds, int memberIdIdx) {
        if (generatedMemberIds != null && memberIdIdx < generatedMemberIds.size()
                && StringUtils.isNotBlank(generatedMemberIds.get(memberIdIdx))) {
            return generatedMemberIds.get(memberIdIdx);
        }
        return UUID.randomUUID().toString();
    }

    /**
     * Enriches a collection of {@link Family} aggregates with live citizen demographic details
     * and declared member assets (full mode) for mutations and detailed searches.
     *
     * @param families    the list of family aggregates whose members require enrichment; may be {@code null}.
     * @param requestInfo the active request context containing auth tokens for inter-service communication.
     */
    private void enrichCitizenDemographics(List<Family> families, RequestInfo requestInfo) {
        enrichCitizenDemographics(families, null, requestInfo, true);
    }

    /**
     * Enriches {@link Family} aggregates according to the search granularity:
     * <ul>
     *   <li><b>Detailed</b> ({@code familyId}, {@code familyIds}, or {@code applicationNo} provided):
     *       resolves full user profiles (demographics, addresses, KYC documents) via {@link UserClient#searchFullProfilesByUuids}
     *       and populates member assets (properties, income, vehicles) via {@link FamilyMemberAssetService}.</li>
     *   <li><b>Basic</b> (searching by user, e.g. {@code memberUserUuid}, {@code mobileNumber}, {@code headUserUuid}):
     *       resolves basic citizen summary info and omits heavy nested details (addresses, documents, assets).</li>
     * </ul>
     *
     * @param families    resolved family aggregates
     * @param criteria    optional search criteria
     * @param requestInfo request context envelope
     * @param detailed    true for complete details, false for basic summary details
     */
    private void enrichCitizenDemographics(List<Family> families,
                                           FamilySearchCriteria criteria,
                                           RequestInfo requestInfo,
                                           boolean detailed) {
        if (families == null || families.isEmpty()) {
            return;
        }

        String effectiveTenant = (criteria != null && StringUtils.isNotBlank(criteria.getTenantId()))
                ? criteria.getTenantId()
                : families.get(0).getTenantId();
        CitizenProfileEnricher.enrichFamilies(families, userClient, effectiveTenant, requestInfo, detailed);

        if (!detailed) {
            for (Family family : families) {
                stripDetailedFieldsForBasicSearch(family);
            }
        } else if (memberAssetService != null) {
            memberAssetService.enrichFamilyMemberAssets(families, requestInfo);
        }
    }

    /**
     * Returns true when the caller searches specifically by family identifier or application number,
     * requiring the complete household, member profile, document, and asset payload.
     */
    private boolean isDetailedSearch(FamilySearchCriteria criteria) {
        if (criteria == null) {
            return false;
        }
        return StringUtils.isNotBlank(criteria.getFamilyId())
                || (criteria.getFamilyIds() != null && !criteria.getFamilyIds().isEmpty())
                || StringUtils.isNotBlank(criteria.getApplicationNo());
    }

    private void stripDetailedFieldsForBasicSearch(Family family) {
        family.setDocuments(Collections.emptyList());
        family.setAddressDetails(Collections.emptyList());
        family.setAdditionalDetails(null);
        if (family.getMembers() == null) {
            return;
        }
        for (FamilyMember member : family.getMembers()) {
            member.setCitizenDetails(null);
            member.setProperties(Collections.emptyList());
            member.setIncomes(Collections.emptyList());
            member.setVehicles(Collections.emptyList());
            member.setBankDetails(Collections.emptyList());
            member.setAgricultureLandDetails(Collections.emptyList());
            member.setEducationalDetails(Collections.emptyList());
            member.setPobDetails(Collections.emptyList());
            member.setRelationDetails(Collections.emptyList());
            member.setDocuments(Collections.emptyList());
            member.setConsentToken(null);
            member.setAdditionalDetails(null);
        }
    }

    /**
     * Inspects family member roster to check if any member has declared assets or demographic documents.
     * Fix for PR Comment #10: Distinguishes between basic membership and declarations requiring egov-user sync.
     *
     * @param members list of family members
     * @return true if at least one member declares properties, vehicles, income, or demographic proof documents
     */
    private boolean hasDeclaredAssets(List<FamilyMember> members) {
        if (members == null || members.isEmpty()) {
            return false;
        }
        for (FamilyMember m : members) {
            if (hasDeclaredAssets(m)) {
                return true;
            }
        }
        return false;
    }

    /**
     * Checks if an individual family member declares properties, vehicles, income, or demographic proof documents.
     * Fix for PR Comment #10 & #11: Used for targeted synchronization filtering.
     *
     * @param m family member contract
     * @return true if member contains declared assets or demographic documents
     */
    private boolean hasDeclaredAssets(FamilyMember m) {
        if (m == null) {
            return false;
        }
        return hasCitizenAssetSignals(m.getCitizenDetails())
                || (m.getProperties() != null && !m.getProperties().isEmpty())
                || (m.getIncomes() != null && !m.getIncomes().isEmpty())
                || (m.getVehicles() != null && !m.getVehicles().isEmpty());
    }

    private boolean hasCitizenAssetSignals(CitizenProfile details) {
        return details != null
                && ((details.getDocuments() != null && !details.getDocuments().isEmpty())
                || StringUtils.isNotBlank(details.getCaste())
                || details.getIsSpeciallyAbled() != null);
    }

    /**
     * Identifies members from an update request that require asset/demographic synchronization to egov-user.
     * Fix for PR Comment #11 (FamilyServiceImpl.java:338):
     * Instead of re-syncing every member in the household on every family update (which causes duplicate
     * processing and excessive inter-service calls), this filters only for:
     * 1) Newly added members with declared assets or demographic documents, or
     * 2) Existing members whose asset declarations or demographic documents are explicitly supplied/modified in the update.
     *
     * @param incomingMembers list of members in the update payload
     * @param previousMembers existing members from the database prior to update
     * @return list of modified/new members requiring asset synchronization
     */
    private List<FamilyMember> getMembersRequiringAssetSync(List<FamilyMember> incomingMembers, List<FamilyMember> previousMembers) {
        if (incomingMembers == null || incomingMembers.isEmpty()) {
            return Collections.emptyList();
        }

        Map<String, FamilyMember> existingMemberMap = new HashMap<>();
        if (previousMembers != null) {
            for (FamilyMember em : previousMembers) {
                if (em != null && StringUtils.isNotBlank(em.getUserUuid())) {
                    existingMemberMap.put(em.getUserUuid(), em);
                }
            }
        }

        List<FamilyMember> membersToSync = new ArrayList<>();
        for (FamilyMember incoming : incomingMembers) {
            addIncomingMemberIfAssetSyncRequired(membersToSync, incoming, existingMemberMap);
        }
        return membersToSync;
    }

    private void addIncomingMemberIfAssetSyncRequired(List<FamilyMember> membersToSync,
                                                      FamilyMember incoming,
                                                      Map<String, FamilyMember> existingMemberMap) {
        if (incoming == null || StringUtils.isBlank(incoming.getUserUuid()) || !hasDeclaredAssets(incoming)) {
            return;
        }
        FamilyMember existing = existingMemberMap.get(incoming.getUserUuid());
        if (existing == null || isMemberAssetModified(incoming, existing)) {
            membersToSync.add(incoming);
        }
    }

    /**
     * Checks if an incoming member's declared assets or demographic declarations differ from the existing member.
     * Fix for PR Comment #11: Avoids re-syncing unmodified existing members during family update.
     *
     * @param incoming incoming member contract from the update request
     * @param existing existing member contract from the database
     * @return true if asset declarations or demographics are modified or newly provided
     */
    private boolean isMemberAssetModified(FamilyMember incoming, FamilyMember existing) {
        if (incoming == null) {
            return false;
        }
        if (existing == null) {
            return true;
        }
        try {
            return jsonListsDiffer(incoming.getProperties(), existing.getProperties())
                    || jsonListsDiffer(incoming.getVehicles(), existing.getVehicles())
                    || jsonListsDiffer(incoming.getIncomes(), existing.getIncomes())
                    || citizenDetailsModified(incoming, existing)
                    || auditTimestampNewer(incoming, existing);
        } catch (Exception e) {
            log.warn("[UPYOG-FAMILY-SERVICE] Error comparing member asset declarations for userUuid: {}. Defaulting to modified=true",
                    incoming.getUserUuid(), e);
            return true;
        }
    }

    private boolean jsonListsDiffer(Object incoming, Object existing) {
        boolean incomingHas = incoming instanceof java.util.Collection<?> c && !c.isEmpty();
        boolean existingHas = existing instanceof java.util.Collection<?> c && !c.isEmpty();
        if (incomingHas != existingHas) {
            return true;
        }
        return incomingHas && !objectMapper.valueToTree(incoming).equals(objectMapper.valueToTree(existing));
    }

    private boolean citizenDetailsModified(FamilyMember incoming, FamilyMember existing) {
        if (incoming.getCitizenDetails() == null) {
            return false;
        }
        if (existing.getCitizenDetails() == null) {
            return true;
        }
        return !objectMapper.valueToTree(incoming.getCitizenDetails())
                .equals(objectMapper.valueToTree(existing.getCitizenDetails()));
    }

    private boolean auditTimestampNewer(FamilyMember incoming, FamilyMember existing) {
        return incoming.getAuditDetails() != null && existing.getAuditDetails() != null
                && incoming.getAuditDetails().getLastModifiedTime() != null
                && existing.getAuditDetails().getLastModifiedTime() != null
                && incoming.getAuditDetails().getLastModifiedTime() > existing.getAuditDetails().getLastModifiedTime();
    }

    /**
     * Records member asset synchronization status and timestamp into family additionalDetails.
     * Fix for PR Comment #10: Ensures sync status is visible in audit trails and query responses.
     *
     * @param family family aggregate entity
     * @param status synchronization status code (SUCCESS, FAILED, or NOT_APPLICABLE)
     */
    private void recordAssetSyncStatus(Family family, String status) {
        if (family == null) return;
        Map<String, Object> details;
        if (family.getAdditionalDetails() instanceof Map<?, ?> map) {
            details = new HashMap<>((Map<String, Object>) map);
        } else if (family.getAdditionalDetails() != null) {
            try {
                details = objectMapper.convertValue(family.getAdditionalDetails(), Map.class);
                if (details == null) {
                    details = new HashMap<>();
                }
            } catch (Exception e) {
                details = new HashMap<>();
            }
        } else {
            details = new HashMap<>();
        }
        if (details == null) {
            details = new HashMap<>();
        }
        details.put(FamilyConstants.KEY_MEMBER_ASSET_SYNC_STATUS, status);
        details.put(FamilyConstants.KEY_MEMBER_ASSET_SYNC_TIMESTAMP, System.currentTimeMillis());
        family.setAdditionalDetails(details);
    }

    /**
     * Resolves and statically caches whether workflow integration ({@code is.workflow.enabled}) is active.
     *
     * @return cached {@link Boolean#TRUE} when workflow is enabled, {@link Boolean#FALSE} otherwise
     */
    private static Boolean getCachedWorkflowEnabled(FamilyConfiguration configuration) {
        if (cachedWorkflowEnabled == null) {
            Boolean enabled = configuration != null ? configuration.getIsWorkflowEnabled() : null;
            cachedWorkflowEnabled = enabled != null ? enabled : Boolean.FALSE;
        }
        return cachedWorkflowEnabled;
    }

    /**
     * Package-private hook for unit tests to clear the static workflow flag cache between test cases.
     */
    static void resetCachedWorkflowEnabled() {
        cachedWorkflowEnabled = null;
    }

    /**
     * Executes workflow status transition for family create/update requests when {@code is.workflow.enabled=true}.
     *
     * @param requestInfo            UPYOG request context envelope
     * @param targetFamily           target family entity whose {@code applicationStatus} (and approval audit fields on update) may be updated
     * @param workflow               incoming workflow action payload
     * @param userUuid               caller user UUID for approval audit tracking
     * @param timestamp              current epoch timestamp in milliseconds
     * @param recordApprovalMetadata whether to populate {@code approvedBy} and {@code approvalDate} on {@code APPROVE} action
     */
    private void handleWorkflowTransition(RequestInfo requestInfo, Family targetFamily,
                                          Workflow workflow, String userUuid, Long timestamp,
                                          boolean recordApprovalMetadata) {
        Boolean workflowEnabled = getCachedWorkflowEnabled(configuration);
        if (!Boolean.TRUE.equals(workflowEnabled) || workflow == null) {
            if (!Boolean.TRUE.equals(workflowEnabled) && workflow != null) {
                log.debug("[UPYOG-FAMILY-SERVICE] Skipping workflow transition for familyId={} because is.workflow.enabled=false",
                        targetFamily.getFamilyId());
            }
            return;
        }
        if (workflowService == null) {
            return;
        }
        targetFamily.setWorkflow(workflow);
        State state = workflowService.updateWorkflowStatus(new FamilyRequest(requestInfo, targetFamily));
        if (state != null) {
            targetFamily.setApplicationStatus(state.getApplicationStatus());
        }
        if (recordApprovalMetadata
                && FamilyConstants.ACTION_APPROVE.equalsIgnoreCase(workflow.getAction())) {
            targetFamily.setApprovedBy(userUuid);
            targetFamily.setApprovalDate(timestamp);
        }
    }
}
