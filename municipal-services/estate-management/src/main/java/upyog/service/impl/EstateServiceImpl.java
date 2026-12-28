package upyog.service.impl;

import upyog.web.models.Allotment;
import upyog.web.models.AllotmentRequest;
import upyog.web.models.AllotmentResponse;
import upyog.web.models.AllotmentSearchCriteria;
import upyog.web.models.AllotmentSearchRequest;
import upyog.web.models.ApplicantDetail;
import upyog.web.models.Asset;
import upyog.web.models.AssetRequest;
import upyog.web.models.AssetResponse;
import upyog.web.models.AssetSearchCriteria;
import upyog.web.models.AssetSearchRequest;
import upyog.web.models.User;
import com.fasterxml.jackson.databind.node.ObjectNode;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.egov.common.contract.request.RequestInfo;
import org.egov.common.contract.request.Role;
import org.egov.tracer.model.CustomException;
import org.springframework.stereotype.Service;
import org.springframework.util.CollectionUtils;
import org.springframework.util.StringUtils;
import upyog.config.EstateConfiguration;
import upyog.config.ServiceConstants;
import upyog.repository.EstateRepository;
import upyog.service.AssetService;
import upyog.service.DemandService;
import upyog.service.EnrichmentService;
import upyog.service.EstateEncryptionService;
import upyog.service.EstateService;
import upyog.service.UserIdentityResolutionService;
import upyog.util.EstateUtil;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * Core service implementation for managing estate assets and allotments.
 */
@Service
@Slf4j
@RequiredArgsConstructor
public class EstateServiceImpl implements EstateService {

    private final EnrichmentService enrichmentService;
    private final EstateRepository estateRepository;
    private final UserIdentityResolutionService userIdentityResolutionService;
    private final EstateEncryptionService encryptionService;
    private final EstateConfiguration estateConfiguration;
    private final AssetService assetService;
    private final DemandService demandService;

    /**
     * Creates a new asset in the estate management system.
     *
     * @param request the asset creation request
     * @return the created {@link Asset}
     */
    @Override
    public Asset createAsset(AssetRequest request) {
        if (request.getAssets() == null || request.getAssets().isEmpty()) {
            log.error("Asset creation failed: Request does not contain any assets");
            throw new CustomException(
                    ServiceConstants.EstateConstants.INVALID_REQUEST,
                    "Asset request must contain at least one asset"
            );
        }

        Asset asset = request.getAssets().get(0);
        log.info("Processing asset creation for tenant: {}, asset type: {}",
                asset.getTenantId(), asset.getAssetType());

        if (StringUtils.hasText(asset.getRefAssetNo())) {
            boolean assetExists = assetService.isAssetExist(
                    asset.getRefAssetNo(),
                    asset.getTenantId(),
                    request.getRequestInfo()
            );
            if (!assetExists) {
                throw new CustomException(
                        "ASSET_NOT_FOUND",
                        "Asset with reference number " + asset.getRefAssetNo() +
                                " does not exist in Asset Service"
                );
            }
        }

        enrichmentService.enrichAssetRequest(request);
        AssetRequest kafkaAssetRequest = new AssetRequest(
                minimizeRequestInfo(request.getRequestInfo()), request.getAssets());
        estateRepository.save(estateConfiguration.getEstateAssetSaveTopic(), kafkaAssetRequest);

        log.info("Asset created successfully. Estate No: {}, Asset ID: {}",
                asset.getEstateNo(), asset.getAssetId());
        return asset;
    }

