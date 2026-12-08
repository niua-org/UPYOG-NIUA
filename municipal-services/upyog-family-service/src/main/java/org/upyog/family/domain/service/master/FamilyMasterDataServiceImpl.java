package org.upyog.family.domain.service.master;

import com.jayway.jsonpath.JsonPath;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.egov.common.contract.request.RequestInfo;
import org.egov.mdms.model.MasterDetail;
import org.egov.mdms.model.MdmsCriteria;
import org.egov.mdms.model.MdmsCriteriaReq;
import org.egov.mdms.model.ModuleDetail;
import org.egov.tracer.model.CustomException;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.upyog.family.config.FamilyConfiguration;
import org.upyog.family.persistence.repository.ServiceRequestRepository;
import org.upyog.family.util.FamilyConstants;

import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;

/**
 * Service implementation managing dynamic family master data retrieval from UPYOG MDMS.
 *
 * <p>Enforces dynamic runtime validation of member relationships, eliminating hardcoded enums
 * and enabling instant master data updates in MDMS without requiring service redeployment.</p>
 *
 * @author UPYOG Team
 * @since 1.0.0
 */
@Service
@Slf4j
public class FamilyMasterDataServiceImpl implements FamilyMasterDataService {

    private final ServiceRequestRepository serviceRequestRepository;
    private final FamilyConfiguration configuration;

    /**
     * Immutable cache entry containing allowed relationship codes and entry creation timestamp.
     */
    public static class CacheEntry {
        private final Set<String> allowedRelationships;
        private final long lastUpdatedTimestamp;

        /**
         * Constructs a new CacheEntry with allowed relationships and timestamp.
         *
         * @param allowedRelationships set of allowed uppercase relationship codes
         * @param lastUpdatedTimestamp timestamp when the cache entry was created
         */
        public CacheEntry(Set<String> allowedRelationships, long lastUpdatedTimestamp) {
            this.allowedRelationships = Collections.unmodifiableSet(new HashSet<>(allowedRelationships));
            this.lastUpdatedTimestamp = lastUpdatedTimestamp;
        }

        /**
         * Gets the unmodifiable set of allowed relationship codes.
         *
         * @return set of relationship codes
         */
        public Set<String> getAllowedRelationships() {
            return allowedRelationships;
        }

        /**
         * Checks if this cache entry has expired beyond the configured TTL in milliseconds.
         *
         * @param ttlMillis time-to-live threshold in milliseconds
         * @return true if current time exceeds timestamp + ttlMillis, false otherwise
         */
        public boolean isExpired(long ttlMillis) {
            return (System.currentTimeMillis() - lastUpdatedTimestamp) > ttlMillis;
        }
    }

    private final Map<String, Map<String, CacheEntry>> masterCaches = new ConcurrentHashMap<>();

    /**
     * Constructs a FamilyMasterDataServiceImpl with ServiceRequestRepository and configuration.
     *
     * @param serviceRequestRepository HTTP request repository for remote calls to MDMS
     * @param configuration            family module configuration for MDMS endpoints and TTLs
     */
    @Autowired
    public FamilyMasterDataServiceImpl(ServiceRequestRepository serviceRequestRepository, FamilyConfiguration configuration) {
        this.serviceRequestRepository = serviceRequestRepository;
        this.configuration = configuration;
    }

    /**
     * Resolves the configured cache TTL in milliseconds without hardcoded fallbacks.
     *
     * @return configured cache TTL milliseconds
     * @throws CustomException if configuration or relationshipCacheTtl is not configured
     */
    private long getCacheTtlMillis() {
        if (configuration == null || configuration.getRelationshipCacheTtl() == null) {
            throw new CustomException(FamilyConstants.ERROR_INVALID_REQUEST, FamilyConstants.MSG_RELATIONSHIP_CACHE_TTL_NOT_CONFIGURED);
        }
        return configuration.getRelationshipCacheTtl();
    }

    /**
     * Retrieves allowed relationship codes for the specified tenant from cache or UPYOG MDMS.
     *
     * @param requestInfo caller's RequestInfo envelope
     * @param tenantId tenant identifier
     * @return set of valid uppercase relationship codes
     */
    @Override
    public Set<String> getAllowedRelationships(RequestInfo requestInfo, String tenantId) {
        String stateTenant = resolveStateTenant(tenantId);
        long ttlMillis = getCacheTtlMillis();
        Map<String, CacheEntry> cache = cacheFor(FamilyConstants.MDMS_MASTER_FAMILY_RELATIONSHIP);

        CacheEntry entry = cache.get(stateTenant);
        if (entry != null && !entry.isExpired(ttlMillis) && !entry.getAllowedRelationships().isEmpty()) {
            return entry.getAllowedRelationships();
        }

        return refreshCache(requestInfo, stateTenant);
    }

