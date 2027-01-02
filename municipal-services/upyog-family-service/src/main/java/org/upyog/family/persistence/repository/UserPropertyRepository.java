package org.upyog.family.persistence.repository;

import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.egov.tracer.model.CustomException;
import org.upyog.family.web.contract.UserDocument;
import org.upyog.family.domain.model.asset.PropertyOwner;
import org.upyog.family.domain.model.asset.RuralPropertyDetail;
import org.upyog.family.domain.model.asset.UrbanPropertyDetail;
import org.upyog.family.domain.model.asset.UserProperty;
import org.upyog.family.config.FamilyConfiguration;
import org.upyog.family.util.AssetConstants;
import org.upyog.family.util.KafkaProducer;
import org.upyog.family.persistence.builder.UserPropertyQueryBuilder;
import org.upyog.family.web.contract.asset.RuralPropertySearchCriteria;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Repository performing transactional persistence for citizen property declarations across
 * 3NF tables: {@code ug_user_property}, {@code ug_user_urban_property},
 * {@code ug_user_rural_property}, {@code ug_user_property_owner}, and their audit tables.
 *
 * @author UPYOG Team
 * @since 1.0.0
 */
@Repository
@Slf4j
public class UserPropertyRepository {

    private static final String PARAM_PROPERTY_ID = "property_id";
    private static final String PARAM_USER_UUID = "user_uuid";
    private static final String COL_R_PROPERTY_RECORD_ID = "r_property_record_id";
    private static final String COL_P_DOCUMENT_ID = "p_document_id";

    private final NamedParameterJdbcTemplate namedParameterJdbcTemplate;
    private final ObjectMapper objectMapper;
    private final UserPropertyQueryBuilder queryBuilder;
    private final KafkaProducer kafkaProducer;
    private final FamilyConfiguration configuration;

    /**
     * Constructs a {@code UserPropertyRepository} for read-only tests without Kafka/configuration.
     */
    public UserPropertyRepository(NamedParameterJdbcTemplate namedParameterJdbcTemplate,
                                  ObjectMapper objectMapper,
                                  UserPropertyQueryBuilder queryBuilder) {
        this(namedParameterJdbcTemplate, objectMapper, queryBuilder, null, null);
    }

    /**
     * Constructs a {@code UserPropertyRepository} with JDBC query dependencies and Kafka persister producer.
     *
     * @param namedParameterJdbcTemplate named parameter JDBC operations template
     * @param objectMapper               Jackson JSON mapper for serialization
     * @param queryBuilder               SQL query builder for property search lookups
     * @param kafkaProducer              Kafka producer publishing property persistence events
     * @param configuration              family configuration providing persister Kafka topic names
     */
    @Autowired
    public UserPropertyRepository(NamedParameterJdbcTemplate namedParameterJdbcTemplate,
                                  ObjectMapper objectMapper,
                                  UserPropertyQueryBuilder queryBuilder,
                                  @Autowired(required = false) KafkaProducer kafkaProducer,
                                  @Autowired(required = false) FamilyConfiguration configuration) {
        this.namedParameterJdbcTemplate = namedParameterJdbcTemplate;
        this.objectMapper = objectMapper;
        this.queryBuilder = queryBuilder;
        this.kafkaProducer = kafkaProducer;
        this.configuration = configuration;
    }

    /**
     * Publishes base property, specialization details (urban/rural), co-owners, and audit metadata
     * to Kafka topic {@code save-ug-user-property} for asynchronous atomic persistence via {@code egov-persister}.
     * Enforces natural key deduplication and foreign property ownership validation.
     *
     * @param property property entity to persist
     */
    public void saveProperty(UserProperty property) {
        resolvePersistedPropertyId(property);

        long now = System.currentTimeMillis();
        if (property.getCreatedTime() == null) {
            property.setCreatedTime(now);
        }
        property.setLastModifiedTime(now);
        if (StringUtils.isBlank(property.getStatus())) {
            property.setStatus(AssetConstants.STATUS_ACTIVE_UPPERCASE);
        }
        if (property.getDeclarationConfirmed() == null) {
            property.setDeclarationConfirmed(false);
        }

        normalizePropertyChildren(property, now);

        Map<String, Object> payload = new HashMap<>();
        payload.put("auditId", UUID.randomUUID().toString());
        payload.put("Property", property);

        String topic = (configuration != null && StringUtils.isNotBlank(configuration.getSaveAssetPropertyTopic()))
                ? configuration.getSaveAssetPropertyTopic()
                : "save-ug-user-property";
        if (kafkaProducer != null) {
            kafkaProducer.push(topic, payload);
        }
        log.info("[USER-PROP-REPO] Queued property id: {} for user: {} to Kafka topic: {}",
                property.getId(), property.getUserUuid(), topic);
    }