    /**
     * Creates a new allotment after resolving citizen identity via {@code egov-user},
     * generating initial demand, encrypting {@code emailId} and {@code alternateMobileNo},
     * and stripping plaintext {@code alloteeName}/{@code mobileNo} from Kafka payloads.
     *
     * @param request the allotment creation request
     * @return {@link AllotmentResponse} containing the created allotment with hydrated profile details
     */
    @Override
    public AllotmentResponse createAllotment(AllotmentRequest request) {
        if (request.getAllotments() == null || request.getAllotments().size() != 1) {
            throw new CustomException(
                    ServiceConstants.EstateConstants.INVALID_REQUEST,
                    "Allotment request must contain exactly one allotment"
            );
        }

        Allotment allotment = request.getAllotments().get(0);
        validateAgreementDates(allotment);

        if (!StringUtils.hasText(allotment.getAssetNo())) {
            throw new CustomException(
                    ServiceConstants.EstateConstants.INVALID_REQUEST,
                    "Asset Number (estateNo) is required for allotment creation"
            );
        }

        // 1. Validate asset existence in DB BEFORE resolving/creating egov-user to avoid orphan users
        List<Asset> assets = searchAssetByEstateNo(allotment.getAssetNo(), allotment.getTenantId());
        if (assets.isEmpty()) {
            throw new CustomException(
                    ServiceConstants.EstateConstants.INVALID_REQUEST,
                    "No asset found with estateNo: " + allotment.getAssetNo()
            );
        }

        // 2. Resolve & authorize userUuid
        userIdentityResolutionService.resolveAndAuthorize(request.getRequestInfo(), allotment);

        // Capture plaintext PII if provided, or hydrate from egov-user for demand creation
        ApplicantDetail resolvedApplicant = null;
        if (!StringUtils.hasText(allotment.getAlloteeName()) && !StringUtils.hasText(allotment.getMobileNo())
                && StringUtils.hasText(allotment.getUserUuid())) {
            User user = userIdentityResolutionService.fetchUserByUuid(request.getRequestInfo(), allotment.getUserUuid());
            resolvedApplicant = toApplicantDetail(user, allotment);
        }

        // Populate transient billing fields if caller supplied only userUuid
        if (!StringUtils.hasText(allotment.getAlloteeName()) && resolvedApplicant != null) {
            allotment.setAlloteeName(resolvedApplicant.getName());
        }
        if (!StringUtils.hasText(allotment.getMobileNo()) && resolvedApplicant != null) {
            allotment.setMobileNo(resolvedApplicant.getMobileNumber());
        }
        if (!StringUtils.hasText(allotment.getEmailId()) && resolvedApplicant != null) {
            allotment.setEmailId(resolvedApplicant.getEmailId());
        }

        String plainName = StringUtils.hasText(allotment.getAlloteeName())
                ? allotment.getAlloteeName()
                : (resolvedApplicant != null ? resolvedApplicant.getName() : null);
        String plainMobile = StringUtils.hasText(allotment.getMobileNo())
                ? allotment.getMobileNo()
                : (resolvedApplicant != null ? resolvedApplicant.getMobileNumber() : null);
        String plainEmail = resolvedApplicant != null && StringUtils.hasText(resolvedApplicant.getEmailId())
                ? resolvedApplicant.getEmailId()
                : allotment.getEmailId();
        String plainAltMobile = resolvedApplicant != null && StringUtils.hasText(resolvedApplicant.getAlternateMobileNumber())
                ? resolvedApplicant.getAlternateMobileNumber()
                : allotment.getAlternateMobileNo();

        // 3. Validate additionalDetails and encrypt sensitive fields BEFORE demand/asset publish so failures leave no side effects
        sanitizeAdditionalDetails(allotment);
        encryptSensitiveFields(allotment, plainEmail, plainAltMobile);
        String encEmail = allotment.getEmailId();
        String encAltMobile = allotment.getAlternateMobileNo();

        // 4. Enrich IDs and audit details, then create demand with plaintext payer details
        enrichmentService.enrichAllotmentRequest(request);
        allotment.setEmailId(plainEmail);
        allotment.setAlternateMobileNo(plainAltMobile);
        demandService.createDemand(request, true);

        // 5. Update corresponding asset allotment status to ALLOTTED
        Asset asset = assets.get(0);
        asset.setAssetAllotmentStatus(ServiceConstants.STATUS_ALLOTTED);
        AssetRequest assetRequest = new AssetRequest(
                minimizeRequestInfo(request.getRequestInfo()), List.of(asset));
        estateRepository.save(estateConfiguration.getEstateAssetUpdateTopic(), assetRequest);

        // 6. Restore encrypted fields, strip plaintext PII, and minimize RequestInfo before publishing to Kafka
        allotment.setEmailId(encEmail);
        allotment.setAlternateMobileNo(encAltMobile);
        stripPlaintextPii(allotment);
        AllotmentRequest kafkaPayload = new AllotmentRequest(
                minimizeRequestInfo(request.getRequestInfo()), request.getAllotments());
        estateRepository.save(estateConfiguration.getEstateAllotmentSaveTopic(), kafkaPayload);

        // 7. Restore plaintext alloteeName, mobileNo, alternateMobileNo, emailId on HTTP response
        allotment.setAlloteeName(plainName);
        allotment.setMobileNo(plainMobile);
        allotment.setEmailId(plainEmail);
        allotment.setAlternateMobileNo(plainAltMobile);

        AllotmentResponse response = new AllotmentResponse();
        response.setAllotments(request.getAllotments());
        return response;
    }