    /**
     * Validates that the provided relationship string is valid according to MDMS taxonomy for the tenant.
     *
     * @param requestInfo caller's RequestInfo envelope
     * @param tenantId tenant identifier
     * @param relationship relationship string to validate against MDMS taxonomy
     * @throws CustomException if relationship is blank or not in allowed set
     */
    @Override
    public void validateRelationship(RequestInfo requestInfo, String tenantId, String relationship) {
        if (StringUtils.isBlank(relationship)) {
            throw new CustomException(FamilyConstants.ERROR_INVALID_RELATIONSHIP, FamilyConstants.MSG_RELATIONSHIP_CANNOT_BE_BLANK);
        }

        Set<String> allowed = getAllowedRelationships(requestInfo, tenantId);
        if (!allowed.contains(relationship.trim().toUpperCase())) {
            log.error("[UPYOG-FAMILY-MASTER] Invalid relationship '{}' for tenant '{}'. Allowed: {}",
                    relationship, tenantId, allowed);
            throw new CustomException(FamilyConstants.ERROR_INVALID_RELATIONSHIP,
                    FamilyConstants.MSG_INVALID_RELATIONSHIP_PREFIX + relationship + FamilyConstants.MSG_MUST_BE_ONE_OF_SUFFIX + allowed);
        }
    }

    /**
     * Retrieves the set of allowed socio-economic category codes configured in MDMS for the specified tenant.
     *
     * @param requestInfo incoming request metadata
     * @param tenantId tenant identifier
     * @return set of valid upper-case category codes
     */
    @Override
    public Set<String> getAllowedCategories(RequestInfo requestInfo, String tenantId) {
        return getAllowedMasterCodes(requestInfo, tenantId,
                FamilyConstants.MDMS_MODULE_FAMILY, FamilyConstants.MDMS_MASTER_FAMILY_CATEGORY,
                FamilyConstants.MDMS_ACTIVE_FILTER, true,
                FamilyConstants.MSG_MDMS_MASTER_PREFIX + FamilyConstants.MDMS_MODULE_FAMILY + "."
                        + FamilyConstants.MDMS_MASTER_FAMILY_CATEGORY + FamilyConstants.MSG_MDMS_MASTER_UNAVAILABLE_SUFFIX);
    }

    /**
     * Validates whether the supplied socio-economic category is defined within MDMS for the tenant.
     *
     * @param requestInfo incoming request metadata
     * @param tenantId tenant identifier
     * @param category category code to validate
     * @throws CustomException if category is invalid
     */
    @Override
    public void validateCategory(RequestInfo requestInfo, String tenantId, String category) {
        if (StringUtils.isNotBlank(category)) {
            Set<String> allowed = getAllowedCategories(requestInfo, tenantId);
            if (!allowed.contains(category.trim().toUpperCase())) {
                log.error("[UPYOG-FAMILY-MASTER] Invalid category '{}' for tenant '{}'. Allowed: {}",
                        category, tenantId, allowed);
                throw new CustomException(FamilyConstants.ERROR_INVALID_CATEGORY,
                        FamilyConstants.MSG_INVALID_CATEGORY_PREFIX + category + FamilyConstants.MSG_ALLOWED_SUFFIX + allowed);
            }
        }
    }

    /**
     * Retrieves the set of allowed occupation codes configured in MDMS for the specified tenant.
     *
     * @param requestInfo incoming request metadata
     * @param tenantId tenant identifier
     * @return set of valid upper-case occupation codes
     */
    @Override
    public Set<String> getAllowedOccupations(RequestInfo requestInfo, String tenantId) {
        return getAllowedMasterCodes(requestInfo, tenantId,
                FamilyConstants.MDMS_MODULE_FAMILY, FamilyConstants.MDMS_MASTER_OCCUPATION,
                FamilyConstants.MDMS_ACTIVE_FILTER, true,
                FamilyConstants.MSG_MDMS_MASTER_PREFIX + FamilyConstants.MDMS_MODULE_FAMILY + "."
                        + FamilyConstants.MDMS_MASTER_OCCUPATION + FamilyConstants.MSG_MDMS_MASTER_UNAVAILABLE_SUFFIX);
    }

