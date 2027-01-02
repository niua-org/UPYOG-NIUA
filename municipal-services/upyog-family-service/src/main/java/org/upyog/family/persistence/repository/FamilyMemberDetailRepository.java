package org.upyog.family.persistence.repository;

import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.egov.tracer.model.CustomException;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;
import org.upyog.family.persistence.builder.FamilyMemberDetailQueryBuilder;
import org.upyog.family.persistence.support.JdbcClientSupport;
import org.upyog.family.util.FamilyConstants;
import org.upyog.family.util.FamilyJsonConverter;
import org.upyog.family.web.contract.AuditDetails;
import org.upyog.family.web.contract.FamilyMemberAgricultureLandDetail;
import org.upyog.family.web.contract.FamilyMemberBankDetail;
import org.upyog.family.web.contract.FamilyMemberEducationalDetail;
import org.upyog.family.web.contract.FamilyMemberPobDetail;
import org.upyog.family.web.contract.FamilyMemberRelationDetail;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Read-only JDBC repository managing batch lookups for the five {@code member_id}-keyed
 * family member detail tables (writes are handled asynchronously via Kafka Persister).
 */
@Repository
@Slf4j
public class FamilyMemberDetailRepository {

    private final JdbcTemplate jdbcTemplate;
    private final FamilyJsonConverter jsonConverter;
    private final FamilyMemberDetailQueryBuilder queryBuilder;

    /**
     * Constructs a {@link FamilyMemberDetailRepository} with mandatory query builder and JDBC dependencies.
     *
     * @param jdbcTemplate   Spring JDBC template for database reads
     * @param jsonConverter  JSONB deserialization utility
     * @param queryBuilder   parameterized SQL builder for member detail tables
     */
    @Autowired
    public FamilyMemberDetailRepository(JdbcTemplate jdbcTemplate,
                                        FamilyJsonConverter jsonConverter,
                                        FamilyMemberDetailQueryBuilder queryBuilder) {
        this.jdbcTemplate = Objects.requireNonNull(jdbcTemplate, "jdbcTemplate must not be null");
        this.jsonConverter = Objects.requireNonNull(jsonConverter, "jsonConverter must not be null");
        this.queryBuilder = Objects.requireNonNull(queryBuilder, "queryBuilder must not be null");
    }

    /**
     * Batch-fetches bank account details grouped by {@code memberId}.
     *
     * @param memberIds list of {@code ug_family_member.member_id} values
     * @return map keyed by {@code memberId} to bank detail lists
     */
    public Map<String, List<FamilyMemberBankDetail>> findBankDetailsByMemberIds(List<String> memberIds) {
        return fetchGroupedByMemberId(
                FamilyMemberDetailQueryBuilder.SELECT_BANK_DETAILS_BASE,
                memberIds,
                (rs, rowNum) -> mapBankDetail(rs),
                FamilyMemberBankDetail::getMemberId);
    }

    /**
     * Batch-fetches agricultural landholding details grouped by {@code memberId}.
     *
     * @param memberIds list of {@code ug_family_member.member_id} values
     * @return map keyed by {@code memberId} to agricultural land detail lists
     */
    public Map<String, List<FamilyMemberAgricultureLandDetail>> findAgricultureLandDetailsByMemberIds(List<String> memberIds) {
        return fetchGroupedByMemberId(
                FamilyMemberDetailQueryBuilder.SELECT_AGRI_LAND_DETAILS_BASE,
                memberIds,
                (rs, rowNum) -> mapAgriLandDetail(rs),
                FamilyMemberAgricultureLandDetail::getMemberId);
    }

    /**
     * Batch-fetches educational qualification details grouped by {@code memberId}.
     *
     * @param memberIds list of {@code ug_family_member.member_id} values
     * @return map keyed by {@code memberId} to educational detail lists
     */
    public Map<String, List<FamilyMemberEducationalDetail>> findEducationalDetailsByMemberIds(List<String> memberIds) {
        return fetchGroupedByMemberId(
                FamilyMemberDetailQueryBuilder.SELECT_EDUCATIONAL_DETAILS_BASE,
                memberIds,
                (rs, rowNum) -> mapEducationalDetail(rs),
                FamilyMemberEducationalDetail::getMemberId);
    }

    /**
     * Batch-fetches place-of-birth and state residency details grouped by {@code memberId}.
     *
     * @param memberIds list of {@code ug_family_member.member_id} values
     * @return map keyed by {@code memberId} to place-of-birth detail lists
     */
    public Map<String, List<FamilyMemberPobDetail>> findPobDetailsByMemberIds(List<String> memberIds) {
        return fetchGroupedByMemberId(
                FamilyMemberDetailQueryBuilder.SELECT_POB_DETAILS_BASE,
                memberIds,
                (rs, rowNum) -> mapPobDetail(rs),
                FamilyMemberPobDetail::getMemberId);
    }

    /**
     * Batch-fetches parental and spouse relation details grouped by {@code memberId}.
     *
     * @param memberIds list of {@code ug_family_member.member_id} values
     * @return map keyed by {@code memberId} to relation detail lists
     */
    public Map<String, List<FamilyMemberRelationDetail>> findRelationDetailsByMemberIds(List<String> memberIds) {
        return fetchGroupedByMemberId(
                FamilyMemberDetailQueryBuilder.SELECT_RELATION_DETAILS_BASE,
                memberIds,
                (rs, rowNum) -> mapRelationDetail(rs),
                FamilyMemberRelationDetail::getMemberId);
    }