    private void resolvePersistedPropertyId(UserProperty property) {
        if (StringUtils.isBlank(property.getId())) {
            assignExistingNaturalKey(property);
            if (StringUtils.isBlank(property.getId())) {
                property.setId(UUID.randomUUID().toString());
            }
            return;
        }
        String existingOwner = findUserUuidByPropertyId(property.getId());
        if (existingOwner != null && !existingOwner.equals(property.getUserUuid())) {
            log.warn("[USER-PROP-REPO] Blocked attempt to overwrite foreign property ID {} owned by {} with data for {}",
                    property.getId(), existingOwner, property.getUserUuid());
            property.setId(UUID.randomUUID().toString());
        }
    }

    private void assignExistingNaturalKey(UserProperty property) {
        if (property.getUrbanPropertyDetail() != null
                && StringUtils.isNotBlank(property.getUrbanPropertyDetail().getUpyogPropertyId())) {
            String existingId = findUrbanPropertyId(property.getUserUuid(),
                    property.getUrbanPropertyDetail().getUpyogPropertyId());
            if (existingId != null) {
                property.setId(existingId);
            }
            return;
        }
        if (property.getRuralPropertyDetail() != null
                && StringUtils.isNotBlank(property.getRuralPropertyDetail().getSurveyNumber())) {
            String existingId = findRuralPropertyId(property.getUserUuid(),
                    property.getRuralPropertyDetail().getSurveyNumber());
            if (existingId != null) {
                property.setId(existingId);
            }
        }
    }

    private void normalizePropertyChildren(UserProperty property, long now) {
        String actorFallback = StringUtils.isNotBlank(property.getLastModifiedBy())
                ? property.getLastModifiedBy()
                : property.getCreatedBy();
        stampUrbanDetail(property, actorFallback, now);
        stampRuralDetail(property, actorFallback, now);
        stampOwners(property, actorFallback, now);
    }

    private void stampUrbanDetail(UserProperty property, String actorFallback, long now) {
        UrbanPropertyDetail urban = property.getUrbanPropertyDetail();
        if (urban == null) {
            return;
        }
        urban.setPropertyRecordId(property.getId());
        urban.setId(property.getId());
        if (StringUtils.isBlank(urban.getTenantId())) {
            urban.setTenantId(property.getTenantId());
        }
        if (StringUtils.isBlank(urban.getUserUuid())) {
            urban.setUserUuid(property.getUserUuid());
        }
        if (StringUtils.isBlank(urban.getCreatedBy())) {
            urban.setCreatedBy(property.getCreatedBy());
        }
        if (urban.getCreatedTime() == null) {
            urban.setCreatedTime(now);
        }
        if (StringUtils.isBlank(urban.getLastModifiedBy())) {
            urban.setLastModifiedBy(actorFallback);
        }
        urban.setLastModifiedTime(now);
    }

    private void stampRuralDetail(UserProperty property, String actorFallback, long now) {
        RuralPropertyDetail rural = property.getRuralPropertyDetail();
        if (rural == null) {
            return;
        }
        rural.setPropertyRecordId(property.getId());
        rural.setId(property.getId());
        if (StringUtils.isBlank(rural.getTenantId())) {
            rural.setTenantId(property.getTenantId());
        }
        if (StringUtils.isBlank(rural.getUserUuid())) {
            rural.setUserUuid(property.getUserUuid());
        }
        if (StringUtils.isBlank(rural.getCreatedBy())) {
            rural.setCreatedBy(property.getCreatedBy());
        }
        if (rural.getCreatedTime() == null) {
            rural.setCreatedTime(now);
        }
        if (StringUtils.isBlank(rural.getLastModifiedBy())) {
            rural.setLastModifiedBy(actorFallback);
        }
        rural.setLastModifiedTime(now);
    }

