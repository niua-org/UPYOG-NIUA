package org.upyog.family.persistence.repository;

import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;
import org.upyog.family.util.FamilyJsonConverter;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.upyog.family.web.contract.AuditDetails;
import org.upyog.family.web.contract.FamilyAgricultureLandDetail;
import org.upyog.family.web.contract.FamilyBankDetail;
import org.upyog.family.web.contract.FamilyEducationalDetail;
import org.upyog.family.web.contract.FamilyMemberRelationDetail;
import org.upyog.family.web.contract.FamilyPobDetail;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Read-only JDBC repository managing batch lookups for the 5 member-owned
 * detail tables keyed by {@code member_id} (writes are persisted via Kafka Persister).
 */
@Repository
@Slf4j
public class FamilyMemberDetailRepository {

    private final JdbcTemplate jdbcTemplate;
    private final FamilyJsonConverter jsonConverter;

    @Autowired
    public FamilyMemberDetailRepository(JdbcTemplate jdbcTemplate, FamilyJsonConverter jsonConverter) {
        this.jdbcTemplate = jdbcTemplate;
        this.jsonConverter = jsonConverter;
    }

    /**
     * Batch-fetches bank account details grouped by {@code memberId}.
     */
    public Map<String, List<FamilyBankDetail>> findBankDetailsByMemberIds(List<String> memberIds) {
        String base = "SELECT id, member_id, account_no, ifsc_code, bank_name, bank_branch_name, account_holder_name, "
                + "additional_details, created_by, created_time, last_modified_by, last_modified_time "
                + "FROM ug_family_bank_details";
        return fetchGroupedByMemberId(base, memberIds, this::mapBankDetail, FamilyBankDetail::getMemberId);
    }

    /**
     * Batch-fetches agricultural landholding details grouped by {@code memberId}.
     */
    public Map<String, List<FamilyAgricultureLandDetail>> findAgricultureLandDetailsByMemberIds(List<String> memberIds) {
        String base = "SELECT id, member_id, owns_agricultural_land, located_in_state, district, block_town, ward_village, "
                + "land_unit, land_value, additional_details, created_by, created_time, last_modified_by, last_modified_time "
                + "FROM ug_family_agriculture_land_details";
        return fetchGroupedByMemberId(base, memberIds, this::mapAgriLandDetail, FamilyAgricultureLandDetail::getMemberId);
    }

    /**
     * Batch-fetches educational qualification details grouped by {@code memberId}.
     */
    public Map<String, List<FamilyEducationalDetail>> findEducationalDetailsByMemberIds(List<String> memberIds) {
        String base = "SELECT id, member_id, education_qualification, institution_name, passing_year, "
                + "additional_details, created_by, created_time, last_modified_by, last_modified_time "
                + "FROM ug_family_educational_details";
        return fetchGroupedByMemberId(base, memberIds, this::mapEducationalDetail, FamilyEducationalDetail::getMemberId);
    }

    /**
     * Batch-fetches place-of-birth details grouped by {@code memberId}.
     */
    public Map<String, List<FamilyPobDetail>> findPobDetailsByMemberIds(List<String> memberIds) {
        String base = "SELECT id, member_id, area_type, city, district, locality, village, residing_in_state_since, "
                + "additional_details, created_by, created_time, last_modified_by, last_modified_time "
                + "FROM ug_family_pob_details";
        return fetchGroupedByMemberId(base, memberIds, this::mapPobDetail, FamilyPobDetail::getMemberId);
    }

    /**
     * Batch-fetches relation details (father/mother/spouse) grouped by {@code memberId}.
     */
    public Map<String, List<FamilyMemberRelationDetail>> findRelationDetailsByMemberIds(List<String> memberIds) {
        String base = "SELECT id, member_id, relation_type, is_alive, first_name, last_name, aadhaar_number, "
                + "death_date, additional_details, "
                + "created_by, created_time, last_modified_by, last_modified_time "
                + "FROM ug_family_member_relation_details";
        return fetchGroupedByMemberId(base, memberIds, this::mapRelationDetail, FamilyMemberRelationDetail::getMemberId);
    }

