package org.upyog.family.persistence.repository;

import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.upyog.family.web.contract.UserDocument;
import org.upyog.family.domain.model.asset.UserVehicle;
import org.upyog.family.config.FamilyConfiguration;
import org.upyog.family.util.AssetConstants;
import org.upyog.family.util.KafkaProducer;
import org.upyog.family.persistence.builder.UserVehicleQueryBuilder;
import org.upyog.family.web.contract.asset.VehicleSearchCriteria;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

import java.sql.Date;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Repository performing transactional persistence for citizen vehicle declarations in
 * {@code ug_user_vehicle} and historical auditing in {@code ug_user_vehicle_audit}.
 *
 * @author UPYOG Team
 * @since 1.0.0
 */
@Repository
@Slf4j
public class UserVehicleRepository {

    private final NamedParameterJdbcTemplate namedParameterJdbcTemplate;
    private final ObjectMapper objectMapper;
    private final UserVehicleQueryBuilder queryBuilder;
    private final KafkaProducer kafkaProducer;
    private final FamilyConfiguration configuration;

    /**
     * Constructs a {@code UserVehicleRepository} for read-only tests without Kafka/configuration.
     */
    public UserVehicleRepository(NamedParameterJdbcTemplate namedParameterJdbcTemplate,
                                 ObjectMapper objectMapper,
                                 UserVehicleQueryBuilder queryBuilder) {
        this(namedParameterJdbcTemplate, objectMapper, queryBuilder, null, null);
    }

    /**
     * Constructs a {@code UserVehicleRepository} with JDBC query dependencies and Kafka persister producer.
     *
     * @param namedParameterJdbcTemplate named parameter JDBC operations template
     * @param objectMapper               Jackson JSON mapper for serialization
     * @param queryBuilder               SQL query builder for vehicle lookups
     * @param kafkaProducer              Kafka producer publishing vehicle persistence events
     * @param configuration              family configuration providing persister Kafka topic names
     */
    @Autowired
    public UserVehicleRepository(NamedParameterJdbcTemplate namedParameterJdbcTemplate,
                                 ObjectMapper objectMapper,
                                 UserVehicleQueryBuilder queryBuilder,
                                 @Autowired(required = false) KafkaProducer kafkaProducer,
                                 @Autowired(required = false) FamilyConfiguration configuration) {
        this.namedParameterJdbcTemplate = namedParameterJdbcTemplate;
        this.objectMapper = objectMapper;
        this.queryBuilder = queryBuilder;
        this.kafkaProducer = kafkaProducer;
        this.configuration = configuration;
    }

    /**
     * Publishes citizen vehicle declaration and audit metadata to Kafka topic {@code save-ug-user-vehicle}
     * for asynchronous atomic persistence via {@code egov-persister}.
     * Enforces natural key deduplication on vehicle registration number and foreign record ownership boundary.
     *
     * @param vehicle vehicle declaration entity
     */
    public void saveVehicle(UserVehicle vehicle) {
        // Natural key deduplication: if id is blank, lookup existing active vehicle by (user_uuid, vehicle_number)
        if (StringUtils.isBlank(vehicle.getId())) {
            if (StringUtils.isNotBlank(vehicle.getVehicleNumber())) {
                String existingId = findVehicleIdByUserAndNumber(vehicle.getUserUuid(), vehicle.getVehicleNumber());
                if (existingId != null) {
                    vehicle.setId(existingId);
                }
            }
            if (StringUtils.isBlank(vehicle.getId())) {
                vehicle.setId(UUID.randomUUID().toString());
            }
        } else {
            // Ownership boundary check: verify client-supplied id does not belong to another citizen
            String existingOwner = findUserUuidByVehicleId(vehicle.getId());
            if (existingOwner != null && !existingOwner.equals(vehicle.getUserUuid())) {
                log.warn("[USER-VEHICLE-REPO] Blocked attempt to overwrite foreign vehicle ID {} owned by {} with data for {}",
                        vehicle.getId(), existingOwner, vehicle.getUserUuid());
                vehicle.setId(UUID.randomUUID().toString());
            }
        }
        long now = System.currentTimeMillis();
        if (vehicle.getCreatedTime() == null) {
            vehicle.setCreatedTime(now);
        }
        vehicle.setLastModifiedTime(now);
        if (StringUtils.isBlank(vehicle.getStatus())) {
            vehicle.setStatus(AssetConstants.STATUS_ACTIVE_UPPERCASE);
        }
        if (vehicle.getIsVerified() == null) {
            vehicle.setIsVerified(false);
        }

        // Normalize purchaseDate to ISO yyyy-MM-dd string so persister CAST(::date) handles all input formats
        Date parsedDate = parsePurchaseDate(vehicle.getPurchaseDate());
        vehicle.setPurchaseDate(parsedDate != null ? parsedDate.toString() : null);

        Map<String, Object> payload = new HashMap<>();
        payload.put("auditId", UUID.randomUUID().toString());
        payload.put("Vehicle", vehicle);

        String topic = (configuration != null && StringUtils.isNotBlank(configuration.getSaveAssetVehicleTopic()))
                ? configuration.getSaveAssetVehicleTopic()
                : "save-ug-user-vehicle";
        if (kafkaProducer != null) {
            kafkaProducer.push(topic, payload);
        }
        log.info("[USER-VEHICLE-REPO] Queued vehicle id: {} for user: {} to Kafka topic: {}",
                vehicle.getId(), vehicle.getUserUuid(), topic);
    }

