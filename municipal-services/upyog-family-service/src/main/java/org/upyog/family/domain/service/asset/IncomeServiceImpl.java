package org.upyog.family.domain.service.asset;

import com.fasterxml.jackson.databind.JsonNode;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.egov.common.contract.request.RequestInfo;
import org.egov.mdms.model.MasterDetail;
import org.egov.mdms.model.MdmsCriteria;
import org.egov.mdms.model.MdmsCriteriaReq;
import org.egov.mdms.model.ModuleDetail;
import org.egov.tracer.model.CustomException;
import org.upyog.family.config.FamilyConfiguration;
import org.upyog.family.domain.model.asset.UserIncome;
import org.upyog.family.domain.service.master.FamilyMasterDataService;
import org.upyog.family.persistence.repository.ServiceRequestRepository;
import org.upyog.family.persistence.repository.UserIncomeRepository;
import org.upyog.family.util.AssetConstants;
import org.upyog.family.web.contract.asset.IncomeRequest;
import org.upyog.family.web.contract.asset.IncomeSearchCriteria;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.CollectionUtils;

import java.math.BigDecimal;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;

/**
 * Service implementation managing standalone CRUD operations and lifecycle status mutations for citizen income declarations.
 *
 * <p>Enforces:</p>
 * <ul>
 *   <li>Citizen existence validation in core {@code eg_user} registry.</li>
 *   <li>Mandatory occupation, annual income, identifier type, and tenantId requirements.</li>
 *   <li>Ownership security boundaries preventing cross-citizen income updates or deletions.</li>
 *   <li>Soft-deactivation setting {@code status = INACTIVE} with complete audit trail persistence.</li>
 * </ul>
 *
 * @author UPYOG Team
 * @since 1.0.0
 */
@Service
@Slf4j
public class IncomeServiceImpl implements IncomeService {

    private final Map<String, CacheEntry> identifierTypeCache = new ConcurrentHashMap<>();

    private final UserIncomeRepository incomeRepository;
    private final AssetAuthorizationService assetAuthorizationService;
    private final FamilyConfiguration familyConfiguration;
    private final ServiceRequestRepository serviceRequestRepository;
    private final FamilyMasterDataService masterDataService;

    /**
     * Constructs {@link IncomeServiceImpl} with persistence repository, authorization service,
     * and optional MDMS configuration, HTTP request repository, and master data validation service.
     *
     * @param incomeRepository          persistence repository for income declarations
     * @param assetAuthorizationService centralized caller authorization and citizen validation service
     * @param familyConfiguration       centralized application and MDMS configurations
     * @param serviceRequestRepository  HTTP repository for querying external MDMS service
     * @param masterDataService         master data validation service for MDMS {@code Family.IncomeSource}
     */
    @Autowired
    public IncomeServiceImpl(UserIncomeRepository incomeRepository,
                             AssetAuthorizationService assetAuthorizationService,
                             @Autowired(required = false) FamilyConfiguration familyConfiguration,
                             @Autowired(required = false) ServiceRequestRepository serviceRequestRepository,
                             @Autowired(required = false) FamilyMasterDataService masterDataService) {
        this.incomeRepository = incomeRepository;
        this.assetAuthorizationService = assetAuthorizationService != null
                ? assetAuthorizationService
                : new AssetAuthorizationService(null, null);
        this.familyConfiguration = familyConfiguration;
        this.serviceRequestRepository = serviceRequestRepository;
        this.masterDataService = masterDataService;
    }

    /**
     * Constructs {@link IncomeServiceImpl} without {@link FamilyMasterDataService}.
     */
    public IncomeServiceImpl(UserIncomeRepository incomeRepository,
                             AssetAuthorizationService assetAuthorizationService,
                             FamilyConfiguration familyConfiguration,
                             ServiceRequestRepository serviceRequestRepository) {
        this(incomeRepository, assetAuthorizationService, familyConfiguration, serviceRequestRepository, null);
    }

    /**
     * Constructs an {@link IncomeServiceImpl} with mandatory repository and authorization service dependencies.
     *
     * @param incomeRepository           repository for citizen income persistence and lookups
     * @param assetAuthorizationService  caller authorization helper for citizen/employee asset access
     */
    public IncomeServiceImpl(UserIncomeRepository incomeRepository,
                             AssetAuthorizationService assetAuthorizationService) {
        this(incomeRepository, assetAuthorizationService, null, null, null);
    }

