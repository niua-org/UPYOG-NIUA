package org.upyog.family.persistence.builder;

import org.apache.commons.lang3.StringUtils;
import org.egov.tracer.model.CustomException;
import org.upyog.family.config.FamilyConfiguration;
import org.upyog.family.util.AssetConstants;
import org.upyog.family.web.contract.asset.IncomeSearchCriteria;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import org.springframework.util.CollectionUtils;

import java.util.Map;

/**
 * SQL Query Builder component generating persistence queries for citizen income and fiscal declarations
 * targeting {@code ug_user_income} and historical auditing table {@code ug_user_income_audit}.
 * Follows the standard UPYOG QueryBuilder architectural pattern.
 *
 * @author UPYOG Team
 * @since 1.0.0
 */
@Component
public class UserIncomeQueryBuilder {

    public static final String SELECT_ACTIVE_INCOME_ID_BY_USER_SQL =
            "SELECT id FROM ug_user_income WHERE user_uuid = :user_uuid AND status = 'ACTIVE' LIMIT 1";

    private final FamilyConfiguration familyConfiguration;

    /**
     * Constructs a {@code UserIncomeQueryBuilder} with optional application configuration for pagination.
     *
     * @param familyConfiguration application configuration
     */
    @Autowired
    public UserIncomeQueryBuilder(@Autowired(required = false) FamilyConfiguration familyConfiguration) {
        this.familyConfiguration = familyConfiguration;
    }