    private void stampOwners(UserProperty property, String actorFallback, long now) {
        if (property.getOwners() == null) {
            property.setOwners(Collections.emptyList());
            return;
        }
        for (PropertyOwner owner : property.getOwners()) {
            stampOwner(property, owner, actorFallback, now);
        }
    }

    private void stampOwner(UserProperty property, PropertyOwner owner, String actorFallback, long now) {
        if (owner == null) {
            return;
        }
        if (StringUtils.isBlank(owner.getId())) {
            assignExistingOwnerId(property, owner);
            if (StringUtils.isBlank(owner.getId())) {
                owner.setId(UUID.randomUUID().toString());
            }
        }
        owner.setAuditId(UUID.randomUUID().toString());
        owner.setPropertyId(property.getId());
        if (StringUtils.isBlank(owner.getTenantId())) {
            owner.setTenantId(property.getTenantId());
        }
        if (owner.getActive() == null) {
            owner.setActive(true);
        }
        if (StringUtils.isBlank(owner.getCreatedBy())) {
            owner.setCreatedBy(property.getCreatedBy());
        }
        if (owner.getCreatedTime() == null) {
            owner.setCreatedTime(now);
        }
        if (StringUtils.isBlank(owner.getLastModifiedBy())) {
            owner.setLastModifiedBy(actorFallback);
        }
        owner.setLastModifiedTime(now);
    }

    private void assignExistingOwnerId(UserProperty property, PropertyOwner owner) {
        if (StringUtils.isBlank(owner.getUserUuid())) {
            return;
        }
        try {
            Map<String, Object> lookupParams = new HashMap<>();
            lookupParams.put(PARAM_PROPERTY_ID, property.getId());
            lookupParams.put(PARAM_USER_UUID, owner.getUserUuid());
            List<String> existingIds = namedParameterJdbcTemplate.query(
                    UserPropertyQueryBuilder.SELECT_PROPERTY_OWNER_ID_BY_PROPERTY_AND_USER_SQL,
                    lookupParams,
                    (rs, rowNum) -> rs.getString("id")
            );
            if (existingIds != null && !existingIds.isEmpty()) {
                owner.setId(existingIds.get(0));
            }
        } catch (Exception e) {
            log.debug("[USER-PROP-REPO] Unable to lookup existing property owner ID: {}", e.getMessage());
        }
    }

    /**
     * Looks up existing property owner user_uuid to enforce ownership boundary.
     *
     * @param propertyId property primary key ID
     * @return owner userUuid if record exists, or null
     */
    public String findUserUuidByPropertyId(String propertyId) {
        if (StringUtils.isBlank(propertyId)) {
            return null;
        }
        try {
            Map<String, Object> params = Collections.singletonMap("id", propertyId);
            List<String> list = namedParameterJdbcTemplate.query(
                    UserPropertyQueryBuilder.SELECT_PROPERTY_USER_UUID_BY_ID_SQL,
                    params,
                    (rs, rowNum) -> rs.getString(PARAM_USER_UUID)
            );
            return (list != null && !list.isEmpty()) ? list.get(0) : null;
        } catch (Exception e) {
            log.debug("[USER-PROP-REPO] Failed to lookup property owner UUID: {}", e.getMessage());
            return null;
        }
    }

    /**
     * Finds existing active property ID for a citizen by UPYOG property ID (natural key deduplication).
     *
     * @param userUuid citizen user UUID
     * @param upyogPropertyId municipal property assessment ID
     * @return existing property ID or null
     */
    public String findUrbanPropertyId(String userUuid, String upyogPropertyId) {
        if (StringUtils.isBlank(userUuid) || StringUtils.isBlank(upyogPropertyId)) {
            return null;
        }
        try {
            Map<String, Object> params = new HashMap<>();
            params.put(PARAM_USER_UUID, userUuid);
            params.put("upyog_property_id", upyogPropertyId.trim());
            List<String> list = namedParameterJdbcTemplate.query(
                    UserPropertyQueryBuilder.SELECT_URBAN_PROPERTY_RECORD_ID_SQL,
                    params,
                    (rs, rowNum) -> rs.getString("id")
            );
            return (list != null && !list.isEmpty()) ? list.get(0) : null;
        } catch (Exception e) {
            log.debug("[USER-PROP-REPO] Failed to lookup existing urban property by upyogPropertyId: {}", e.getMessage());
            return null;
        }
    }

