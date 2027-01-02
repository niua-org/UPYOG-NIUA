package org.upyog.family.persistence.builder;

import org.apache.commons.lang3.StringUtils;
import org.egov.tracer.model.CustomException;
import org.upyog.family.config.FamilyConfiguration;
import org.upyog.family.util.AssetConstants;
import org.upyog.family.web.contract.asset.RuralPropertySearchCriteria;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.util.Map;

/**
 * SQL Query Builder component generating persistence queries for citizen property declarations across
 * 3NF tables: {@code ug_user_property}, {@code ug_user_urban_property},
 * {@code ug_user_rural_property}, {@code ug_user_property_owner}, and their historical audit tables.
 * Follows the standard UPYOG QueryBuilder architectural pattern.
 *
 * @author UPYOG Team
 * @since 1.0.0
 */
@Component
public class UserPropertyQueryBuilder {

    private static final String AND_P_STATUS_ACTIVE = " AND p.status = 'ACTIVE'";
    private static final String ORDER_BY_P_CREATED_TIME_DESC = " ORDER BY p.created_time DESC";

    public static final String SELECT_PROPERTY_OWNER_ID_BY_PROPERTY_AND_USER_SQL =
            "SELECT id FROM ug_user_property_owner " +
            "WHERE property_id = :property_id AND user_uuid = :user_uuid AND active = true LIMIT 1";

    public static final String SELECT_PROPERTY_USER_UUID_BY_ID_SQL =
            "SELECT user_uuid FROM ug_user_property WHERE id = :id";

    public static final String SELECT_URBAN_PROPERTY_RECORD_ID_SQL =
            "SELECT p.id FROM ug_user_property p JOIN ug_user_urban_property u ON p.id = u.property_record_id " +
            "WHERE p.user_uuid = :user_uuid AND u.upyog_property_id = :upyog_property_id AND p.status = 'ACTIVE' LIMIT 1";

    /**
     * SQL query looking up active citizen profile linkages across {@code ug_user_property} and {@code ug_user_urban_property}
     * for a specific municipal assessment identifier and tenant.
     */
    public static final String SELECT_LINKED_USERS_BY_UPYOG_PROPERTY_ID_SQL =
            "SELECT p.user_uuid, p.id AS property_record_id, p.ownership_type " +
            "FROM ug_user_property p " +
            "JOIN ug_user_urban_property up ON p.id = up.property_record_id " +
            "WHERE up.tenant_id = :tenant_id " +
            "  AND up.upyog_property_id = :upyog_property_id " +
            "  AND UPPER(p.status) = 'ACTIVE'";

    public static final String SELECT_RURAL_PROPERTY_RECORD_ID_SQL =
            "SELECT p.id FROM ug_user_property p JOIN ug_user_rural_property r ON p.id = r.property_record_id " +
            "WHERE p.user_uuid = :user_uuid AND r.survey_number = :survey_number AND p.status = 'ACTIVE' LIMIT 1";

    public static final String SELECT_RURAL_PROPERTY_RECORD_ID_BY_PROPERTY_ID_SQL =
            "SELECT p.id FROM ug_user_property p JOIN ug_user_rural_property r ON p.id = r.property_record_id " +
            "WHERE p.user_uuid = :user_uuid AND r.property_id = :property_id AND p.status = 'ACTIVE' LIMIT 1";

    public static final String SELECT_RURAL_PROPERTY_BASE_SQL =
            "SELECT p.id as p_id, p.user_uuid as p_user_uuid, p.tenant_id as p_tenant_id, " +
            "p.locality_type as p_locality_type, p.ownership_type as p_ownership_type, " +
            "p.declaration_confirmed as p_declaration_confirmed, p.document_id as p_document_id, " +
            "p.status as p_status, p.additional_details as p_additional_details, " +
            "p.created_by as p_created_by, p.created_time as p_created_time, " +
            "p.last_modified_by as p_last_modified_by, p.last_modified_time as p_last_modified_time, " +
            "r.property_record_id as r_property_record_id, r.tenant_id as r_tenant_id, r.property_id as r_property_id, " +
            "r.gram_panchayat as r_gram_panchayat, r.village_name as r_village_name, " +
            "r.ward_number as r_ward_number, r.property_address as r_property_address, " +
            "r.property_type as r_property_type, r.property_usage as r_property_usage, " +
            "r.survey_number as r_survey_number, " +
            "r.created_by as r_created_by, r.created_time as r_created_time, " +
            "r.last_modified_by as r_last_modified_by, r.last_modified_time as r_last_modified_time " +
            "FROM ug_user_property p " +
            "JOIN ug_user_rural_property r ON p.id = r.property_record_id " +
            "WHERE p.locality_type = 'RURAL'";