    /**
     * Searches allotments returning summary fields only (no PII or profile hydration).
     *
     * @param request the allotment search request
     * @return {@link AllotmentResponse} containing summary allotments
     */
    @Override
    public AllotmentResponse searchAllotments(AllotmentSearchRequest request) {
        AllotmentSearchCriteria scopedCriteria = buildAuthorizationScopedCriteria(request);
        if (scopedCriteria == null) {
            return AllotmentResponse.builder().allotments(Collections.emptyList()).build();
        }
        applyPaginationBounds(scopedCriteria);
        List<Allotment> allotments = estateRepository.searchAllotments(scopedCriteria);
        if (CollectionUtils.isEmpty(allotments)) {
            return AllotmentResponse.builder().allotments(Collections.emptyList()).build();
        }

        // Batch-fetch user names for summary cards without exposing mobile/email PII
        Set<String> userUuids = new LinkedHashSet<>();
        for (Allotment allotment : allotments) {
            if (allotment != null && StringUtils.hasText(allotment.getUserUuid())) {
                userUuids.add(allotment.getUserUuid());
            }
        }
        Map<String, User> usersMap = fetchUsersMapSafely(request.getRequestInfo(), userUuids);

        List<Allotment> summaries = new ArrayList<>(allotments.size());
        for (Allotment allotment : allotments) {
            summaries.add(toSummaryAllotment(allotment, usersMap));
        }
        return AllotmentResponse.builder().allotments(summaries).build();
    }

    /**
     * Searches allotments with {@code alloteeName}/{@code mobileNo} hydrated from {@code egov-user}
     * and batch-decrypted {@code emailId}/{@code alternateMobileNo}.
     *
     * @param request the allotment search request
     * @return {@link AllotmentResponse} containing enriched allotments
     */
    @Override
    public AllotmentResponse detailSearchAllotments(AllotmentSearchRequest request) {
        AllotmentSearchCriteria scopedCriteria = buildAuthorizationScopedCriteria(request);
        if (scopedCriteria == null) {
            return AllotmentResponse.builder().allotments(Collections.emptyList()).build();
        }
        applyPaginationBounds(scopedCriteria);
        List<Allotment> allotments = estateRepository.searchAllotments(scopedCriteria);
        enrichAllotmentAssetsIfFiltered(allotments, scopedCriteria);
        hydrateProfileAndDecryptPii(request.getRequestInfo(), allotments);
        return AllotmentResponse.builder().allotments(allotments).build();
    }

    /**
     * Counts allotments matching the authorization-scoped search criteria.
     *
     * @param request the allotment search request
     * @return total matching allotment count
     */
    @Override
    public long countAllotments(AllotmentSearchRequest request) {
        AllotmentSearchCriteria scopedCriteria = buildAuthorizationScopedCriteria(request);
        if (scopedCriteria == null) {
            return 0L;
        }
        return estateRepository.countAllotments(scopedCriteria);
    }