    /**
     * Finds all active citizen profiles linked to an urban property by upyogPropertyId and tenantId.
     *
     * @param tenantId tenant identifier
     * @param upyogPropertyId municipal property assessment ID
     * @return list of maps containing userUuid, mobileNumber, propertyRecordId, and ownershipType
     */
    public List<Map<String, Object>> findActiveLinkedUsersForUrbanProperty(String tenantId, String upyogPropertyId) {
        // Fast-fail if query parameters are missing or blank
        if (StringUtils.isBlank(tenantId) || StringUtils.isBlank(upyogPropertyId)) {
            return Collections.emptyList();
        }
        try {
            // Bind query parameters to avoid SQL injection
            Map<String, Object> params = new HashMap<>();
            params.put(AssetConstants.SQL_PARAM_TENANT_ID, tenantId.trim());
            params.put(AssetConstants.SQL_PARAM_UPYOG_PROPERTY_ID, upyogPropertyId.trim());

            // Query active linkages joining ug_user_property, ug_user_urban_property, and eg_user
            return namedParameterJdbcTemplate.query(
                    UserPropertyQueryBuilder.SELECT_LINKED_USERS_BY_UPYOG_PROPERTY_ID_SQL,
                    params,
                    (rs, rowNum) -> {
                        Map<String, Object> row = new HashMap<>();
                        row.put(AssetConstants.JSON_KEY_USER_UUID, rs.getString(AssetConstants.COL_USER_UUID));
                        row.put(AssetConstants.PT_JSON_MOBILE_NUMBER, null);
                        row.put(AssetConstants.JSON_KEY_PROPERTY_RECORD_ID, rs.getString(AssetConstants.COL_PROPERTY_RECORD_ID));
                        row.put(AssetConstants.JSON_KEY_OWNERSHIP_TYPE, rs.getString(AssetConstants.COL_OWNERSHIP_TYPE));
                        return row;
                    }
            );
        } catch (Exception e) {
            log.error("[USER-PROP-REPO] Error querying active linked users for urban property {}: {}", upyogPropertyId, e.getMessage());
            throw new CustomException(AssetConstants.ERROR_PROPERTY_SERVICE_ERROR,
                    AssetConstants.MSG_PROPERTY_LINKAGE_QUERY_FAILED_PREFIX + upyogPropertyId);
        }
    }

    /**
     * Finds existing active rural property ID for a citizen by survey/khasra number (natural key deduplication).
     *
     * @param userUuid citizen user UUID
     * @param surveyNumber khasra or survey number
     * @return existing property ID or null
     */
    public String findRuralPropertyId(String userUuid, String surveyNumber) {
        if (StringUtils.isBlank(userUuid) || StringUtils.isBlank(surveyNumber)) {
            return null;
        }
        try {
            Map<String, Object> params = new HashMap<>();
            params.put(PARAM_USER_UUID, userUuid);
            params.put("survey_number", surveyNumber.trim());
            List<String> list = namedParameterJdbcTemplate.query(
                    UserPropertyQueryBuilder.SELECT_RURAL_PROPERTY_RECORD_ID_SQL,
                    params,
                    (rs, rowNum) -> rs.getString("id")
            );
            return (list != null && !list.isEmpty()) ? list.get(0) : null;
        } catch (Exception e) {
            log.debug("[USER-PROP-REPO] Failed to lookup existing rural property by surveyNumber: {}", e.getMessage());
            return null;
        }
    }

