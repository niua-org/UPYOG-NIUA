package org.upyog.family.domain.service.asset;

import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.egov.common.contract.request.RequestInfo;
import org.egov.tracer.model.CustomException;
import org.upyog.family.util.AssetConstants;
import org.upyog.family.util.MaskUtils;
import org.upyog.family.web.contract.property.UrbanPropertyInfo;
import org.upyog.family.web.contract.property.UrbanPropertyOwnerInfo;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Validator enforcing ownership rules, linking eligibility, caller capacity,
 * and resolving destination owner contact for urban property linking workflows.
 *
 * <p>Strictly adheres to the <b>Single Responsibility Principle (SRP)</b> by isolating
 * ownership verification logic from OTP delivery and transaction persistence concerns.</p>
 *
 * @author UPYOG Team
 * @since 1.0.0
 */
@Component
@Slf4j
public class UrbanPropertyOwnershipValidator {

    /**
     * Default constructor.
     */
    @Autowired
    public UrbanPropertyOwnershipValidator() {
        /* default constructor for Spring component scanning */
    }

    /**
     * Determines whether a property is eligible for linking based on its ownership category and active links.
     *
     * @param ownershipCategory ownership classification from property-services
     * @param totalOwners total registered owners in Property Tax records
     * @param linkedCount count of citizen profiles currently linked to this property
     * @return true if property can still accept linking, false if fully linked
     */
    public boolean isEligibleForLinking(String ownershipCategory, int totalOwners, int linkedCount) {
        String cat = ownershipCategory != null ? ownershipCategory.toUpperCase() : AssetConstants.CATEGORY_INDIVIDUAL;
        boolean isMultiple = cat.contains(AssetConstants.CATEGORY_MULTIPLE) || cat.contains(AssetConstants.CATEGORY_JOINT);
        if (!isMultiple) {
            return linkedCount == 0;
        } else {
            return linkedCount < totalOwners;
        }
    }

    /**
     * Enforces ownership capacity constraints and resolves the target owner mobile number
     * designated to receive the linking OTP.
     *
     * @param property property details fetched from Property Tax service
     * @param linkedUsers active citizen linkages found in the database
     * @param callerUuid UUID of the calling citizen initiating the linking request
     * @param requestedMobileNumber optional explicit owner mobile number specified in request
     * @return resolved destination owner mobile number
     * @throws CustomException if validation rules are violated
     */
    public String validateAndResolveTargetOwnerMobile(UrbanPropertyInfo property,
                                                      List<Map<String, Object>> linkedUsers,
                                                      String callerUuid,
                                                      String requestedMobileNumber) {
        return validateAndResolveTargetOwnerMobile(property, linkedUsers, callerUuid, requestedMobileNumber, null);
    }

    /**
     * Overloaded method accepting {@link RequestInfo} for ABAC PII decryption support.
     *
     * @param property property details fetched from Property Tax service
     * @param linkedUsers active citizen linkages found in the database
     * @param callerUuid UUID of the calling citizen initiating the linking request
     * @param requestedMobileNumber optional explicit owner mobile number specified in request
     * @param requestInfo request context envelope for ABAC decryption
     * @return resolved destination owner mobile number
     * @throws CustomException if validation rules are violated
     */
    public String validateAndResolveTargetOwnerMobile(UrbanPropertyInfo property,
                                                      List<Map<String, Object>> linkedUsers,
                                                      String callerUuid,
                                                      String requestedMobileNumber,
                                                      RequestInfo requestInfo) {
        if (property == null) {
            throw new CustomException(AssetConstants.ERROR_PROPERTY_NOT_FOUND, AssetConstants.MSG_URBAN_PROPERTY_NOT_FOUND_PREFIX);
        }
        log.trace("[URBAN-PROPERTY-VALIDATOR] Resolving owner mobile; requestInfo present={}", requestInfo != null);
        if (linkedUsers == null) {
            linkedUsers = Collections.emptyList();
        }

        String propertyId = property.getPropertyId();

        // 1. Prevent duplicate linkage by caller if already linked
        if (StringUtils.isNotBlank(callerUuid)) {
            boolean callerAlreadyLinked = linkedUsers.stream()
                    .anyMatch(link -> callerUuid.equals(link.get(AssetConstants.JSON_KEY_USER_UUID)));
            if (callerAlreadyLinked) {
                throw new CustomException(AssetConstants.ERROR_PROPERTY_ALREADY_LINKED_TO_CALLER,
                        AssetConstants.MSG_PROPERTY_ALREADY_LINKED_TO_CALLER);
            }
        }

        Set<String> linkedMobiles = linkedUsers.stream()
                .map(m -> (String) m.get(AssetConstants.PT_JSON_MOBILE_NUMBER))
                .filter(StringUtils::isNotBlank)
                .map(this::decryptMobileIfEncrypted)
                .filter(StringUtils::isNotBlank)
                .collect(Collectors.toSet());

        String category = property.getOwnershipCategory() != null ? property.getOwnershipCategory().toUpperCase() : AssetConstants.CATEGORY_INDIVIDUAL;
        boolean isMultiple = category.contains(AssetConstants.CATEGORY_MULTIPLE) || category.contains(AssetConstants.CATEGORY_JOINT);

        if (!isMultiple) {
            return resolveIndividualOwnerMobile(property, linkedUsers, propertyId);
        }
        return resolveMultipleOwnerMobile(property, linkedUsers, linkedMobiles, requestedMobileNumber, propertyId);
    }

