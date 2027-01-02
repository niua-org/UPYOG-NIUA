package org.upyog.family.domain.service.asset;

import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.egov.common.contract.request.RequestInfo;
import org.egov.tracer.model.CustomException;
import org.upyog.family.domain.model.asset.PropertyOwner;
import org.upyog.family.domain.model.asset.RuralPropertyDetail;
import org.upyog.family.domain.model.asset.UserProperty;
import org.upyog.family.persistence.repository.IdGenRepository;
import org.upyog.family.persistence.repository.UserPropertyRepository;
import org.upyog.family.util.AssetConstants;
import org.upyog.family.web.contract.asset.RuralPropertyRequest;
import org.upyog.family.web.contract.asset.RuralPropertySearchCriteria;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.CollectionUtils;

import java.util.Collections;
import java.util.List;
import java.util.UUID;

/**
 * Service implementation managing standalone CRUD operations and lifecycle status mutations for citizen rural properties.
 *
 * <p>Enforces:</p>
 * <ul>
 *   <li>Citizen existence validation in core {@code eg_user} registry.</li>
 *   <li>Mandatory Gram Panchayat and Village name requirements for rural properties.</li>
 *   <li>Ownership security boundaries preventing cross-citizen property updates or deletions.</li>
 *   <li>Soft-deactivation setting {@code status = INACTIVE} with complete audit trail persistence.</li>
 * </ul>
 *
 * @author UPYOG Team
 * @since 1.0.0
 */
@Service
@Slf4j
public class RuralPropertyServiceImpl implements RuralPropertyService {

    private final UserPropertyRepository propertyRepository;
    private final IdGenRepository idGenRepository;
    private final AssetAuthorizationService assetAuthorizationService;

    /**
     * Constructs {@link RuralPropertyServiceImpl} with persistence repository, optional IdGen, and authorization service.
     *
     * @param propertyRepository        persistence repository for 3NF property tables
     * @param idGenRepository           repository for generating formatted sequential rural property IDs
     * @param assetAuthorizationService centralized caller authorization and citizen validation service
     */
    @Autowired
    public RuralPropertyServiceImpl(UserPropertyRepository propertyRepository,
                                    @Autowired(required = false) IdGenRepository idGenRepository,
                                    AssetAuthorizationService assetAuthorizationService) {
        this.propertyRepository = propertyRepository;
        this.idGenRepository = idGenRepository;
        this.assetAuthorizationService = assetAuthorizationService != null
                ? assetAuthorizationService
                : new AssetAuthorizationService(null, null);
    }

    /**
     * Testing constructor without {@link IdGenRepository}.
     */
    public RuralPropertyServiceImpl(UserPropertyRepository propertyRepository,
                                    AssetAuthorizationService assetAuthorizationService) {
        this(propertyRepository, null, assetAuthorizationService);
    }

    /**
     * Creates a new rural property declaration for a citizen.
     *
     * @param request rural property creation request payload
     * @return persisted {@link UserProperty} domain entity with populated IDs and audit timestamps
     */
    @Override
    @Transactional
    public UserProperty createRuralProperty(RuralPropertyRequest request) {
        if (request == null) {
            throw new CustomException(AssetConstants.ERROR_INVALID_PROPERTY_REQUEST, "Request payload cannot be null");
        }

        String callerUuid = assetAuthorizationService.resolveCallerUuid(request.getRequestInfo());
        UserProperty prop = request.resolveProperty();
        String userUuid = prop.getUserUuid();
        if (StringUtils.isBlank(userUuid)) {
            if (assetAuthorizationService.isPrivilegedCaller(request.getRequestInfo())) {
                throw new CustomException(AssetConstants.ERROR_USER_UUID_REQUIRED, AssetConstants.MSG_CITIZEN_USER_UUID_REQUIRED);
            }
            userUuid = callerUuid;
            prop.setUserUuid(userUuid);
        }

        // Enforce caller authorization: caller must be self, Head of Family for member, or privileged employee
        assetAuthorizationService.validateAssetAccess(callerUuid, userUuid, prop.getTenantId(), request.getRequestInfo());

        // Validate citizen exists in egov-user
        assetAuthorizationService.validateCitizenExists(userUuid, request.getRequestInfo());

        RuralPropertyDetail rural = prop.getRuralPropertyDetail();
        if (rural == null || StringUtils.isBlank(rural.getGramPanchayat()) || StringUtils.isBlank(rural.getVillageName())
                || StringUtils.isBlank(prop.getTenantId())) {
            throw new CustomException(AssetConstants.ERROR_RURAL_PROPERTY_MANDATORY_FIELDS, AssetConstants.MSG_RURAL_MANDATORY_FIELDS);
        }

        String actorUuid = callerUuid;
        initializeNewRuralProperty(request, prop, rural, userUuid, actorUuid);

        // Attach verification document if supplied
        String docId = assetAuthorizationService.persistAssetDocument(
                prop.getDocument(), userUuid, prop.getTenantId(),
                AssetConstants.DOC_REF_TYPE_PROPERTY, prop.getId(), actorUuid, request.getRequestInfo());
        if (StringUtils.isNotBlank(docId)) {
            prop.setDocumentId(docId);
        }

        // Prepare co-owners on aggregate before atomic Kafka persistence
        if (!CollectionUtils.isEmpty(prop.getOwners())) {
            for (PropertyOwner owner : prop.getOwners()) {
                if (owner == null) continue;
                if (StringUtils.isBlank(owner.getId())) {
                    owner.setId(UUID.randomUUID().toString());
                }
                owner.setPropertyId(prop.getId());
                owner.setTenantId(prop.getTenantId());
                owner.setCreatedBy(actorUuid);
                owner.setLastModifiedBy(actorUuid);
            }
        }
        prop.setRuralPropertyDetail(rural);
        propertyRepository.saveProperty(prop);

        log.info("[RURAL-PROP-SERVICE] Queued rural property ID: {} for citizen UUID: {}", prop.getId(), userUuid);
        return prop;
    }