    /**
     * Creates a new citizen income declaration.
     *
     * @param request income creation request payload
     * @return persisted {@link UserIncome} domain entity with populated IDs and audit timestamps
     */
    @Override
    @Transactional
    public UserIncome createIncome(IncomeRequest request) {
        if (request == null) {
            throw new CustomException(AssetConstants.ERROR_INVALID_INCOME_REQUEST, "Request payload cannot be null");
        }

        String callerUuid = assetAuthorizationService.resolveCallerUuid(request.getRequestInfo());
        UserIncome inc = request.resolveIncome();
        String userUuid = resolveIncomeOwnerUuid(request, inc, callerUuid);

        // Enforce caller authorization: caller must be self, Head of Family for member, or privileged employee
        assetAuthorizationService.validateAssetAccess(callerUuid, userUuid, inc.getTenantId(), request.getRequestInfo());

        // Validate citizen exists in egov-user
        assetAuthorizationService.validateCitizenExists(userUuid, request.getRequestInfo());

        // Validate mandatory tenantId
        if (StringUtils.isBlank(inc.getTenantId())) {
            throw new CustomException("INVALID_TENANT_ID", "tenantId is mandatory for income declarations");
        }

        validateCreateIncomeFields(request, inc);

        String actorUuid = callerUuid;

        if (StringUtils.isBlank(inc.getId())) {
            inc.setId(UUID.randomUUID().toString());
        }

        inc.setUserUuid(userUuid);
        if (StringUtils.isBlank(inc.getStatus())) {
            inc.setStatus(AssetConstants.STATUS_ACTIVE_UPPERCASE);
        }
        inc.setCreatedBy(actorUuid);
        inc.setLastModifiedBy(actorUuid);

        // Attach salary proof document if supplied
        String salaryDocId = assetAuthorizationService.persistAssetDocument(
                inc.getSalaryProofDocument(), userUuid, inc.getTenantId(),
                AssetConstants.DOC_REF_TYPE_INCOME_SALARY, inc.getId(), actorUuid, request.getRequestInfo());
        if (StringUtils.isNotBlank(salaryDocId)) {
            inc.setSalaryProofDocId(salaryDocId);
        }

        // Attach tax proof document if supplied
        String taxDocId = assetAuthorizationService.persistAssetDocument(
                inc.getTaxProofDocument(), userUuid, inc.getTenantId(),
                AssetConstants.DOC_REF_TYPE_INCOME_TAX, inc.getId(), actorUuid, request.getRequestInfo());
        if (StringUtils.isNotBlank(taxDocId)) {
            inc.setTaxProofDocId(taxDocId);
        }

        incomeRepository.saveIncome(inc);
        log.info("[INCOME-SERVICE] Queued income declaration ID: {} for citizen UUID: {}", inc.getId(), userUuid);
        return inc;
    }

