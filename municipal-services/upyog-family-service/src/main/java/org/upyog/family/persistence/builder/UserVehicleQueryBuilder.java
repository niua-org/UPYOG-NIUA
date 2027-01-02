package org.upyog.family.persistence.builder;

import org.apache.commons.lang3.StringUtils;
import org.egov.tracer.model.CustomException;
import org.upyog.family.config.FamilyConfiguration;
import org.upyog.family.util.AssetConstants;
import org.upyog.family.web.contract.asset.VehicleSearchCriteria;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import org.springframework.util.CollectionUtils;

import java.util.Map;

/**
 * SQL Query Builder component generating persistence queries for citizen vehicle declarations
 * targeting {@code ug_user_vehicle} and historical auditing table {@code ug_user_vehicle_audit}.
 * Follows the standard UPYOG QueryBuilder architectural pattern.
 *
 * @author UPYOG Team
 * @since 1.0.0
 */
@Component
public class UserVehicleQueryBuilder {

    public static final String SELECT_ACTIVE_VEHICLE_ID_BY_USER_AND_NUMBER_SQL =
            "SELECT id FROM ug_user_vehicle WHERE user_uuid = :user_uuid AND UPPER(vehicle_number) = UPPER(:vehicle_number) AND status = 'ACTIVE' LIMIT 1";

    public static final String SELECT_ACTIVE_VEHICLE_OWNER_BY_NUMBER_SQL =
            "SELECT user_uuid FROM ug_user_vehicle WHERE UPPER(vehicle_number) = UPPER(:vehicle_number) AND status = 'ACTIVE' LIMIT 1";

    private static final String AND_V_STATUS_ACTIVE = " AND v.status = 'ACTIVE'";
    private static final String ORDER_BY_V_CREATED_TIME_DESC = " ORDER BY v.created_time DESC";

    private final FamilyConfiguration familyConfiguration;

    /**
     * Constructs a {@code UserVehicleQueryBuilder} with optional application configuration for pagination.
     *
     * @param familyConfiguration application configuration
     */
    @Autowired
    public UserVehicleQueryBuilder(@Autowired(required = false) FamilyConfiguration familyConfiguration) {
        this.familyConfiguration = familyConfiguration;
    }