    /**
     * Parses a flexible vehicle purchase date string (epoch timestamp, ISO yyyy-MM-dd, or dd-MM-yyyy) into a SQL Date.
     *
     * @param dateStr input date string
     * @return parsed {@link Date} object or null if input is empty or cannot be parsed
     */
    private Date parsePurchaseDate(String dateStr) {
        if (StringUtils.isBlank(dateStr)) return null;
        try {
            if (dateStr.matches("^\\d+$")) {
                long epoch = Long.parseLong(dateStr);
                return new Date(epoch);
            }
            if (dateStr.matches("^\\d{4}-\\d{2}-\\d{2}$")) {
                return Date.valueOf(dateStr);
            }
            SimpleDateFormat sdf = new SimpleDateFormat("dd-MM-yyyy");
            return new Date(sdf.parse(dateStr).getTime());
        } catch (Exception e) {
            log.warn("[USER-VEHICLE-REPO] Unable to parse purchase date '{}': {}", dateStr, e.getMessage());
            return null;
        }
    }

    /**
     * Serializes an arbitrary object to a JSON string representation for JSONB column storage.
     *
     * @param obj object to serialize
     * @return JSON string or null if object is null or serialization fails
     */
    private String serializeJson(Object obj) {
        if (obj == null) return null;
        try {
            return objectMapper.writeValueAsString(obj);
        } catch (Exception e) {
            log.warn("[USER-VEHICLE-REPO] Failed to serialize additionalDetails: {}", e.getMessage());
            return null;
        }
    }

    /**
     * Looks up existing active vehicle ID by citizen user UUID and vehicle registration number.
     *
     * @param userUuid citizen user UUID
     * @param vehicleNumber registration plate number
     * @return existing vehicle record ID or null
     */
    public String findVehicleIdByUserAndNumber(String userUuid, String vehicleNumber) {
        if (StringUtils.isBlank(userUuid) || StringUtils.isBlank(vehicleNumber)) {
            return null;
        }
        try {
            Map<String, Object> params = new HashMap<>();
            params.put("user_uuid", userUuid);
            params.put("vehicle_number", vehicleNumber.trim());
            List<String> list = namedParameterJdbcTemplate.query(
                    UserVehicleQueryBuilder.SELECT_ACTIVE_VEHICLE_ID_BY_USER_AND_NUMBER_SQL,
                    params,
                    (rs, rowNum) -> rs.getString("id")
            );
            return (list != null && !list.isEmpty()) ? list.get(0) : null;
        } catch (Exception e) {
            log.debug("[USER-VEHICLE-REPO] Failed to lookup existing vehicle by number: {}", e.getMessage());
            return null;
        }
    }