    /**
     * Updates an existing citizen income declaration.
     *
     * @param request income update request payload
     * @return updated {@link UserIncome} domain entity
     */
    @Override
    @Transactional
    public UserIncome updateIncome(IncomeRequest request) {
        if (request == null) {
            throw new CustomException(AssetConstants.ERROR_INVALID_INCOME_REQUEST, "Request payload cannot be null");
        }

        String callerUuid = assetAuthorizationService.resolveCallerUuid(request.getRequestInfo());
        String incomeId = request.resolveIncomeId();
        if (StringUtils.isBlank(incomeId)) {
            throw new CustomException(AssetConstants.ERROR_INVALID_INCOME_REQUEST, "Income ID is mandatory for update");
        }

        UserIncome existing = incomeRepository.findIncomeById(incomeId);
        if (existing == null) {
            throw new CustomException(AssetConstants.ERROR_INCOME_NOT_FOUND, AssetConstants.MSG_INCOME_NOT_FOUND + incomeId);
        }

        // Enforce caller authorization: caller must be owner, Head of Family for member, or privileged employee
        assetAuthorizationService.validateAssetAccess(callerUuid, existing.getUserUuid(), existing.getTenantId(), request.getRequestInfo());

        // Prevent cross-user ownership reassignment in update payload
        String requestedUserUuid = request.resolveUserUuid();
        if (StringUtils.isNotBlank(requestedUserUuid) && !requestedUserUuid.trim().equalsIgnoreCase(existing.getUserUuid())) {
            log.warn("[INCOME-SERVICE] Ownership reassignment blocked: income {} belongs to {} but update payload contained userUuid {}",
                    incomeId, existing.getUserUuid(), requestedUserUuid);
            throw new CustomException(AssetConstants.ERROR_UNAUTHORIZED_ACCESS, AssetConstants.MSG_INCOME_ACCESS_DENIED);
        }

        String actorUuid = callerUuid;
        UserIncome incoming = request.resolveIncome();

        applyIncomingIncomeFields(request, existing, incoming);
        existing.setLastModifiedBy(actorUuid);

        // Update salary proof document if provided
        if (incoming.getSalaryProofDocument() != null && StringUtils.isNotBlank(incoming.getSalaryProofDocument().getFilestoreId())) {
            assetAuthorizationService.validateCitizenExists(existing.getUserUuid(), request.getRequestInfo());
            String salaryDocId = assetAuthorizationService.persistAssetDocument(
                    incoming.getSalaryProofDocument(), existing.getUserUuid(), existing.getTenantId(),
                    AssetConstants.DOC_REF_TYPE_INCOME_SALARY, existing.getId(), actorUuid, request.getRequestInfo());
            existing.setSalaryProofDocId(salaryDocId);
            existing.setSalaryProofDocument(incoming.getSalaryProofDocument());
        }

        // Update tax proof document if provided
        if (incoming.getTaxProofDocument() != null && StringUtils.isNotBlank(incoming.getTaxProofDocument().getFilestoreId())) {
            assetAuthorizationService.validateCitizenExists(existing.getUserUuid(), request.getRequestInfo());
            String taxDocId = assetAuthorizationService.persistAssetDocument(
                    incoming.getTaxProofDocument(), existing.getUserUuid(), existing.getTenantId(),
                    AssetConstants.DOC_REF_TYPE_INCOME_TAX, existing.getId(), actorUuid, request.getRequestInfo());
            existing.setTaxProofDocId(taxDocId);
            existing.setTaxProofDocument(incoming.getTaxProofDocument());
        }

        incomeRepository.saveIncome(existing);
        log.info("[INCOME-SERVICE] Queued income declaration update ID: {} for citizen UUID: {}", incomeId, existing.getUserUuid());
        return existing;
    }

    /**
     * Searches citizen income declarations matching the specified criteria.
     * Enforces caller authorization and scopes unconstrained citizen searches to their own records.
     *
     * @param criteria    query criteria filters
     * @param requestInfo standard UPYOG request context envelope
     * @return list of matching {@link UserIncome} entities
     */
    @Override
    public List<UserIncome> searchIncome(IncomeSearchCriteria criteria, RequestInfo requestInfo) {
        if (criteria == null) {
            throw new CustomException(AssetConstants.ERROR_EMPTY_SEARCH_CRITERIA, "Search criteria payload cannot be null");
        }

        if (requestInfo == null && criteria.getRequestInfo() != null) {
            requestInfo = criteria.getRequestInfo();
        }

        String callerUuid = assetAuthorizationService.resolveCallerUuid(requestInfo);
        IncomeSearchCriteria effectiveCriteria = criteria.resolveCriteria();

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
            log.warn("[INCOME-SERVICE] Unscoped income search attempted by citizen caller {}", callerUuid);
            throw new CustomException(AssetConstants.ERROR_UNAUTHORIZED_ACCESS,
                    "Citizen searches must be scoped to an authorized userUuid");
        }

        if (!effectiveCriteria.hasAnyFilter()) {
            throw new CustomException(AssetConstants.ERROR_INVALID_SEARCH_CRITERIA,
                    "At least one search filter (userUuid, incomeId, tenantId, occupation, identifierType, or identifierValue) must be provided");
        }

        log.info("[INCOME-SERVICE] Searching income declarations: userUuid={}, incomeId={}, tenantId={}, status={}",
                effectiveCriteria.getUserUuid(), effectiveCriteria.resolveIncomeId(),
                effectiveCriteria.getTenantId(), effectiveCriteria.getStatus());