    /**
     * Default constructor for backward compatibility and unit tests.
     */
    public UserVehicleQueryBuilder() {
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

    public static final String SELECT_VEHICLE_USER_UUID_BY_ID_SQL =
            "SELECT user_uuid FROM ug_user_vehicle WHERE id = :id";

    public static final String SELECT_VEHICLE_BY_ID_SQL =
            "SELECT v.id as v_id, v.user_uuid as v_user_uuid, v.tenant_id as v_tenant_id, " +
            "v.vehicle_number as v_vehicle_number, v.purchase_date as v_purchase_date, " +
            "v.is_verified as v_is_verified, v.validation_source as v_validation_source, " +
            "v.rc_doc_id as v_rc_doc_id, v.vehicle_type as v_vehicle_type, " +
            "v.maker_model as v_maker_model, v.fuel_type as v_fuel_type, " +
            "v.category as v_category, v.status as v_status, " +
            "v.additional_details as v_additional_details, " +
            "v.created_by as v_created_by, v.created_time as v_created_time, " +
            "v.last_modified_by as v_last_modified_by, v.last_modified_time as v_last_modified_time " +
            "FROM ug_user_vehicle v " +
            "WHERE v.id = :id";

    public static final String SELECT_VEHICLES_BY_USER_BASE_SQL =
            "SELECT v.id as v_id, v.user_uuid as v_user_uuid, v.tenant_id as v_tenant_id, " +
            "v.vehicle_number as v_vehicle_number, v.purchase_date as v_purchase_date, " +
            "v.is_verified as v_is_verified, v.validation_source as v_validation_source, " +
            "v.rc_doc_id as v_rc_doc_id, v.vehicle_type as v_vehicle_type, " +
            "v.maker_model as v_maker_model, v.fuel_type as v_fuel_type, " +
            "v.category as v_category, v.status as v_status, " +
            "v.additional_details as v_additional_details, " +
            "v.created_by as v_created_by, v.created_time as v_created_time, " +
            "v.last_modified_by as v_last_modified_by, v.last_modified_time as v_last_modified_time " +
            "FROM ug_user_vehicle v " +
            "WHERE v.user_uuid = :user_uuid";



    /**
     * Builds dynamic parameterized SQL query for retrieving citizen vehicle ownership declarations.
     *
     * @param active optional status filter (true = ACTIVE, false = INACTIVE, null = ALL)
     * @return SQL query string
     */
    public String buildVehiclesByUserQuery(Boolean active) {
        StringBuilder query = new StringBuilder(SELECT_VEHICLES_BY_USER_BASE_SQL);
        if (Boolean.TRUE.equals(active)) {
            query.append(AND_V_STATUS_ACTIVE);
        } else if (Boolean.FALSE.equals(active)) {
            query.append(" AND v.status = 'INACTIVE'");
        }
        query.append(ORDER_BY_V_CREATED_TIME_DESC);
        return query.toString();
    }

    /**
     * Builds dynamic parameterized SQL query for batch retrieving citizen vehicle ownership declarations for multiple user UUIDs.
     *
     * @param active optional status filter (true = ACTIVE, false = INACTIVE, null = ALL)
     * @return SQL query string
     */
    public String buildVehiclesByUserUuidsQuery(Boolean active) {
        StringBuilder query = new StringBuilder(
                "SELECT v.id as v_id, v.user_uuid as v_user_uuid, v.tenant_id as v_tenant_id, " +
                "v.vehicle_number as v_vehicle_number, v.purchase_date as v_purchase_date, " +
                "v.is_verified as v_is_verified, v.validation_source as v_validation_source, " +
                "v.rc_doc_id as v_rc_doc_id, v.vehicle_type as v_vehicle_type, " +
                "v.maker_model as v_maker_model, v.fuel_type as v_fuel_type, " +
                "v.category as v_category, v.status as v_status, " +
                "v.additional_details as v_additional_details, " +
                "v.created_by as v_created_by, v.created_time as v_created_time, " +
                "v.last_modified_by as v_last_modified_by, v.last_modified_time as v_last_modified_time " +
                "FROM ug_user_vehicle v " +
                "WHERE v.user_uuid IN (:user_uuids)"
        );
        if (Boolean.TRUE.equals(active)) {
            query.append(AND_V_STATUS_ACTIVE);
        } else if (Boolean.FALSE.equals(active)) {
            query.append(" AND v.status = 'INACTIVE'");
        }
        query.append(ORDER_BY_V_CREATED_TIME_DESC);
        return query.toString();
    }

    /**
     * Builds dynamic parameterized SQL query for querying citizen vehicles matching criteria filters.
     *
     * @param criteria search criteria filters
     * @param params   parameter map to populate with query values
     * @return constructed SQL query string
     */
    public String buildSearchQuery(VehicleSearchCriteria criteria, Map<String, Object> params) {
        StringBuilder query = new StringBuilder(
                "SELECT v.id as v_id, v.user_uuid as v_user_uuid, v.tenant_id as v_tenant_id, " +
                "v.vehicle_number as v_vehicle_number, v.purchase_date as v_purchase_date, " +
                "v.is_verified as v_is_verified, v.validation_source as v_validation_source, " +
                "v.rc_doc_id as v_rc_doc_id, v.vehicle_type as v_vehicle_type, " +
                "v.maker_model as v_maker_model, v.fuel_type as v_fuel_type, " +
                "v.category as v_category, v.status as v_status, " +
                "v.additional_details as v_additional_details, " +
                "v.created_by as v_created_by, v.created_time as v_created_time, " +
                "v.last_modified_by as v_last_modified_by, v.last_modified_time as v_last_modified_time " +
                "FROM ug_user_vehicle v " +
                "WHERE 1=1"
        );

        if (criteria == null) {
            query.append(AND_V_STATUS_ACTIVE).append(ORDER_BY_V_CREATED_TIME_DESC).append(" LIMIT :limit OFFSET :offset");
            params.put("limit", getDefaultSearchLimit());
            params.put("offset", getDefaultSearchOffset());
            return query.toString();
        }

        appendVehicleIdentityFilters(query, params, criteria);
        appendVehicleAttributeFilters(query, params, criteria);
        appendVehicleStatusFilter(query, params, criteria);
        query.append(ORDER_BY_V_CREATED_TIME_DESC);
        appendVehicleLimitOffset(query, params, criteria);
        return query.toString();
    }

    private void appendVehicleIdentityFilters(StringBuilder query, Map<String, Object> params,
                                              VehicleSearchCriteria criteria) {
        String userUuid = criteria.resolveUserUuid();
        if (StringUtils.isNotBlank(userUuid)) {
            query.append(" AND v.user_uuid = :user_uuid");
            params.put("user_uuid", userUuid.trim());
        } else if (!CollectionUtils.isEmpty(criteria.getUserUuids())) {
            query.append(" AND v.user_uuid IN (:user_uuids)");
            params.put("user_uuids", criteria.getUserUuids());
        }
        String vehicleId = criteria.resolveVehicleId();
        if (StringUtils.isNotBlank(vehicleId)) {
            query.append(" AND v.id = :id");
            params.put("id", vehicleId.trim());
        } else if (!CollectionUtils.isEmpty(criteria.getVehicleIds())) {
            query.append(" AND v.id IN (:ids)");
            params.put("ids", criteria.getVehicleIds());
        }
    }

    private void appendVehicleAttributeFilters(StringBuilder query, Map<String, Object> params,
                                               VehicleSearchCriteria criteria) {
        appendVehicleEquals(query, params, " AND UPPER(v.vehicle_number) = UPPER(:vehicle_number)",
                "vehicle_number", criteria.getVehicleNumber());
        appendVehicleEquals(query, params, " AND v.tenant_id = :tenant_id", "tenant_id", criteria.getTenantId());
        appendVehicleEquals(query, params, " AND UPPER(v.vehicle_type) = UPPER(:vehicle_type)",
                "vehicle_type", criteria.getVehicleType());
        appendVehicleEquals(query, params, " AND UPPER(v.fuel_type) = UPPER(:fuel_type)",
                "fuel_type", criteria.getFuelType());
        appendVehicleEquals(query, params, " AND UPPER(v.category) = UPPER(:category)",
                "category", criteria.getCategory());
    }

    private void appendVehicleEquals(StringBuilder query, Map<String, Object> params, String sql, String param, String value) {
        if (StringUtils.isBlank(value)) {
            return;
        }
        query.append(sql);
        params.put(param, value.trim());
    }

    private void appendVehicleStatusFilter(StringBuilder query, Map<String, Object> params,
                                           VehicleSearchCriteria criteria) {
        if (StringUtils.isNotBlank(criteria.getStatus())) {
            String st = criteria.getStatus().trim().toUpperCase();
            if (!AssetConstants.STATUS_ALL.equalsIgnoreCase(st)) {
                query.append(" AND v.status = :status");
                params.put("status", st);
            }
            return;
        }
        if (criteria.getActive() != null) {
            query.append(" AND v.status = :status");
            params.put("status", Boolean.TRUE.equals(criteria.getActive())
                    ? AssetConstants.STATUS_ACTIVE_UPPERCASE
                    : AssetConstants.STATUS_INACTIVE_UPPERCASE);
            return;
        }
        query.append(AND_V_STATUS_ACTIVE);
    }

    private void appendVehicleLimitOffset(StringBuilder query, Map<String, Object> params,
                                          VehicleSearchCriteria criteria) {
        int limit = getDefaultSearchLimit();
        if (criteria.getLimit() != null && criteria.getLimit() > 0) {
            limit = Math.min(criteria.getLimit(), getMaxSearchLimit());
        }
        int offset = getDefaultSearchOffset();
        if (criteria.getOffset() != null && criteria.getOffset() >= 0) {
            offset = criteria.getOffset();
        }
        query.append(" LIMIT :limit OFFSET :offset");
        params.put("limit", limit);
        params.put("offset", offset);
    }
}