    /**
     * Updates an existing rural property declaration for a citizen.
     *
     * @param request rural property update request payload
     * @return updated {@link UserProperty} domain entity
     */
    @Override
    @Transactional
    public UserProperty updateRuralProperty(RuralPropertyRequest request) {
        if (request == null) {
            throw new CustomException(AssetConstants.ERROR_INVALID_PROPERTY_REQUEST, "Request payload cannot be null");
        }

        String callerUuid = assetAuthorizationService.resolveCallerUuid(request.getRequestInfo());
        String propertyId = request.resolvePropertyId();
        if (StringUtils.isBlank(propertyId)) {
            throw new CustomException(AssetConstants.ERROR_INVALID_PROPERTY_REQUEST, "Property ID is mandatory for update");
        }

        UserProperty existing = propertyRepository.findRuralPropertyById(propertyId);
        if (existing == null) {
            throw new CustomException(AssetConstants.ERROR_PROPERTY_NOT_FOUND, AssetConstants.MSG_PROPERTY_NOT_FOUND + propertyId);
        }

        // Enforce caller authorization: caller must be owner, Head of Family for member, or privileged employee
        assetAuthorizationService.validateAssetAccess(callerUuid, existing.getUserUuid(), existing.getTenantId(), request.getRequestInfo());

        // Prevent cross-user ownership reassignment in update payload
        String requestedUserUuid = request.resolveUserUuid();
        if (StringUtils.isNotBlank(requestedUserUuid) && !requestedUserUuid.trim().equalsIgnoreCase(existing.getUserUuid())) {
            log.warn("[RURAL-PROP-SERVICE] Ownership reassignment blocked: property {} belongs to {} but update payload contained userUuid {}",
                    propertyId, existing.getUserUuid(), requestedUserUuid);
            throw new CustomException(AssetConstants.ERROR_UNAUTHORIZED_ACCESS, AssetConstants.MSG_PROPERTY_ACCESS_DENIED);
        }

        String actorUuid = callerUuid;

        UserProperty incoming = request.resolveProperty();

        mergeRuralBaseFields(existing, incoming, actorUuid);
        RuralPropertyDetail existingRural = mergeRuralDetailFields(existing, incoming, request);

        // Update document proof if new document attached
        if (incoming.getDocument() != null && StringUtils.isNotBlank(incoming.getDocument().getFilestoreId())) {
            assetAuthorizationService.validateCitizenExists(existing.getUserUuid(), request.getRequestInfo());
            String docId = assetAuthorizationService.persistAssetDocument(
                    incoming.getDocument(), existing.getUserUuid(), existing.getTenantId(),
                    AssetConstants.DOC_REF_TYPE_PROPERTY, existing.getId(), actorUuid, request.getRequestInfo());
            existing.setDocumentId(docId);
            existing.setDocument(incoming.getDocument());
        }

        // Update or add co-owners if provided
        if (incoming.getOwners() != null && !incoming.getOwners().isEmpty()) {
            for (PropertyOwner owner : incoming.getOwners()) {
                if (owner == null) continue;
                if (StringUtils.isBlank(owner.getId())) {
                    owner.setId(UUID.randomUUID().toString());
                }
                owner.setPropertyId(existing.getId());
                owner.setTenantId(existing.getTenantId());
                owner.setCreatedBy(actorUuid);
                owner.setLastModifiedBy(actorUuid);
            }
            existing.setOwners(incoming.getOwners());
        }

        existing.setRuralPropertyDetail(existingRural);
        propertyRepository.saveProperty(existing);

        log.info("[RURAL-PROP-SERVICE] Queued rural property update ID: {} for citizen UUID: {}", propertyId, existing.getUserUuid());
        return existing;
    }

