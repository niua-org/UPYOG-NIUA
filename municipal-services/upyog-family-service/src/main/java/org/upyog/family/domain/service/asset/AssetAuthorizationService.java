package org.upyog.family.domain.service.asset;

import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.egov.common.contract.request.RequestInfo;
import org.egov.common.contract.request.Role;
import org.egov.common.contract.request.User;
import org.egov.tracer.model.CustomException;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.util.CollectionUtils;
import org.upyog.family.config.FamilyConfiguration;
import org.upyog.family.persistence.repository.FamilyDocumentRepository;
import org.upyog.family.persistence.repository.FamilyRepository;
import org.upyog.family.persistence.repository.UserClient;
import org.upyog.family.util.AssetConstants;
import org.upyog.family.util.FamilyConstants;
import org.upyog.family.web.contract.CitizenProfile;
import org.upyog.family.web.contract.Family;
import org.upyog.family.web.contract.FamilyMember;
import org.upyog.family.web.contract.FamilySearchCriteria;
import org.upyog.family.web.contract.UserDocument;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;

/**
 * Centralized authorization and shared citizen/document validation component
 * securing citizen asset CRUD operations (Rural Property, Vehicle, Income).
 */
@Service
@Slf4j
public class AssetAuthorizationService {

    private final UserClient userClient;
    private final FamilyRepository familyRepository;
    private final FamilyConfiguration configuration;
    private final FamilyDocumentRepository familyDocumentRepository;

    /**
     * Constructs {@link AssetAuthorizationService} with user client, family repository, configuration, and local document repository.
     *
     * @param userClient               client communicating with {@code egov-user}
     * @param familyRepository         local repository for verifying Head of Family household membership
     * @param configuration            centralized family service configuration
     * @param familyDocumentRepository local read-only repository for reading and hydrating proof documents from {@code ug_family_document}
     */
    @Autowired
    public AssetAuthorizationService(@Autowired(required = false) UserClient userClient,
                                     @Autowired(required = false) FamilyRepository familyRepository,
                                     @Autowired(required = false) FamilyConfiguration configuration,
                                     @Autowired(required = false) FamilyDocumentRepository familyDocumentRepository) {
        this.userClient = userClient;
        this.familyRepository = familyRepository;
        this.configuration = configuration;
        this.familyDocumentRepository = familyDocumentRepository;
    }

    /**
     * Convenience constructor without explicit document repository.
     *
     * @param userClient       client communicating with {@code egov-user}
     * @param familyRepository local family repository
     * @param configuration    centralized family service configuration
     */
    public AssetAuthorizationService(UserClient userClient,
                                     FamilyRepository familyRepository,
                                     FamilyConfiguration configuration) {
        this(userClient, familyRepository, configuration, null);
    }

    /**
     * Convenience constructor without explicit configuration or document repository.
     *
     * @param userClient       client communicating with {@code egov-user}
     * @param familyRepository local family repository
     */
    public AssetAuthorizationService(UserClient userClient, FamilyRepository familyRepository) {
        this(userClient, familyRepository, null, null);
    }

    /**
     * Resolves the authenticated caller's UUID strictly from {@link RequestInfo#getUserInfo()}.
     *
     * @param requestInfo request context containing caller credentials
     * @return non-blank caller user UUID string
     * @throws CustomException if caller context is missing or blank
     */
    public String resolveCallerUuid(RequestInfo requestInfo) {
        if (requestInfo == null || requestInfo.getUserInfo() == null
                || StringUtils.isBlank(requestInfo.getUserInfo().getUuid())) {
            log.error("[ASSET-AUTH] Unauthorized access attempt: RequestInfo.userInfo.uuid is missing or blank");
            throw new CustomException(AssetConstants.ERROR_CALLER_INFO_REQUIRED, AssetConstants.MSG_CALLER_INFO_REQUIRED);
        }
        return requestInfo.getUserInfo().getUuid().trim();
    }

    /**
     * Determines whether the caller has a privileged administrative or system role configured in
     * {@code egov.asset.privileged.roles}.
     *
     * @param requestInfo request context
     * @return true if caller is SYSTEM or holds a configured privileged role, false otherwise
     */
    public boolean isPrivilegedCaller(RequestInfo requestInfo) {
        if (requestInfo == null || requestInfo.getUserInfo() == null) {
            return false;
        }
        User callerInfo = requestInfo.getUserInfo();
        if (AssetConstants.USER_TYPE_SYSTEM.equalsIgnoreCase(callerInfo.getType())) {
            return true;
        }
        if (configuration == null || callerInfo.getRoles() == null) {
            return false;
        }
        Set<String> privilegedRoles = configuration.getAssetPrivilegedRoles();
        if (privilegedRoles == null || privilegedRoles.isEmpty()) {
            return false;
        }
        for (Role role : callerInfo.getRoles()) {
            if (role != null && StringUtils.isNotBlank(role.getCode())
                    && privilegedRoles.contains(role.getCode().trim().toUpperCase())) {
                return true;
            }
        }
        return false;
    }