    /**
     * Looks up the citizen {@code userUuid} who actively owns the vehicle with the specified registration plate number.
     * Prevents a vehicle actively registered to one citizen from being registered to another.
     *
     * @param vehicleNumber registration plate number (e.g. DL01AB1234)
     * @return citizen userUuid owning the active vehicle, or null if unassigned
     */
    public String findActiveOwnerByVehicleNumber(String vehicleNumber) {
        if (StringUtils.isBlank(vehicleNumber)) {
            return null;
        }
        try {
            Map<String, Object> params = Collections.singletonMap("vehicle_number", vehicleNumber.trim());
            List<String> list = namedParameterJdbcTemplate.query(
                    UserVehicleQueryBuilder.SELECT_ACTIVE_VEHICLE_OWNER_BY_NUMBER_SQL,
                    params,
                    (rs, rowNum) -> rs.getString("user_uuid")
            );
            return (list != null && !list.isEmpty()) ? list.get(0) : null;
        } catch (Exception e) {
            log.debug("[USER-VEHICLE-REPO] Failed to lookup active vehicle owner by number: {}", e.getMessage());
            return null;
        }
    }

    /**
     * Looks up user_uuid of existing vehicle record by primary key ID.
     *
     * @param vehicleId vehicle primary key ID
     * @return userUuid owning the vehicle or null
     */
    public String findUserUuidByVehicleId(String vehicleId) {
        if (StringUtils.isBlank(vehicleId)) {
            return null;
        }
        try {
            Map<String, Object> params = Collections.singletonMap("id", vehicleId);
            List<String> list = namedParameterJdbcTemplate.query(
                    UserVehicleQueryBuilder.SELECT_VEHICLE_USER_UUID_BY_ID_SQL,
                    params,
                    (rs, rowNum) -> rs.getString("user_uuid")
            );
            return (list != null && !list.isEmpty()) ? list.get(0) : null;
        } catch (Exception e) {
            log.debug("[USER-VEHICLE-REPO] Failed to lookup vehicle owner userUuid: {}", e.getMessage());
            return null;
        }
    }

    /**
     * Retrieves a single citizen vehicle record by primary key identifier.
     * Hydrates child Registration Certificate (RC) verification document if present.
     *
     * @param id vehicle record primary key identifier
     * @return matched {@link UserVehicle} entity or null if not found
     */
    public UserVehicle findVehicleById(String id) {
        if (StringUtils.isBlank(id)) {
            return null;
        }
        try {
            Map<String, Object> params = Collections.singletonMap("id", id.trim());
            List<UserVehicle> list = namedParameterJdbcTemplate.query(
                    UserVehicleQueryBuilder.SELECT_VEHICLE_BY_ID_SQL,
                    params,
                    (rs, rowNum) -> mapRowToUserVehicle(rs)
            );
            return (list != null && !list.isEmpty()) ? list.get(0) : null;
        } catch (Exception e) {
            log.error("[USER-VEHICLE-REPO] Failed to lookup vehicle by ID {}: {}", id, e.getMessage());
            return null;
        }
    }

    /**
     * Executes a dynamic search for citizen vehicle declarations based on criteria filters.
     *
     * @param criteria search criteria filters
     * @return list of matched {@link UserVehicle} entities
     */
    public List<UserVehicle> searchVehicles(VehicleSearchCriteria criteria) {
        try {
            Map<String, Object> params = new HashMap<>();
            String sql = queryBuilder.buildSearchQuery(criteria, params);
            return namedParameterJdbcTemplate.query(sql, params, (rs, rowNum) -> mapRowToUserVehicle(rs));
        } catch (Exception e) {
            log.error("[USER-VEHICLE-REPO] Failed to search vehicles with criteria {}: {}", criteria, e.getMessage());
            return Collections.emptyList();
        }
    }

    /**
     * Retrieves declared citizen vehicle records for the specified citizen user UUID.
     * Hydrates child Registration Certificate (RC) verification documents.
     *
     * @param userUuid citizen user UUID
     * @param active   optional status filter (true = ACTIVE, false = INACTIVE, null = ALL)
     * @return list of matching {@link UserVehicle} domain instances
     */
    public List<UserVehicle> findVehiclesByUserUuid(String userUuid, Boolean active) {
        if (StringUtils.isBlank(userUuid)) {
            return Collections.emptyList();
        }
        try {
            Map<String, Object> params = Collections.singletonMap("user_uuid", userUuid.trim());
            String sql = queryBuilder.buildVehiclesByUserQuery(active);
            return namedParameterJdbcTemplate.query(sql, params, (rs, rowNum) -> mapRowToUserVehicle(rs));
        } catch (Exception e) {
            log.error("[USER-VEHICLE-REPO] Failed to lookup vehicles by user UUID {}: {}", userUuid, e.getMessage());
            return Collections.emptyList();
        }
    }