    /**
     * Looks up existing active rural property record ID by citizen user UUID and rural property ID.
     *
     * @param userUuid citizen user UUID
     * @param propertyId generated or assigned rural property ID
     * @return existing property record ID or null
     */
    public String findRuralPropertyIdByPropertyId(String userUuid, String propertyId) {
        if (StringUtils.isBlank(userUuid) || StringUtils.isBlank(propertyId)) {
            return null;
        }
        try {
            Map<String, Object> params = new HashMap<>();
            params.put(PARAM_USER_UUID, userUuid);
            params.put(PARAM_PROPERTY_ID, propertyId.trim());
            List<String> list = namedParameterJdbcTemplate.query(
                    UserPropertyQueryBuilder.SELECT_RURAL_PROPERTY_RECORD_ID_BY_PROPERTY_ID_SQL,
                    params,
                    (rs, rowNum) -> rs.getString("id")
            );
            return (list != null && !list.isEmpty()) ? list.get(0) : null;
        } catch (Exception e) {
            log.debug("[USER-PROP-REPO] Failed to lookup existing rural property by propertyId: {}", e.getMessage());
            return null;
        }
    }

    /**
     * Searches rural property assets matching the supplied criteria, hydrating child rural specializations,
     * attached documents, and co-owners.
     *
     * @param criteria query search criteria
     * @return list of matching {@link UserProperty} domain instances
     */
    public List<UserProperty> searchRuralProperties(RuralPropertySearchCriteria criteria) {
        Map<String, Object> params = new HashMap<>();
        String sql = queryBuilder.buildRuralPropertySearchQuery(criteria, params);
        log.debug("[USER-PROP-REPO] Executing rural property search SQL: {} with params: {}", sql, params);

        List<UserProperty> properties = namedParameterJdbcTemplate.query(sql, params, this::mapRuralSearchRow);

        if (properties.isEmpty()) {
            return Collections.emptyList();
        }

        // Hydrate co-owners for all retrieved properties
        List<String> propertyIds = properties.stream().map(UserProperty::getId).toList();
        Map<String, List<PropertyOwner>> ownersByProperty = fetchPropertyOwners(propertyIds);

        for (UserProperty prop : properties) {
            if (ownersByProperty.containsKey(prop.getId())) {
                prop.setOwners(ownersByProperty.get(prop.getId()));
            }
        }

        return properties;
    }

    private UserProperty mapRuralSearchRow(ResultSet rs, int rowNum) throws SQLException {
        RuralPropertyDetail rural = RuralPropertyDetail.builder()
                .propertyRecordId(rs.getString(COL_R_PROPERTY_RECORD_ID))
                .id(rs.getString(COL_R_PROPERTY_RECORD_ID))
                .propertyId(rs.getString("r_property_id"))
                .tenantId(rs.getString("r_tenant_id"))
                .gramPanchayat(rs.getString("r_gram_panchayat"))
                .villageName(rs.getString("r_village_name"))
                .wardNumber(rs.getString("r_ward_number"))
                .propertyAddress(rs.getString("r_property_address"))
                .propertyType(rs.getString("r_property_type"))
                .propertyUsage(rs.getString("r_property_usage"))
                .surveyNumber(rs.getString("r_survey_number"))
                .createdBy(rs.getString("r_created_by"))
                .createdTime(rs.getLong("r_created_time"))
                .lastModifiedBy(rs.getString("r_last_modified_by"))
                .lastModifiedTime(rs.getLong("r_last_modified_time"))
                .build();

        String docId = rs.getString(COL_P_DOCUMENT_ID);
        UserDocument doc = StringUtils.isNotBlank(docId)
                ? UserDocument.builder().id(docId).build()
                : null;

        return UserProperty.builder()
                .id(rs.getString("p_id"))
                .userUuid(rs.getString("p_user_uuid"))
                .tenantId(rs.getString("p_tenant_id"))
                .localityType(rs.getString("p_locality_type"))
                .ownershipType(rs.getString("p_ownership_type"))
                .declarationConfirmed(rs.getBoolean("p_declaration_confirmed"))
                .documentId(rs.getString(COL_P_DOCUMENT_ID))
                .document(doc)
                .status(rs.getString("p_status"))
                .additionalDetails(readAdditionalDetails(rs.getString("p_additional_details")))
                .ruralPropertyDetail(rural)
                .owners(new ArrayList<>())
                .createdBy(rs.getString("p_created_by"))
                .createdTime(rs.getLong("p_created_time"))
                .lastModifiedBy(rs.getString("p_last_modified_by"))
                .lastModifiedTime(rs.getLong("p_last_modified_time"))
                .build();
    }