    /**
     * Searches rural property assets matching the specified criteria.
     * Enforces caller read authorization and scopes unconstrained searches to the calling citizen.
     *
     * @param criteria    query criteria filters
     * @param requestInfo standard UPYOG request context envelope
     * @return list of matching {@link UserProperty} entities
     */
    @Override
    public List<UserProperty> searchRuralProperties(RuralPropertySearchCriteria criteria, RequestInfo requestInfo) {
        if (criteria == null) {
            throw new CustomException(AssetConstants.ERROR_EMPTY_SEARCH_CRITERIA, "Search criteria payload cannot be null");
        }

        if (requestInfo == null && criteria.getRequestInfo() != null) {
            requestInfo = criteria.getRequestInfo();
        }

        String callerUuid = assetAuthorizationService.resolveCallerUuid(requestInfo);
        RuralPropertySearchCriteria effectiveCriteria = criteria.resolveCriteria();

        // Enforce caller authorization and auto-scope unconstrained citizen searches
        assetAuthorizationService.scopeSearchCriteria(
                callerUuid,
                effectiveCriteria.getUserUuid(),
                effectiveCriteria.getUserUuids(),
                effectiveCriteria.getTenantId(),
                requestInfo,
                effectiveCriteria::setUserUuid
        );

        if (!assetAuthorizationService.isPrivilegedCaller(requestInfo)
                && StringUtils.isBlank(effectiveCriteria.getUserUuid())
                && (effectiveCriteria.getUserUuids() == null || effectiveCriteria.getUserUuids().isEmpty())) {
            log.warn("[RURAL-PROP-SERVICE] Unscoped rural property search attempted by citizen caller {}", callerUuid);
            throw new CustomException(AssetConstants.ERROR_UNAUTHORIZED_ACCESS,
                    "Citizen searches must be scoped to an authorized userUuid");
        }

        if (!effectiveCriteria.hasAnyFilter()) {
            throw new CustomException(AssetConstants.ERROR_INVALID_SEARCH_CRITERIA,
                    "At least one search filter (userUuid, propertyId, tenantId, or surveyNumber) must be provided");
        }

        log.info("[RURAL-PROP-SERVICE] Searching rural properties: userUuid={}, propertyId={}, tenantId={}, status={}",
                effectiveCriteria.getUserUuid(), effectiveCriteria.getPropertyId(),
                effectiveCriteria.getTenantId(), effectiveCriteria.getStatus());

        return propertyRepository.searchRuralProperties(effectiveCriteria);
    }

    /**
     * Deactivates / soft-deletes a rural property by setting its status to {@code INACTIVE}.
     *
     * @param request rural property delete/deactivation request payload
     * @return deactivated {@link UserProperty} entity with {@code INACTIVE} status
     */
    @Override
    @Transactional
    public UserProperty deleteRuralProperty(RuralPropertyRequest request) {
        if (request == null) {
            throw new CustomException(AssetConstants.ERROR_INVALID_PROPERTY_REQUEST, "Request payload cannot be null");
        }
        String propertyId = request.resolvePropertyId();
        String userUuid = request.resolveUserUuid();
        return deactivateRuralPropertyInternal(propertyId, userUuid, request.getRequestInfo());
    }

    /**
     * Direct deactivation helper method marking a rural property as {@code INACTIVE}.
     * Enforces that the caller is the property owner, Head of Family, or a privileged employee.
     *
     * @param propertyId  property record primary key ID
     * @param userUuid    citizen user UUID
     * @param requestInfo standard UPYOG request context envelope
     * @return deactivated {@link UserProperty} entity
     */
    @Override
    @Transactional
    public UserProperty deactivateRuralProperty(String propertyId, String userUuid, RequestInfo requestInfo) {
        return deactivateRuralPropertyInternal(propertyId, userUuid, requestInfo);
    }

