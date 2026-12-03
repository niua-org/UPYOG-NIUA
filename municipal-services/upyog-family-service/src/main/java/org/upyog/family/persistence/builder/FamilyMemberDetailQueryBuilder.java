package org.upyog.family.persistence.builder;

import org.springframework.stereotype.Component;

import java.util.stream.Collectors;
import java.util.stream.IntStream;

/**
 * Parameterized SQL query builder for batch-reading the five {@code member_id}-keyed
 * family member detail tables ({@code ug_family_member_bank_details}, {@code ug_family_member_agriculture_land_details},
 * {@code ug_family_member_educational_details}, {@code ug_family_member_pob_details}, and
 * {@code ug_family_member_relation_details}).
 */
@Component
public class FamilyMemberDetailQueryBuilder {

    public static final String SELECT_BANK_DETAILS_BASE =
            "SELECT id, member_id, account_no, ifsc_code, bank_name, bank_branch_name, account_holder_name, "
            + "additional_details, created_by, created_time, last_modified_by, last_modified_time "
            + "FROM ug_family_member_bank_details";

    public static final String SELECT_AGRI_LAND_DETAILS_BASE =
            "SELECT id, member_id, owns_agricultural_land, located_in_state, district, block_town, ward_village, "
            + "land_unit, land_value, additional_details, created_by, created_time, last_modified_by, last_modified_time "
            + "FROM ug_family_member_agriculture_land_details";

    public static final String SELECT_EDUCATIONAL_DETAILS_BASE =
            "SELECT id, member_id, education_qualification, institution_name, passing_year, "
            + "additional_details, created_by, created_time, last_modified_by, last_modified_time "
            + "FROM ug_family_member_educational_details";

    public static final String SELECT_POB_DETAILS_BASE =
            "SELECT id, member_id, area_type, city, district, locality, village, residing_in_state_since, "
            + "additional_details, created_by, created_time, last_modified_by, last_modified_time "
            + "FROM ug_family_member_pob_details";

    public static final String SELECT_RELATION_DETAILS_BASE =
            "SELECT id, member_id, relation_type, is_alive, first_name, last_name, aadhaar_number, "
            + "death_date, additional_details, created_by, created_time, last_modified_by, last_modified_time "
            + "FROM ug_family_member_relation_details";

    /**
     * Builds a parameterized batch {@code WHERE member_id IN (?, ...)} SQL query ordered by {@code created_time ASC}.
     *
     * @param baseSelectSql base {@code SELECT ... FROM table} SQL fragment
     * @param memberIdCount number of bound {@code member_id} parameters (must be positive)
     * @return parameterized SQL query string
     */
    public String buildBatchSelectByMemberIdsQuery(String baseSelectSql, int memberIdCount) {
        if (memberIdCount <= 0) {
            throw new IllegalArgumentException("memberIdCount must be positive");
        }
        String placeholders = IntStream.range(0, memberIdCount)
                .mapToObj(i -> "?")
                .collect(Collectors.joining(", "));
        return baseSelectSql + " WHERE member_id IN (" + placeholders + ") ORDER BY created_time ASC";
    }
}