    public static final String SELECT_PROPERTIES_BY_USER_BASE_SQL =
            "SELECT p.id as p_id, p.user_uuid as p_user_uuid, p.tenant_id as p_tenant_id, " +
            "p.locality_type as p_locality_type, p.ownership_type as p_ownership_type, " +
            "p.declaration_confirmed as p_declaration_confirmed, p.document_id as p_document_id, " +
            "p.status as p_status, p.additional_details as p_additional_details, " +
            "p.created_by as p_created_by, p.created_time as p_created_time, " +
            "p.last_modified_by as p_last_modified_by, p.last_modified_time as p_last_modified_time, " +
            "u.property_record_id as u_property_record_id, u.tenant_id as u_tenant_id, " +
            "u.upyog_property_id as u_upyog_property_id, u.property_tax_amount as u_property_tax_amount, " +
            "u.urban_address as u_urban_address, u.created_by as u_created_by, " +
            "u.created_time as u_created_time, u.last_modified_by as u_last_modified_by, " +
            "u.last_modified_time as u_last_modified_time, " +
            "r.property_record_id as r_property_record_id, r.tenant_id as r_tenant_id, r.property_id as r_property_id, " +
            "r.gram_panchayat as r_gram_panchayat, r.village_name as r_village_name, " +
            "r.ward_number as r_ward_number, r.property_address as r_property_address, " +
            "r.property_type as r_property_type, r.property_usage as r_property_usage, " +
            "r.survey_number as r_survey_number, r.created_by as r_created_by, " +
            "r.created_time as r_created_time, r.last_modified_by as r_last_modified_by, " +
            "r.last_modified_time as r_last_modified_time " +
            "FROM ug_user_property p " +
            "LEFT JOIN ug_user_urban_property u ON p.id = u.property_record_id " +
            "LEFT JOIN ug_user_rural_property r ON p.id = r.property_record_id " +
            "WHERE p.user_uuid = :user_uuid";

    public static final String SELECT_PROPERTY_OWNERS_BY_PROPERTY_IDS_SQL =
            "SELECT id, property_id, tenant_id, owner_type, user_uuid, active, additional_details, " +
            "created_by, created_time, last_modified_by, last_modified_time " +
            "FROM ug_user_property_owner WHERE property_id IN (:property_ids) AND active = true";

    public static final String UPDATE_PROPERTY_STATUS_SQL =
            "UPDATE ug_user_property SET status = :status, last_modified_by = :last_modified_by, " +
            "last_modified_time = :last_modified_time WHERE id = :id AND user_uuid = :user_uuid";

    public static final String DEACTIVATE_PROPERTY_OWNERS_SQL =
            "UPDATE ug_user_property_owner SET active = false, last_modified_by = :last_modified_by, " +
            "last_modified_time = :last_modified_time WHERE property_id = :property_id";

    private final FamilyConfiguration familyConfiguration;

    /**
     * Constructs a {@code UserPropertyQueryBuilder} with optional application configuration for pagination.
     *
     * @param familyConfiguration application configuration
     */
    @Autowired
    public UserPropertyQueryBuilder(@Autowired(required = false) FamilyConfiguration familyConfiguration) {
        this.familyConfiguration = familyConfiguration;
    }

    /**
     * Default constructor for backward compatibility and unit tests.
     */
    public UserPropertyQueryBuilder() {
        this(null);
    }

    public int getDefaultSearchLimit() {
        if (familyConfiguration == null || familyConfiguration.getAssetSearchDefaultLimit() == null) {
            throw new CustomException(AssetConstants.ERROR_INVALID_REQUEST,
                    "egov.asset.search.default.limit is not configured");
        }
        return familyConfiguration.getAssetSearchDefaultLimit();
    }

