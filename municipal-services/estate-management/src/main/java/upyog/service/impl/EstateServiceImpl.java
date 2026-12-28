package upyog.service.impl;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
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
import upyog.web.models.*;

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
    private final ObjectMapper objectMapper;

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
        estateRepository.save(estateConfiguration.getEstateAssetSaveTopic(), request);

        log.info("Asset created successfully. Estate No: {}, Asset ID: {}",
                asset.getEstateNo(), asset.getAssetId());
        return asset;
    }

    /**
     * Creates a new allotment after resolving citizen identity and address via {@code egov-user},
     * encrypting sensitive PII into {@code additionalDetails}, and stripping plaintext PII from Kafka payloads.
     *
     * @param request the allotment creation request
     * @return {@link AllotmentResponse} containing the created allotment with hydrated profile details
     */
    @Override
    public AllotmentResponse createAllotment(AllotmentRequest request) {
        if (request.getAllotments() == null || request.getAllotments().isEmpty()) {
            throw new CustomException(
                    ServiceConstants.EstateConstants.INVALID_REQUEST,
                    "Allotment request must contain at least one allotment"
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

        // 1. Resolve & authorize userUuid FIRST before enrichment, demand, or Kafka publish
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

        // 2. Capture plaintext PII for HTTP response, then encrypt emailId & alternateMobileNo into columns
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

        encryptSensitiveFields(allotment, plainEmail, plainAltMobile);

        // 3. Enrich IDs and audit details
        enrichmentService.enrichAllotmentRequest(request);

        // 4. Validate asset existence in DB and create demand
        List<Asset> assets = searchAssetByEstateNo(allotment.getAssetNo(), allotment.getTenantId());
        if (assets.isEmpty()) {
            throw new CustomException(
                    ServiceConstants.EstateConstants.INVALID_REQUEST,
                    "No asset found with estateNo: " + allotment.getAssetNo()
            );
        }
        demandService.createDemand(request, true);

        // 5. Update corresponding asset allotment status to ALLOTTED
        Asset asset = assets.get(0);
        asset.setAssetAllotmentStatus(ServiceConstants.STATUS_ALLOTTED);
        AssetRequest assetRequest = new AssetRequest(request.getRequestInfo(), List.of(asset));
        estateRepository.save(estateConfiguration.getEstateAssetUpdateTopic(), assetRequest);

        // 6. Strip plaintext PII from Kafka payload before publishing
        stripPlaintextPii(allotment);
        estateRepository.save(estateConfiguration.getEstateAllotmentSaveTopic(), request);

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
        Map<String, User> usersMap = userIdentityResolutionService.fetchUsersMap(request.getRequestInfo(), userUuids);

        List<Allotment> summaries = new ArrayList<>(allotments.size());
        for (Allotment allotment : allotments) {
            summaries.add(toSummaryAllotment(allotment, usersMap));
        }
        return AllotmentResponse.builder().allotments(summaries).build();
    }

    /**
     * Searches allotments with full profile hydration ({@code applicantDetail}, {@code addressDetail})
     * and batch-decrypted {@code additionalDetails} PII.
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
        if (request == null || CollectionUtils.isEmpty(request.getAllotments())) {
            throw new CustomException(ServiceConstants.INVALID_APPLICATION,
                    "Allotment request must contain at least one allotment");
        }
        authorizeEmployeeRole(request.getRequestInfo(), ServiceConstants.UNAUTHORIZED_UPDATE);

        Allotment incoming = request.getAllotments().get(0);
        if (incoming == null || (!StringUtils.hasText(incoming.getAllotmentNo())
                && !StringUtils.hasText(incoming.getAllotmentId()))) {
            throw new CustomException(ServiceConstants.INVALID_BOOKING_CODE,
                    "allotmentNo or allotmentId is required for update");
        }

        AllotmentSearchCriteria lookup = new AllotmentSearchCriteria();
        lookup.setTenantId(incoming.getTenantId());
        lookup.setAllotmentNo(incoming.getAllotmentNo());
        List<Allotment> existingList = estateRepository.searchAllotments(lookup);
        if (CollectionUtils.isEmpty(existingList)) {
            throw new CustomException(ServiceConstants.INVALID_BOOKING_CODE,
                    "Allotment not found for update");
        }
        Allotment existing = existingList.get(0);

        // Preserve server-owned identity fields from DB record
        incoming.setAllotmentId(existing.getAllotmentId());
        incoming.setAllotmentNo(existing.getAllotmentNo());
        incoming.setTenantId(existing.getTenantId());
        incoming.setUserUuid(existing.getUserUuid());

        String modifierUuid = request.getRequestInfo().getUserInfo().getUuid();
        incoming.setAuditDetails(EstateUtil.getAuditDetails(modifierUuid, false));

        String plainName = incoming.getAlloteeName();
        String plainMobile = incoming.getMobileNo();
        String plainEmail = incoming.getEmailId();
        String plainAltMobile = incoming.getAlternateMobileNo();

        encryptSensitiveFields(incoming, plainEmail, plainAltMobile);
        stripPlaintextPii(incoming);
        estateRepository.save(estateConfiguration.getEstateAllotmentUpdateTopic(), request);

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

        estateRepository.save(estateConfiguration.getEstateAssetUpdateTopic(), request);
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

        boolean isCitizen = ServiceConstants.CITIZEN.equalsIgnoreCase(caller.getType());
        boolean isEmployee = ServiceConstants.EMPLOYEE.equalsIgnoreCase(caller.getType());
        if (!isCitizen && !isEmployee) {
            throw new CustomException(ServiceConstants.UNAUTHORIZED_SEARCH, "Unsupported caller user type");
        }

        boolean hasNonCitizenRole = hasNonCitizenRole(caller.getRoles());
        if (isEmployee && !hasNonCitizenRole) {
            throw new CustomException(ServiceConstants.UNAUTHORIZED_SEARCH,
                    "Employee caller lacks required non-CITIZEN role for search");
        }

        if (isCitizen || !hasNonCitizenRole) {
            if (!StringUtils.hasText(caller.getUuid())) {
                throw new CustomException(ServiceConstants.INVALID_USER_UUID, "Citizen user UUID is missing");
            }
            if (StringUtils.hasText(criteria.getMobileNumber())) {
                throw new CustomException(ServiceConstants.UNAUTHORIZED_SEARCH,
                        "Citizen callers cannot filter search by mobileNumber");
            }
            criteria.setUserUuids(Collections.singletonList(caller.getUuid()));
            return criteria;
        }

        if (StringUtils.hasText(criteria.getMobileNumber())) {
            List<String> matchedUuids = userIdentityResolutionService.searchUserUuidsByMobile(
                    request.getRequestInfo(), criteria.getMobileNumber(), criteria.getTenantId());
            if (CollectionUtils.isEmpty(matchedUuids)) {
                return null;
            }
            criteria.setUserUuids(matchedUuids);
        }

        return criteria;
    }

    /**
     * Authorizes that the caller is an {@code EMPLOYEE} holding at least one non-{@code CITIZEN} role.
     */
    private void authorizeEmployeeRole(RequestInfo requestInfo, String errorCode) {
        if (requestInfo == null || requestInfo.getUserInfo() == null) {
            throw new CustomException(ServiceConstants.UNAUTHORIZED, "User information is missing in RequestInfo");
        }
        var caller = requestInfo.getUserInfo();
        if (!ServiceConstants.EMPLOYEE.equalsIgnoreCase(caller.getType()) || !hasNonCitizenRole(caller.getRoles())) {
            throw new CustomException(errorCode, "Caller is not authorized for this operation");
        }
    }

    /**
     * Returns {@code true} when the role list contains at least one role code other than {@code CITIZEN}.
     */
    private boolean hasNonCitizenRole(List<Role> roles) {
        if (CollectionUtils.isEmpty(roles)) {
            return false;
        }
        return roles.stream()
                .filter(Objects::nonNull)
                .map(Role::getCode)
                .filter(StringUtils::hasText)
                .anyMatch(code -> !ServiceConstants.CITIZEN.equalsIgnoreCase(code.trim()));
    }

    /**
     * Batch-hydrates {@code alloteeName} and {@code mobileNo} from {@code egov-user} and batch-decrypts
     * {@code emailId} and {@code alternateMobileNo} from the database columns.
     */
    private void hydrateProfileAndDecryptPii(RequestInfo requestInfo, List<Allotment> allotments) {
        if (CollectionUtils.isEmpty(allotments)) {
            return;
        }

        Set<String> userUuids = new LinkedHashSet<>();
        for (Allotment allotment : allotments) {
            if (allotment != null && StringUtils.hasText(allotment.getUserUuid())) {
                userUuids.add(allotment.getUserUuid());
            }
        }

        Map<String, User> usersMap = userIdentityResolutionService.fetchUsersMap(requestInfo, userUuids);

        List<String> ciphertexts = new ArrayList<>();
        for (Allotment allotment : allotments) {
            if (allotment == null) {
                continue;
            }
            addIfText(ciphertexts, allotment.getEmailId());
            addIfText(ciphertexts, allotment.getAlternateMobileNo());
        }

        Map<String, String> decryptedByCiphertext = new LinkedHashMap<>();
        if (!ciphertexts.isEmpty()) {
            List<String> plaintexts = encryptionService.decryptBatch(ciphertexts);
            for (int i = 0; i < ciphertexts.size(); i++) {
                decryptedByCiphertext.put(ciphertexts.get(i), plaintexts.get(i));
            }
        }

        for (Allotment allotment : allotments) {
            if (allotment == null) {
                continue;
            }
            User user = StringUtils.hasText(allotment.getUserUuid()) ? usersMap.get(allotment.getUserUuid()) : null;
            if (user != null) {
                allotment.setAlloteeName(user.getName());
                allotment.setMobileNo(user.getMobileNumber());
            }
            if (StringUtils.hasText(allotment.getEmailId())
                    && decryptedByCiphertext.containsKey(allotment.getEmailId())) {
                allotment.setEmailId(decryptedByCiphertext.get(allotment.getEmailId()));
            }
            if (StringUtils.hasText(allotment.getAlternateMobileNo())
                    && decryptedByCiphertext.containsKey(allotment.getAlternateMobileNo())) {
                allotment.setAlternateMobileNo(decryptedByCiphertext.get(allotment.getAlternateMobileNo()));
            }
        }
    }

    /**
     * Encrypts {@code emailId} and {@code alternateMobileNo} directly onto the {@link Allotment}
     * for persistence in {@code email_id} and {@code alternate_contact_no}.
     */
    private void encryptSensitiveFields(Allotment allotment, String emailId, String altMobile) {
        if (StringUtils.hasText(emailId)) {
            allotment.setEmailId(encryptionService.encrypt(emailId.trim()));
        }
        if (StringUtils.hasText(altMobile)) {
            allotment.setAlternateMobileNo(encryptionService.encrypt(altMobile.trim()));
        }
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
     * Converts {@code additionalDetails} (whether {@link Map}, JSON {@link String}, or POJO) into a mutable map.
     */
    private Map<String, Object> toMutableMap(Object additionalDetails) {
        if (additionalDetails == null) {
            return null;
        }
        if (additionalDetails instanceof Map<?, ?> map) {
            Map<String, Object> copy = new LinkedHashMap<>();
            for (Map.Entry<?, ?> entry : map.entrySet()) {
                if (entry.getKey() != null) {
                    copy.put(String.valueOf(entry.getKey()), entry.getValue());
                }
            }
            return copy;
        }
        if (additionalDetails instanceof String json && StringUtils.hasText(json)) {
            try {
                return objectMapper.readValue(json, new TypeReference<LinkedHashMap<String, Object>>() {});
            } catch (Exception e) {
                log.warn("Unable to parse additionalDetails JSON string: {}", e.getMessage());
                return null;
            }
        }
        return objectMapper.convertValue(additionalDetails, new TypeReference<LinkedHashMap<String, Object>>() {});
    }

    /**
     * Appends the string representation of {@code value} to {@code target} when non-blank.
     */
    private void addIfText(List<String> target, Object value) {
        if (value != null) {
            String str = String.valueOf(value);
            if (StringUtils.hasText(str)) {
                target.add(str);
            }
        }
    }

    private Long parseLongSafe(String raw) {
        if (!StringUtils.hasText(raw)) {
            return null;
        }
        try {
            return Long.valueOf(raw.trim());
        } catch (NumberFormatException ignored) {
            return null;
        }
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
     * Attaches the corresponding {@link Asset} when searching by a specific {@code allotmentNo}.
     */
    private void enrichAllotmentAssetsIfFiltered(List<Allotment> allotments, AllotmentSearchCriteria criteria) {
        if (CollectionUtils.isEmpty(allotments) || criteria == null || !StringUtils.hasText(criteria.getAllotmentNo())) {
            return;
        }
        for (Allotment allotment : allotments) {
            if (StringUtils.hasText(allotment.getAssetNo())) {
                List<Asset> assets = searchAssetByEstateNo(allotment.getAssetNo(), allotment.getTenantId());
                if (!assets.isEmpty()) {
                    allotment.setAsset(assets.get(0));
                }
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
        if (user != null) {
            summary.setAlloteeName(user.getName());
        }
        return summary;
    }

    /**
     * Copies caller-supplied search filters into a new {@link AllotmentSearchCriteria} without user-scoping fields.
     */
    private AllotmentSearchCriteria copyCriteria(AllotmentSearchCriteria src) {
        AllotmentSearchCriteria copy = new AllotmentSearchCriteria();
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