    private <T> Map<String, List<T>> fetchGroupedByMemberId(String selectFromSql,
                                                            List<String> memberIds,
                                                            RowMapper<T> rowMapper,
                                                            Function<T, String> keyExtractor) {
        if (memberIds == null || memberIds.isEmpty()) {
            return Collections.emptyMap();
        }
        List<String> distinctIds = memberIds.stream()
                .filter(StringUtils::isNotBlank)
                .distinct()
                .toList();
        if (distinctIds.isEmpty()) {
            return Collections.emptyMap();
        }
        String sql = queryBuilder.buildBatchSelectByMemberIdsQuery(selectFromSql, distinctIds.size());
        try {
            List<T> rows = JdbcClientSupport.query(jdbcTemplate, sql, rowMapper, distinctIds.toArray());
            Map<String, List<T>> grouped = new HashMap<>();
            if (rows != null) {
                for (T row : rows) {
                    String key = keyExtractor.apply(row);
                    if (StringUtils.isNotBlank(key)) {
                        grouped.computeIfAbsent(key, k -> new ArrayList<>()).add(row);
                    }
                }
            }
            return grouped;
        } catch (DataAccessException ex) {
            log.error("[UPYOG-MEMBER-DETAIL-REPO] Batch lookup failed for SQL {}", sql, ex);
            throw new CustomException(FamilyConstants.ERROR_DB_FETCH_FAILED,
                    "Failed to fetch family member detail records: " + ex.getMessage());
        }
    }

    private static final String COL_MEMBER_ID = "member_id";
    private static final String COL_ADDITIONAL_DETAILS = "additional_details";

    private FamilyMemberBankDetail mapBankDetail(ResultSet rs) throws SQLException {
        return FamilyMemberBankDetail.builder()
                .id(rs.getString("id"))
                .memberId(rs.getString(COL_MEMBER_ID))
                .accountNo(rs.getString("account_no"))
                .ifscCode(rs.getString("ifsc_code"))
                .bankName(rs.getString("bank_name"))
                .bankBranchName(rs.getString("bank_branch_name"))
                .accountHolderName(rs.getString("account_holder_name"))
                .additionalDetails(fromJson(rs.getString(COL_ADDITIONAL_DETAILS)))
                .auditDetails(readAudit(rs))
                .build();
    }

    private FamilyMemberAgricultureLandDetail mapAgriLandDetail(ResultSet rs) throws SQLException {
        return FamilyMemberAgricultureLandDetail.builder()
                .id(rs.getString("id"))
                .memberId(rs.getString(COL_MEMBER_ID))
                .ownsAgriculturalLand(getNullableBoolean(rs, "owns_agricultural_land"))
                .locatedInState(getNullableBoolean(rs, "located_in_state"))
                .district(rs.getString("district"))
                .blockTown(rs.getString("block_town"))
                .wardVillage(rs.getString("ward_village"))
                .landUnit(rs.getString("land_unit"))
                .landValue(rs.getString("land_value"))
                .additionalDetails(fromJson(rs.getString(COL_ADDITIONAL_DETAILS)))
                .auditDetails(readAudit(rs))
                .build();
    }

    private FamilyMemberEducationalDetail mapEducationalDetail(ResultSet rs) throws SQLException {
        return FamilyMemberEducationalDetail.builder()
                .id(rs.getString("id"))
                .memberId(rs.getString(COL_MEMBER_ID))
                .educationQualification(rs.getString("education_qualification"))
                .institutionName(rs.getString("institution_name"))
                .passingYear(rs.getString("passing_year"))
                .additionalDetails(fromJson(rs.getString(COL_ADDITIONAL_DETAILS)))
                .auditDetails(readAudit(rs))
                .build();
    }

    private FamilyMemberPobDetail mapPobDetail(ResultSet rs) throws SQLException {
        return FamilyMemberPobDetail.builder()
                .id(rs.getString("id"))
                .memberId(rs.getString(COL_MEMBER_ID))
                .areaType(rs.getString("area_type"))
                .city(rs.getString("city"))
                .district(rs.getString("district"))
                .locality(rs.getString("locality"))
                .village(rs.getString("village"))
                .residingInStateSince(rs.getString("residing_in_state_since"))
                .additionalDetails(fromJson(rs.getString(COL_ADDITIONAL_DETAILS)))
                .auditDetails(readAudit(rs))
                .build();
    }

    private FamilyMemberRelationDetail mapRelationDetail(ResultSet rs) throws SQLException {
        return FamilyMemberRelationDetail.builder()
                .id(rs.getString("id"))
                .memberId(rs.getString(COL_MEMBER_ID))
                .relationType(rs.getString("relation_type"))
                .isAlive(getNullableBoolean(rs, "is_alive"))
                .firstName(rs.getString("first_name"))
                .lastName(rs.getString("last_name"))
                .aadhaarNumber(rs.getString("aadhaar_number"))
                .deathDate(rs.getString("death_date"))
                .additionalDetails(fromJson(rs.getString(COL_ADDITIONAL_DETAILS)))
                .auditDetails(readAudit(rs))
                .build();
    }

    private AuditDetails readAudit(ResultSet rs) throws SQLException {
        return AuditDetails.builder()
                .createdBy(rs.getString("created_by"))
                .createdTime(rs.getObject("created_time") != null ? rs.getLong("created_time") : null)
                .lastModifiedBy(rs.getString("last_modified_by"))
                .lastModifiedTime(rs.getObject("last_modified_time") != null ? rs.getLong("last_modified_time") : null)
                .build();
    }

    private Boolean getNullableBoolean(ResultSet rs, String col) throws SQLException {
        Object val = rs.getObject(col);
        return val != null ? rs.getBoolean(col) : null;
    }

    private Object fromJson(String json) {
        return StringUtils.isNotBlank(json) ? jsonConverter.parseJson(json) : null;
    }
}