    /**
     * Updates an existing allotment while preserving server-owned identity fields and encrypting PII.
     *
     * @param request the allotment update request
     * @return {@link AllotmentResponse} containing the updated allotment
     */
    @Override
    public AllotmentResponse updateAllotment(AllotmentRequest request) {
        if (request == null || CollectionUtils.isEmpty(request.getAllotments())
                || request.getAllotments().size() != 1) {
            throw new CustomException(ServiceConstants.INVALID_APPLICATION,
                    "Allotment request must contain exactly one allotment");
        }
        authorizeEmployeeRole(request.getRequestInfo(), ServiceConstants.UNAUTHORIZED_UPDATE);

        Allotment incoming = request.getAllotments().get(0);
        if (incoming == null || !StringUtils.hasText(incoming.getTenantId())) {
            throw new CustomException(ServiceConstants.EstateConstants.INVALID_TENANT,
                    "tenantId is required for update");
        }
        if (!hasEstateEmployeeRole(request.getRequestInfo().getUserInfo().getRoles(), incoming.getTenantId())) {
            throw new CustomException(ServiceConstants.UNAUTHORIZED_UPDATE,
                    "Employee caller is not authorized for tenant " + incoming.getTenantId());
        }
        if (!StringUtils.hasText(incoming.getAllotmentNo())
                && !StringUtils.hasText(incoming.getAllotmentId())) {
            throw new CustomException(ServiceConstants.INVALID_ALLOTMENT_ID,
                    "allotmentNo or allotmentId is required for update");
        }

        AllotmentSearchCriteria lookup = new AllotmentSearchCriteria();
        lookup.setTenantId(incoming.getTenantId());
        lookup.setAllotmentId(incoming.getAllotmentId());
        lookup.setAllotmentNo(incoming.getAllotmentNo());
        List<Allotment> existingList = estateRepository.searchAllotments(lookup);
        if (CollectionUtils.isEmpty(existingList)) {
            throw new CustomException(ServiceConstants.INVALID_ALLOTMENT_ID,
                    "Allotment not found for update");
        }
        Allotment existing = existingList.get(0);

        // Merge incoming onto existing so omitted fields are never nulled
        String plainName = incoming.getAlloteeName();
        String plainMobile = incoming.getMobileNo();
        String plainEmail = incoming.getEmailId();
        String plainAltMobile = incoming.getAlternateMobileNo();

        if (incoming.getDueDate() == null) {
            incoming.setDueDate(existing.getDueDate());
        }
        if (StringUtils.hasText(incoming.getStatus()) && !incoming.getStatus().equals(existing.getStatus())) {
            throw new CustomException(ServiceConstants.EstateConstants.INVALID_REQUEST,
                    "Direct status updates are not allowed");
        }
        incoming.setStatus(existing.getStatus());
        if (incoming.getAdditionalDetails() == null) {
            incoming.setAdditionalDetails(existing.getAdditionalDetails());
        }

        // Preserve server-owned identity fields and audit creation metadata from DB record
        incoming.setAllotmentId(existing.getAllotmentId());
        incoming.setAllotmentNo(existing.getAllotmentNo());
        incoming.setTenantId(existing.getTenantId());
        incoming.setUserUuid(existing.getUserUuid());

        String modifierUuid = request.getRequestInfo().getUserInfo().getUuid();
        var updatedAudit = EstateUtil.getAuditDetails(modifierUuid, false);
        if (existing.getAuditDetails() != null) {
            updatedAudit.setCreatedBy(existing.getAuditDetails().getCreatedBy());
            updatedAudit.setCreatedTime(existing.getAuditDetails().getCreatedTime());
        }
        incoming.setAuditDetails(updatedAudit);

        encryptSensitiveFields(incoming, plainEmail, plainAltMobile);
        if (!StringUtils.hasText(plainEmail)) {
            incoming.setEmailId(existing.getEmailId());
        }
        if (!StringUtils.hasText(plainAltMobile)) {
            incoming.setAlternateMobileNo(existing.getAlternateMobileNo());
        }
        stripPlaintextPii(incoming);
        sanitizeAdditionalDetails(incoming);
        AllotmentRequest kafkaPayload = new AllotmentRequest(
                minimizeRequestInfo(request.getRequestInfo()), request.getAllotments());
        estateRepository.save(estateConfiguration.getEstateAllotmentUpdateTopic(), kafkaPayload);

        incoming.setAlloteeName(plainName);
        incoming.setMobileNo(plainMobile);
        incoming.setEmailId(plainEmail);
        incoming.setAlternateMobileNo(plainAltMobile);

        return AllotmentResponse.builder().allotments(List.of(incoming)).build();
    }

    /**
     * Searches for assets based on the provided search criteria.
     *
     * @param searchRequest the asset search request
     * @return {@link AssetResponse} containing matching assets
     */
    @Override
    public AssetResponse searchAssets(AssetSearchRequest searchRequest) {
        AssetSearchCriteria criteria = searchRequest.getCriteria();
        List<Asset> assets = estateRepository.searchAssets(criteria);
        return AssetResponse.builder().assets(assets).build();
    }

    /**
     * Updates an existing asset.
     *
     * @param request the asset update request
     * @return updated {@link Asset}
     */
    @Override
    public Asset updateAsset(AssetRequest request) {
        if (request.getAssets() == null || request.getAssets().isEmpty()) {
            throw new CustomException(
                    ServiceConstants.EstateConstants.INVALID_REQUEST,
                    "Asset request must contain at least one asset"
            );
        }
        Asset asset = request.getAssets().get(0);

        if (!StringUtils.hasText(asset.getEstateNo())) {
            throw new CustomException(
                    "Estate_NO_REQUIRED",
                    "Estate Number is required for update operation"
            );
        }

        List<Asset> existingAssets = searchAssetByEstateNo(asset.getEstateNo(), asset.getTenantId());
        if (existingAssets.isEmpty()) {
            throw new CustomException(
                    "ASSET_NOT_FOUND",
                    "Asset with Estate Number " + asset.getEstateNo() + " not found"
            );
        }

        Asset existingAsset = existingAssets.get(0);
        asset.setAssetId(existingAsset.getAssetId());
        asset.setEstateNo(existingAsset.getEstateNo());
        String userUuid = request.getRequestInfo().getUserInfo().getUuid();
        asset.setAuditDetails(EstateUtil.getAuditDetails(userUuid, false));

        AssetRequest kafkaAssetRequest = new AssetRequest(
                minimizeRequestInfo(request.getRequestInfo()), request.getAssets());
        estateRepository.save(estateConfiguration.getEstateAssetUpdateTopic(), kafkaAssetRequest);
        return asset;
    }