    /**
     * Validates whether the supplied occupation is defined within MDMS for the tenant.
     *
     * @param requestInfo incoming request metadata
     * @param tenantId tenant identifier
     * @param occupation occupation code to validate
     * @throws CustomException if occupation is invalid
     */
    @Override
    public void validateOccupation(RequestInfo requestInfo, String tenantId, String occupation) {
        if (StringUtils.isNotBlank(occupation)) {
            Set<String> allowed = getAllowedOccupations(requestInfo, tenantId);
            if (!allowed.contains(occupation.trim().toUpperCase())) {
                log.error("[UPYOG-FAMILY-MASTER] Invalid occupation '{}' for tenant '{}'. Allowed: {}",
                        occupation, tenantId, allowed);
                throw new CustomException(FamilyConstants.ERROR_INVALID_REQUEST,
                        FamilyConstants.MSG_INVALID_OCCUPATION_PREFIX + occupation + FamilyConstants.MSG_ALLOWED_SUFFIX + allowed);
            }
        }
    }

    /**
     * Retrieves the set of allowed income source codes configured in MDMS ({@code Family.IncomeSource}) for the specified tenant.
     *
     * @param requestInfo incoming request metadata
     * @param tenantId    tenant identifier
     * @return set of valid upper-case income source codes
     */
    @Override
    public Set<String> getAllowedIncomeSources(RequestInfo requestInfo, String tenantId) {
        return getAllowedMasterCodes(requestInfo, tenantId,
                FamilyConstants.MDMS_MODULE_FAMILY, FamilyConstants.MDMS_MASTER_INCOME_SOURCE,
                FamilyConstants.MDMS_ACTIVE_FILTER, true,
                FamilyConstants.MSG_MDMS_MASTER_PREFIX + FamilyConstants.MDMS_MODULE_FAMILY + "."
                        + FamilyConstants.MDMS_MASTER_INCOME_SOURCE + FamilyConstants.MSG_MDMS_MASTER_UNAVAILABLE_SUFFIX);
    }

    /**
     * Validates whether the supplied source of income is defined within MDMS ({@code Family.IncomeSource}) for the tenant.
     *
     * @param requestInfo    incoming request metadata
     * @param tenantId       tenant identifier
     * @param sourceOfIncome source of income code to validate
     * @throws CustomException if source of income is invalid
     */
    @Override
    public void validateIncomeSource(RequestInfo requestInfo, String tenantId, String sourceOfIncome) {
        validateMasterValue(requestInfo, tenantId, sourceOfIncome,
                FamilyConstants.MDMS_MASTER_INCOME_SOURCE, FamilyConstants.JSON_KEY_SOURCE_OF_INCOME);
    }

    /**
     * Retrieves the set of allowed property types configured in MDMS for the specified tenant.
     *
     * @param requestInfo incoming request metadata
     * @param tenantId tenant identifier
     * @return set of valid upper-case property types
     */
    @Override
    public Set<String> getAllowedPropertyTypes(RequestInfo requestInfo, String tenantId) {
        return getAllowedMasterCodes(requestInfo, tenantId,
                FamilyConstants.MDMS_MODULE_PROPERTY_TAX, FamilyConstants.MDMS_MASTER_PROPERTY_TYPE,
                FamilyConstants.MDMS_ACTIVE_FILTER, false, null);
    }

    /**
     * Validates whether the supplied property type is defined within MDMS for the tenant.
     *
     * @param requestInfo incoming request metadata
     * @param tenantId tenant identifier
     * @param propertyType property type to validate
     * @throws CustomException if property type is invalid
     */
    @Override
    public void validatePropertyType(RequestInfo requestInfo, String tenantId, String propertyType) {
        if (StringUtils.isNotBlank(propertyType)) {
            Set<String> allowed = getAllowedPropertyTypes(requestInfo, tenantId);
            if (!allowed.contains(propertyType.trim().toUpperCase())) {
                log.error("[UPYOG-FAMILY-MASTER] Invalid propertyType '{}' for tenant '{}'. Allowed: {}",
                        propertyType, tenantId, allowed);
                throw new CustomException(FamilyConstants.ERROR_INVALID_REQUEST,
                        FamilyConstants.MSG_INVALID_PROPERTY_TYPE_PREFIX + propertyType + FamilyConstants.MSG_ALLOWED_SUFFIX + allowed);
            }
        }
    }