    private UserProperty deactivateRuralPropertyInternal(String propertyId, String userUuid, RequestInfo requestInfo) {
        if (StringUtils.isBlank(propertyId)) {
            throw new CustomException(AssetConstants.ERROR_INVALID_PROPERTY_REQUEST, "Property ID is mandatory for deactivation");
        }

        String callerUuid = assetAuthorizationService.resolveCallerUuid(requestInfo);

        UserProperty existing = propertyRepository.findRuralPropertyById(propertyId);
        if (existing == null) {
            throw new CustomException(AssetConstants.ERROR_PROPERTY_NOT_FOUND, AssetConstants.MSG_PROPERTY_NOT_FOUND + propertyId);
        }

        // Enforce caller authorization: caller must be owner, Head of Family for member, or privileged employee
        assetAuthorizationService.validateAssetAccess(callerUuid, existing.getUserUuid(), existing.getTenantId(), requestInfo);

        if (StringUtils.isNotBlank(userUuid) && !userUuid.trim().equalsIgnoreCase(existing.getUserUuid())) {
            log.warn("[RURAL-PROP-SERVICE] Blocked deactivation attempt: property {} owned by {} requested with userUuid {}",
                    propertyId, existing.getUserUuid(), userUuid);
            throw new CustomException(AssetConstants.ERROR_UNAUTHORIZED_ACCESS, AssetConstants.MSG_PROPERTY_ACCESS_DENIED);
        }

        String actorUuid = callerUuid;
        boolean success = propertyRepository.updatePropertyStatus(propertyId, existing.getUserUuid(), AssetConstants.STATUS_INACTIVE_UPPERCASE, actorUuid);
        if (!success) {
            throw new CustomException(AssetConstants.ERROR_PROPERTY_NOT_FOUND, "Failed to mark property as inactive: " + propertyId);
        }

        existing.setStatus(AssetConstants.STATUS_INACTIVE_UPPERCASE);
        existing.setLastModifiedBy(actorUuid);
        log.info("[RURAL-PROP-SERVICE] Soft-deactivated rural property ID: {} for citizen UUID: {}", propertyId, existing.getUserUuid());
        return existing;
    }

    private void initializeNewRuralProperty(RuralPropertyRequest request, UserProperty prop, RuralPropertyDetail rural,
                                            String userUuid, String actorUuid) {
        if (StringUtils.isNotBlank(prop.getId())) {
            log.warn("[RURAL-PROP-SERVICE] Client-supplied property ID {} ignored during creation for citizen {}",
                    prop.getId(), userUuid);
            prop.setId(null);
        }
        if (rural.getId() != null || rural.getPropertyRecordId() != null) {
            rural.setId(null);
            rural.setPropertyRecordId(null);
        }
        assignExistingRuralId(prop, rural, userUuid);
        if (StringUtils.isBlank(prop.getId())) {
            prop.setId(UUID.randomUUID().toString());
        }
        if (StringUtils.isBlank(rural.getPropertyId())) {
            rural.setPropertyId(generateRuralPropertyId(request.getRequestInfo(), prop.getTenantId()));
        }
        prop.setUserUuid(userUuid);
        prop.setLocalityType(AssetConstants.LOCALITY_TYPE_RURAL);
        if (StringUtils.isBlank(prop.getStatus())) {
            prop.setStatus(AssetConstants.STATUS_ACTIVE_UPPERCASE);
        }
        prop.setCreatedBy(actorUuid);
        prop.setLastModifiedBy(actorUuid);
        rural.setPropertyRecordId(prop.getId());
        rural.setId(prop.getId());
        rural.setUserUuid(userUuid);
        rural.setTenantId(prop.getTenantId());
        rural.setCreatedBy(actorUuid);
        rural.setLastModifiedBy(actorUuid);
    }

    private void assignExistingRuralId(UserProperty prop, RuralPropertyDetail rural, String userUuid) {
        if (StringUtils.isNotBlank(rural.getPropertyId())) {
            String existingId = propertyRepository.findRuralPropertyIdByPropertyId(userUuid, rural.getPropertyId());
            if (existingId != null) {
                prop.setId(existingId);
            }
            return;
        }
        if (StringUtils.isNotBlank(rural.getSurveyNumber())) {
            String existingId = propertyRepository.findRuralPropertyId(userUuid, rural.getSurveyNumber());
            if (existingId != null) {
                prop.setId(existingId);
            }
        }
    }

