package org.upyog.family.persistence.builder;

import org.apache.commons.lang3.StringUtils;
import org.egov.tracer.model.CustomException;
import org.upyog.family.util.FamilyConstants;
import org.upyog.family.config.FamilyConfiguration;
import org.upyog.family.web.contract.FamilySearchCriteria;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * SQL Query Builder for Family and Member search operations against ug_ tables in UPYOG.
 *
 * @author UPYOG Team
 * @since 1.0.0
 */
@Component
public class FamilyQueryBuilder {

    private final FamilyConfiguration configuration;

    public static final String INSERT_FAMILY_SQL =
            "INSERT INTO ug_family (id, family_id, tenant_id, head_user_uuid, category, "
            + "status, family_type, additional_details, created_by, created_time, last_modified_by, last_modified_time) "
            + "VALUES (?, ?, ?, ?, ?, ?, ?, ?::jsonb, ?, ?, ?, ?)";

    public static final String INSERT_FAMILY_AUDIT_SQL =
            "INSERT INTO ug_family_audit (id, family_id, tenant_id, head_user_uuid, category, "
            + "status, family_type, additional_details, created_by, created_time, last_modified_by, last_modified_time) "
            + "SELECT id, family_id, tenant_id, head_user_uuid, category, "
            + "status, family_type, additional_details, created_by, created_time, last_modified_by, last_modified_time "
            + "FROM ug_family WHERE family_id = ?";

    public static final String INSERT_MEMBER_SQL =
            "INSERT INTO ug_family_member (id, member_id, family_id, tenant_id, user_uuid, relationship_with_head, "
            + "is_head, is_verified, active, status, exit_reason, exit_date, consent_token, consent_date, "
            + "effective_from, effective_to, additional_details, "
            + "created_by, created_time, last_modified_by, last_modified_time) "
            + "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?::jsonb, ?, ?, ?, ?)";

    public static final String UPDATE_FAMILY_SQL =
            "UPDATE ug_family SET head_user_uuid = ?, category = ?, "
            + "status = ?, family_type = ?, additional_details = ?::jsonb, last_modified_by = ?, last_modified_time = ? "
            + "WHERE family_id = ?";

    public static final String UPDATE_MEMBER_SQL =
            "UPDATE ug_family_member SET member_id = COALESCE(member_id, ?), user_uuid = ?, relationship_with_head = ?, is_head = ?, is_verified = ?, "
            + "active = ?, status = ?, exit_reason = ?, exit_date = ?, consent_token = ?, consent_date = ?, "
            + "effective_from = ?, effective_to = ?, additional_details = ?::jsonb, "
            + "last_modified_by = ?, last_modified_time = ? WHERE id = ?";

    public static final String SELECT_ADDRESS_BY_FAMILY_IDS_PREFIX =
            "SELECT id, family_id, address_type, house_no, address_line_1, address_line_2, street_name, landmark, "
            + "city, city_code, locality, locality_code, pincode, owns_residence_property, electricity_consumer_no, "
            + "electricity_provider, property_ownership, electricity_consumer_source, "
            + "electricity_bill_filestore_id, address_proof_filestore_id, additional_details, "
            + "created_by, created_time, last_modified_by, last_modified_time FROM ug_family_address_details WHERE family_id IN (";

    public static final String SELECT_DOCS_BY_OWNER_IDS_PREFIX =
            "SELECT id, owner_id, owner_type, tenant_id, document_type, filestore_id, active, additional_details, "
            + "created_by, created_time, last_modified_by, last_modified_time FROM ug_family_document WHERE owner_id IN (";

    public static final String SELECT_DOCS_BY_IDS_PREFIX =
            "SELECT id, owner_id, owner_type, tenant_id, document_type, filestore_id, active, additional_details, "
            + "created_by, created_time, last_modified_by, last_modified_time FROM ug_family_document WHERE id IN (";

    public static final String ACTIVE_DOC_SUFFIX = "AND active = true";

    public static final String INSERT_LINEAGE_SQL =
            "INSERT INTO ug_family_lineage (id, parent_family_id, child_family_id, action_type, reason, created_time) "
            + "VALUES (?, ?, ?, ?, ?, ?)";

    public static final String SELECT_LINEAGE_BY_FAMILY_ID_SQL =
            "SELECT id, parent_family_id, child_family_id, action_type, reason, created_time "
            + "FROM ug_family_lineage WHERE parent_family_id = ? OR child_family_id = ? ORDER BY created_time DESC";

    public static final String EXISTS_MEMBER_SQL =
            "SELECT count(1) FROM ug_family_member WHERE id = ?";