    /**
     * Retrieves the set of allowed property usage categories configured in MDMS for the specified tenant.
     *
     * @param requestInfo incoming request metadata
     * @param tenantId tenant identifier
     * @return set of valid upper-case property usage categories
     */
    @Override
    public Set<String> getAllowedPropertyUsages(RequestInfo requestInfo, String tenantId) {
        return getAllowedMasterCodes(requestInfo, tenantId,
                FamilyConstants.MDMS_MODULE_PROPERTY_TAX, FamilyConstants.MDMS_MASTER_USAGE_CATEGORY,
                FamilyConstants.MDMS_ACTIVE_FILTER, false, null);
    }

    /**
     * Validates whether the supplied property usage category is defined within MDMS for the tenant.
     *
     * @param requestInfo incoming request metadata
     * @param tenantId tenant identifier
     * @param propertyUsage property usage category to validate
     * @throws CustomException if property usage category is invalid
     */
    @Override
    public void validatePropertyUsage(RequestInfo requestInfo, String tenantId, String propertyUsage) {
        if (StringUtils.isNotBlank(propertyUsage)) {
            Set<String> allowed = getAllowedPropertyUsages(requestInfo, tenantId);
            if (!allowed.contains(propertyUsage.trim().toUpperCase())) {
                log.error("[UPYOG-FAMILY-MASTER] Invalid propertyUsage '{}' for tenant '{}'. Allowed: {}",
                        propertyUsage, tenantId, allowed);
                throw new CustomException(FamilyConstants.ERROR_INVALID_REQUEST,
                        FamilyConstants.MSG_INVALID_PROPERTY_USAGE_PREFIX + propertyUsage + FamilyConstants.MSG_ALLOWED_SUFFIX + allowed);
            }
        }
    }

    /**
     * Retrieves the set of allowed property ownership types configured in MDMS for the specified tenant.
     *
     * @param requestInfo incoming request metadata
     * @param tenantId tenant identifier
     * @return set of valid upper-case property ownership types
     */
    @Override
    public Set<String> getAllowedOwnershipTypes(RequestInfo requestInfo, String tenantId) {
        return getAllowedMasterCodes(requestInfo, tenantId,
                FamilyConstants.MDMS_MODULE_FAMILY, FamilyConstants.MDMS_MASTER_PROPERTY_OWNERSHIP_TYPE,
                FamilyConstants.MDMS_ACTIVE_FILTER, true, FamilyConstants.MSG_PROPERTY_OWNERSHIP_TYPE_NOT_CONFIGURED);
    }

    /**
     * Validates whether the supplied property ownership type is defined within MDMS for the tenant.
     * Performs exact code matching and fails closed if allowed master codes cannot be resolved.
     *
     * @param requestInfo incoming request metadata
     * @param tenantId tenant identifier
     * @param ownershipType property ownership type to validate
     * @throws CustomException if ownershipType is mandatory and missing, or invalid in MDMS
     */
    @Override
    public void validateOwnershipType(RequestInfo requestInfo, String tenantId, String ownershipType) {
        if (StringUtils.isBlank(ownershipType)) {
            throw new CustomException(FamilyConstants.ERROR_INVALID_REQUEST, FamilyConstants.MSG_PROPERTY_OWNERSHIP_TYPE_MANDATORY);
        }
        Set<String> allowed = getAllowedOwnershipTypes(requestInfo, tenantId);
        String normalized = ownershipType.trim().toUpperCase();
        if (!allowed.contains(normalized)) {
            log.error("[UPYOG-FAMILY-MASTER] Invalid property ownershipType '{}' for tenant '{}'. Allowed: {}",
                    ownershipType, tenantId, allowed);
            throw new CustomException(FamilyConstants.ERROR_INVALID_REQUEST,
                    FamilyConstants.MSG_INVALID_OWNERSHIP_TYPE_PREFIX + ownershipType + FamilyConstants.MSG_ALLOWED_SUFFIX + allowed);
        }
    }

    /**
     * Validates member marital status against MDMS master {@code Family.MartialStatus} when non-blank.
     *
     * @param requestInfo incoming request metadata
     * @param tenantId tenant identifier
     * @param maritalStatus marital status code to validate
     * @throws CustomException if marital status code is invalid or MDMS master is unavailable
     */
    @Override
    public void validateMaritalStatus(RequestInfo requestInfo, String tenantId, String maritalStatus) {
        validateMasterValue(requestInfo, tenantId, maritalStatus,
                FamilyConstants.MDMS_MASTER_MARITAL_STATUS, FamilyConstants.JSON_KEY_MARITAL_STATUS);
    }