    private Object readAdditionalDetails(String jsonStr) {
        if (StringUtils.isBlank(jsonStr)) {
            return null;
        }
        try {
            return objectMapper.readValue(jsonStr, Object.class);
        } catch (Exception e) {
            log.debug("[USER-PROP-REPO] Unable to deserialize additional_details: {}", e.getMessage());
            return null;
        }
    }

    /**
     * Retrieves co-owners for a collection of property primary key IDs.
     *
     * @param propertyIds list of property primary key IDs
     * @return map grouping property ID to its active co-owners
     */
    private Map<String, List<PropertyOwner>> fetchPropertyOwners(List<String> propertyIds) {
        if (propertyIds == null || propertyIds.isEmpty()) {
            return Collections.emptyMap();
        }
        try {
            Map<String, Object> params = Collections.singletonMap("property_ids", propertyIds);
            List<PropertyOwner> owners = namedParameterJdbcTemplate.query(
                    queryBuilder.getSelectPropertyOwnersByPropertyIdsQuery(),
                    params,
                    (rs, rowNum) -> {
                        Object ownerAdditional = null;
                        String addJson = rs.getString("additional_details");
                        if (StringUtils.isNotBlank(addJson)) {
                            try {
                                ownerAdditional = objectMapper.readValue(addJson, Object.class);
                            } catch (Exception e) {
                                log.debug("[USER-PROP-REPO] Unable to deserialize property owner additional_details: {}", e.getMessage());
                            }
                        }
                        return PropertyOwner.builder()
                                .id(rs.getString("id"))
                                .propertyId(rs.getString(PARAM_PROPERTY_ID))
                                .tenantId(rs.getString("tenant_id"))
                                .ownerType(rs.getString("owner_type"))
                                .userUuid(rs.getString(PARAM_USER_UUID))
                                .active(rs.getBoolean("active"))
                                .additionalDetails(ownerAdditional)
                                .createdBy(rs.getString("created_by"))
                                .createdTime(rs.getLong("created_time"))
                                .lastModifiedBy(rs.getString("last_modified_by"))
                                .lastModifiedTime(rs.getLong("last_modified_time"))
                                .build();
                    }
            );

            Map<String, List<PropertyOwner>> result = new HashMap<>();
            for (PropertyOwner owner : owners) {
                result.computeIfAbsent(owner.getPropertyId(), k -> new ArrayList<>()).add(owner);
            }
            return result;
        } catch (Exception e) {
            log.warn("[USER-PROP-REPO] Failed to fetch property owners for IDs: {}", propertyIds, e);
            return Collections.emptyMap();
        }
    }

    /**
     * Looks up an individual rural property by its unique record ID.
     *
     * @param propertyId property primary key ID
     * @return populated {@link UserProperty} or null if not found
     */
    public UserProperty findRuralPropertyById(String propertyId) {
        if (StringUtils.isBlank(propertyId)) {
            return null;
        }
        RuralPropertySearchCriteria criteria = RuralPropertySearchCriteria.builder()
                .propertyId(propertyId.trim())
                .includeDeactivated(true)
                .build();
        List<UserProperty> list = searchRuralProperties(criteria);
        return (list != null && !list.isEmpty()) ? list.get(0) : null;
    }

    /**
     * Updates the status of a property (e.g. marking as {@code INACTIVE}), updates modification audit,
     * and logs the mutation in the historical audit table.
     *
     * @param propertyId property primary key ID
     * @param userUuid   citizen user UUID (enforces ownership guard)
     * @param status     new lifecycle status (e.g. {@code INACTIVE})
     * @param actorUuid  actor UUID performing the modification
     * @return true if property was found and updated, false otherwise
     */
    public boolean updatePropertyStatus(String propertyId, String userUuid, String status, String actorUuid) {
        if (StringUtils.isBlank(propertyId) || StringUtils.isBlank(userUuid)) {
            return false;
        }
        UserProperty existing = findRuralPropertyById(propertyId.trim());
        if (existing == null || !userUuid.trim().equals(existing.getUserUuid())) {
            return false;
        }
        long now = System.currentTimeMillis();
        String effectiveStatus = status != null ? status.trim().toUpperCase() : AssetConstants.STATUS_INACTIVE_UPPERCASE;
        existing.setStatus(effectiveStatus);
        existing.setLastModifiedBy(actorUuid);
        existing.setLastModifiedTime(now);

        if (AssetConstants.STATUS_INACTIVE_UPPERCASE.equalsIgnoreCase(effectiveStatus) && existing.getOwners() != null) {
            for (PropertyOwner owner : existing.getOwners()) {
                if (owner != null) {
                    owner.setActive(false);
                    owner.setLastModifiedBy(actorUuid);
                    owner.setLastModifiedTime(now);
                }
            }
        }

        saveProperty(existing);
        return true;
    }