    private void mergeRuralBaseFields(UserProperty existing, UserProperty incoming, String actorUuid) {
        if (StringUtils.isNotBlank(incoming.getOwnershipType())) {
            existing.setOwnershipType(incoming.getOwnershipType());
        }
        if (incoming.getDeclarationConfirmed() != null) {
            existing.setDeclarationConfirmed(incoming.getDeclarationConfirmed());
        }
        if (incoming.getAdditionalDetails() != null) {
            existing.setAdditionalDetails(incoming.getAdditionalDetails());
        }
        if (StringUtils.isNotBlank(incoming.getStatus())) {
            existing.setStatus(incoming.getStatus().trim().toUpperCase());
        }
        existing.setLastModifiedBy(actorUuid);
    }

    private RuralPropertyDetail mergeRuralDetailFields(UserProperty existing, UserProperty incoming, RuralPropertyRequest request) {
        RuralPropertyDetail incomingRural = incoming.getRuralPropertyDetail();
        RuralPropertyDetail existingRural = existing.getRuralPropertyDetail();
        if (existingRural == null) {
            existingRural = new RuralPropertyDetail();
            existingRural.setPropertyRecordId(existing.getId());
            existingRural.setId(existing.getId());
            existingRural.setTenantId(existing.getTenantId());
            existing.setRuralPropertyDetail(existingRural);
        }
        if (incomingRural != null) {
            copyRuralDetailFields(existingRural, incomingRural, request, existing.getTenantId());
        }
        existingRural.setUserUuid(existing.getUserUuid());
        existingRural.setLastModifiedBy(existing.getLastModifiedBy());
        return existingRural;
    }

    private void copyRuralDetailFields(RuralPropertyDetail existingRural, RuralPropertyDetail incomingRural,
                                       RuralPropertyRequest request, String tenantId) {
        if (StringUtils.isNotBlank(incomingRural.getGramPanchayat())) {
            existingRural.setGramPanchayat(incomingRural.getGramPanchayat());
        }
        if (StringUtils.isNotBlank(incomingRural.getVillageName())) {
            existingRural.setVillageName(incomingRural.getVillageName());
        }
        if (StringUtils.isNotBlank(incomingRural.getWardNumber())) {
            existingRural.setWardNumber(incomingRural.getWardNumber());
        }
        if (StringUtils.isNotBlank(incomingRural.getPropertyAddress())) {
            existingRural.setPropertyAddress(incomingRural.getPropertyAddress());
        }
        if (StringUtils.isNotBlank(incomingRural.getPropertyType())) {
            existingRural.setPropertyType(incomingRural.getPropertyType());
        }
        if (StringUtils.isNotBlank(incomingRural.getPropertyUsage())) {
            existingRural.setPropertyUsage(incomingRural.getPropertyUsage());
        }
        if (StringUtils.isNotBlank(incomingRural.getSurveyNumber())) {
            existingRural.setSurveyNumber(incomingRural.getSurveyNumber());
        }
        if (StringUtils.isNotBlank(incomingRural.getPropertyId())) {
            existingRural.setPropertyId(incomingRural.getPropertyId());
        } else if (StringUtils.isBlank(existingRural.getPropertyId()) && idGenRepository != null) {
            try {
                existingRural.setPropertyId(idGenRepository.generateRuralPropertyId(request.getRequestInfo(), tenantId));
            } catch (Exception e) {
                log.warn("[RURAL-PROP-SERVICE] Failed to generate rural property ID during update: {}", e.getMessage());
            }
        }
    }

    /**
     * Generates a unique, formatted human-readable rural property ID using {@link IdGenRepository}.
     * All ID formatting is managed and resolved directly by the IdGen microservice.
     *
     * @param requestInfo request context containing client and authentication details
     * @param tenantId    tenant identifier for scoping ID sequence
     * @return generated rural property identifier from IdGen
     */
    @Override
    public String generateRuralPropertyId(RequestInfo requestInfo, String tenantId) {
        assetAuthorizationService.resolveCallerUuid(requestInfo);
        if (StringUtils.isBlank(tenantId)) {
            throw new CustomException(AssetConstants.ERROR_INVALID_PROPERTY_REQUEST, "tenantId is mandatory for rural property ID generation");
        }
        if (idGenRepository != null) {
            String generatedId = idGenRepository.generateRuralPropertyId(requestInfo, tenantId);
            if (StringUtils.isNotBlank(generatedId)) {
                return generatedId;
            }
        }
        log.error("[RURAL-PROP-SERVICE] IdGen service failed or is unconfigured for rural property ID generation");
        throw new CustomException("IDGEN_ERROR", "Failed to generate rural property ID from IdGen service");
    }
}