    /**
     * Checks whether a privileged caller's tenant permits accessing resources under {@code targetTenantId}.
     *
     * @param requestInfo    request context containing caller tenant affiliation
     * @param targetTenantId tenant identifier of the target asset
     * @return true if tenant matches or caller belongs to configured {@code state.level.tenant.id}
     */
    public boolean isTenantAllowed(RequestInfo requestInfo, String targetTenantId) {
        String callerTenant = (requestInfo != null && requestInfo.getUserInfo() != null)
                ? requestInfo.getUserInfo().getTenantId()
                : null;
        if (StringUtils.isBlank(targetTenantId) || StringUtils.isBlank(callerTenant)) {
            return true;
        }
        String stateTenant = configuration != null ? configuration.getStateLevelTenantId() : null;
        return callerTenant.trim().equalsIgnoreCase(targetTenantId.trim())
                || (StringUtils.isNotBlank(stateTenant) && stateTenant.trim().equalsIgnoreCase(callerTenant.trim()));
    }

    /**
     * Validates that the caller is authorized to view or mutate assets belonging to {@code targetUserUuid}.
     *
     * @param callerUuid     UUID of the calling actor
     * @param targetUserUuid UUID of the citizen owning the asset
     * @param tenantId       tenant identifier
     * @param requestInfo    request context
     */
    public void validateAssetAccess(String callerUuid, String targetUserUuid, String tenantId, RequestInfo requestInfo) {
        if (StringUtils.isBlank(targetUserUuid)) {
            throw new CustomException(AssetConstants.ERROR_USER_UUID_REQUIRED, AssetConstants.MSG_CITIZEN_USER_UUID_REQUIRED);
        }

        if (callerUuid.equalsIgnoreCase(targetUserUuid.trim())) {
            return;
        }

        if (isPrivilegedCaller(requestInfo)) {
            if (!isTenantAllowed(requestInfo, tenantId)) {
                log.warn("[ASSET-AUTH] Cross-tenant asset access blocked for privileged actor {} on tenant {}", callerUuid, tenantId);
                throw new CustomException(AssetConstants.ERROR_UNAUTHORIZED_ACCESS,
                        "Unauthorized access: Caller tenant does not match asset tenant " + tenantId);
            }
            log.info("[ASSET-AUTH] Privileged actor {} granted access to assets of citizen {}", callerUuid, targetUserUuid);
            return;
        }

        if (isCallerHeadOfFamilyForMember(callerUuid, targetUserUuid, tenantId)) {
            log.info("[ASSET-AUTH] Head of Family {} authorized to manage assets for family member {}", callerUuid, targetUserUuid);
            return;
        }

        log.warn("[ASSET-AUTH] Unauthorized cross-citizen asset operation blocked: caller {} attempted to access assets of citizen {}",
                callerUuid, targetUserUuid);
        throw new CustomException(AssetConstants.ERROR_UNAUTHORIZED_ACCESS,
                "Unauthorized access: You are only permitted to manage your own assets or family member assets as Head of Family.");
    }

    /**
     * Determines whether the caller context is authorized to view assets belonging to {@code targetUserUuid}.
     *
     * @param targetUserUuid UUID of the citizen owning the asset
     * @param tenantId       tenant identifier
     * @param requestInfo    request context
     * @return true if authorized, false otherwise
     */
    public boolean isAuthorizedToViewAssets(String targetUserUuid, String tenantId, RequestInfo requestInfo) {
        if (StringUtils.isBlank(targetUserUuid)) {
            return false;
        }
        if (isPrivilegedCaller(requestInfo)) {
            return isTenantAllowed(requestInfo, tenantId);
        }
        if (requestInfo == null || requestInfo.getUserInfo() == null
                || StringUtils.isBlank(requestInfo.getUserInfo().getUuid())) {
            return false;
        }
        String callerUuid = requestInfo.getUserInfo().getUuid().trim();
        return callerUuid.equalsIgnoreCase(targetUserUuid.trim())
                || isCallerHeadOfFamilyForMember(callerUuid, targetUserUuid, tenantId);
    }

