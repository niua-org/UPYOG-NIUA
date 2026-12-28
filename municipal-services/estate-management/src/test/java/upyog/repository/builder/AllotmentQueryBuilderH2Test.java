package upyog.repository.builder;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import upyog.config.EstateConfiguration;
import upyog.repository.rowmapper.AllotmentRowmapper;
import upyog.web.models.Allotment;
import upyog.web.models.AllotmentSearchCriteria;

import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * H2 PostgreSQL-mode JDBC tests for {@link AllotmentQueryBuilder} and {@link AllotmentRowmapper}.
 */
class AllotmentQueryBuilderH2Test {

    private JdbcTemplate jdbcTemplate;
    private AllotmentQueryBuilder queryBuilder;
    private AllotmentRowmapper rowmapper;

    @BeforeEach
    void setUp() {
        DriverManagerDataSource ds = new DriverManagerDataSource();
        ds.setDriverClassName("org.h2.Driver");
        ds.setUrl("jdbc:h2:mem:estatetest;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1");
        jdbcTemplate = new JdbcTemplate(ds);

        jdbcTemplate.execute("DROP TABLE IF EXISTS ug_em_allotment_details");
        jdbcTemplate.execute("DROP TABLE IF EXISTS ug_em_asset_details");

        jdbcTemplate.execute("CREATE TABLE ug_em_asset_details (" +
                "asset_id VARCHAR(64) PRIMARY KEY, estate_no VARCHAR(16) NOT NULL UNIQUE, " +
                "tenant_id VARCHAR(100) NOT NULL, locality_code VARCHAR(100), locality VARCHAR(100), " +
                "createdtime BIGINT)");

        jdbcTemplate.execute("CREATE TABLE ug_em_allotment_details (" +
                "allotment_id VARCHAR(64) PRIMARY KEY, allotment_no VARCHAR(64), due_date DATE, " +
                "estate_no VARCHAR(64) NOT NULL, tenant_id VARCHAR(100), user_uuid VARCHAR(64), " +
                "allotee_name VARCHAR(200), mobile_number VARCHAR(15), alternate_contact_no VARCHAR(256), email_id VARCHAR(256), " +
                "agreement_start_date DATE, agreement_end_date DATE, duration INT, rate NUMERIC, " +
                "monthly_rent NUMERIC, advance_payment NUMERIC, allotment_date DATE, advance_payment_date DATE, " +
                "eoffice_file_no VARCHAR(100), asset_reference_no VARCHAR(100), property_type VARCHAR(100), " +
                "citizen_request_letter VARCHAR(100), allotment_letter VARCHAR(100), signed_deed VARCHAR(100), " +
                "billing_cycle VARCHAR(20), status VARCHAR(50), additional_details VARCHAR(2000), " +
                "createdby VARCHAR(64), lastmodifiedby VARCHAR(64), createdtime BIGINT, lastmodifiedtime BIGINT)");

        jdbcTemplate.update("INSERT INTO ug_em_asset_details VALUES ('A1', 'EST-1', 'pg.citya', 'LOC1', 'Sector 1', 1000)");
        jdbcTemplate.update("INSERT INTO ug_em_asset_details VALUES ('A2', 'EST-2', 'pg.citya', 'LOC2', 'Sector 2', 1001)");

        jdbcTemplate.update("INSERT INTO ug_em_allotment_details (allotment_id, allotment_no, estate_no, tenant_id, " +
                "user_uuid, status, additional_details, createdby, createdtime) " +
                "VALUES ('AL-1', 'AL-NO-1', 'EST-1', 'pg.citya', 'u-1', 'PENDING_FOR_PAYMENT', " +
                "'{\"encryptedEmailId\":\"enc-e1\"}', 'u-1', 1000)");
        jdbcTemplate.update("INSERT INTO ug_em_allotment_details (allotment_id, allotment_no, estate_no, tenant_id, " +
                "user_uuid, status, additional_details, createdby, createdtime) " +
                "VALUES ('AL-2', 'AL-NO-2', 'EST-2', 'pg.cityb', 'u-2', 'PENDING_FOR_PAYMENT', " +
                "NULL, 'u-2', 1001)");

        EstateConfiguration config = new EstateConfiguration();
        config.setDefaultLimit(10L);
        config.setDefaultOffset(0L);
        config.setMaxSearchLimit(100L);
        queryBuilder = new AllotmentQueryBuilder(config);
        rowmapper = new AllotmentRowmapper(new ObjectMapper());
    }

    @Test
    void searchAndCount_exactTenantAndMultiLocality_returnsExpectedRows() {
        AllotmentSearchCriteria criteria = new AllotmentSearchCriteria();
        criteria.setTenantId("pg.citya");
        criteria.setLocalityCodes(List.of("LOC1", "LOC2"));
        criteria.setUserUuids(List.of("u-1", "u-3"));

        List<Object> params = new ArrayList<>();
        String query = queryBuilder.getAllotmentSearchQuery(criteria, params);
        List<Allotment> results = jdbcTemplate.query(query, params.toArray(), rowmapper);

        assertThat(results).hasSize(1);
        assertThat(results.get(0).getAllotmentId()).isEqualTo("AL-1");
        assertThat(results.get(0).getUserUuid()).isEqualTo("u-1");

        List<Object> countParams = new ArrayList<>();
        String countQuery = queryBuilder.getAllotmentCountQuery(criteria, countParams);
        Long count = jdbcTemplate.queryForObject(countQuery, countParams.toArray(), Long.class);
        assertThat(count).isEqualTo(1L);
    }

    @Test
    void coalesceUpdate_whenEmailAndAltMobileNull_preservesStoredValues() {
        jdbcTemplate.update("UPDATE ug_em_allotment_details SET email_id = '12345|enc-email', " +
                "alternate_contact_no = '12345|enc-alt' WHERE allotment_id = 'AL-1'");

        jdbcTemplate.update("UPDATE ug_em_allotment_details SET status = 'PAID', " +
                "alternate_contact_no = COALESCE(?, alternate_contact_no), " +
                "email_id = COALESCE(?, email_id) WHERE allotment_id = ?",
                null, null, "AL-1");

        String email = jdbcTemplate.queryForObject(
                "SELECT email_id FROM ug_em_allotment_details WHERE allotment_id = 'AL-1'", String.class);
        String alt = jdbcTemplate.queryForObject(
                "SELECT alternate_contact_no FROM ug_em_allotment_details WHERE allotment_id = 'AL-1'", String.class);
        assertThat(email).isEqualTo("12345|enc-email");
        assertThat(alt).isEqualTo("12345|enc-alt");
    }
}