    /**
     * Fail-closed authorization scoping shared across {@code _search}, {@code _detailsearch}, and {@code _count}.
     * Returns {@code null} when an employee mobile search matches zero users in {@code egov-user}.
     */
    private AllotmentSearchCriteria buildAuthorizationScopedCriteria(AllotmentSearchRequest request) {
        if (request == null || request.getRequestInfo() == null || request.getRequestInfo().getUserInfo() == null) {
            throw new CustomException(ServiceConstants.UNAUTHORIZED, "User information is missing in RequestInfo");
        }
        var caller = request.getRequestInfo().getUserInfo();
        if (!StringUtils.hasText(caller.getType())) {
            throw new CustomException(ServiceConstants.UNAUTHORIZED_SEARCH, "Caller user type is missing");
        }

        AllotmentSearchCriteria criteria = request.getCriteria() != null
                ? copyCriteria(request.getCriteria())
                : new AllotmentSearchCriteria();

        // Clear client-supplied user scoping fields
        criteria.setUserUuids(null);
        criteria.setUserUuid(null);
        criteria.setCreatedBy(null);

        if (StringUtils.hasText(criteria.getAlloteeName())) {
            throw new CustomException(ServiceConstants.EstateConstants.INVALID_REQUEST,
                    "Filtering by alloteeName is not supported; use mobileNumber or allotmentNo");
        }

        boolean isCitizen = ServiceConstants.CITIZEN.equalsIgnoreCase(caller.getType());
        boolean isEmployee = ServiceConstants.EMPLOYEE.equalsIgnoreCase(caller.getType());
        if (!isCitizen && !isEmployee) {
            throw new CustomException(ServiceConstants.UNAUTHORIZED_SEARCH, "Unsupported caller user type");
        }

        boolean hasEstateRole = hasEstateEmployeeRole(caller.getRoles(), null);
        if (isEmployee && !hasEstateRole) {
            throw new CustomException(ServiceConstants.UNAUTHORIZED_SEARCH,
                    "Employee caller lacks required estate role for search");
        }

        if (isCitizen) {
            if (!StringUtils.hasText(caller.getUuid())) {
                throw new CustomException(ServiceConstants.INVALID_USER_UUID, "Citizen user UUID is missing");
            }
            if (StringUtils.hasText(criteria.getMobileNumber())) {
                throw new CustomException(ServiceConstants.UNAUTHORIZED_SEARCH,
                        "Citizen callers cannot filter search by mobileNumber");
            }
            criteria.setUserUuids(Collections.singletonList(caller.getUuid()));
            if (StringUtils.hasText(caller.getMobileNumber())) {
                criteria.setMobileNumber(caller.getMobileNumber());
            }
            return criteria;
        }

        if (!StringUtils.hasText(criteria.getTenantId())) {
            throw new CustomException(ServiceConstants.UNAUTHORIZED_SEARCH,
                    "tenantId is required for employee search");
        }
        if (!hasEstateEmployeeRole(caller.getRoles(), criteria.getTenantId())) {
            throw new CustomException(ServiceConstants.UNAUTHORIZED_SEARCH,
                    "Employee caller is not authorized for tenant " + criteria.getTenantId());
        }

        if (StringUtils.hasText(criteria.getMobileNumber())) {
            List<String> matchedUuids = userIdentityResolutionService.searchUserUuidsByMobile(
                    request.getRequestInfo(), criteria.getMobileNumber(), criteria.getTenantId());
            if (!CollectionUtils.isEmpty(matchedUuids)) {
                criteria.setUserUuids(matchedUuids);
            }
        }

        return criteria;
    }

    /**
     * Authorizes that the caller is an {@code EMPLOYEE} holding an estate role.
     */
    private void authorizeEmployeeRole(RequestInfo requestInfo, String errorCode) {
        if (requestInfo == null || requestInfo.getUserInfo() == null) {
            throw new CustomException(ServiceConstants.UNAUTHORIZED, "User information is missing in RequestInfo");
        }
        var caller = requestInfo.getUserInfo();
        if (!ServiceConstants.EMPLOYEE.equalsIgnoreCase(caller.getType())
                || !hasEstateEmployeeRole(caller.getRoles(), null)) {
            throw new CustomException(errorCode, "Caller is not authorized for this operation");
        }
    }

    /**
     * Returns {@code true} when the caller holds an estate role (from {@code estate.onbehalf.roles} or {@code SUPERUSER}),
     * optionally scoped to {@code requiredTenantId}.
     */
    private boolean hasEstateEmployeeRole(List<Role> roles, String requiredTenantId) {
        if (CollectionUtils.isEmpty(roles)) {
            return false;
        }
        List<String> allowedRoles = estateConfiguration.getOnBehalfRoles();
        String stateTenant = estateConfiguration.getStateLevelTenantId();
        return roles.stream()
                .filter(Objects::nonNull)
                .filter(r -> StringUtils.hasText(r.getCode()))
                .anyMatch(r -> {
                    String code = r.getCode().trim();
                    boolean roleAllowed = ServiceConstants.SUPERUSER.equalsIgnoreCase(code)
                            || (allowedRoles != null && allowedRoles.contains(code));
                    if (!roleAllowed) {
                        return false;
                    }
                    if (!StringUtils.hasText(requiredTenantId)) {
                        return true;
                    }
                    if (ServiceConstants.SUPERUSER.equalsIgnoreCase(code)
                            && StringUtils.hasText(stateTenant)
                            && stateTenant.equalsIgnoreCase(r.getTenantId())) {
                        return true;
                    }
                    return requiredTenantId.equalsIgnoreCase(r.getTenantId());
                });
    }