    /**
     * Default constructor for backward compatibility and unit tests.
     */
    public UserIncomeQueryBuilder() {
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

    public static final String SELECT_INCOME_USER_UUID_BY_ID_SQL =
            "SELECT user_uuid FROM ug_user_income WHERE id = :id";

    public static final String SELECT_INCOME_BY_ID_SQL =
            "SELECT i.id as i_id, i.user_uuid as i_user_uuid, i.tenant_id as i_tenant_id, " +
            "i.occupation as i_occupation, i.annual_income as i_annual_income, " +
            "i.identifier_type as i_identifier_type, i.identifier_value as i_identifier_value, " +
            "i.is_verified as i_is_verified, i.verification_source as i_verification_source, " +
            "i.verification_date as i_verification_date, i.otp_verified as i_otp_verified, " +
            "i.salary_proof_doc_id as i_salary_proof_doc_id, i.tax_proof_doc_id as i_tax_proof_doc_id, " +
            "i.status as i_status, i.additional_details as i_additional_details, " +
            "i.created_by as i_created_by, i.created_time as i_created_time, " +
            "i.last_modified_by as i_last_modified_by, i.last_modified_time as i_last_modified_time " +
            "FROM ug_user_income i " +
            "WHERE i.id = :id";

    public static final String SELECT_INCOME_BY_USER_BASE_SQL =
            "SELECT i.id as i_id, i.user_uuid as i_user_uuid, i.tenant_id as i_tenant_id, " +
            "i.occupation as i_occupation, i.annual_income as i_annual_income, " +
            "i.identifier_type as i_identifier_type, i.identifier_value as i_identifier_value, " +
            "i.is_verified as i_is_verified, i.verification_source as i_verification_source, " +
            "i.verification_date as i_verification_date, i.otp_verified as i_otp_verified, " +
            "i.salary_proof_doc_id as i_salary_proof_doc_id, i.tax_proof_doc_id as i_tax_proof_doc_id, " +
            "i.status as i_status, i.additional_details as i_additional_details, " +
            "i.created_by as i_created_by, i.created_time as i_created_time, " +
            "i.last_modified_by as i_last_modified_by, i.last_modified_time as i_last_modified_time " +
            "FROM ug_user_income i " +
            "WHERE i.user_uuid = :user_uuid";



    /**
     * Builds dynamic parameterized SQL query for retrieving citizen income declarations.
     *
     * @param active optional status filter (true = ACTIVE, false = INACTIVE, null = ALL)
     * @return SQL query string
     */
    public String buildIncomeByUserQuery(Boolean active) {
        StringBuilder query = new StringBuilder(SELECT_INCOME_BY_USER_BASE_SQL);
        if (Boolean.TRUE.equals(active)) {
            query.append(" AND i.status = 'ACTIVE'");
        } else if (Boolean.FALSE.equals(active)) {
            query.append(" AND i.status = 'INACTIVE'");
        }
        query.append(" ORDER BY i.created_time DESC LIMIT 1");
        return query.toString();
    }

    /**
     * Builds dynamic parameterized SQL query for batch retrieving citizen income declarations for multiple user UUIDs.
     *
     * @param active optional status filter (true = ACTIVE, false = INACTIVE, null = ALL)
     * @return SQL query string
     */
    public String buildIncomeByUserUuidsQuery(Boolean active) {
        StringBuilder query = new StringBuilder(
                "SELECT i.id as i_id, i.user_uuid as i_user_uuid, i.tenant_id as i_tenant_id, " +
                "i.occupation as i_occupation, i.annual_income as i_annual_income, " +
                "i.identifier_type as i_identifier_type, i.identifier_value as i_identifier_value, " +
                "i.is_verified as i_is_verified, i.verification_source as i_verification_source, " +
                "i.verification_date as i_verification_date, i.otp_verified as i_otp_verified, " +
                "i.salary_proof_doc_id as i_salary_proof_doc_id, i.tax_proof_doc_id as i_tax_proof_doc_id, " +
                "i.status as i_status, i.additional_details as i_additional_details, " +
                "i.created_by as i_created_by, i.created_time as i_created_time, " +
                "i.last_modified_by as i_last_modified_by, i.last_modified_time as i_last_modified_time " +
                "FROM ug_user_income i " +
                "WHERE i.user_uuid IN (:user_uuids)"
        );
        if (Boolean.TRUE.equals(active)) {
            query.append(" AND i.status = 'ACTIVE'");
        } else if (Boolean.FALSE.equals(active)) {
            query.append(" AND i.status = 'INACTIVE'");
        }
        query.append(" ORDER BY i.created_time DESC");
        return query.toString();
    }

    /**
     * Builds dynamic parameterized SQL query for searching citizen income declarations based on criteria.
     *
     * @param criteria search criteria filters
     * @param params   parameter map to populate
     * @return SQL query string
     */
    public String buildSearchQuery(IncomeSearchCriteria criteria, Map<String, Object> params) {
        StringBuilder query = new StringBuilder(
                "SELECT i.id as i_id, i.user_uuid as i_user_uuid, i.tenant_id as i_tenant_id, " +
                "i.occupation as i_occupation, i.annual_income as i_annual_income, " +
                "i.identifier_type as i_identifier_type, i.identifier_value as i_identifier_value, " +
                "i.is_verified as i_is_verified, i.verification_source as i_verification_source, " +
                "i.verification_date as i_verification_date, i.otp_verified as i_otp_verified, " +
                "i.salary_proof_doc_id as i_salary_proof_doc_id, i.tax_proof_doc_id as i_tax_proof_doc_id, " +
                "i.status as i_status, i.additional_details as i_additional_details, " +
                "i.created_by as i_created_by, i.created_time as i_created_time, " +
                "i.last_modified_by as i_last_modified_by, i.last_modified_time as i_last_modified_time " +
                "FROM ug_user_income i " +
                "WHERE 1=1"
        );

        if (criteria != null) {
            if (StringUtils.isNotBlank(criteria.getUserUuid())) {
                query.append(" AND i.user_uuid = :user_uuid");
                params.put("user_uuid", criteria.getUserUuid().trim());
            } else if (!CollectionUtils.isEmpty(criteria.getUserUuids())) {
                query.append(" AND i.user_uuid IN (:user_uuids)");
                params.put("user_uuids", criteria.getUserUuids());
            }

            String effectiveId = criteria.resolveIncomeId();
            if (StringUtils.isNotBlank(effectiveId)) {
                query.append(" AND i.id = :id");
                params.put("id", effectiveId);
            } else if (!CollectionUtils.isEmpty(criteria.getIncomeIds())) {
                query.append(" AND i.id IN (:ids)");
                params.put("ids", criteria.getIncomeIds());
            }

            if (StringUtils.isNotBlank(criteria.getTenantId())) {
                query.append(" AND i.tenant_id = :tenant_id");
                params.put("tenant_id", criteria.getTenantId().trim());
            }

            if (StringUtils.isNotBlank(criteria.getOccupation())) {
                query.append(" AND i.occupation = :occupation");
                params.put("occupation", criteria.getOccupation().trim());
            }

            if (StringUtils.isNotBlank(criteria.getIdentifierType())) {
                query.append(" AND i.identifier_type = :identifier_type");
                params.put("identifier_type", criteria.getIdentifierType().trim());
            }

            if (StringUtils.isNotBlank(criteria.getIdentifierValue())) {
                query.append(" AND i.identifier_value = :identifier_value");
                params.put("identifier_value", criteria.getIdentifierValue().trim());
            }

            if (StringUtils.isNotBlank(criteria.getStatus())) {
                if (!"ALL".equalsIgnoreCase(criteria.getStatus().trim())) {
                    query.append(" AND i.status = :status");
                    params.put("status", criteria.getStatus().trim().toUpperCase());
                }
            } else if (!Boolean.TRUE.equals(criteria.getIncludeDeactivated())) {
                query.append(" AND i.status = 'ACTIVE'");
            }
        } else {
            query.append(" AND i.status = 'ACTIVE'");
        }

        query.append(" ORDER BY i.created_time DESC");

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

        return query.toString();
    }
}