        return incomeRepository.searchIncome(effectiveCriteria);
    }

    /**
     * Deactivates / soft-deletes a citizen income declaration by setting its status to {@code INACTIVE}.
     *
     * @param request income delete/deactivation request payload
     * @return deactivated {@link UserIncome} entity with {@code INACTIVE} status
     */
    @Override
    @Transactional
    public UserIncome deleteIncome(IncomeRequest request) {
        if (request == null) {
            throw new CustomException(AssetConstants.ERROR_INVALID_INCOME_REQUEST, "Request payload cannot be null");
        }
        String incomeId = request.resolveIncomeId();
        String userUuid = request.resolveUserUuid();
        return deactivateIncomeInternal(incomeId, userUuid, request.getRequestInfo());
    }

    /**
     * Direct deactivation helper method marking an income declaration as {@code INACTIVE}.
     * Enforces that the caller is the income declaration owner, Head of Family, or a privileged employee.
     *
     * @param incomeId    income record primary key ID
     * @param userUuid    citizen user UUID
     * @param requestInfo standard UPYOG request context envelope
     * @return deactivated {@link UserIncome} entity
     */
    @Override
    @Transactional
    public UserIncome deactivateIncome(String incomeId, String userUuid, RequestInfo requestInfo) {
        return deactivateIncomeInternal(incomeId, userUuid, requestInfo);
    }

    private UserIncome deactivateIncomeInternal(String incomeId, String userUuid, RequestInfo requestInfo) {
        if (StringUtils.isBlank(incomeId)) {
            throw new CustomException(AssetConstants.ERROR_INVALID_INCOME_REQUEST, "Income ID is mandatory for deactivation");
        }

        String callerUuid = assetAuthorizationService.resolveCallerUuid(requestInfo);

        UserIncome existing = incomeRepository.findIncomeById(incomeId);
        if (existing == null) {
            throw new CustomException(AssetConstants.ERROR_INCOME_NOT_FOUND, AssetConstants.MSG_INCOME_NOT_FOUND + incomeId);
        }

        // Enforce caller authorization: caller must be owner, Head of Family for member, or privileged employee
        assetAuthorizationService.validateAssetAccess(callerUuid, existing.getUserUuid(), existing.getTenantId(), requestInfo);

        if (StringUtils.isNotBlank(userUuid) && !userUuid.trim().equalsIgnoreCase(existing.getUserUuid())) {
            log.warn("[INCOME-SERVICE] Blocked deactivation attempt: income {} owned by {} requested with userUuid {}",
                    incomeId, existing.getUserUuid(), userUuid);
            throw new CustomException(AssetConstants.ERROR_UNAUTHORIZED_ACCESS, AssetConstants.MSG_INCOME_ACCESS_DENIED);
        }

        String actorUuid = callerUuid;
        boolean success = incomeRepository.updateIncomeStatus(incomeId, existing.getUserUuid(), AssetConstants.STATUS_INACTIVE_UPPERCASE, actorUuid);
        if (!success) {
            throw new CustomException(AssetConstants.ERROR_INCOME_NOT_FOUND, "Failed to mark income declaration as inactive: " + incomeId);
        }

        existing.setStatus(AssetConstants.STATUS_INACTIVE_UPPERCASE);
        existing.setLastModifiedBy(actorUuid);
        log.info("[INCOME-SERVICE] Soft-deactivated income declaration ID: {} for citizen UUID: {}", incomeId, existing.getUserUuid());
        return existing;
    }

    /**
     * Retrieves allowed income identifier types for the specified tenant, resolving from MDMS
     * when enabled, with automatic fallback to {@code application.properties} and in-memory TTL caching.
     *
     * @param requestInfo caller RequestInfo
     * @param tenantId    tenant identifier
     * @return set of valid uppercase identifier types (e.g. PAN, TAN, GSTIN)
     */
    public Set<String> getAllowedIdentifierTypes(RequestInfo requestInfo, String tenantId) {
        if (familyConfiguration == null || familyConfiguration.getIncomeIdentifierTypeCacheTtlMillis() == null) {
            throw new CustomException(AssetConstants.ERROR_INVALID_REQUEST,
                    "income.identifier.type.cache.ttl.millis is not configured");
        }
        String stateTenant = getStateLevelTenant(tenantId);
        long ttlMillis = familyConfiguration.getIncomeIdentifierTypeCacheTtlMillis();

        CacheEntry entry = identifierTypeCache.get(stateTenant);
        if (entry != null && !entry.isExpired(ttlMillis)) {
            return entry.getTypes();
        }
        Set<String> allowedTypes = loadIdentifierTypes(requestInfo, stateTenant);
        CacheEntry newEntry = new CacheEntry(allowedTypes, System.currentTimeMillis());
        identifierTypeCache.put(stateTenant, newEntry);
        return newEntry.getTypes();
    }

    private Set<String> loadIdentifierTypes(RequestInfo requestInfo, String stateTenant) {
        if (familyConfiguration.getMdmsIncomeIdentifierTypeEnabled() == null) {
            throw new CustomException(AssetConstants.ERROR_INVALID_REQUEST,
                    "mdms.income.identifier.type.enabled is not configured");
        }
        if (Boolean.TRUE.equals(familyConfiguration.getMdmsIncomeIdentifierTypeEnabled())) {
            Set<String> mdmsTypes = loadIdentifierTypesFromMdms(requestInfo, stateTenant);
            if (mdmsTypes != null && !mdmsTypes.isEmpty()) {
                return mdmsTypes;
            }
        }
        Set<String> allowedTypes = parsePropertiesAllowedTypes();
        if (allowedTypes.isEmpty()) {
            throw new CustomException(AssetConstants.ERROR_INVALID_REQUEST,
                    "No valid identifier types found in income.identifier.types.allowed");
        }
        log.info("[INCOME-MDMS] Loaded {} identifier types from application.properties: {}",
                allowedTypes.size(), allowedTypes);
        return allowedTypes;
    }

    private Set<String> loadIdentifierTypesFromMdms(RequestInfo requestInfo, String stateTenant) {
        String mdmsHost = familyConfiguration.getMdmsHost();
        String mdmsPath = familyConfiguration.getMdmsSearchPath();
        if (serviceRequestRepository == null || StringUtils.isBlank(mdmsHost) || StringUtils.isBlank(mdmsPath)) {
            throw new CustomException(AssetConstants.ERROR_INVALID_REQUEST,
                    "MDMS host and path must be configured when MDMS is enabled for income identifier types");
        }
        try {
            Set<String> allowedTypes = fetchIdentifierTypesFromMdms(requestInfo, stateTenant, mdmsHost, mdmsPath);
            if (allowedTypes != null && !allowedTypes.isEmpty()) {
                log.info("[INCOME-MDMS] Successfully loaded {} identifier types from MDMS for tenant {}: {}",
                        allowedTypes.size(), stateTenant, allowedTypes);
                return allowedTypes;
            }
        } catch (CustomException ce) {
            throw ce;
        } catch (Exception e) {
            log.warn("[INCOME-MDMS] Failed to fetch identifier types from MDMS ({}). Falling back to application.properties: {}",
                    e.getClass().getSimpleName(), e.getMessage());
        }
        return Collections.emptySet();
    }

    private Set<String> fetchIdentifierTypesFromMdms(RequestInfo requestInfo, String stateTenant, String mdmsHost, String mdmsPath) {
        if (familyConfiguration == null || StringUtils.isBlank(familyConfiguration.getMdmsIncomeIdentifierTypeModuleName())) {
            throw new CustomException(AssetConstants.ERROR_INVALID_REQUEST, "mdms.income.identifier.type.moduleName is not configured");
        }
        if (StringUtils.isBlank(familyConfiguration.getMdmsIncomeIdentifierTypeMasterName())) {
            throw new CustomException(AssetConstants.ERROR_INVALID_REQUEST, "mdms.income.identifier.type.masterName is not configured");
        }
        if (StringUtils.isBlank(familyConfiguration.getMdmsIncomeIdentifierTypeFilter())) {
            throw new CustomException(AssetConstants.ERROR_INVALID_REQUEST, "mdms.income.identifier.type.filter is not configured");
        }

        String moduleName = familyConfiguration.getMdmsIncomeIdentifierTypeModuleName();
        String masterName = familyConfiguration.getMdmsIncomeIdentifierTypeMasterName();
        String filter = familyConfiguration.getMdmsIncomeIdentifierTypeFilter();

        String url = mdmsHost.endsWith("/")
                ? mdmsHost + mdmsPath
                : mdmsHost + "/" + mdmsPath;

        MasterDetail masterDetail = MasterDetail.builder()
                .name(masterName)
                .filter(filter)
                .build();

        ModuleDetail moduleDetail = ModuleDetail.builder()
                .moduleName(moduleName)
                .masterDetails(Collections.singletonList(masterDetail))
                .build();

        MdmsCriteria criteria = new MdmsCriteria();
        criteria.setTenantId(stateTenant);
        criteria.setModuleDetails(Collections.singletonList(moduleDetail));

        MdmsCriteriaReq criteriaReq = new MdmsCriteriaReq();
        criteriaReq.setRequestInfo(requestInfo != null ? requestInfo : new RequestInfo());
        criteriaReq.setMdmsCriteria(criteria);

        JsonNode responseNode = serviceRequestRepository != null
                ? serviceRequestRepository.fetchResult(url, criteriaReq, JsonNode.class)
                : null;

        return parseMdmsIdentifierTypes(responseNode, moduleName, masterName);
    }

    private Set<String> parseMdmsIdentifierTypes(JsonNode responseNode, String moduleName, String masterName) {
        Set<String> types = new HashSet<>();
        if (responseNode == null) {
            return types;
        }
        JsonNode mdmsRes = responseNode.path("MdmsRes").path(moduleName).path(masterName);
        if (mdmsRes == null || !mdmsRes.isArray()) {
            return types;
        }
        for (JsonNode item : mdmsRes) {
            if (item.hasNonNull("code")) {
                types.add(item.get("code").asText().trim().toUpperCase());
            }
        }
        return types;
    }

    private String resolveIncomeOwnerUuid(IncomeRequest request, UserIncome inc, String callerUuid) {
        String userUuid = inc.getUserUuid();
        if (StringUtils.isNotBlank(userUuid)) {
            return userUuid;
        }
        if (assetAuthorizationService.isPrivilegedCaller(request.getRequestInfo())) {
            throw new CustomException(AssetConstants.ERROR_USER_UUID_REQUIRED, AssetConstants.MSG_CITIZEN_USER_UUID_REQUIRED);
        }
        inc.setUserUuid(callerUuid);
        return callerUuid;
    }

    private void validateCreateIncomeFields(IncomeRequest request, UserIncome inc) {
        boolean unemployed = AssetConstants.SOURCE_UNEMPLOYED.equalsIgnoreCase(StringUtils.trimToEmpty(inc.getSourceOfIncome()));
        boolean panAbsent = Boolean.FALSE.equals(inc.getHasPanCard());
        if (!unemployed && !panAbsent
                && (StringUtils.isBlank(inc.getSourceOfIncome()) || inc.getAnnualIncome() == null
                || StringUtils.isBlank(inc.getIdentifierType()))) {
            throw new CustomException(AssetConstants.ERROR_INCOME_MANDATORY_FIELDS, AssetConstants.MSG_INCOME_MANDATORY_FIELDS);
        }
        validateSourceOfIncomeIfPresent(request.getRequestInfo(), inc.getTenantId(), inc.getSourceOfIncome());
        if (inc.getAnnualIncome() != null && inc.getAnnualIncome().compareTo(BigDecimal.ZERO) <= 0) {
            throw new CustomException(AssetConstants.ERROR_INVALID_INCOME_REQUEST, AssetConstants.MSG_ANNUAL_INCOME_GREATER_THAN_ZERO);
        }
        if (StringUtils.isNotBlank(inc.getIdentifierType())) {
            Set<String> allowedIdentifierTypes = getAllowedIdentifierTypes(request.getRequestInfo(), inc.getTenantId());
            String identifierType = inc.getIdentifierType().trim().toUpperCase();
            if (!allowedIdentifierTypes.contains(identifierType)) {
                throw new CustomException(AssetConstants.ERROR_INVALID_INCOME_REQUEST,
                        AssetConstants.MSG_INVALID_IDENTIFIER_TYPE_PREFIX + identifierType
                                + AssetConstants.MSG_ALLOWABLE_TYPES_SUFFIX + String.join(", ", allowedIdentifierTypes));
            }
            inc.setIdentifierType(identifierType);
        }
    }

    private void applyIncomingIncomeFields(IncomeRequest request, UserIncome existing, UserIncome incoming) {
        applyIncomingIncomeSourceAndAmount(request, existing, incoming);
        applyIncomingIncomeIdentifier(request, existing, incoming);
        applyIncomingIncomeVerification(existing, incoming);
    }

    private void applyIncomingIncomeSourceAndAmount(IncomeRequest request, UserIncome existing, UserIncome incoming) {
        if (StringUtils.isNotBlank(incoming.getSourceOfIncome())) {
            validateSourceOfIncomeIfPresent(request.getRequestInfo(), existing.getTenantId(), incoming.getSourceOfIncome());
            existing.setSourceOfIncome(incoming.getSourceOfIncome().trim());
        }
        if (incoming.getHasPanCard() != null) {
            existing.setHasPanCard(incoming.getHasPanCard());
        }
        if (incoming.getAnnualIncome() == null) {
            return;
        }
        if (incoming.getAnnualIncome().compareTo(BigDecimal.ZERO) <= 0) {
            throw new CustomException(AssetConstants.ERROR_INVALID_INCOME_REQUEST, AssetConstants.MSG_ANNUAL_INCOME_GREATER_THAN_ZERO);
        }
        existing.setAnnualIncome(incoming.getAnnualIncome());
    }

    private void applyIncomingIncomeIdentifier(IncomeRequest request, UserIncome existing, UserIncome incoming) {
        if (StringUtils.isNotBlank(incoming.getIdentifierType())) {
            Set<String> allowedIdentifierTypes = getAllowedIdentifierTypes(request.getRequestInfo(), existing.getTenantId());
            String idType = incoming.getIdentifierType().trim().toUpperCase();
            if (!allowedIdentifierTypes.contains(idType)) {
                throw new CustomException(AssetConstants.ERROR_INVALID_INCOME_REQUEST,
                        AssetConstants.MSG_INVALID_IDENTIFIER_TYPE_PREFIX + idType
                                + AssetConstants.MSG_ALLOWABLE_TYPES_SUFFIX + String.join(", ", allowedIdentifierTypes));
            }
            existing.setIdentifierType(idType);
        }
        if (StringUtils.isNotBlank(incoming.getIdentifierValue())) {
            existing.setIdentifierValue(incoming.getIdentifierValue().trim().toUpperCase());
        }
    }

    private void applyIncomingIncomeVerification(UserIncome existing, UserIncome incoming) {
        if (incoming.getIsVerified() != null) {
            existing.setIsVerified(incoming.getIsVerified());
        }
        if (StringUtils.isNotBlank(incoming.getVerificationSource())) {
            existing.setVerificationSource(incoming.getVerificationSource().trim());
        }
        if (incoming.getVerificationDate() != null) {
            existing.setVerificationDate(incoming.getVerificationDate());
        }
        if (incoming.getOtpVerified() != null) {
            existing.setOtpVerified(incoming.getOtpVerified());
        }
        if (StringUtils.isNotBlank(incoming.getStatus())) {
            existing.setStatus(incoming.getStatus().trim().toUpperCase());
        }
        if (incoming.getAdditionalDetails() != null) {
            existing.setAdditionalDetails(incoming.getAdditionalDetails());
        }
    }

    private void validateSourceOfIncomeIfPresent(RequestInfo requestInfo, String tenantId, String sourceOfIncome) {
        if (masterDataService != null
                && StringUtils.isNotBlank(sourceOfIncome)
                && !AssetConstants.SOURCE_UNEMPLOYED.equalsIgnoreCase(sourceOfIncome.trim())) {
            masterDataService.validateIncomeSource(requestInfo, tenantId, sourceOfIncome);
        }
    }

    private Set<String> parsePropertiesAllowedTypes() {
        if (familyConfiguration == null || StringUtils.isBlank(familyConfiguration.getAllowedIncomeIdentifierTypes())) {
            throw new CustomException(AssetConstants.ERROR_INVALID_REQUEST, "income.identifier.types.allowed is not configured");
        }
        return Arrays.stream(familyConfiguration.getAllowedIncomeIdentifierTypes().split(","))
                .map(String::trim)
                .map(String::toUpperCase)
                .filter(StringUtils::isNotBlank)
                .collect(Collectors.toSet());
    }

    private String getStateLevelTenant(String tenantId) {
        if (StringUtils.isBlank(tenantId)) {
            throw new CustomException(AssetConstants.ERROR_INVALID_REQUEST, "tenantId cannot be null or blank");
        }
        return tenantId.split("\\.")[0];
    }

    private static class CacheEntry {
        private final Set<String> types;
        private final long timestamp;

        public CacheEntry(Set<String> types, long timestamp) {
            this.types = types;
            this.timestamp = timestamp;
        }

        public boolean isExpired(long ttlMillis) {
            return System.currentTimeMillis() - timestamp > ttlMillis;
        }

        public Set<String> getTypes() {
            return types;
        }
    }
}