    /**
     * Batch-hydrates {@code alloteeName} and {@code mobileNo} from {@code egov-user} and batch-decrypts
     * {@code emailId} and {@code alternateMobileNo} from the database columns.
     */
    @Override
    public void hydrateProfileAndDecryptPii(RequestInfo requestInfo, List<Allotment> allotments) {
        if (CollectionUtils.isEmpty(allotments)) {
            return;
        }

        Set<String> userUuids = new LinkedHashSet<>();
        for (Allotment allotment : allotments) {
            if (allotment != null && StringUtils.hasText(allotment.getUserUuid())) {
                userUuids.add(allotment.getUserUuid());
            }
        }

        Map<String, User> usersMap = fetchUsersMapSafely(requestInfo, userUuids);

        List<String> ciphertexts = new ArrayList<>();
        for (Allotment allotment : allotments) {
            if (allotment == null) {
                continue;
            }
            if (isEncryptedValue(allotment.getEmailId())) {
                ciphertexts.add(allotment.getEmailId());
            }
            if (isEncryptedValue(allotment.getAlternateMobileNo())) {
                ciphertexts.add(allotment.getAlternateMobileNo());
            }
        }

        Map<String, String> decryptedByCiphertext = decryptSafely(ciphertexts);

        for (Allotment allotment : allotments) {
            if (allotment == null) {
                continue;
            }
            User user = StringUtils.hasText(allotment.getUserUuid()) ? usersMap.get(allotment.getUserUuid()) : null;
            if (user != null) {
                allotment.setAlloteeName(user.getName());
                allotment.setMobileNo(user.getMobileNumber());
            }
            if (isEncryptedValue(allotment.getEmailId())) {
                allotment.setEmailId(decryptedByCiphertext.get(allotment.getEmailId()));
            }
            if (isEncryptedValue(allotment.getAlternateMobileNo())) {
                allotment.setAlternateMobileNo(decryptedByCiphertext.get(allotment.getAlternateMobileNo()));
            }
        }
    }

    /**
     * Encrypts {@code emailId} and {@code alternateMobileNo} in a single batch call
     * for persistence in {@code email_id} and {@code alternate_contact_no}.
     */
    private void encryptSensitiveFields(Allotment allotment, String emailId, String altMobile) {
        boolean hasEmail = StringUtils.hasText(emailId);
        boolean hasAlt = StringUtils.hasText(altMobile);
        if (!hasEmail && !hasAlt) {
            return;
        }
        List<String> plaintexts = new ArrayList<>(2);
        if (hasEmail) {
            plaintexts.add(emailId.trim());
        }
        if (hasAlt) {
            plaintexts.add(altMobile.trim());
        }
        List<String> encrypted = encryptionService.encryptBatch(plaintexts);
        int idx = 0;
        if (hasEmail) {
            allotment.setEmailId(encrypted.get(idx++));
        }
        if (hasAlt) {
            allotment.setAlternateMobileNo(encrypted.get(idx));
        }
    }

    private static final Set<String> ALLOWED_ADDITIONAL_DETAILS_KEYS =
            Set.of("note", "remarks", "description", "custom", "existingKey", "fileReferenceNumber");

    /**
     * Allow-lists {@code additionalDetails} to non-PII scalar keys before Kafka persistence.
     */
    private void sanitizeAdditionalDetails(Allotment allotment) {
        Object details = allotment.getAdditionalDetails();
        if (details == null) {
            return;
        }
        Map<String, Object> sanitized = new LinkedHashMap<>();
        if (details instanceof Map<?, ?> rawMap) {
            for (Map.Entry<?, ?> entry : rawMap.entrySet()) {
                if (entry.getKey() == null) {
                    continue;
                }
                String key = String.valueOf(entry.getKey());
                if (ALLOWED_ADDITIONAL_DETAILS_KEYS.contains(key) && !(entry.getValue() instanceof Map<?, ?>)) {
                    sanitized.put(key, entry.getValue());
                }
            }
        } else if (details instanceof ObjectNode objectNode) {
            objectNode.fields().forEachRemaining(entry -> {
                String key = entry.getKey();
                var val = entry.getValue();
                if (ALLOWED_ADDITIONAL_DETAILS_KEYS.contains(key) && !val.isObject()) {
                    if (val.isTextual()) {
                        sanitized.put(key, val.asText());
                    } else if (val.isNumber()) {
                        sanitized.put(key, val.numberValue());
                    } else if (val.isBoolean()) {
                        sanitized.put(key, val.booleanValue());
                    } else if (val.isNull()) {
                        sanitized.put(key, null);
                    }
                }
            });
        } else {
            throw new CustomException(ServiceConstants.EstateConstants.INVALID_REQUEST,
                    "additionalDetails must be a JSON object");
        }
        allotment.setAdditionalDetails(sanitized);
    }