    /**
     * Retrieves declared property assets (urban and rural) belonging to the specified citizen user UUID.
     * Hydrates child urban/rural details, attached verification documents, and active co-owners.
     *
     * @param userUuid citizen user UUID
     * @param active   optional status filter (true = ACTIVE, false = INACTIVE, null = ALL)
     * @return list of matching {@link UserProperty} domain instances
     */
    public List<UserProperty> findPropertiesByUserUuid(String userUuid, Boolean active) {
        if (StringUtils.isBlank(userUuid)) {
            return Collections.emptyList();
        }
        Map<String, Object> params = new HashMap<>();
        params.put(PARAM_USER_UUID, userUuid.trim());
        String sql = queryBuilder.buildPropertiesByUserQuery(active, params);
        log.debug("[USER-PROP-REPO] Executing properties search SQL: {} with params: {}", sql, params);

        List<UserProperty> properties = namedParameterJdbcTemplate.query(sql, params, (rs, rowNum) -> mapRowToUserProperty(rs));

        if (properties.isEmpty()) {
            return Collections.emptyList();
        }

        List<String> propertyIds = properties.stream().map(UserProperty::getId).toList();
        Map<String, List<PropertyOwner>> ownersByProperty = fetchPropertyOwners(propertyIds);

        for (UserProperty prop : properties) {
            if (ownersByProperty.containsKey(prop.getId())) {
                prop.setOwners(ownersByProperty.get(prop.getId()));
            }
        }

        return properties;
    }

    /**
     * Maps a database result row to a {@link UserProperty} domain entity with urban and rural details.
     *
     * @param rs JDBC result set
     * @return populated {@link UserProperty} entity
     * @throws java.sql.SQLException if SQL reading fails
     */
    private UserProperty mapRowToUserProperty(java.sql.ResultSet rs) throws java.sql.SQLException {
        RuralPropertyDetail rural = null;
        String rId = rs.getString(COL_R_PROPERTY_RECORD_ID);
        if (StringUtils.isNotBlank(rId)) {
            rural = RuralPropertyDetail.builder()
                    .propertyRecordId(rId)
                    .id(rId)
                    .propertyId(rs.getString("r_property_id"))
                    .tenantId(rs.getString("r_tenant_id"))
                    .gramPanchayat(rs.getString("r_gram_panchayat"))
                    .villageName(rs.getString("r_village_name"))
                    .wardNumber(rs.getString("r_ward_number"))
                    .propertyAddress(rs.getString("r_property_address"))
                    .propertyType(rs.getString("r_property_type"))
                    .propertyUsage(rs.getString("r_property_usage"))
                    .surveyNumber(rs.getString("r_survey_number"))
                    .createdBy(rs.getString("r_created_by"))
                    .createdTime(rs.getLong("r_created_time"))
                    .lastModifiedBy(rs.getString("r_last_modified_by"))
                    .lastModifiedTime(rs.getLong("r_last_modified_time"))
                    .build();
        }

        UrbanPropertyDetail urban = null;
        String uId = rs.getString("u_property_record_id");
        if (StringUtils.isNotBlank(uId)) {
            urban = UrbanPropertyDetail.builder()
                    .propertyRecordId(uId)
                    .tenantId(rs.getString("u_tenant_id"))
                    .upyogPropertyId(rs.getString("u_upyog_property_id"))
                    .propertyTaxAmount(rs.getBigDecimal("u_property_tax_amount"))
                    .urbanAddress(rs.getString("u_urban_address"))
                    .createdBy(rs.getString("u_created_by"))
                    .createdTime(rs.getLong("u_created_time"))
                    .lastModifiedBy(rs.getString("u_last_modified_by"))
                    .lastModifiedTime(rs.getLong("u_last_modified_time"))
                    .build();
        }

        String docId = rs.getString(COL_P_DOCUMENT_ID);
        UserDocument doc = StringUtils.isNotBlank(docId)
                ? UserDocument.builder().id(docId).build()
                : null;

        Object additionalDetails = null;
        String jsonStr = rs.getString("p_additional_details");
        if (StringUtils.isNotBlank(jsonStr)) {
            try {
                additionalDetails = objectMapper.readValue(jsonStr, Object.class);
            } catch (Exception e) {
                log.debug("[USER-PROP-REPO] Unable to deserialize additional_details: {}", e.getMessage());
            }
        }

        return UserProperty.builder()
                .id(rs.getString("p_id"))
                .userUuid(rs.getString("p_user_uuid"))
                .tenantId(rs.getString("p_tenant_id"))
                .localityType(rs.getString("p_locality_type"))
                .ownershipType(rs.getString("p_ownership_type"))
                .declarationConfirmed(rs.getBoolean("p_declaration_confirmed"))
                .documentId(rs.getString(COL_P_DOCUMENT_ID))
                .document(doc)
                .status(rs.getString("p_status"))
                .additionalDetails(additionalDetails)
                .urbanPropertyDetail(urban)
                .ruralPropertyDetail(rural)
                .owners(new ArrayList<>())
                .createdBy(rs.getString("p_created_by"))
                .createdTime(rs.getLong("p_created_time"))
                .lastModifiedBy(rs.getString("p_last_modified_by"))
                .lastModifiedTime(rs.getLong("p_last_modified_time"))
                .build();
    }