    /**
     * Validates member educational qualification against MDMS master {@code Family.EducationDetails} when non-blank.
     *
     * @param requestInfo incoming request metadata
     * @param tenantId tenant identifier
     * @param qualification education qualification code to validate
     * @throws CustomException if qualification code is invalid or MDMS master is unavailable
     */
    @Override
    public void validateEducationQualification(RequestInfo requestInfo, String tenantId, String qualification) {
        validateMasterValue(requestInfo, tenantId, qualification,
                FamilyConstants.MDMS_MASTER_EDUCATION_DETAILS, FamilyConstants.JSON_KEY_EDUCATION_QUALIFICATION);
    }

    /**
     * Validates agricultural land unit against MDMS master {@code Family.LandUnits} when non-blank.
     *
     * @param requestInfo incoming request metadata
     * @param tenantId tenant identifier
     * @param landUnit land measurement unit code to validate
     * @throws CustomException if land unit code is invalid or MDMS master is unavailable
     */
    @Override
    public void validateLandUnit(RequestInfo requestInfo, String tenantId, String landUnit) {
        validateMasterValue(requestInfo, tenantId, landUnit,
                FamilyConstants.MDMS_MASTER_LAND_UNITS, FamilyConstants.JSON_KEY_LAND_UNIT);
    }

    /**
     * Validates district code against MDMS master {@code Family.Districts} when non-blank.
     *
     * @param requestInfo incoming request metadata
     * @param tenantId tenant identifier
     * @param district district code to validate
     * @throws CustomException if district code is invalid or MDMS master is unavailable
     */
    @Override
    public void validateDistrict(RequestInfo requestInfo, String tenantId, String district) {
        validateMasterValue(requestInfo, tenantId, district,
                FamilyConstants.MDMS_MASTER_DISTRICTS, FamilyConstants.JSON_KEY_DISTRICT);
    }

    /**
     * Validates disability type against MDMS master {@code Family.DisabilityType} when non-blank.
     *
     * @param requestInfo incoming request metadata
     * @param tenantId tenant identifier
     * @param disabilityType disability type code to validate
     * @throws CustomException if disability type code is invalid or MDMS master is unavailable
     */
    @Override
    public void validateDisabilityType(RequestInfo requestInfo, String tenantId, String disabilityType) {
        validateMasterValue(requestInfo, tenantId, disabilityType,
                FamilyConstants.MDMS_MASTER_DISABILITY_TYPE, FamilyConstants.JSON_KEY_DIVYANG_TYPE);
    }

    /**
     * Validates household address ownership type against MDMS master {@code Family.PropertyOwnership} when non-blank.
     *
     * @param requestInfo incoming request metadata
     * @param tenantId tenant identifier
     * @param ownership household residence ownership code to validate
     * @throws CustomException if ownership code is invalid or MDMS master is unavailable
     */
    @Override
    public void validateHouseholdPropertyOwnership(RequestInfo requestInfo, String tenantId, String ownership) {
        validateMasterValue(requestInfo, tenantId, ownership,
                FamilyConstants.MDMS_MASTER_PROPERTY_OWNERSHIP, FamilyConstants.JSON_KEY_PROPERTY_OWNERSHIP);
    }

    /**
     * Validates household electricity consumer source against MDMS master {@code Family.ElectricityConsumptionFrom} when non-blank.
     *
     * @param requestInfo incoming request metadata
     * @param tenantId tenant identifier
     * @param source electricity consumer source code to validate
     * @throws CustomException if consumer source code is invalid or MDMS master is unavailable
     */
    @Override
    public void validateElectricityConsumerSource(RequestInfo requestInfo, String tenantId, String source) {
        validateMasterValue(requestInfo, tenantId, source,
                FamilyConstants.MDMS_MASTER_ELECTRICITY_CONSUMPTION_FROM, FamilyConstants.JSON_KEY_ELECTRICITY_CONSUMER_SOURCE);
    }

    /**
     * Validates vehicle type against MDMS master {@code Family.VehicleTypes} when non-blank.
     *
     * @param requestInfo incoming request metadata
     * @param tenantId tenant identifier
     * @param vehicleType vehicle type code to validate
     * @throws CustomException if vehicle type code is invalid or MDMS master is unavailable
     */
    @Override
    public void validateVehicleType(RequestInfo requestInfo, String tenantId, String vehicleType) {
        validateMasterValue(requestInfo, tenantId, vehicleType,
                FamilyConstants.MDMS_MASTER_VEHICLE_TYPES, FamilyConstants.JSON_KEY_VEHICLE_TYPE);
    }