    /**
     * Returns a minimized {@link RequestInfo} retaining only {@code userInfo.uuid} for Kafka persistence.
     */
    @Override
    public RequestInfo minimizeRequestInfo(RequestInfo source) {
        if (source == null) {
            return null;
        }
        org.egov.common.contract.request.User minimalUser = source.getUserInfo() != null
                ? org.egov.common.contract.request.User.builder()
                        .uuid(source.getUserInfo().getUuid())
                        .build()
                : null;
        return RequestInfo.builder()
                .apiId(source.getApiId())
                .ver(source.getVer())
                .ts(source.getTs())
                .action(source.getAction())
                .did(source.getDid())
                .key(source.getKey())
                .msgId(source.getMsgId())
                .userInfo(minimalUser)
                .build();
    }

    /**
     * Clears {@code alloteeName} and {@code mobileNo} before publishing to Kafka
     * so only {@code userUuid} and encrypted {@code emailId} / {@code alternateMobileNo} are persisted.
     */
    private void stripPlaintextPii(Allotment allotment) {
        allotment.setAlloteeName(null);
        allotment.setMobileNo(null);
    }

    /**
     * Builds an {@link ApplicantDetail} from a resolved {@link User} and optional transient allotment fields.
     */
    private ApplicantDetail toApplicantDetail(User user, Allotment allotment) {
        if (user == null) {
            return null;
        }
        return ApplicantDetail.builder()
                .name(user.getName())
                .mobileNumber(user.getMobileNumber())
                .emailId(StringUtils.hasText(allotment.getEmailId()) ? allotment.getEmailId() : user.getEmailId())
                .alternateMobileNumber(allotment.getAlternateMobileNo())
                .build();
    }

    /**
     * Validates that agreement start and end dates are present and chronologically consistent.
     */
    private void validateAgreementDates(Allotment allotment) {
        if (allotment.getAgreementStartDate() == null) {
            throw new CustomException(
                    "INVALID_AGREEMENT_START_DATE",
                    "Agreement start date is required for allotment creation"
            );
        }
        if (allotment.getAgreementStartDate().isBefore(LocalDate.now())) {
            throw new CustomException(
                    "INVALID_AGREEMENT_START_DATE",
                    "Agreement start date cannot be a past date. It must be today or a future date"
            );
        }
        if (allotment.getAgreementEndDate() != null
                && allotment.getAgreementEndDate().isBefore(allotment.getAgreementStartDate())) {
            throw new CustomException(
                    "INVALID_AGREEMENT_END_DATE",
                    "Agreement end date cannot be before agreement start date"
            );
        }
    }

    /**
     * Looks up an estate asset by exact {@code estateNo} and {@code tenantId}.
     */
    private List<Asset> searchAssetByEstateNo(String estateNo, String tenantId) {
        AssetSearchCriteria criteria = new AssetSearchCriteria();
        criteria.setEstateNo(estateNo);
        criteria.setTenantId(tenantId);
        List<Asset> assets = estateRepository.searchAssets(criteria);
        return assets != null ? assets : Collections.emptyList();
    }

    /**
     * Batch-fetches users from {@code egov-user}, degrading gracefully to an empty map on service errors.
     */
    private Map<String, User> fetchUsersMapSafely(RequestInfo requestInfo, Set<String> userUuids) {
        if (CollectionUtils.isEmpty(userUuids)) {
            return Collections.emptyMap();
        }
        try {
            return userIdentityResolutionService.fetchUsersMap(requestInfo, userUuids);
        } catch (Exception e) {
            log.warn("Failed to hydrate users from egov-user ({}); degrading gracefully", e.getMessage());
            return Collections.emptyMap();
        }
    }