    private <T> Map<String, List<T>> fetchGroupedByMemberId(String selectFromSql,
                                                            List<String> memberIds,
                                                            RowMapper<T> rowMapper,
                                                            Function<T, String> keyExtractor) {
        if (jdbcTemplate == null || memberIds == null || memberIds.isEmpty()) {
            return Collections.emptyMap();
        }
        List<String> distinctIds = memberIds.stream()
                .filter(StringUtils::isNotBlank)
                .distinct()
                .collect(Collectors.toList());
        if (distinctIds.isEmpty()) {
            return Collections.emptyMap();
        }
        String placeholders = distinctIds.stream().map(u -> "?").collect(Collectors.joining(", "));
        String sql = selectFromSql + " WHERE member_id IN (" + placeholders + ") ORDER BY created_time ASC";
        try {
            List<T> rows = jdbcTemplate.query(sql, distinctIds.toArray(), rowMapper);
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
        } catch (Exception e) {
            log.warn("[UPYOG-MEMBER-DETAIL-REPO] Batch lookup failed for SQL {}: {}", selectFromSql, e.getMessage());
            return Collections.emptyMap();
        }
    }

    private FamilyBankDetail mapBankDetail(ResultSet rs, int rowNum) throws SQLException {
        return FamilyBankDetail.builder()
                .id(rs.getString("id"))
                .memberId(rs.getString("member_id"))
                .accountNo(rs.getString("account_no"))
                .ifscCode(rs.getString("ifsc_code"))
                .bankName(rs.getString("bank_name"))
                .bankBranchName(rs.getString("bank_branch_name"))
                .accountHolderName(rs.getString("account_holder_name"))
                .additionalDetails(fromJson(rs.getString("additional_details")))
                .auditDetails(readAudit(rs))
                .build();
    }

    private FamilyAgricultureLandDetail mapAgriLandDetail(ResultSet rs, int rowNum) throws SQLException {
        return FamilyAgricultureLandDetail.builder()
                .id(rs.getString("id"))
                .memberId(rs.getString("member_id"))
                .ownsAgriculturalLand(getNullableBoolean(rs, "owns_agricultural_land"))
                .locatedInState(getNullableBoolean(rs, "located_in_state"))
                .district(rs.getString("district"))
                .blockTown(rs.getString("block_town"))
                .wardVillage(rs.getString("ward_village"))
                .landUnit(rs.getString("land_unit"))
                .landValue(rs.getString("land_value"))
                .additionalDetails(fromJson(rs.getString("additional_details")))
                .auditDetails(readAudit(rs))
                .build();
    }

    private FamilyEducationalDetail mapEducationalDetail(ResultSet rs, int rowNum) throws SQLException {
        return FamilyEducationalDetail.builder()
                .id(rs.getString("id"))
                .memberId(rs.getString("member_id"))
                .educationQualification(rs.getString("education_qualification"))
                .institutionName(rs.getString("institution_name"))
                .passingYear(rs.getString("passing_year"))
                .additionalDetails(fromJson(rs.getString("additional_details")))
                .auditDetails(readAudit(rs))
                .build();
    }

    private FamilyPobDetail mapPobDetail(ResultSet rs, int rowNum) throws SQLException {
        return FamilyPobDetail.builder()
                .id(rs.getString("id"))
                .memberId(rs.getString("member_id"))
                .areaType(rs.getString("area_type"))
                .city(rs.getString("city"))
                .district(rs.getString("district"))
                .locality(rs.getString("locality"))
                .village(rs.getString("village"))
                .residingInStateSince(rs.getString("residing_in_state_since"))
                .additionalDetails(fromJson(rs.getString("additional_details")))
                .auditDetails(readAudit(rs))
                .build();
    }

    private FamilyMemberRelationDetail mapRelationDetail(ResultSet rs, int rowNum) throws SQLException {
        return FamilyMemberRelationDetail.builder()
                .id(rs.getString("id"))
                .memberId(rs.getString("member_id"))
                .relationType(rs.getString("relation_type"))
                .isAlive(getNullableBoolean(rs, "is_alive"))
                .firstName(rs.getString("first_name"))
                .lastName(rs.getString("last_name"))
                .aadhaarNumber(rs.getString("aadhaar_number"))
                .deathDate(rs.getString("death_date"))
                .additionalDetails(fromJson(rs.getString("additional_details")))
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
        return (jsonConverter != null && StringUtils.isNotBlank(json))
                ? jsonConverter.parseJson(json)
                : null;
    }
}