    /**
     * Batch retrieves citizen property assets across multiple citizen user UUIDs in a single query.
     * Prevents N+1 query overhead during bulk citizen profile searches.
     *
     * @param userUuids collection of citizen user UUIDs
     * @param active    optional status filter (true = ACTIVE, false = INACTIVE, null = ALL)
     * @return map associating each citizen user UUID to their corresponding list of properties
     */
    public Map<String, List<UserProperty>> findPropertiesByUserUuids(List<String> userUuids, Boolean active) {
        if (userUuids == null || userUuids.isEmpty()) {
            return Collections.emptyMap();
        }
        try {
            Map<String, Object> params = Collections.singletonMap("user_uuids", userUuids);
            String sql = queryBuilder.buildPropertiesByUserUuidsQuery(active);
            List<UserProperty> properties = namedParameterJdbcTemplate.query(sql, params, (rs, rowNum) -> mapRowToUserProperty(rs));
            if (properties == null || properties.isEmpty()) {
                return Collections.emptyMap();
            }

            List<String> propertyIds = properties.stream().map(UserProperty::getId).toList();
            Map<String, List<PropertyOwner>> ownersByProperty = fetchPropertyOwners(propertyIds);

            for (UserProperty prop : properties) {
                if (ownersByProperty.containsKey(prop.getId())) {
                    prop.setOwners(ownersByProperty.get(prop.getId()));
                }
            }

            Map<String, List<UserProperty>> result = new HashMap<>();
            for (UserProperty prop : properties) {
                if (prop != null && StringUtils.isNotBlank(prop.getUserUuid())) {
                    result.computeIfAbsent(prop.getUserUuid(), k -> new ArrayList<>()).add(prop);
                }
            }
            return result;
        } catch (Exception e) {
            log.error("[USER-PROP-REPO] Failed to batch lookup properties by user UUIDs: {}", e.getMessage(), e);
            return Collections.emptyMap();
        }
    }

    /**
     * Overloaded convenience method retrieving active property assets for a citizen user UUID.
     *
     * @param userUuid citizen user UUID
     * @return list of active {@link UserProperty} domain instances
     */
    public List<UserProperty> findPropertiesByUserUuid(String userUuid) {
        return findPropertiesByUserUuid(userUuid, Boolean.TRUE);
    }
}