    public int getMaxSearchLimit() {
        if (familyConfiguration == null || familyConfiguration.getAssetSearchMaxLimit() == null) {
            throw new CustomException(AssetConstants.ERROR_INVALID_REQUEST,
                    "egov.asset.search.max.limit is not configured");
        }
        return familyConfiguration.getAssetSearchMaxLimit();
    }

    public int getDefaultSearchOffset() {
        if (familyConfiguration == null || familyConfiguration.getAssetSearchDefaultOffset() == null) {
            throw new CustomException(AssetConstants.ERROR_INVALID_REQUEST,
                    "egov.asset.search.default.offset is not configured");
        }
        return familyConfiguration.getAssetSearchDefaultOffset();
    }

    /**
     * Builds dynamic parameterized SQL query for querying rural properties.
     *
     * @param criteria search filter criteria
     * @param params   parameter map to populate with named bind variables
     * @return fully constructed SQL query string
     */
    public String buildRuralPropertySearchQuery(RuralPropertySearchCriteria criteria, Map<String, Object> params) {
        StringBuilder query = new StringBuilder(SELECT_RURAL_PROPERTY_BASE_SQL);

        appendRuralSearchFilters(query, params, criteria);
        query.append(ORDER_BY_P_CREATED_TIME_DESC);
        appendRuralLimitOffset(query, params, criteria);
        return query.toString();
    }

    private void appendRuralSearchFilters(StringBuilder query, Map<String, Object> params,
                                          RuralPropertySearchCriteria criteria) {
        if (criteria == null) {
            query.append(AND_P_STATUS_ACTIVE);
            return;
        }
        appendRuralEquals(query, params, " AND p.user_uuid = :user_uuid", "user_uuid", criteria.getUserUuid());
        if (criteria.getUserUuids() != null && !criteria.getUserUuids().isEmpty()) {
            query.append(" AND p.user_uuid IN (:user_uuids)");
            params.put("user_uuids", criteria.getUserUuids());
        }
        appendRuralEquals(query, params, " AND (p.id = :property_id OR r.property_id = :property_id)",
                "property_id", criteria.getPropertyId());
        if (criteria.getPropertyIds() != null && !criteria.getPropertyIds().isEmpty()) {
            query.append(" AND (p.id IN (:property_ids) OR r.property_id IN (:property_ids))");
            params.put("property_ids", criteria.getPropertyIds());
        }
        appendRuralEquals(query, params, " AND p.tenant_id = :tenant_id", "tenant_id", criteria.getTenantId());
        appendRuralEquals(query, params, " AND LOWER(r.gram_panchayat) = LOWER(:gram_panchayat)",
                "gram_panchayat", criteria.getGramPanchayat());
        appendRuralEquals(query, params, " AND LOWER(r.village_name) = LOWER(:village_name)",
                "village_name", criteria.getVillageName());
        appendRuralEquals(query, params, " AND r.survey_number = :survey_number",
                "survey_number", criteria.getSurveyNumber());
        appendRuralStatusFilter(query, params, criteria);
    }

    private void appendRuralEquals(StringBuilder query, Map<String, Object> params, String sql, String param, String value) {
        if (StringUtils.isBlank(value)) {
            return;
        }
        query.append(sql);
        params.put(param, value.trim());
    }

    private void appendRuralStatusFilter(StringBuilder query, Map<String, Object> params,
                                         RuralPropertySearchCriteria criteria) {
        boolean allStatus = Boolean.TRUE.equals(criteria.getIncludeDeactivated())
                || AssetConstants.STATUS_ALL.equalsIgnoreCase(criteria.getStatus());
        if (allStatus) {
            return;
        }
        query.append(" AND p.status = :status");
        params.put("status", StringUtils.isNotBlank(criteria.getStatus())
                ? criteria.getStatus().trim().toUpperCase()
                : AssetConstants.STATUS_ACTIVE_UPPERCASE);
    }

    private void appendRuralLimitOffset(StringBuilder query, Map<String, Object> params,
                                        RuralPropertySearchCriteria criteria) {
        int limit = getDefaultSearchLimit();
        if (criteria != null && criteria.getLimit() != null && criteria.getLimit() > 0) {
            limit = Math.min(criteria.getLimit(), getMaxSearchLimit());
        }
        int offset = getDefaultSearchOffset();
        if (criteria != null && criteria.getOffset() != null && criteria.getOffset() >= 0) {
            offset = criteria.getOffset();
        }
        query.append(" LIMIT :limit OFFSET :offset");
        params.put("limit", limit);
        params.put("offset", offset);
    }