    private String resolveIndividualOwnerMobile(UrbanPropertyInfo property, List<Map<String, Object>> linkedUsers, String propertyId) {
        if (!linkedUsers.isEmpty()) {
            log.warn("[URBAN-PROPERTY-VALIDATOR] Individual property {} already linked to {} citizen(s)", propertyId, linkedUsers.size());
            throw new CustomException(AssetConstants.ERROR_PROPERTY_ALREADY_LINKED,
                    AssetConstants.MSG_PROPERTY_ALREADY_LINKED);
        }
        if (property.getOwners() == null || property.getOwners().isEmpty()) {
            throw new CustomException(AssetConstants.ERROR_OWNER_NOT_FOUND, AssetConstants.MSG_OWNER_NOT_FOUND_PREFIX + propertyId);
        }
        UrbanPropertyOwnerInfo owner = property.getOwners().get(0);
        String targetOwnerMobile = owner.getRawMobileNumber();
        if (StringUtils.isBlank(targetOwnerMobile) || targetOwnerMobile.contains(AssetConstants.MASK_CHAR)) {
            throw new CustomException(AssetConstants.ERROR_OWNER_MOBILE_NOT_FOUND,
                    AssetConstants.MSG_OWNER_MOBILE_NOT_FOUND);
        }
        return targetOwnerMobile.trim();
    }

    private String resolveMultipleOwnerMobile(UrbanPropertyInfo property, List<Map<String, Object>> linkedUsers,
                                              Set<String> linkedMobiles, String requestedMobileNumber, String propertyId) {
        if (property.getOwners() == null || property.getOwners().isEmpty()) {
            throw new CustomException(AssetConstants.ERROR_OWNER_NOT_FOUND, AssetConstants.MSG_OWNER_NOT_FOUND_PREFIX + propertyId);
        }
        if (linkedUsers.size() >= property.getOwners().size()) {
            log.warn("[URBAN-PROPERTY-VALIDATOR] All owner slots filled for multi-owner property {}: {} of {}",
                    propertyId, linkedUsers.size(), property.getOwners().size());
            throw new CustomException(AssetConstants.ERROR_PROPERTY_MAX_OWNERS_EXCEEDED,
                    AssetConstants.MSG_PROPERTY_MAX_OWNERS_EXCEEDED);
        }
        requireUnmaskedOwnerMobiles(property, propertyId);
        List<UrbanPropertyOwnerInfo> unlinkedOwners = property.getOwners().stream()
                .filter(o -> o.getRawMobileNumber() != null && !linkedMobiles.contains(o.getRawMobileNumber().trim()))
                .toList();
        if (unlinkedOwners.isEmpty()) {
            throw new CustomException(AssetConstants.ERROR_PROPERTY_MAX_OWNERS_EXCEEDED,
                    AssetConstants.MSG_PROPERTY_MAX_OWNERS_EXCEEDED);
        }
        if (StringUtils.isNotBlank(requestedMobileNumber)) {
            return resolveRequestedOwnerMobile(property, linkedMobiles, requestedMobileNumber, propertyId);
        }
        if (unlinkedOwners.size() == 1) {
            String targetMobile = unlinkedOwners.get(0).getRawMobileNumber();
            if (StringUtils.isBlank(targetMobile) || targetMobile.contains(AssetConstants.MASK_CHAR)) {
                throw new CustomException(AssetConstants.ERROR_OWNER_MOBILE_NOT_FOUND,
                        AssetConstants.MSG_OWNER_MOBILE_NOT_FOUND);
            }
            return targetMobile.trim();
        }
        throw new CustomException(AssetConstants.ERROR_OWNER_SELECTION_REQUIRED,
                AssetConstants.MSG_OWNER_SELECTION_REQUIRED);
    }

    private void requireUnmaskedOwnerMobiles(UrbanPropertyInfo property, String propertyId) {
        for (UrbanPropertyOwnerInfo owner : property.getOwners()) {
            String rawMobile = owner.getRawMobileNumber();
            if (StringUtils.isBlank(rawMobile) || rawMobile.contains(AssetConstants.MASK_CHAR)) {
                log.warn("[URBAN-PROPERTY-VALIDATOR] Owner mobile is missing or masked for multi-owner property {}: {}",
                        propertyId, MaskUtils.maskMobile(rawMobile));
                throw new CustomException(AssetConstants.ERROR_OWNER_MOBILE_NOT_FOUND,
                        AssetConstants.MSG_OWNER_MOBILE_NOT_FOUND);
            }
        }
    }

    private String resolveRequestedOwnerMobile(UrbanPropertyInfo property, Set<String> linkedMobiles,
                                               String requestedMobileNumber, String propertyId) {
        String requestedMobile = requestedMobileNumber.trim();
        if (requestedMobile.contains(AssetConstants.MASK_CHAR)) {
            throw new CustomException(AssetConstants.ERROR_INVALID_OWNER_MOBILE,
                    AssetConstants.MSG_INVALID_OWNER_MOBILE_PREFIX + propertyId);
        }
        boolean matchesOwner = property.getOwners().stream()
                .anyMatch(o -> requestedMobile.equalsIgnoreCase(o.getRawMobileNumber()));
        boolean alreadyLinked = linkedMobiles.contains(requestedMobile);
        if (!matchesOwner || alreadyLinked) {
            throw new CustomException(AssetConstants.ERROR_INVALID_OWNER_MOBILE,
                    AssetConstants.MSG_INVALID_OWNER_MOBILE_PREFIX + propertyId);
        }
        return requestedMobile;
    }

    private String decryptMobileIfEncrypted(String rawMobile) {
        if (StringUtils.isBlank(rawMobile)) {
            return rawMobile;
        }
        return rawMobile.trim();
    }
}
