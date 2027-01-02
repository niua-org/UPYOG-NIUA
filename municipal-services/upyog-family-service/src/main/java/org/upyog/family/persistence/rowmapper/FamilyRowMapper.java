package org.upyog.family.persistence.rowmapper;

import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.upyog.family.domain.model.ExitReason;
import org.upyog.family.domain.model.FamilyStatus;
import org.upyog.family.domain.model.MemberStatus;
import org.upyog.family.web.contract.AuditDetails;
import org.upyog.family.web.contract.Family;
import org.upyog.family.web.contract.FamilyMember;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.ResultSetExtractor;
import org.springframework.stereotype.Component;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * ResultSetExtractor aggregating flat relational rows into hierarchical Family domain objects in UPYOG.
 *
 * @author UPYOG Team
 * @since 1.0.0
 */
@Component
@Slf4j
public class FamilyRowMapper implements ResultSetExtractor<List<Family>> {

    private final ObjectMapper objectMapper;

    /**
     * Constructs a FamilyRowMapper with the specified ObjectMapper for deserializing JSONB columns.
     *
     * @param objectMapper Jackson ObjectMapper used for JSON parsing
     */
    @Autowired
    public FamilyRowMapper(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    /**
     * Maps and aggregates relational result set rows from {@code ug_family} joined with {@code ug_family_member}
     * and {@code ug_family_document} into rich Family aggregate domain objects in UPYOG.
     *
     * <p>Populates core family attributes, application status, application number, approver UUID, approval date,
     * family certificate ID, JSONB additional details, and child member and document collections.</p>
     *
     * @param rs SQL ResultSet containing joined family rows
     * @return list of distinct Family domain aggregates
     * @throws SQLException in case of SQL errors
     * @throws DataAccessException in case of Spring JDBC data access errors
     */
    @Override
    public List<Family> extractData(ResultSet rs) throws SQLException, DataAccessException {
        Map<String, Family> familyMap = new LinkedHashMap<>();
        Map<String, Set<String>> memberIdMap = new LinkedHashMap<>();

        while (rs.next()) {
            String familyId = rs.getString("f_family_id");
            if (StringUtils.isBlank(familyId)) {
                continue;
            }
            Family family = familyMap.computeIfAbsent(familyId, id -> {
                try {
                    return mapFamily(rs, id);
                } catch (SQLException ex) {
                    throw new DataAccessException("Failed to map family aggregate row", ex) { };
                }
            });
            memberIdMap.computeIfAbsent(familyId, id -> new HashSet<>());
            mapMemberIfPresent(rs, family, familyId, memberIdMap);
        }

        return new ArrayList<>(familyMap.values());
    }

    private Family mapFamily(ResultSet rs, String familyId) throws SQLException {
        AuditDetails familyAudit = AuditDetails.builder()
                .createdBy(rs.getString("f_created_by"))
                .createdTime(rs.getLong("f_created_time"))
                .lastModifiedBy(rs.getString("f_last_modified_by"))
                .lastModifiedTime(rs.getLong("f_last_modified_time"))
                .build();

        Object additionalDetails = parseJson(rs.getString("f_additional_details"), familyId, "family");
        OptionalFamilyColumns optional = readOptionalFamilyColumns(rs);

        return Family.builder()
                .id(rs.getString("f_id"))
                .familyId(familyId)
                .tenantId(rs.getString("f_tenant_id"))
                .headUserUuid(rs.getString("f_head_user_uuid"))
                .category(rs.getString("f_category"))
                .status(FamilyStatus.fromValue(rs.getString("f_status")))
                .applicationStatus(optional.applicationStatus)
                .applicationNo(optional.applicationNo)
                .approvedBy(optional.approvedBy)
                .approvalDate(optional.approvalDate)
                .familyCertificateId(optional.familyCertificateId)
                .familyType(rs.getString("f_family_type"))
                .occupation(optional.occupation)
                .familyAddressPropertyId(optional.familyAddressPropertyId)
                .familySource(optional.familySource)
                .additionalDetails(additionalDetails)
                .addressDetails(new ArrayList<>())
                .members(new ArrayList<>())
                .documents(new ArrayList<>())
                .auditDetails(familyAudit)
                .build();
    }

    private OptionalFamilyColumns readOptionalFamilyColumns(ResultSet rs) {
        OptionalFamilyColumns columns = new OptionalFamilyColumns();
        try {
            columns.familyAddressPropertyId = rs.getString("f_family_address_property_id");
            columns.familySource = rs.getString("f_family_source");
            columns.occupation = safeGetString(rs, "f_occupation");
            columns.applicationStatus = rs.getString("f_application_status");
            columns.applicationNo = rs.getString("f_application_no");
            columns.approvedBy = rs.getString("f_approved_by");
            long appDateVal = rs.getLong("f_approval_date");
            if (!rs.wasNull()) {
                columns.approvalDate = appDateVal;
            }
            columns.familyCertificateId = rs.getString("f_family_certificate_id");
        } catch (Exception ignored) {
            // Older schemas omit optional family columns; leave mapped fields null.
        }
        return columns;
    }

    private void mapMemberIfPresent(ResultSet rs, Family family, String familyId,
                                    Map<String, Set<String>> memberIdMap) throws SQLException {
        String memberId = rs.getString("m_id");
        if (StringUtils.isBlank(memberId) || memberIdMap.get(familyId).contains(memberId)) {
            return;
        }
        family.getMembers().add(mapMember(rs, memberId));
        memberIdMap.get(familyId).add(memberId);
    }

    private FamilyMember mapMember(ResultSet rs, String memberId) throws SQLException {
        AuditDetails memberAudit = AuditDetails.builder()
                .createdBy(rs.getString("m_created_by"))
                .createdTime(rs.getLong("m_created_time"))
                .lastModifiedBy(rs.getString("m_last_modified_by"))
                .lastModifiedTime(rs.getLong("m_last_modified_time"))
                .build();

        Object memberAdditionalDetails = parseJson(rs.getString("m_additional_details"), memberId, "member");
        String memberBusinessId = null;
        try {
            memberBusinessId = rs.getString("m_member_id");
        } catch (SQLException ignored) {
            // m_member_id is absent on some search projections; keep memberId as the record id only.
        }

        return FamilyMember.builder()
                .id(memberId)
                .memberId(memberBusinessId)
                .familyId(rs.getString("m_family_id"))
                .tenantId(rs.getString("m_tenant_id"))
                .userUuid(rs.getString("m_user_uuid"))
                .relationshipWithHead(rs.getString("m_relationship"))
                .isHead(rs.getBoolean("m_is_head"))
                .isVerified(rs.getBoolean("m_is_verified"))
                .active(rs.getBoolean("m_active"))
                .status(MemberStatus.fromValue(rs.getString("m_status")))
                .exitReason(ExitReason.fromValue(rs.getString("m_exit_reason")))
                .exitDate(rs.getObject("m_exit_date") != null ? rs.getLong("m_exit_date") : null)
                .consentToken(rs.getString("m_consent_token"))
                .consentDate(rs.getObject("m_consent_date") != null ? rs.getLong("m_consent_date") : null)
                .effectiveFrom(rs.getLong("m_effective_from"))
                .effectiveTo(rs.getLong("m_effective_to"))
                .residingInIndia(nullableBoolean(rs, "m_residing_in_india"))
                .maritalStatus(safeGetString(rs, "m_marital_status"))
                .isVoterInState(nullableBoolean(rs, "m_is_voter_in_state"))
                .voterIdNumber(safeGetString(rs, "m_voter_id_number"))
                .voterIdIssueDate(safeGetString(rs, "m_voter_id_issue_date"))
                .voterElectoralRegistrationOfficer(safeGetString(rs, "m_voter_electoral_registration_officer"))
                .isDivyang(nullableBoolean(rs, "m_is_divyang"))
                .divyangType(safeGetString(rs, "m_divyang_type"))
                .divyangPercentage(safeGetBigDecimal(rs, "m_divyang_percentage"))
                .divyangCertificateIssuedBy(safeGetString(rs, "m_divyang_certificate_issued_by"))
                .divyangCertificateValidity(safeGetString(rs, "m_divyang_certificate_validity"))
                .documents(new ArrayList<>())
                .additionalDetails(memberAdditionalDetails)
                .auditDetails(memberAudit)
                .build();
    }

    private Object parseJson(String json, String ownerId, String ownerKind) {
        if (StringUtils.isBlank(json)) {
            return null;
        }
        try {
            return objectMapper.readTree(json);
        } catch (Exception e) {
            log.warn("[UPYOG-ROW-MAPPER] Error deserializing {} additional_details for {}: {}", ownerKind, ownerId, e.getMessage());
            return null;
        }
    }

    private static final class OptionalFamilyColumns {
        private String familyAddressPropertyId;
        private String familySource;
        private String occupation;
        private String applicationStatus;
        private String applicationNo;
        private String approvedBy;
        private Long approvalDate;
        private String familyCertificateId;
    }

    private String safeGetString(ResultSet rs, String col) {
        try {
            return rs.getString(col);
        } catch (SQLException e) {
            return null;
        }
    }

    private Boolean nullableBoolean(ResultSet rs, String col) {
        return safeGetBoolean(rs, col).orElse(null);
    }

    private java.util.Optional<Boolean> safeGetBoolean(ResultSet rs, String col) {
        try {
            Object val = rs.getObject(col);
            if (val == null) {
                return java.util.Optional.empty();
            }
            return java.util.Optional.of(rs.getBoolean(col));
        } catch (SQLException e) {
            return java.util.Optional.empty();
        }
    }

    private java.math.BigDecimal safeGetBigDecimal(ResultSet rs, String col) {
        try {
            return rs.getBigDecimal(col);
        } catch (SQLException e) {
            return null;
        }
    }
}