    /**
     * Attaches the corresponding {@link Asset} when searching by a specific {@code allotmentNo},
     * caching lookups by {@code estateNo} to avoid N+1 queries.
     */
    private void enrichAllotmentAssetsIfFiltered(List<Allotment> allotments, AllotmentSearchCriteria criteria) {
        if (CollectionUtils.isEmpty(allotments) || criteria == null || !StringUtils.hasText(criteria.getAllotmentNo())) {
            return;
        }
        Map<String, Asset> assetCache = new LinkedHashMap<>();
        for (Allotment allotment : allotments) {
            String assetNo = allotment.getAssetNo();
            if (!StringUtils.hasText(assetNo)) {
                continue;
            }
            Asset cached = assetCache.computeIfAbsent(assetNo + "|" + allotment.getTenantId(), k -> {
                List<Asset> assets = searchAssetByEstateNo(assetNo, allotment.getTenantId());
                return assets.isEmpty() ? null : assets.get(0);
            });
            if (cached != null) {
                allotment.setAsset(cached);
            }
        }
    }

    /**
     * Projects an {@link Allotment} to the lightweight summary fields required by {@code _search} cards.
     */
    private Allotment toSummaryAllotment(Allotment source, Map<String, User> usersMap) {
        Allotment summary = new Allotment();
        summary.setAllotmentId(source.getAllotmentId());
        summary.setAllotmentNo(source.getAllotmentNo());
        summary.setAssetNo(source.getAssetNo());
        summary.setTenantId(source.getTenantId());
        summary.setUserUuid(source.getUserUuid());
        summary.setStatus(source.getStatus());
        summary.setPropertyType(source.getPropertyType());
        summary.setBillingCycle(source.getBillingCycle());
        summary.setMonthlyRent(source.getMonthlyRent());
        summary.setDueDate(source.getDueDate());
        summary.setAgreementStartDate(source.getAgreementStartDate());
        summary.setAgreementEndDate(source.getAgreementEndDate());
        User user = StringUtils.hasText(source.getUserUuid()) ? usersMap.get(source.getUserUuid()) : null;
        summary.setAlloteeName(user != null ? user.getName() : source.getAlloteeName());
        return summary;
    }

    /**
     * Checks whether a value matches the {@code <keyId>|<ciphertext>} format produced by {@code egov-enc-service}.
     */
    private boolean isEncryptedValue(String value) {
        if (!StringUtils.hasText(value)) {
            return false;
        }
        int pipeIdx = value.indexOf('|');
        if (pipeIdx <= 0 || pipeIdx == value.length() - 1) {
            return false;
        }
        for (int i = 0; i < pipeIdx; i++) {
            if (!Character.isDigit(value.charAt(i))) {
                return false;
            }
        }
        return true;
    }

    /**
     * Decrypts ciphertexts in a single batch call. If the encryption service is unavailable,
     * logs a warning and returns an empty map so encrypted fields are nulled rather than
     * exposing ciphertext or issuing per-row fallback calls.
     */
    private Map<String, String> decryptSafely(List<String> ciphertexts) {
        Map<String, String> result = new LinkedHashMap<>();
        if (CollectionUtils.isEmpty(ciphertexts)) {
            return result;
        }
        try {
            List<String> plaintexts = encryptionService.decryptBatch(ciphertexts);
            for (int i = 0; i < ciphertexts.size(); i++) {
                result.put(ciphertexts.get(i), plaintexts.get(i));
            }
        } catch (Exception e) {
            log.warn("Batch decryption failed ({}); returning null for encrypted fields", e.getMessage());
        }
        return result;
    }

    /**
     * Copies caller-supplied search filters into a new {@link AllotmentSearchCriteria} without user-scoping fields.
     */
    private static final int DEFAULT_SEARCH_LIMIT = 50;
    private static final int MAX_SEARCH_LIMIT = 100;

    /**
     * Applies default and maximum page-size bounds to public search criteria.
     */
    private void applyPaginationBounds(AllotmentSearchCriteria criteria) {
        if (criteria.getLimit() == null || criteria.getLimit() <= 0) {
            criteria.setLimit(DEFAULT_SEARCH_LIMIT);
        } else if (criteria.getLimit() > MAX_SEARCH_LIMIT) {
            criteria.setLimit(MAX_SEARCH_LIMIT);
        }
        if (criteria.getOffset() == null || criteria.getOffset() < 0) {
            criteria.setOffset(0);
        }
    }

    private AllotmentSearchCriteria copyCriteria(AllotmentSearchCriteria src) {
        AllotmentSearchCriteria copy = new AllotmentSearchCriteria();
        copy.setAllotmentId(src.getAllotmentId());
        copy.setAssetNo(src.getAssetNo());
        copy.setAllotmentNo(src.getAllotmentNo());
        copy.setAlloteeName(src.getAlloteeName());
        copy.setMobileNumber(src.getMobileNumber());
        copy.setStatus(src.getStatus());
        copy.setTenantId(src.getTenantId());
        copy.setLocalityCodes(src.getLocalityCodes());
        copy.setLocality(src.getLocality());
        copy.setLimit(src.getLimit());
        copy.setOffset(src.getOffset());
        return copy;
    }
}