    /**
     * Validates vehicle fuel type against MDMS master {@code Family.FuelType} when non-blank.
     *
     * @param requestInfo incoming request metadata
     * @param tenantId tenant identifier
     * @param fuelType vehicle fuel type code to validate
     * @throws CustomException if fuel type code is invalid or MDMS master is unavailable
     */
    @Override
    public void validateFuelType(RequestInfo requestInfo, String tenantId, String fuelType) {
        validateMasterValue(requestInfo, tenantId, fuelType,
                FamilyConstants.MDMS_MASTER_FUEL_TYPE, FamilyConstants.JSON_KEY_FUEL_TYPE);
    }

    /**
     * Validates a non-blank field value strictly against the allowed codes of a {@code Family} MDMS master.
     *
     * @param requestInfo incoming request metadata
     * @param tenantId tenant identifier
     * @param value field value to validate
     * @param masterName MDMS master name under the {@code Family} module
     * @param fieldLabel contract field label for diagnostics
     * @throws CustomException if allowed codes cannot be resolved or value is not permitted
     */
    private void validateMasterValue(RequestInfo requestInfo, String tenantId, String value,
                                     String masterName, String fieldLabel) {
        if (StringUtils.isBlank(value)) {
            return;
        }
        Set<String> allowed = getAllowedMasterCodes(requestInfo, tenantId,
                FamilyConstants.MDMS_MODULE_FAMILY, masterName, FamilyConstants.MDMS_ACTIVE_FILTER,
                true, FamilyConstants.MSG_MDMS_MASTER_PREFIX + FamilyConstants.MDMS_MODULE_FAMILY + "." + masterName
                        + FamilyConstants.MSG_MDMS_MASTER_UNAVAILABLE_SUFFIX);
        if (!allowed.contains(value.trim().toUpperCase())) {
            log.error("[UPYOG-FAMILY-MASTER] Invalid {} ({}) '{}' for tenant '{}'. Allowed: {}",
                    fieldLabel, masterName, value, tenantId, allowed);
            throw new CustomException(FamilyConstants.ERROR_INVALID_REQUEST,
                    FamilyConstants.MSG_INVALID_PREFIX + fieldLabel + " (" + FamilyConstants.MDMS_MODULE_FAMILY
                            + "." + masterName + "): '" + value + FamilyConstants.MSG_ALLOWED_SUFFIX + allowed);
        }
    }

    /**
     * Resolves and caches allowed uppercase MDMS codes for the given module and master,
     * retaining valid cached entries on transient MDMS outages without caching empty responses.
     *
     * @param requestInfo incoming request metadata
     * @param tenantId tenant identifier
     * @param moduleName MDMS module name
     * @param masterName MDMS master name (also used as cache bucket key)
     * @param filter MDMS active filter expression
     * @param failClosed whether to throw when neither MDMS nor cache yields codes
     * @param failClosedPrefix error message prefix when failing closed
     * @return set of valid uppercase master codes
     */
    private Set<String> getAllowedMasterCodes(RequestInfo requestInfo,
                                              String tenantId,
                                              String moduleName,
                                              String masterName,
                                              String filter,
                                              boolean failClosed,
                                              String failClosedPrefix) {
        String stateTenant = resolveStateTenant(tenantId);
        long ttlMillis = getCacheTtlMillis();
        Map<String, CacheEntry> cache = cacheFor(masterName);

        CacheEntry entry = cache.get(stateTenant);
        if (entry != null && !entry.isExpired(ttlMillis) && !entry.getAllowedRelationships().isEmpty()) {
            return entry.getAllowedRelationships();
        }
        Set<String> fromMdms = fetchMasterCodesFromMdms(requestInfo, stateTenant, moduleName, masterName, filter);
        if (fromMdms != null && !fromMdms.isEmpty()) {
            cache.put(stateTenant, new CacheEntry(fromMdms, System.currentTimeMillis()));
            return fromMdms;
        }

        // Fix for PR Comment #13 / High 5 (FamilyMasterDataServiceImpl.java:351):
        // Avoid 24h negative cache on MDMS outage or empty response.
        // Do not cache empty/failed MDMS results for 24h. Fallback to existing valid cache if available.
        log.warn("[UPYOG-FAMILY-MASTER] Failed to resolve {}.{} from MDMS for tenant: {}. Skipping negative cache.",
                moduleName, masterName, stateTenant);
        if (entry != null && !entry.getAllowedRelationships().isEmpty()) {
            log.info("[UPYOG-FAMILY-MASTER] Retaining previous valid cached {} for tenant: {}", masterName, stateTenant);
            return entry.getAllowedRelationships();
        }
        if (failClosed) {
            throw new CustomException(FamilyConstants.ERROR_INVALID_REQUEST, failClosedPrefix + stateTenant);
        }
        return Collections.emptySet();
    }

