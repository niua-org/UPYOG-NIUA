package org.upyog.family.domain.service.master;

import org.egov.common.contract.request.RequestInfo;

import java.util.Set;

/**
 * Service contract responsible for managing and dynamically validating family master data from UPYOG MDMS.
 *
 * <p>Enables runtime addition and modification of relationships and categories in MDMS without requiring service redeployment.</p>
 *
 * @author UPYOG Team
 * @since 1.0.0
 */
public interface FamilyMasterDataService {

    /**
     * Retrieves the set of valid uppercase relationship codes for the specified tenant from UPYOG MDMS.
     * Caches results in-memory with configurable TTL to optimize network roundtrips.
     *
     * @param requestInfo RequestInfo of the caller
     * @param tenantId    tenant identifier
     * @return set of valid uppercase relationship codes
     */
    Set<String> getAllowedRelationships(RequestInfo requestInfo, String tenantId);

    /**
     * Validates whether the given relationship code is valid under UPYOG MDMS definitions for the tenant.
     *
     * @param requestInfo  RequestInfo of the caller
     * @param tenantId     tenant identifier
     * @param relationship relationship string to validate
     */
    void validateRelationship(RequestInfo requestInfo, String tenantId, String relationship);

    /**
     * Retrieves the set of valid uppercase family category codes for the specified tenant from UPYOG MDMS.
     *
     * @param requestInfo RequestInfo of the caller
     * @param tenantId    tenant identifier
     * @return set of valid uppercase category codes
     */
    Set<String> getAllowedCategories(RequestInfo requestInfo, String tenantId);

    /**
     * Validates whether the given category / caste code is valid under UPYOG MDMS definitions for the tenant.
     *
     * @param requestInfo RequestInfo of the caller
     * @param tenantId    tenant identifier
     * @param category    category or caste string to validate
     */
    void validateCategory(RequestInfo requestInfo, String tenantId, String category);

    /**
     * Retrieves allowed occupation codes from UPYOG MDMS or default fallback.
     *
     * @param requestInfo RequestInfo of the caller
     * @param tenantId    tenant identifier
     * @return set of valid uppercase occupation codes
     */
    Set<String> getAllowedOccupations(RequestInfo requestInfo, String tenantId);

    /**
     * Validates whether the occupation string is valid under MDMS taxonomy for the tenant.
     *
     * @param requestInfo RequestInfo of the caller
     * @param tenantId    tenant identifier
     * @param occupation  occupation string to validate
     */
    void validateOccupation(RequestInfo requestInfo, String tenantId, String occupation);

    /**
     * Retrieves allowed income source codes from UPYOG MDMS ({@code Family.IncomeSource}).
     *
     * @param requestInfo RequestInfo of the caller
     * @param tenantId    tenant identifier
     * @return set of valid uppercase income source codes
     */
    Set<String> getAllowedIncomeSources(RequestInfo requestInfo, String tenantId);

    /**
     * Validates whether the income source string is valid under MDMS {@code Family.IncomeSource} for the tenant.
     *
     * @param requestInfo    RequestInfo of the caller
     * @param tenantId       tenant identifier
     * @param sourceOfIncome source of income code to validate
     */
    void validateIncomeSource(RequestInfo requestInfo, String tenantId, String sourceOfIncome);

    /**
     * Retrieves allowed property types from UPYOG PropertyTax MDMS or default fallback.
     *
     * @param requestInfo RequestInfo of the caller
     * @param tenantId    tenant identifier
     * @return set of valid uppercase property types
     */
    Set<String> getAllowedPropertyTypes(RequestInfo requestInfo, String tenantId);

    /**
     * Validates whether the property type is valid under MDMS taxonomy for the tenant.
     *
     * @param requestInfo  RequestInfo of the caller
     * @param tenantId     tenant identifier
     * @param propertyType property type to validate
     */
    void validatePropertyType(RequestInfo requestInfo, String tenantId, String propertyType);

    /**
     * Retrieves allowed property usages from UPYOG PropertyTax MDMS or default fallback.
     *
     * @param requestInfo RequestInfo of the caller
     * @param tenantId    tenant identifier
     * @return set of valid uppercase property usage categories
     */
    Set<String> getAllowedPropertyUsages(RequestInfo requestInfo, String tenantId);

    /**
     * Validates whether the property usage is valid under MDMS taxonomy for the tenant.
     *
     * @param requestInfo   RequestInfo of the caller
     * @param tenantId      tenant identifier
     * @param propertyUsage property usage to validate
     */
    void validatePropertyUsage(RequestInfo requestInfo, String tenantId, String propertyUsage);