    /**
     * Scopes search criteria and validates read access for citizen and privileged callers.
     *
     * @param callerUuid      UUID of the calling actor
     * @param targetUserUuid  optional single target citizen UUID filter
     * @param targetUserUuids optional list of target citizen UUIDs filter
     * @param tenantId        target tenant identifier
     * @param requestInfo     request context envelope
     * @param userUuidSetter  callback to scope query criteria to {@code callerUuid} for citizens
     */
    public void scopeSearchCriteria(String callerUuid,
                                    String targetUserUuid,
                                    List<String> targetUserUuids,
                                    String tenantId,
                                    RequestInfo requestInfo,
                                    Consumer<String> userUuidSetter) {
        if (isPrivilegedCaller(requestInfo)) {
            if (!isTenantAllowed(requestInfo, tenantId)) {
                log.warn("[ASSET-AUTH] Cross-tenant asset search blocked for actor {} on tenant {}", callerUuid, tenantId);
                throw new CustomException(AssetConstants.ERROR_UNAUTHORIZED_ACCESS,
                        "Unauthorized access: Caller tenant does not match search tenant " + tenantId);
            }
            return;
        }
        if (StringUtils.isBlank(targetUserUuid) && CollectionUtils.isEmpty(targetUserUuids)) {
            if (userUuidSetter != null) {
                userUuidSetter.accept(callerUuid);
                log.info("[ASSET-AUTH] Auto-scoped search criteria to caller citizen UUID: {}", callerUuid);
            }
            return;
        }
        if (StringUtils.isNotBlank(targetUserUuid)) {
            validateAssetAccess(callerUuid, targetUserUuid, tenantId, requestInfo);
        }
        if (!CollectionUtils.isEmpty(targetUserUuids)) {
            for (String uuid : targetUserUuids) {
                if (StringUtils.isNotBlank(uuid)) {
                    validateAssetAccess(callerUuid, uuid, tenantId, requestInfo);
                }
            }
        }
    }

    /**
     * Validates that the target citizen exists in {@code egov-user} via {@link UserClient}.
     *
     * @param userUuid    citizen user UUID
     * @param requestInfo request context envelope
     * @return resolved {@link CitizenProfile}
     */
    public CitizenProfile validateCitizenExists(String userUuid, RequestInfo requestInfo) {
        if (StringUtils.isBlank(userUuid)) {
            throw new CustomException(AssetConstants.ERROR_USER_UUID_REQUIRED, AssetConstants.MSG_CITIZEN_USER_UUID_REQUIRED);
        }
        if (userClient == null) {
            throw new CustomException(AssetConstants.ERROR_USER_NOT_FOUND,
                    AssetConstants.MSG_USER_RECORD_NOT_FOUND_PREFIX + userUuid + AssetConstants.MSG_USER_RECORD_NOT_FOUND_SUFFIX);
        }
        Map<String, CitizenProfile> profiles = userClient.searchUsersByUuids(Collections.singletonList(userUuid.trim()), requestInfo);
        CitizenProfile found = profiles != null ? profiles.get(userUuid.trim()) : null;
        if (found == null && profiles != null && !profiles.isEmpty()) {
            found = profiles.values().iterator().next();
        }
        if (found == null) {
            throw new CustomException(AssetConstants.ERROR_USER_NOT_FOUND,
                    AssetConstants.MSG_USER_RECORD_NOT_FOUND_PREFIX + userUuid + AssetConstants.MSG_USER_RECORD_NOT_FOUND_SUFFIX);
        }
        return found;
    }