    /**
     * Returns the per-tenant cache map for a given logical master key.
     *
     * @param key cache bucket key
     * @return tenant-keyed {@link CacheEntry} map
     */
    private Map<String, CacheEntry> cacheFor(String key) {
        return masterCaches.computeIfAbsent(key, k -> new ConcurrentHashMap<>());
    }

    /**
     * Evicts cached relationship, occupation, and property sets across all tenants.
     */
    @Override
    public void clearCache() {
        log.info("[UPYOG-FAMILY-MASTER] Invalidate master caches across all tenants");
        masterCaches.clear();
    }

    /**
     * Invalidates and fetches fresh Relationship master data from UPYOG MDMS for a tenant.
     * Updates the in-memory cache and returns the refreshed set of relationship codes.
     *
     * @param requestInfo UPYOG request context envelope
     * @param tenantId target tenant identifier
     * @return refreshed set of valid uppercase relationship codes
     */
    @Override
    public Set<String> refreshCache(RequestInfo requestInfo, String tenantId) {
        String stateTenant = resolveStateTenant(tenantId);
        log.info("[UPYOG-FAMILY-MASTER] Fetching Relationship master from UPYOG MDMS for tenant: {}", stateTenant);

        Set<String> relationships = null;
        try {
            relationships = fetchRelationshipsFromMdms(requestInfo, stateTenant);
        } catch (Exception e) {
            log.warn("[UPYOG-FAMILY-MASTER] Exception fetching Relationship from MDMS for tenant {}: {}", stateTenant, e.getMessage());
        }

        Map<String, CacheEntry> cache = cacheFor(FamilyConstants.MDMS_MASTER_FAMILY_RELATIONSHIP);
        if (relationships != null && !relationships.isEmpty()) {
            cache.put(stateTenant, new CacheEntry(relationships, System.currentTimeMillis()));
            return relationships;
        }

        // Fix for PR Comment #13 / High 5 (FamilyMasterDataServiceImpl.java:351):
        // Avoid 24h negative cache on MDMS outage. If MDMS returned empty or failed,
        // do not cache the empty set for 24 hours. Fallback to existing valid cache if available.
        log.warn("[UPYOG-FAMILY-MASTER] MDMS returned empty or unreachable relationships for tenant: {}. Skipping negative cache.", stateTenant);
        CacheEntry existing = cache.get(stateTenant);
        if (existing != null && !existing.getAllowedRelationships().isEmpty()) {
            log.info("[UPYOG-FAMILY-MASTER] Retaining previous valid cached relationships for tenant: {}", stateTenant);
            return existing.getAllowedRelationships();
        }

        return Collections.emptySet();
    }