    /**
     * Batch retrieves citizen vehicle ownership declarations for multiple user UUIDs in a single query.
     * Prevents N+1 query overhead during bulk citizen profile searches.
     *
     * @param userUuids collection of citizen user UUIDs
     * @param active    optional status filter (true = ACTIVE, false = INACTIVE, null = ALL)
     * @return map associating each citizen user UUID to their corresponding list of vehicle declarations
     */
    public Map<String, List<UserVehicle>> findVehiclesByUserUuids(List<String> userUuids, Boolean active) {
        if (userUuids == null || userUuids.isEmpty()) {
            return Collections.emptyMap();
        }
        try {
            Map<String, Object> params = Collections.singletonMap("user_uuids", userUuids);
            String sql = queryBuilder.buildVehiclesByUserUuidsQuery(active);
            List<UserVehicle> vehicles = namedParameterJdbcTemplate.query(sql, params, (rs, rowNum) -> mapRowToUserVehicle(rs));
            Map<String, List<UserVehicle>> result = new HashMap<>();
            if (vehicles != null) {
                for (UserVehicle v : vehicles) {
                    if (v != null && StringUtils.isNotBlank(v.getUserUuid())) {
                        result.computeIfAbsent(v.getUserUuid(), k -> new ArrayList<>()).add(v);
                    }
                }
            }
            return result;
        } catch (Exception e) {
            log.error("[USER-VEHICLE-REPO] Failed to batch lookup vehicles by user UUIDs: {}", e.getMessage(), e);
            return Collections.emptyMap();
        }
    }

    /**
     * Overloaded convenience method retrieving active vehicle declarations for a citizen user UUID.
     *
     * @param userUuid citizen user UUID
     * @return list of active {@link UserVehicle} domain instances
     */
    public List<UserVehicle> findVehiclesByUserUuid(String userUuid) {
        return findVehiclesByUserUuid(userUuid, Boolean.TRUE);
    }

    /**
     * Maps a JDBC {@link ResultSet} row to a fully populated {@link UserVehicle} domain entity.
     *
     * @param rs JDBC result set positioned at current row
     * @return populated {@link UserVehicle} instance
     * @throws SQLException if a database access error occurs
     */
    private UserVehicle mapRowToUserVehicle(ResultSet rs) throws SQLException {
        String rcDocId = rs.getString("v_rc_doc_id");
        UserDocument rcDoc = StringUtils.isNotBlank(rcDocId)
                ? UserDocument.builder().id(rcDocId).build()
                : null;

        Object additionalDetails = null;
        String jsonStr = rs.getString("v_additional_details");
        if (StringUtils.isNotBlank(jsonStr)) {
            try {
                additionalDetails = objectMapper.readValue(jsonStr, Object.class);
            } catch (Exception e) {
                log.debug("[USER-VEHICLE-REPO] Unable to deserialize additional_details: {}", e.getMessage());
            }
        }

        Date pDate = rs.getDate("v_purchase_date");
        String purchaseDateStr = pDate != null ? pDate.toString() : null;

        return UserVehicle.builder()
                .id(rs.getString("v_id"))
                .userUuid(rs.getString("v_user_uuid"))
                .tenantId(rs.getString("v_tenant_id"))
                .vehicleNumber(rs.getString("v_vehicle_number"))
                .purchaseDate(purchaseDateStr)
                .isVerified(rs.getObject("v_is_verified") != null ? rs.getBoolean("v_is_verified") : null)
                .validationSource(rs.getString("v_validation_source"))
                .rcDocId(rs.getString("v_rc_doc_id"))
                .rcDocument(rcDoc)
                .vehicleType(rs.getString("v_vehicle_type"))
                .makerModel(rs.getString("v_maker_model"))
                .fuelType(rs.getString("v_fuel_type"))
                .category(rs.getString("v_category"))
                .status(rs.getString("v_status"))
                .additionalDetails(additionalDetails)
                .createdBy(rs.getString("v_created_by"))
                .createdTime(rs.getLong("v_created_time"))
                .lastModifiedBy(rs.getString("v_last_modified_by"))
                .lastModifiedTime(rs.getObject("v_last_modified_time") != null ? rs.getLong("v_last_modified_time") : null)
                .build();
    }
}