    /**
     * Enriches document metadata ({@code id}, {@code referenceId}/{@code ownerId}, {@code referenceType}/{@code ownerType},
     * {@code documentType}, audit fields, and {@code additionalDetails}) for Kafka Persister insertion into {@code ug_family_document}.
     *
     * @param doc           document payload
     * @param userUuid      citizen UUID
     * @param tenantId      tenant identifier
     * @param referenceType entity category constant
     * @param referenceId   parent asset record ID
     * @param actorUuid     calling actor UUID
     * @param requestInfo   request context
     * @return generated or existing document ID, or null if no document/filestoreId supplied
     */
    public String persistAssetDocument(UserDocument doc,
                                       String userUuid,
                                       String tenantId,
                                       String referenceType,
                                       String referenceId,
                                       String actorUuid,
                                       RequestInfo requestInfo) {
        if (doc == null || StringUtils.isBlank(doc.getFilestoreId())) {
            return null;
        }
        // Always generate server-side UUID and audit metadata so callers cannot overwrite foreign ug_family_document rows.
        doc.setId(UUID.randomUUID().toString());
        long now = System.currentTimeMillis();
        String effectiveRefId = StringUtils.isNotBlank(referenceId) ? referenceId.trim() : userUuid;
        String effectiveDocType = StringUtils.isNotBlank(doc.getDocumentType())
                ? doc.getDocumentType().trim()
                : referenceType;
        doc.setUserUuid(userUuid);
        doc.setTenantId(tenantId);
        doc.setReferenceType(referenceType);
        doc.setReferenceId(effectiveRefId);
        doc.setDocumentType(effectiveDocType);
        if (doc.getActive() == null) {
            doc.setActive(true);
        }
        doc.setCreatedBy(actorUuid);
        doc.setCreatedTime(now);
        doc.setLastModifiedBy(actorUuid);
        doc.setLastModifiedTime(now);
        enrichDocumentAdditionalDetails(doc);
        return doc.getId();
    }

    @SuppressWarnings("unchecked")
    private void enrichDocumentAdditionalDetails(UserDocument doc) {
        Map<String, Object> details = doc.getAdditionalDetails() instanceof Map<?, ?> existing
                ? new LinkedHashMap<>((Map<String, Object>) existing)
                : new LinkedHashMap<>();
        if (StringUtils.isNotBlank(doc.getUserUuid())) {
            details.putIfAbsent(FamilyConstants.JSON_KEY_USER_UUID, doc.getUserUuid().trim());
        }
        if (doc.getUserId() != null) {
            details.putIfAbsent(FamilyConstants.JSON_KEY_USER_ID, doc.getUserId());
        }
        if (StringUtils.isNotBlank(doc.getDocumentUid())) {
            details.putIfAbsent(FamilyConstants.JSON_KEY_DOCUMENT_UID, doc.getDocumentUid().trim());
        }
        if (StringUtils.isNotBlank(doc.getFileName())) {
            details.putIfAbsent(FamilyConstants.JSON_KEY_FILE_NAME, doc.getFileName().trim());
        }
        if (doc.getIsVerified() != null) {
            details.putIfAbsent(FamilyConstants.JSON_KEY_IS_VERIFIED, doc.getIsVerified());
        }
        if (!details.isEmpty()) {
            doc.setAdditionalDetails(details);
        }
    }

    /**
     * Batch-fetches asset proof documents from {@code ug_family_document} by their IDs.
     *
     * @param documentIds list of document identifiers
     * @return map of document ID to hydrated {@link UserDocument}
     */
    public Map<String, UserDocument> searchAssetDocumentsByIds(List<String> documentIds) {
        if (familyDocumentRepository == null || CollectionUtils.isEmpty(documentIds)) {
            return Collections.emptyMap();
        }
        return familyDocumentRepository.findDocumentsByIds(documentIds);
    }

    private boolean isCallerHeadOfFamilyForMember(String callerUuid, String targetUserUuid, String tenantId) {
        if (familyRepository == null || StringUtils.isBlank(callerUuid) || StringUtils.isBlank(targetUserUuid)) {
            return false;
        }
        if (StringUtils.isBlank(tenantId)) {
            return false;
        }
        try {
            FamilySearchCriteria criteria = FamilySearchCriteria.builder()
                    .tenantId(tenantId.trim())
                    .memberUserUuid(targetUserUuid.trim())
                    .limit(10)
                    .offset(0)
                    .build();
            List<Family> families = familyRepository.search(criteria);
            if (CollectionUtils.isEmpty(families)) {
                return false;
            }
            for (Family family : families) {
                if (isCallerHeadWithActiveMember(family, callerUuid, targetUserUuid)) {
                    return true;
                }
            }
        } catch (Exception e) {
            log.warn("[ASSET-AUTH] Failed local HoF lookup for caller {} and member {}: {}",
                    callerUuid, targetUserUuid, e.getMessage());
        }
        return false;
    }

    private boolean isCallerHeadWithActiveMember(Family family, String callerUuid, String targetUserUuid) {
        if (family == null || !callerUuid.trim().equalsIgnoreCase(family.getHeadUserUuid())
                || family.getMembers() == null) {
            return false;
        }
        for (FamilyMember member : family.getMembers()) {
            if (member != null && targetUserUuid.trim().equalsIgnoreCase(member.getUserUuid())
                    && !Boolean.FALSE.equals(member.getActive())) {
                return true;
            }
        }
        return false;
    }
}