    /**
     * Executes MDMS search request to fetch master codes for the specified module and master name.
     *
     * @param requestInfo caller's RequestInfo envelope
     * @param stateTenant state tenant identifier (e.g. "pg")
     * @param moduleName MDMS module name (e.g. "Family", "PropertyTax")
     * @param masterName MDMS master name (e.g. "Occupation", "PropertyType", "UsageCategory")
     * @param filter MDMS filter expression
     * @return set of normalized uppercase codes, or empty set on failure
     */
    private Set<String> fetchMasterCodesFromMdms(RequestInfo requestInfo, String stateTenant,
                                                 String moduleName, String masterName, String filter) {
        // Fix for PR Comment #13 / High 5: Fail-fast on MDMS host/path misconfiguration rather than swallowing silently
        if (configuration == null || StringUtils.isBlank(configuration.getMdmsHost())) {
            log.error("[UPYOG-FAMILY-MASTER] MDMS host is not configured");
            throw new CustomException(FamilyConstants.ERROR_INVALID_REQUEST, FamilyConstants.MSG_MDMS_HOST_NOT_CONFIGURED);
        }
        if (StringUtils.isBlank(configuration.getMdmsSearchPath())) {
            log.error("[UPYOG-FAMILY-MASTER] MDMS search path is not configured");
            throw new CustomException(FamilyConstants.ERROR_INVALID_REQUEST, FamilyConstants.MSG_MDMS_SEARCH_PATH_NOT_CONFIGURED);
        }
        String url = configuration.getMdmsHost() + configuration.getMdmsSearchPath();
        String effectiveFilter = StringUtils.isNotBlank(filter) ? filter : FamilyConstants.MDMS_ACTIVE_FILTER;

        MasterDetail masterDetail = MasterDetail.builder()
                .name(masterName)
                .filter(effectiveFilter)
                .build();

        ModuleDetail moduleDetail = ModuleDetail.builder()
                .moduleName(moduleName)
                .masterDetails(Collections.singletonList(masterDetail))
                .build();

        MdmsCriteria criteria = MdmsCriteria.builder()
                .tenantId(stateTenant)
                .moduleDetails(Collections.singletonList(moduleDetail))
                .build();

        MdmsCriteriaReq request = MdmsCriteriaReq.builder()
                .requestInfo(requestInfo != null ? requestInfo : new RequestInfo())
                .mdmsCriteria(criteria)
                .build();

        try {
            Object response = serviceRequestRepository.fetchResult(url, request);
            if (response != null) {
                String jsonPath = "$.MdmsRes." + moduleName + "." + masterName + "[*].code";
                List<String> rawCodes = JsonPath.read(response, jsonPath);
                if (rawCodes != null && !rawCodes.isEmpty()) {
                    Set<String> normalized = rawCodes.stream()
                            .filter(StringUtils::isNotBlank)
                            .map(String::trim)
                            .map(String::toUpperCase)
                            .collect(Collectors.toSet());
                    log.info("[UPYOG-FAMILY-MASTER] Successfully loaded {} codes from MDMS for {}.{}: {}",
                            normalized.size(), moduleName, masterName, normalized);
                    return normalized;
                }
            }
        } catch (Exception e) {
            log.warn("[UPYOG-FAMILY-MASTER] Failed to fetch {}.{} from MDMS at {}: {}.",
                    moduleName, masterName, url, e.getMessage());
        }

        return Collections.emptySet();
    }

    /**
     * Executes MDMS search request to fetch family relationships configured for the state tenant.
     *
     * @param requestInfo caller's RequestInfo envelope
     * @param stateTenant state tenant identifier (e.g. "pg")
     * @return set of normalized relationship codes, or empty set on failure
     */
    private Set<String> fetchRelationshipsFromMdms(RequestInfo requestInfo, String stateTenant) {
        if (configuration == null || StringUtils.isBlank(configuration.getMdmsHost())) {
            throw new CustomException(FamilyConstants.ERROR_INVALID_REQUEST, FamilyConstants.MSG_MDMS_HOST_NOT_CONFIGURED);
        }
        if (StringUtils.isBlank(configuration.getMdmsSearchPath())) {
            throw new CustomException(FamilyConstants.ERROR_INVALID_REQUEST, FamilyConstants.MSG_MDMS_SEARCH_PATH_NOT_CONFIGURED);
        }
        if (StringUtils.isBlank(configuration.getMdmsFamilyModule())) {
            throw new CustomException(FamilyConstants.ERROR_INVALID_REQUEST, FamilyConstants.MSG_FAMILY_MDMS_MODULE_NOT_CONFIGURED);
        }
        if (StringUtils.isBlank(configuration.getMdmsRelationshipMaster())) {
            throw new CustomException(FamilyConstants.ERROR_INVALID_REQUEST, FamilyConstants.MSG_FAMILY_MDMS_RELATIONSHIP_MASTER_NOT_CONFIGURED);
        }
        return fetchMasterCodesFromMdms(requestInfo, stateTenant, configuration.getMdmsFamilyModule(),
                configuration.getMdmsRelationshipMaster(), configuration.getMdmsRelationshipFilter());
    }

    /**
     * Resolves the state-level tenant identifier from a city or sub-tenant string (e.g., 'pg.citya' -> 'pg').
     *
     * @param tenantId input tenant identifier
     * @return resolved state tenant code
     */
    private String resolveStateTenant(String tenantId) {
        if (StringUtils.isBlank(tenantId)) {
            throw new CustomException(FamilyConstants.ERROR_INVALID_REQUEST, FamilyConstants.MSG_TENANT_ID_MANDATORY);
        }
        return tenantId.contains(".") ? tenantId.split("\\.")[0] : tenantId;
    }
}
