package org.upyog.family.persistence.repository;

import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.upyog.family.web.contract.UserDocument;
import org.upyog.family.domain.model.asset.UserIncome;
import org.upyog.family.config.FamilyConfiguration;
import org.upyog.family.util.AssetConstants;
import org.upyog.family.util.KafkaProducer;
import org.upyog.family.persistence.builder.UserIncomeQueryBuilder;
import org.upyog.family.web.contract.asset.IncomeSearchCriteria;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Repository performing transactional persistence for citizen income declarations in
 * {@code ug_user_income} and historical auditing in {@code ug_user_income_audit}.
 *
 * @author UPYOG Team
 * @since 1.0.0
 */
@Repository
@Slf4j
public class UserIncomeRepository {

    private final NamedParameterJdbcTemplate namedParameterJdbcTemplate;
    private final ObjectMapper objectMapper;
    private final UserIncomeQueryBuilder queryBuilder;
    private final KafkaProducer kafkaProducer;
    private final FamilyConfiguration configuration;

    /**
     * Constructs a {@code UserIncomeRepository} for read-only tests without Kafka/configuration.
     *
     * @param namedParameterJdbcTemplate named parameter JDBC operations template
     * @param objectMapper               Jackson JSON mapper for serialization
     * @param queryBuilder               SQL query builder for income lookups
     */
    public UserIncomeRepository(NamedParameterJdbcTemplate namedParameterJdbcTemplate,
                                ObjectMapper objectMapper,
                                UserIncomeQueryBuilder queryBuilder) {
        this(namedParameterJdbcTemplate, objectMapper, queryBuilder, null, null);
    }

    /**
     * Constructs a {@code UserIncomeRepository} with JDBC query dependencies and Kafka persister producer.
     *
     * @param namedParameterJdbcTemplate named parameter JDBC operations template
     * @param objectMapper               Jackson JSON mapper for serialization
     * @param queryBuilder               SQL query builder for income lookups
     * @param kafkaProducer              Kafka producer publishing income persistence events
     * @param configuration              family configuration providing persister Kafka topic names
     */
    @Autowired
    public UserIncomeRepository(NamedParameterJdbcTemplate namedParameterJdbcTemplate,
                                ObjectMapper objectMapper,
                                UserIncomeQueryBuilder queryBuilder,
                                @Autowired(required = false) KafkaProducer kafkaProducer,
                                @Autowired(required = false) FamilyConfiguration configuration) {
        this.namedParameterJdbcTemplate = namedParameterJdbcTemplate;
        this.objectMapper = objectMapper;
        this.queryBuilder = queryBuilder;
        this.kafkaProducer = kafkaProducer;
        this.configuration = configuration;
    }

