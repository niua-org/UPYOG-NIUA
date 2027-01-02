package org.upyog.family.persistence.rowmapper;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.upyog.family.domain.model.ExitReason;
import org.upyog.family.domain.model.FamilyStatus;
import org.upyog.family.domain.model.MemberStatus;
import org.upyog.family.testsupport.MockResultSetSupport;
import org.upyog.family.web.contract.Family;
import org.upyog.family.web.contract.FamilyMember;

import java.math.BigDecimal;
import java.sql.ResultSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FamilyRowMapperTest {

    private FamilyRowMapper mapper;

    @BeforeEach
    void setUp() {
        mapper = new FamilyRowMapper(new ObjectMapper());
    }

    @Test
    @DisplayName("extractData aggregates family and member rows and skips blank family IDs")
    void extractData_AggregatesFamilyAndMembers() throws Exception {
        Map<String, Object> familyRow = baseFamilyColumns("FAM-1");
        familyRow.put("m_id", "mem-1");
        familyRow.put("m_member_id", "MEM-001");
        familyRow.put("m_family_id", "FAM-1");
        familyRow.put("m_tenant_id", "pg.citya");
        familyRow.put("m_user_uuid", "user-1");
        familyRow.put("m_relationship", "HEAD");
        familyRow.put("m_is_head", true);
        familyRow.put("m_is_verified", true);
        familyRow.put("m_active", true);
        familyRow.put("m_status", "ACTIVE");
        familyRow.put("m_exit_reason", null);
        familyRow.put("m_exit_date", null);
        familyRow.put("m_consent_token", "tok");
        familyRow.put("m_consent_date", 100L);
        familyRow.put("m_effective_from", 10L);
        familyRow.put("m_effective_to", 20L);
        familyRow.put("m_residing_in_india", true);
        familyRow.put("m_marital_status", "MARRIED");
        familyRow.put("m_is_voter_in_state", true);
        familyRow.put("m_voter_id_number", "VOTER-1");
        familyRow.put("m_voter_id_issue_date", "2020-01-01");
        familyRow.put("m_voter_electoral_registration_officer", "ERO");
        familyRow.put("m_is_divyang", false);
        familyRow.put("m_divyang_type", null);
        familyRow.put("m_divyang_percentage", new BigDecimal("0"));
        familyRow.put("m_divyang_certificate_issued_by", null);
        familyRow.put("m_divyang_certificate_validity", null);
        familyRow.put("m_additional_details", "{\"note\":\"m\"}");
        familyRow.put("m_created_by", "c1");
        familyRow.put("m_created_time", 1L);
        familyRow.put("m_last_modified_by", "c1");
        familyRow.put("m_last_modified_time", 2L);

        Map<String, Object> skipRow = new LinkedHashMap<>(familyRow);
        skipRow.put("f_family_id", "  ");

        Map<String, Object> dupMemberRow = new LinkedHashMap<>(familyRow);

        ResultSet rs = MockResultSetSupport.scrollingResultSet(List.of(skipRow, familyRow, dupMemberRow));
        List<Family> families = mapper.extractData(rs);

        assertEquals(1, families.size());
        Family family = families.get(0);
        assertEquals("FAM-1", family.getFamilyId());
        assertEquals(FamilyStatus.ACTIVE, family.getStatus());
        assertEquals("APP-1", family.getApplicationNo());
        assertNotNull(family.getAdditionalDetails());
        assertEquals(1, family.getMembers().size());
        FamilyMember member = family.getMembers().get(0);
        assertEquals("mem-1", member.getId());
        assertEquals(MemberStatus.ACTIVE, member.getStatus());
        assertEquals(ExitReason.fromValue(null), member.getExitReason());
        assertTrue(member.getResidingInIndia());
    }

    @Test
    @DisplayName("extractData tolerates invalid JSON and missing optional columns")
    void extractData_InvalidJsonAndMissingOptionalColumns() throws Exception {
        Map<String, Object> row = baseFamilyColumns("FAM-2");
        row.put("f_additional_details", "{not-json");
        row.put("m_id", "mem-2");
        row.put("m_additional_details", "[]broken");
        row.put("m_created_by", "c");
        row.put("m_created_time", 1L);
        row.put("m_last_modified_by", "c");
        row.put("m_last_modified_time", 1L);
        row.put("m_family_id", "FAM-2");
        row.put("m_tenant_id", "pg.citya");
        row.put("m_user_uuid", "u2");
        row.put("m_relationship", "SPOUSE");
        row.put("m_is_head", false);
        row.put("m_is_verified", false);
        row.put("m_active", true);
        row.put("m_status", "ACTIVE");
        row.put("m_effective_from", 0L);
        row.put("m_effective_to", 0L);

        ResultSet rs = MockResultSetSupport.scrollingResultSet(List.of(row));
        List<Family> families = mapper.extractData(rs);
        assertEquals(1, families.size());
        assertNull(families.get(0).getAdditionalDetails());
        assertFalse(families.get(0).getMembers().isEmpty());
    }

    private static Map<String, Object> baseFamilyColumns(String familyId) {
        Map<String, Object> cols = new LinkedHashMap<>();
        cols.put("f_family_id", familyId);
        cols.put("f_id", "fid-" + familyId);
        cols.put("f_tenant_id", "pg.citya");
        cols.put("f_head_user_uuid", "head-1");
        cols.put("f_category", "GENERAL");
        cols.put("f_status", "ACTIVE");
        cols.put("f_family_type", "UPYOG");
        cols.put("f_additional_details", "{\"k\":1}");
        cols.put("f_created_by", "sys");
        cols.put("f_created_time", 1L);
        cols.put("f_last_modified_by", "sys");
        cols.put("f_last_modified_time", 2L);
        cols.put("f_family_address_property_id", "prop-1");
        cols.put("f_family_source", "PORTAL");
        cols.put("f_occupation", "FARMER");
        cols.put("f_application_status", "APPROVED");
        cols.put("f_application_no", "APP-1");
        cols.put("f_approved_by", "approver");
        cols.put("f_approval_date", null);
        cols.put("f_family_certificate_id", "CERT-1");
        return cols;
    }
}