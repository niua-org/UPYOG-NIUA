package org.egov.ewst.repository;

import digit.models.coremodels.user.AddressV2;
import org.egov.ewst.config.EwasteConfiguration;
import org.egov.ewst.models.EwasteApplication;
import org.egov.ewst.models.EwasteApplicationSearchCriteria;
import org.egov.ewst.repository.builder.EwasteApplicationQueryBuilder;
import org.egov.ewst.repository.rowmapper.EwasteApplicationRowMapper;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * DB-level integration test verifying {@link EwasteApplicationQueryBuilder} SQL
 * against {@link EwasteApplicationRowMapper} using an in-memory H2 database in PostgreSQL mode.
 */
class EwasteApplicationQueryAndMapperTest {

    private static JdbcTemplate jdbcTemplate;
    private static EwasteApplicationQueryBuilder queryBuilder;
    private static EwasteApplicationRowMapper rowMapper;

    @BeforeAll
    static void setUpDatabase() {
        DriverManagerDataSource dataSource = new DriverManagerDataSource();
        dataSource.setDriverClassName("org.h2.Driver");
        dataSource.setUrl("jdbc:h2:mem:ewaste_db_test;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1");
        dataSource.setUsername("sa");
        dataSource.setPassword("");

        jdbcTemplate = new JdbcTemplate(dataSource);
        jdbcTemplate.execute("CREATE TABLE IF NOT EXISTS eg_ew_requests ("
                + "id VARCHAR(64) PRIMARY KEY, tenantid VARCHAR(64), requestid VARCHAR(64), "
                + "calculatedamount VARCHAR(64), vendoruuid VARCHAR(64), transactionid VARCHAR(64), "
                + "payment_mode VARCHAR(64), pickupdate VARCHAR(64), finalamount VARCHAR(64), "
                + "requeststatus VARCHAR(64), user_uuid VARCHAR(64), address_id BIGINT, "
                + "alternate_mobile_no VARCHAR(256), additional_info VARCHAR(1024), "
                + "createdby VARCHAR(64), lastmodifiedby VARCHAR(64), createdtime BIGINT, lastmodifiedtime BIGINT)");
        jdbcTemplate.execute("CREATE TABLE IF NOT EXISTS eg_ew_ewastedetails ("
                + "id VARCHAR(64) PRIMARY KEY, ewid VARCHAR(64), productid VARCHAR(64), "
                + "productname VARCHAR(128), quantity VARCHAR(64), price VARCHAR(64))");
        jdbcTemplate.execute("CREATE TABLE IF NOT EXISTS eg_ew_ewastedocuments ("
                + "id VARCHAR(64) PRIMARY KEY, ewid VARCHAR(64), tenantid VARCHAR(64), "
                + "documenttype VARCHAR(64), filestoreid VARCHAR(64), documentuid VARCHAR(64), "
                + "active BOOLEAN, createdby VARCHAR(64), lastmodifiedby VARCHAR(64), "
                + "createdtime BIGINT, lastmodifiedtime BIGINT)");

        jdbcTemplate.update("DELETE FROM eg_ew_ewastedocuments");
        jdbcTemplate.update("DELETE FROM eg_ew_ewastedetails");
        jdbcTemplate.update("DELETE FROM eg_ew_requests");

        jdbcTemplate.update("INSERT INTO eg_ew_requests VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
                "ew-1", "pg.citya", "PG-EW-2026-001", "500.0", "vendor-1", "TXN-123",
                "UPI", "2026-12-17", "450.0", "REQUESTCOMPLETED", "user-uuid-1", 82985L,
                "enc-alt", null, "user-uuid-1", "emp-1", 1000L, 2000L);

        jdbcTemplate.update("INSERT INTO eg_ew_ewastedetails VALUES (?, ?, ?, ?, ?, ?)",
                "ewd-1", "ew-1", "p-1", "Video Camera", "1", "300.0");
        jdbcTemplate.update("INSERT INTO eg_ew_ewastedetails VALUES (?, ?, ?, ?, ?, ?)",
                "ewd-2", "ew-1", "p-2", "CPU Fan", "2", "200.0");

        jdbcTemplate.update("INSERT INTO eg_ew_ewastedocuments VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
                "doc-1", "ew-1", "pg.citya", "Photo1", "fs-1", "du-1", true, "user-uuid-1", "user-uuid-1", 1000L, 1000L);
        jdbcTemplate.update("INSERT INTO eg_ew_ewastedocuments VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
                "doc-2", "ew-1", "pg.citya", "Photo2", "fs-2", "du-2", true, "user-uuid-1", "user-uuid-1", 1000L, 1000L);

        EwasteConfiguration config = Mockito.mock(EwasteConfiguration.class);
        Mockito.when(config.getDefaultLimit()).thenReturn(10);
        Mockito.when(config.getDefaultOffset()).thenReturn(0);
        Mockito.when(config.getMaxSearchLimit()).thenReturn(100);
        queryBuilder = new EwasteApplicationQueryBuilder(config);
        rowMapper = new EwasteApplicationRowMapper();
    }

    @Test
    void searchQueryAndRowMapper_deduplicatesProductsAndMapsFields() {
        EwasteApplicationSearchCriteria criteria = EwasteApplicationSearchCriteria.builder()
                .tenantId("pg.citya")
                .requestId("PG-EW-2026-001")
                .build();
        List<Object> params = new ArrayList<>();
        String sql = queryBuilder.getEwasteApplicationSearchQuery(criteria, params);

        List<EwasteApplication> results = jdbcTemplate.query(sql, rowMapper, params.toArray());

        assertThat(results).hasSize(1);
        EwasteApplication app = results.get(0);
        assertThat(app.getId()).isEqualTo("ew-1");
        assertThat(app.getRequestId()).isEqualTo("PG-EW-2026-001");
        assertThat(app.getPaymentMode()).isEqualTo("UPI");
        assertThat(app.getUserUuid()).isEqualTo("user-uuid-1");
        assertThat(app.getAddressId()).isEqualTo(82985L);
        assertThat(app.getEwasteDetails()).hasSize(2);
        assertThat(app.getEwasteDetails()).extracting("id").containsExactlyInAnyOrder("ewd-1", "ewd-2");
        assertThat(app.getDocuments()).hasSize(2);
    }

    @Test
    void searchQueryAndRowMapper_filtersByUserUuidsInClause() {
        EwasteApplicationSearchCriteria criteria = EwasteApplicationSearchCriteria.builder()
                .tenantId("pg.citya")
                .userUuids(List.of("user-uuid-1", "user-uuid-2"))
                .build();
        List<Object> params = new ArrayList<>();
        String sql = queryBuilder.getEwasteApplicationSearchQuery(criteria, params);

        List<EwasteApplication> results = jdbcTemplate.query(sql, rowMapper, params.toArray());

        assertThat(results).hasSize(1);
        assertThat(results.get(0).getUserUuid()).isEqualTo("user-uuid-1");
    }
}