    private static final String BASE_FAMILY_SELECT_FIELDS =
            "SELECT f.id as f_id, f.family_id as f_family_id, f.tenant_id as f_tenant_id, "
            + "f.head_user_uuid as f_head_user_uuid, f.category as f_category, "
            + "f.status as f_status, f.family_type as f_family_type, f.occupation as f_occupation, "
            + "f.application_status as f_application_status, "
            + "f.application_no as f_application_no, "
            + "f.approved_by as f_approved_by, "
            + "f.approval_date as f_approval_date, "
            + "f.family_certificate_id as f_family_certificate_id, "
            + "f.family_address_property_id as f_family_address_property_id, "
            + "f.family_source as f_family_source, "
            + "f.additional_details as f_additional_details, f.created_by as f_created_by, "
            + "f.created_time as f_created_time, f.last_modified_by as f_last_modified_by, "
            + "f.last_modified_time as f_last_modified_time, "
            + "m.id as m_id, m.member_id as m_member_id, m.family_id as m_family_id, m.tenant_id as m_tenant_id, "
            + "m.user_uuid as m_user_uuid, m.relationship_with_head as m_relationship, "
            + "m.is_head as m_is_head, m.is_verified as m_is_verified, m.active as m_active, "
            + "m.status as m_status, m.exit_reason as m_exit_reason, m.exit_date as m_exit_date, "
            + "m.consent_token as m_consent_token, m.consent_date as m_consent_date, "
            + "m.effective_from as m_effective_from, m.effective_to as m_effective_to, "
            + "m.residing_in_india as m_residing_in_india, m.marital_status as m_marital_status, "
            + "m.is_voter_in_state as m_is_voter_in_state, m.voter_id_number as m_voter_id_number, "
            + "m.voter_id_issue_date as m_voter_id_issue_date, "
            + "m.voter_electoral_registration_officer as m_voter_electoral_registration_officer, m.is_divyang as m_is_divyang, m.divyang_type as m_divyang_type, "
            + "m.divyang_percentage as m_divyang_percentage, "
            + "m.divyang_certificate_issued_by as m_divyang_certificate_issued_by, "
            + "m.divyang_certificate_validity as m_divyang_certificate_validity, "
            + "m.additional_details as m_additional_details, m.created_by as m_created_by, "
            + "m.created_time as m_created_time, m.last_modified_by as m_last_modified_by, "
            + "m.last_modified_time as m_last_modified_time ";

    /**
     * Constructs a {@link FamilyQueryBuilder} with the injected family service configuration.
     *
     * @param configuration family module configuration for limits and offsets
     */
    @Autowired
    public FamilyQueryBuilder(FamilyConfiguration configuration) {
        this.configuration = configuration;
    }

    /**
     * Builds dynamic parameterized SQL query for searching Family units based on criteria in UPYOG.
     * Appends query parameters to preparedStmtList to prevent SQL injection vulnerabilities.
     *
     * @param criteria query search filter object
     * @param preparedStmtList list accumulating query argument values
     * @return parameterized SQL query string
     */
    public String getFamilySearchQuery(FamilySearchCriteria criteria, List<Object> preparedStmtList) {
        StringBuilder query = new StringBuilder(BASE_FAMILY_SELECT_FIELDS);
        query.append("FROM (SELECT f.* FROM ug_family f ");

        StringBuilder whereClause = new StringBuilder();

        if (StringUtils.isNotBlank(criteria.getTenantId())) {
            addClause(whereClause);
            whereClause.append("f.tenant_id = ? ");
            preparedStmtList.add(criteria.getTenantId());
        }

        if (StringUtils.isNotBlank(criteria.getFamilyId())) {
            addClause(whereClause);
            whereClause.append("f.family_id = ? ");
            preparedStmtList.add(criteria.getFamilyId());
        }

        if (criteria.getFamilyIds() != null && !criteria.getFamilyIds().isEmpty()) {
            addClause(whereClause);
            whereClause.append("f.family_id IN (");
            for (int i = 0; i < criteria.getFamilyIds().size(); i++) {
                whereClause.append("?");
                if (i < criteria.getFamilyIds().size() - 1) {
                    whereClause.append(", ");
                }
                preparedStmtList.add(criteria.getFamilyIds().get(i));
            }
            whereClause.append(") ");
        }

        if (StringUtils.isNotBlank(criteria.getHeadUserUuid())) {
            addClause(whereClause);
            whereClause.append("f.head_user_uuid = ? ");
            preparedStmtList.add(criteria.getHeadUserUuid());
        }

        if (StringUtils.isNotBlank(criteria.getCategory())) {
            addClause(whereClause);
            whereClause.append("f.category = ? ");
            preparedStmtList.add(criteria.getCategory());
        }

        if (criteria.getStatus() != null) {
            addClause(whereClause);
            whereClause.append("f.status = ? ");
            preparedStmtList.add(criteria.getStatus().name());
        }

        if (StringUtils.isNotBlank(criteria.getFamilyType())) {
            addClause(whereClause);
            whereClause.append("f.family_type = ? ");
            preparedStmtList.add(criteria.getFamilyType());
        }

        if (StringUtils.isNotBlank(criteria.getApplicationStatus())) {
            addClause(whereClause);
            whereClause.append("f.application_status = ? ");
            preparedStmtList.add(criteria.getApplicationStatus());
        }

        if (StringUtils.isNotBlank(criteria.getApplicationNo())) {
            addClause(whereClause);
            whereClause.append("f.application_no = ? ");
            preparedStmtList.add(criteria.getApplicationNo());
        }

        if (StringUtils.isNotBlank(criteria.getMemberUserUuid())) {
            addClause(whereClause);
            whereClause.append("f.family_id IN (SELECT family_id FROM ug_family_member WHERE user_uuid = ? AND active = true) ");
            preparedStmtList.add(criteria.getMemberUserUuid());
        }

        if (criteria.getMemberUserUuids() != null && !criteria.getMemberUserUuids().isEmpty()) {
            addClause(whereClause);
            addMemberUserUuidsClause(whereClause, criteria.getMemberUserUuids(), preparedStmtList);
        }

        if (whereClause.length() > 0) {
            query.append("WHERE ").append(whereClause);
        }

        query.append("ORDER BY f.created_time DESC ");

        if (configuration == null || configuration.getMaxLimit() == null || configuration.getDefaultLimit() == null || configuration.getDefaultOffset() == null) {
            throw new CustomException(FamilyConstants.ERROR_INVALID_REQUEST, "Family pagination configurations are missing");
        }

        int limit = (criteria.getLimit() != null && criteria.getLimit() > 0)
                ? Math.min(criteria.getLimit(), configuration.getMaxLimit())
                : configuration.getDefaultLimit();

        int offset = (criteria.getOffset() != null && criteria.getOffset() >= 0)
                ? criteria.getOffset()
                : configuration.getDefaultOffset();

        query.append("LIMIT ? OFFSET ?) f ")
             .append("LEFT JOIN ug_family_member m ON f.family_id = m.family_id ")
             .append("ORDER BY f.created_time DESC, m.created_time ASC ");

        preparedStmtList.add(limit);
        preparedStmtList.add(offset);

        return query.toString();
    }