    /**
     * Retrieves allowed property ownership types from UPYOG MDMS (PropertyTax.OwnerShipCategory or common-masters).
     *
     * @param requestInfo RequestInfo of the caller
     * @param tenantId    tenant identifier
     * @return set of valid uppercase property ownership types
     */
    Set<String> getAllowedOwnershipTypes(RequestInfo requestInfo, String tenantId);

    /**
     * Validates whether the property ownership type is valid under MDMS taxonomy for the tenant.
     *
     * @param requestInfo   RequestInfo of the caller
     * @param tenantId      tenant identifier
     * @param ownershipType property ownership type to validate
     */
    void validateOwnershipType(RequestInfo requestInfo, String tenantId, String ownershipType);

    /**
     * Validates marital status code against {@code Family.MartialStatus} when non-blank.
     *
     * @param requestInfo   RequestInfo of the caller
     * @param tenantId      tenant identifier
     * @param maritalStatus marital status code to validate
     */
    default void validateMaritalStatus(RequestInfo requestInfo, String tenantId, String maritalStatus) {
    }

    /**
     * Validates education qualification code against {@code Family.EducationDetails} when non-blank.
     *
     * @param requestInfo   RequestInfo of the caller
     * @param tenantId      tenant identifier
     * @param qualification education qualification code to validate
     */
    default void validateEducationQualification(RequestInfo requestInfo, String tenantId, String qualification) {
    }

    /**
     * Validates agricultural land unit code against {@code Family.LandUnits} when non-blank.
     *
     * @param requestInfo RequestInfo of the caller
     * @param tenantId    tenant identifier
     * @param landUnit    land unit code to validate
     */
    default void validateLandUnit(RequestInfo requestInfo, String tenantId, String landUnit) {
    }

    /**
     * Validates district code against {@code Family.Districts} when non-blank.
     *
     * @param requestInfo RequestInfo of the caller
     * @param tenantId    tenant identifier
     * @param district    district code to validate
     */
    default void validateDistrict(RequestInfo requestInfo, String tenantId, String district) {
    }

    /**
     * Validates disability classification code against {@code Family.DisabilityType} when non-blank.
     *
     * @param requestInfo    RequestInfo of the caller
     * @param tenantId       tenant identifier
     * @param disabilityType disability classification code to validate
     */
    default void validateDisabilityType(RequestInfo requestInfo, String tenantId, String disabilityType) {
    }

    /**
     * Validates household address residence ownership against {@code Family.PropertyOwnership} when non-blank.
     *
     * @param requestInfo RequestInfo of the caller
     * @param tenantId    tenant identifier
     * @param ownership   residence ownership code to validate
     */
    default void validateHouseholdPropertyOwnership(RequestInfo requestInfo, String tenantId, String ownership) {
    }

    /**
     * Validates electricity consumer source against {@code Family.ElectricityConsumptionFrom} when non-blank.
     *
     * @param requestInfo RequestInfo of the caller
     * @param tenantId    tenant identifier
     * @param source      electricity consumer source code to validate
     */
    default void validateElectricityConsumerSource(RequestInfo requestInfo, String tenantId, String source) {
    }

    /**
     * Validates vehicle type code against {@code Family.VehicleTypes} when non-blank.
     *
     * @param requestInfo RequestInfo of the caller
     * @param tenantId    tenant identifier
     * @param vehicleType vehicle type code to validate
     */
    default void validateVehicleType(RequestInfo requestInfo, String tenantId, String vehicleType) {
    }

    /**
     * Validates vehicle fuel type code against {@code Family.FuelType} when non-blank.
     *
     * @param requestInfo RequestInfo of the caller
     * @param tenantId    tenant identifier
     * @param fuelType    vehicle fuel type code to validate
     */
    default void validateFuelType(RequestInfo requestInfo, String tenantId, String fuelType) {
    }

    /**
     * Evicts the relationship cache across all tenants.
     */
    void clearCache();

    /**
     * Manually invalidates and refreshes the relationship cache from UPYOG MDMS for a specific tenant.
     *
     * @param requestInfo RequestInfo of the caller
     * @param tenantId    tenant identifier
     * @return refreshed set of valid uppercase relationship codes
     */
    Set<String> refreshCache(RequestInfo requestInfo, String tenantId);
}