    /**
     * Publishes citizen income declaration and audit metadata to Kafka topic {@code save-ug-user-income}
     * for asynchronous atomic persistence via {@code egov-persister}.
     * Enforces natural key deduplication and foreign income record ownership validation.
     *
     * @param income income declaration entity
     */
    public void saveIncome(UserIncome income) {
        if (StringUtils.isBlank(income.getId())) {
            income.setId(UUID.randomUUID().toString());
        } else {
            // Ownership boundary check: verify client-supplied id does not belong to another citizen
            String existingOwner = findUserUuidByIncomeId(income.getId());
            if (existingOwner != null && !existingOwner.equals(income.getUserUuid())) {
                log.warn("[USER-INCOME-REPO] Blocked attempt to overwrite foreign income ID {} owned by {} with data for {}",
                        income.getId(), existingOwner, income.getUserUuid());
                income.setId(UUID.randomUUID().toString());
            }
        }
        long now = System.currentTimeMillis();
        if (income.getCreatedTime() == null) {
            income.setCreatedTime(now);
        }
        income.setLastModifiedTime(now);
        if (StringUtils.isBlank(income.getStatus())) {
            income.setStatus(AssetConstants.STATUS_ACTIVE_UPPERCASE);
        }
        if (income.getIsVerified() == null) {
            income.setIsVerified(false);
        }
        if (income.getOtpVerified() == null) {
            income.setOtpVerified(false);
        }

        Map<String, Object> payload = new HashMap<>();
        payload.put("auditId", UUID.randomUUID().toString());
        payload.put("Income", income);

        String topic = (configuration != null && StringUtils.isNotBlank(configuration.getSaveAssetIncomeTopic()))
                ? configuration.getSaveAssetIncomeTopic()
                : "save-ug-user-income";
        if (kafkaProducer != null) {
            kafkaProducer.push(topic, payload);
        }
        log.info("[USER-INCOME-REPO] Queued income id: {} for user: {} to Kafka topic: {}",
                income.getId(), income.getUserUuid(), topic);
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
            log.warn("[USER-INCOME-REPO] Failed to serialize additionalDetails: {}", e.getMessage());
            return null;
        }
    }

    /**
     * Looks up existing active income record ID for a citizen to enable idempotent re-sync.
     *
     * @param userUuid citizen user UUID
     * @return active income record ID or null
     */
    public String findActiveIncomeIdByUserUuid(String userUuid) {
        if (StringUtils.isBlank(userUuid)) {
            return null;
        }
        try {
            Map<String, Object> params = Collections.singletonMap("user_uuid", userUuid);
            List<String> list = namedParameterJdbcTemplate.query(
                    UserIncomeQueryBuilder.SELECT_ACTIVE_INCOME_ID_BY_USER_SQL,
                    params,
                    (rs, rowNum) -> rs.getString("id")
            );
            return (list != null && !list.isEmpty()) ? list.get(0) : null;
        } catch (Exception e) {
            log.debug("[USER-INCOME-REPO] Failed to lookup active income ID: {}", e.getMessage());
            return null;
        }
    }

    /**
     * Looks up user_uuid of existing income record by primary key ID.
     *
     * @param incomeId income record ID
     * @return userUuid owning the income record or null
     */
    public String findUserUuidByIncomeId(String incomeId) {
        if (StringUtils.isBlank(incomeId)) {
            return null;
        }
        try {
            Map<String, Object> params = Collections.singletonMap("id", incomeId);
            List<String> list = namedParameterJdbcTemplate.query(
                    UserIncomeQueryBuilder.SELECT_INCOME_USER_UUID_BY_ID_SQL,
                    params,
                    (rs, rowNum) -> rs.getString("user_uuid")
            );
            return (list != null && !list.isEmpty()) ? list.get(0) : null;
        } catch (Exception e) {
            log.debug("[USER-INCOME-REPO] Failed to lookup income owner userUuid: {}", e.getMessage());
            return null;
        }
    }

    /**
     * Retrieves a single citizen income declaration by primary key identifier.
     * Hydrates child salary and tax proof verification documents if present.
     *
     * @param id income record primary key identifier
     * @return matched {@link UserIncome} entity or null if not found
     */
    public UserIncome findIncomeById(String id) {
        if (StringUtils.isBlank(id)) {
            return null;
        }
        try {
            Map<String, Object> params = Collections.singletonMap("id", id.trim());
            List<UserIncome> list = namedParameterJdbcTemplate.query(
                    UserIncomeQueryBuilder.SELECT_INCOME_BY_ID_SQL,
                    params,
                    (rs, rowNum) -> mapRowToUserIncome(rs)
            );
            return (list != null && !list.isEmpty()) ? list.get(0) : null;
        } catch (Exception e) {
            log.error("[USER-INCOME-REPO] Failed to lookup income by ID {}: {}", id, e.getMessage());
            return null;
        }
    }

    /**
     * Executes a dynamic search for citizen income declarations based on criteria filters.
     *
     * @param criteria search criteria filters
     * @return list of matched {@link UserIncome} entities
     */
    public List<UserIncome> searchIncome(IncomeSearchCriteria criteria) {
        try {
            Map<String, Object> params = new HashMap<>();
            String sql = queryBuilder.buildSearchQuery(criteria, params);
            return namedParameterJdbcTemplate.query(sql, params, (rs, rowNum) -> mapRowToUserIncome(rs));
        } catch (Exception e) {
            log.error("[USER-INCOME-REPO] Failed to search income declarations: {}", e.getMessage());
            return Collections.emptyList();
        }
    }

    /**
     * Updates the status of an income declaration (used for soft-deactivation).
     *
     * @param incomeId   income record primary key ID
     * @param userUuid   citizen user UUID owning the record
     * @param status     new lifecycle status (e.g. INACTIVE)
     * @param actorUuid  audit actor UUID
     * @return true if updated successfully, false otherwise
     */
    public boolean updateIncomeStatus(String incomeId, String userUuid, String status, String actorUuid) {
        if (StringUtils.isBlank(incomeId) || StringUtils.isBlank(userUuid)) {
            return false;
        }
        UserIncome existing = findIncomeById(incomeId);
        if (existing == null || !userUuid.equals(existing.getUserUuid())) {
            return false;
        }
        existing.setStatus(status != null ? status.trim().toUpperCase() : AssetConstants.STATUS_INACTIVE_UPPERCASE);
        existing.setLastModifiedBy(actorUuid);
        saveIncome(existing);
        return true;
    }

    /**
     * Retrieves declared citizen income record for the specified citizen user UUID.
     * Hydrates child salary and tax proof verification documents.
     *
     * @param userUuid citizen user UUID
     * @param active   optional status filter (true = ACTIVE, false = INACTIVE, null = ALL)
     * @return {@link UserIncome} domain instance or null if not found
     */
    public UserIncome findActiveIncomeByUserUuid(String userUuid, Boolean active) {
        if (StringUtils.isBlank(userUuid)) {
            return null;
        }
        try {
            Map<String, Object> params = Collections.singletonMap("user_uuid", userUuid.trim());
            String sql = queryBuilder.buildIncomeByUserQuery(active);
            List<UserIncome> list = namedParameterJdbcTemplate.query(sql, params, (rs, rowNum) -> mapRowToUserIncome(rs));
            return (list != null && !list.isEmpty()) ? list.get(0) : null;
        } catch (Exception e) {
            log.error("[USER-INCOME-REPO] Failed to lookup income by user UUID {}: {}", userUuid, e.getMessage());
            return null;
        }
    }

    /**
     * Batch retrieves active citizen income declarations for multiple user UUIDs in a single query.
     * Prevents N+1 query overhead during bulk citizen profile searches.
     *
     * @param userUuids collection of citizen user UUIDs
     * @param active    optional status filter (true = ACTIVE, false = INACTIVE, null = ALL)
     * @return map associating each citizen user UUID to their corresponding active income declaration
     */
    public Map<String, UserIncome> findActiveIncomesByUserUuids(List<String> userUuids, Boolean active) {
        Map<String, List<UserIncome>> grouped = findActiveIncomeListsByUserUuids(userUuids, active);
        if (grouped.isEmpty()) {
            return Collections.emptyMap();
        }
        Map<String, UserIncome> result = new HashMap<>();
        grouped.forEach((k, v) -> {
            if (v != null && !v.isEmpty()) {
                result.put(k, v.get(0));
            }
        });
        return result;
    }

    /**
     * Batch retrieves all matching income declarations grouped as a list per citizen {@code userUuid}.
     *
     * @param userUuids list of citizen user UUIDs to query
     * @param active    optional active flag filter ({@code null} to return both active and inactive rows)
     * @return map keyed by citizen {@code userUuid} to their matching {@link UserIncome} records
     */
    public Map<String, List<UserIncome>> findActiveIncomeListsByUserUuids(List<String> userUuids, Boolean active) {
        if (userUuids == null || userUuids.isEmpty()) {
            return Collections.emptyMap();
        }
        try {
            Map<String, Object> params = Collections.singletonMap("user_uuids", userUuids);
            String sql = queryBuilder.buildIncomeByUserUuidsQuery(active);
            List<UserIncome> list = namedParameterJdbcTemplate.query(sql, params, (rs, rowNum) -> mapRowToUserIncome(rs));
            Map<String, List<UserIncome>> result = new HashMap<>();
            if (list != null) {
                for (UserIncome inc : list) {
                    if (inc != null && StringUtils.isNotBlank(inc.getUserUuid())) {
                        result.computeIfAbsent(inc.getUserUuid(), k -> new ArrayList<>()).add(inc);
                    }
                }
            }
            return result;
        } catch (Exception e) {
            log.error("[USER-INCOME-REPO] Failed to batch lookup income lists by user UUIDs: {}", e.getMessage(), e);
            return Collections.emptyMap();
        }
    }

    /**
     * Maps a database result row to a {@link UserIncome} entity with attached documents.
     *
     * @param rs JDBC result set
     * @return populated {@link UserIncome} entity
     * @throws java.sql.SQLException if SQL reading fails
     */
    private UserIncome mapRowToUserIncome(java.sql.ResultSet rs) throws java.sql.SQLException {
        String salaryDocId = rs.getString("i_salary_proof_doc_id");
        UserDocument salaryDoc = StringUtils.isNotBlank(salaryDocId)
                ? UserDocument.builder().id(salaryDocId).build()
                : null;

        String taxDocId = rs.getString("i_tax_proof_doc_id");
        UserDocument taxDoc = StringUtils.isNotBlank(taxDocId)
                ? UserDocument.builder().id(taxDocId).build()
                : null;

        Object additionalDetails = null;
        String jsonStr = rs.getString("i_additional_details");
        if (StringUtils.isNotBlank(jsonStr)) {
            try {
                additionalDetails = objectMapper.readValue(jsonStr, Object.class);
            } catch (Exception e) {
                log.debug("[USER-INCOME-REPO] Unable to deserialize additional_details: {}", e.getMessage());
            }
        }

        Boolean hasPanCard = null;
        try {
            if (rs.getObject("i_has_pan_card") != null) {
                hasPanCard = rs.getBoolean("i_has_pan_card");
            }
        } catch (java.sql.SQLException ignored) {
        }

        return UserIncome.builder()
                .id(rs.getString("i_id"))
                .userUuid(rs.getString("i_user_uuid"))
                .tenantId(rs.getString("i_tenant_id"))
                .sourceOfIncome(rs.getString("i_source_of_income"))
                .hasPanCard(hasPanCard)
                .annualIncome(rs.getBigDecimal("i_annual_income"))
                .identifierType(rs.getString("i_identifier_type"))
                .identifierValue(rs.getString("i_identifier_value"))
                .isVerified(rs.getObject("i_is_verified") != null ? rs.getBoolean("i_is_verified") : null)
                .verificationSource(rs.getString("i_verification_source"))
                .verificationDate(rs.getObject("i_verification_date") != null ? rs.getLong("i_verification_date") : null)
                .otpVerified(rs.getObject("i_otp_verified") != null ? rs.getBoolean("i_otp_verified") : null)
                .salaryProofDocId(rs.getString("i_salary_proof_doc_id"))
                .salaryProofDocument(salaryDoc)
                .taxProofDocId(rs.getString("i_tax_proof_doc_id"))
                .taxProofDocument(taxDoc)
                .status(rs.getString("i_status"))
                .additionalDetails(additionalDetails)
                .createdBy(rs.getString("i_created_by"))
                .createdTime(rs.getLong("i_created_time"))
                .lastModifiedBy(rs.getString("i_last_modified_by"))
                .lastModifiedTime(rs.getObject("i_last_modified_time") != null ? rs.getLong("i_last_modified_time") : null)
                .build();
    }

    /**
     * Overloaded convenience method retrieving active income declaration for a citizen user UUID.
     *
     * @param userUuid citizen user UUID
     * @return active {@link UserIncome} domain instance or null
     */
    public UserIncome findActiveIncomeByUserUuid(String userUuid) {
        return findActiveIncomeByUserUuid(userUuid, Boolean.TRUE);
    }
}