    /**
     * Returns the parameterized SQL query for retrieving co-owners of given property IDs.
     *
     * @return SQL query string
     */
    public String getSelectPropertyOwnersByPropertyIdsQuery() {
        return SELECT_PROPERTY_OWNERS_BY_PROPERTY_IDS_SQL;
    }

    /**
     * Returns the parameterized SQL query for updating property lifecycle status.
     *
     * @return SQL query string
     */
    public String getUpdatePropertyStatusQuery() {
        return UPDATE_PROPERTY_STATUS_SQL;
    }

    /**
     * Builds dynamic parameterized SQL query for retrieving citizen property assets across urban and rural domains.
     *
     * @param active optional status filter (true = ACTIVE, false = INACTIVE, null = ALL)
     * @param params parameter map to populate with named bind variables
     * @return fully constructed SQL query string
     */
    public String buildPropertiesByUserQuery(Boolean active, Map<String, Object> params) {
        StringBuilder query = new StringBuilder(SELECT_PROPERTIES_BY_USER_BASE_SQL);
        if (Boolean.TRUE.equals(active)) {
            query.append(AND_P_STATUS_ACTIVE);
        } else if (Boolean.FALSE.equals(active)) {
            query.append(" AND p.status = 'INACTIVE'");
        }
        query.append(ORDER_BY_P_CREATED_TIME_DESC);
        return query.toString();
    }

    /**
     * Builds dynamic parameterized SQL query for batch retrieving citizen property assets across multiple citizen user UUIDs.
     *
     * @param active optional status filter (true = ACTIVE, false = INACTIVE, null = ALL)
     * @return fully constructed SQL query string
     */
    public String buildPropertiesByUserUuidsQuery(Boolean active) {
        StringBuilder query = new StringBuilder(
                "SELECT p.id as p_id, p.user_uuid as p_user_uuid, p.tenant_id as p_tenant_id, " +
                "p.locality_type as p_locality_type, p.ownership_type as p_ownership_type, " +
                "p.declaration_confirmed as p_declaration_confirmed, p.document_id as p_document_id, " +
                "p.status as p_status, p.additional_details as p_additional_details, " +
                "p.created_by as p_created_by, p.created_time as p_created_time, " +
                "p.last_modified_by as p_last_modified_by, p.last_modified_time as p_last_modified_time, " +
                "u.property_record_id as u_property_record_id, u.tenant_id as u_tenant_id, " +
                "u.upyog_property_id as u_upyog_property_id, u.property_tax_amount as u_property_tax_amount, " +
                "u.urban_address as u_urban_address, u.created_by as u_created_by, " +
                "u.created_time as u_created_time, u.last_modified_by as u_last_modified_by, " +
                "u.last_modified_time as u_last_modified_time, " +
                "r.property_record_id as r_property_record_id, r.tenant_id as r_tenant_id, r.property_id as r_property_id, " +
                "r.gram_panchayat as r_gram_panchayat, r.village_name as r_village_name, " +
                "r.ward_number as r_ward_number, r.property_address as r_property_address, " +
                "r.property_type as r_property_type, r.property_usage as r_property_usage, " +
                "r.survey_number as r_survey_number, r.created_by as r_created_by, " +
                "r.created_time as r_created_time, r.last_modified_by as r_last_modified_by, " +
                "r.last_modified_time as r_last_modified_time " +
                "FROM ug_user_property p " +
                "LEFT JOIN ug_user_urban_property u ON p.id = u.property_record_id " +
                "LEFT JOIN ug_user_rural_property r ON p.id = r.property_record_id " +
                "WHERE p.user_uuid IN (:user_uuids)"
        );
        if (Boolean.TRUE.equals(active)) {
            query.append(AND_P_STATUS_ACTIVE);
        } else if (Boolean.FALSE.equals(active)) {
            query.append(" AND p.status = 'INACTIVE'");
        }
        query.append(ORDER_BY_P_CREATED_TIME_DESC);
        return query.toString();
    }

    /**
     * Returns the parameterized SQL query for deactivating property owners.
     *
     * @return SQL query string
     */
    public String getDeactivatePropertyOwnersQuery() {
        return DEACTIVATE_PROPERTY_OWNERS_SQL;
    }
}
