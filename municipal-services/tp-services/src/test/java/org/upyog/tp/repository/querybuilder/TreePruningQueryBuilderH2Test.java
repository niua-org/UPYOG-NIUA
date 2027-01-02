package org.upyog.tp.repository.querybuilder;

import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.upyog.tp.config.TreePruningConfiguration;
import org.upyog.tp.repository.rowMapper.GenericRowMapper;
import org.upyog.tp.web.models.treePruning.TreePruningBookingDetail;
import org.upyog.tp.web.models.treePruning.TreePruningBookingSearchCriteria;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

/**
 * H2 PostgreSQL-mode integration tests for {@link TreePruningQueryBuilder} and {@link GenericRowMapper}.
 */
class TreePruningQueryBuilderH2Test {

    @Test
    void queryBuilderAndGenericRowMapper_withH2PostgreSqlMode_returnsMatchingBooking() {
        DriverManagerDataSource dataSource = new DriverManagerDataSource();
        dataSource.setDriverClassName("org.h2.Driver");
        dataSource.setUrl("jdbc:h2:mem:tp_test_" + UUID.randomUUID()
                + ";MODE=PostgreSQL;DB_CLOSE_DELAY=-1;INIT=CREATE SCHEMA IF NOT EXISTS public");
        dataSource.setUsername("sa");
        dataSource.setPassword("");

        JdbcTemplate jdbcTemplate = new JdbcTemplate(dataSource);
        jdbcTemplate.execute("CREATE TABLE IF NOT EXISTS public.upyog_rs_tree_pruning_booking_detail (" +
                "booking_id VARCHAR(64) PRIMARY KEY, booking_no VARCHAR(30), applicant_uuid VARCHAR(64), " +
                "mobile_number VARCHAR(20), locality_code VARCHAR(30), reason_for_pruning VARCHAR(255), " +
                "latitude NUMERIC(10,8), longitude NUMERIC(11,8), payment_date BIGINT, application_date BIGINT, " +
                "booking_createdby VARCHAR(64), " +
                "payment_receipt_filestore_id VARCHAR(64), address_detail_id VARCHAR(64), booking_status VARCHAR(64), " +
                "additional_details VARCHAR(1000), createdby VARCHAR(64), lastmodifiedby VARCHAR(64), " +
                "createdtime BIGINT, lastmodifiedtime BIGINT, tenant_id VARCHAR(64))");
        jdbcTemplate.execute("CREATE TABLE IF NOT EXISTS public.upyog_rs_tree_pruning_document_detail (" +
                "document_detail_id VARCHAR(64) PRIMARY KEY, booking_id VARCHAR(64), document_type VARCHAR(64), filestore_id VARCHAR(64))");

        jdbcTemplate.update("INSERT INTO public.upyog_rs_tree_pruning_booking_detail " +
                "(booking_id, booking_no, applicant_uuid, address_detail_id, locality_code, " +
                "reason_for_pruning, booking_status, application_date, createdtime, tenant_id) " +
                "VALUES ('bk-1', 'TP-001', 'usr-1', '101', 'LOC-1', 'Overgrown', 'BOOKED', 5000, 1000, 'pg.citya')");

        TreePruningConfiguration config = new TreePruningConfiguration();
        config.setDefaultLimit(10);
        config.setDefaultOffset(0);
        config.setMaxSearchLimit(50);
        TreePruningQueryBuilder queryBuilder = new TreePruningQueryBuilder(config);

        TreePruningBookingSearchCriteria criteria = TreePruningBookingSearchCriteria.builder()
                .tenantId("pg.citya")
                .userUuids(Collections.singletonList("usr-1"))
                .build();

        List<Object> params = new ArrayList<>();
        String sql = queryBuilder.getTreePruningQuery(criteria, params);
        List<TreePruningBookingDetail> results = jdbcTemplate.query(
                sql, new GenericRowMapper<>(TreePruningBookingDetail.class), params.toArray());

        assertNotNull(results);
        assertEquals(1, results.size());
        assertEquals("bk-1", results.get(0).getBookingId());
        assertEquals("usr-1", results.get(0).getApplicantUuid());
        assertEquals("101", results.get(0).getAddressDetailId());

        for (String wildcardTenant : new String[]{"%", "_", "pg"}) {
            List<Object> wildcardParams = new ArrayList<>();
            String wildcardSql = queryBuilder.getTreePruningQuery(
                    TreePruningBookingSearchCriteria.builder().tenantId(wildcardTenant).build(),
                    wildcardParams);
            List<TreePruningBookingDetail> wildcardResults = jdbcTemplate.query(
                    wildcardSql, new GenericRowMapper<>(TreePruningBookingDetail.class), wildcardParams.toArray());
            assertEquals(0, wildcardResults.size(), "Wildcard/prefix tenantId should not match pg.citya: " + wildcardTenant);
        }

        // No tenantId + bookingNo (e.g. PaymentUpdateConsumer) must produce valid WHERE ... AND ... SQL
        List<Object> noTenantParams = new ArrayList<>();
        String noTenantSql = queryBuilder.getTreePruningQuery(
                TreePruningBookingSearchCriteria.builder().bookingNo("TP-001").build(),
                noTenantParams);
        List<TreePruningBookingDetail> noTenantResults = jdbcTemplate.query(
                noTenantSql, new GenericRowMapper<>(TreePruningBookingDetail.class), noTenantParams.toArray());
        assertEquals(1, noTenantResults.size());
        assertEquals("bk-1", noTenantResults.get(0).getBookingId());

        // Date-range filtering on application_date
        List<Object> inRangeParams = new ArrayList<>();
        String inRangeSql = queryBuilder.getTreePruningQuery(
                TreePruningBookingSearchCriteria.builder().fromDate("4000").toDate("6000").build(),
                inRangeParams);
        assertEquals(1, jdbcTemplate.query(
                inRangeSql, new GenericRowMapper<>(TreePruningBookingDetail.class), inRangeParams.toArray()).size());

        List<Object> outOfRangeParams = new ArrayList<>();
        String outOfRangeSql = queryBuilder.getTreePruningQuery(
                TreePruningBookingSearchCriteria.builder().fromDate("6001").toDate("7000").build(),
                outOfRangeParams);
        assertEquals(0, jdbcTemplate.query(
                outOfRangeSql, new GenericRowMapper<>(TreePruningBookingDetail.class), outOfRangeParams.toArray()).size());

        // Search by list of localities (localityCodes) and comma-separated localityCode
        List<Object> localityListParams = new ArrayList<>();
        String localityListSql = queryBuilder.getTreePruningQuery(
                TreePruningBookingSearchCriteria.builder().localityCodes(Arrays.asList("LOC-2", "LOC-1")).build(),
                localityListParams);
        assertEquals(1, jdbcTemplate.query(
                localityListSql, new GenericRowMapper<>(TreePruningBookingDetail.class), localityListParams.toArray()).size());

        List<Object> localityCsvParams = new ArrayList<>();
        String localityCsvSql = queryBuilder.getTreePruningQuery(
                TreePruningBookingSearchCriteria.builder().localityCode("LOC-2, LOC-3").build(),
                localityCsvParams);
        assertEquals(0, jdbcTemplate.query(
                localityCsvSql, new GenericRowMapper<>(TreePruningBookingDetail.class), localityCsvParams.toArray()).size());
    }
}