    /**
     * Builds parameterized SQL query to retrieve active family IDs where a given user UUID is an active member in UPYOG.
     *
     * @param userUuid citizen user UUID
     * @param preparedStmtList list accumulating query argument values
     * @return parameterized SQL query string
     */
    public String getActiveFamilyByMemberUuidQuery(String userUuid, List<Object> preparedStmtList) {
        preparedStmtList.add(userUuid);
        return "SELECT f.family_id FROM ug_family f "
                + "JOIN ug_family_member m ON f.family_id = m.family_id "
                + "WHERE m.user_uuid = ? AND m.active = true AND f.status = 'ACTIVE'";
    }

    /**
     * Appends an 'AND' keyword to the WHERE clause builder if preceding conditions already exist.
     *
     * @param whereClause StringBuilder accumulating WHERE conditions
     */
    private void addClause(StringBuilder whereClause) {
        if (whereClause.length() > 0) {
            whereClause.append("AND ");
        }
    }

    /**
     * Appends an IN clause filtering families having active members matching the given list of user UUIDs.
     *
     * @param whereClause StringBuilder accumulating WHERE conditions
     * @param memberUserUuids list of citizen user UUIDs to filter on
     * @param preparedStmtList list accumulating prepared statement parameters
     */
    private void addMemberUserUuidsClause(StringBuilder whereClause, List<String> memberUserUuids, List<Object> preparedStmtList) {
        whereClause.append("f.family_id IN (SELECT family_id FROM ug_family_member WHERE user_uuid IN (");
        for (int i = 0; i < memberUserUuids.size(); i++) {
            whereClause.append("?");
            if (i < memberUserUuids.size() - 1) {
                whereClause.append(", ");
            }
            preparedStmtList.add(memberUserUuids.get(i));
        }
        whereClause.append(") AND active = true) ");
    }

    /**
     * Builds a parameterized {@code IN (?, ...)} SQL query from a {@code ... WHERE col IN (} prefix.
     *
     * @param selectWhereInPrefix leading SQL ending right after the opening parenthesis of {@code IN (}
     * @param paramCount          number of {@code ?} placeholders to emit
     * @param suffix              trailing SQL clause (such as {@code ORDER BY ...}) appended after {@code )}
     * @return complete parameterized batch lookup SQL string
     */
    public String buildBatchInQuery(String selectWhereInPrefix, int paramCount, String suffix) {
        StringBuilder sb = new StringBuilder(selectWhereInPrefix);
        for (int i = 0; i < paramCount; i++) {
            if (i > 0) {
                sb.append(", ");
            }
            sb.append("?");
        }
        sb.append(") ").append(suffix);
        return sb.toString();
    }
}
