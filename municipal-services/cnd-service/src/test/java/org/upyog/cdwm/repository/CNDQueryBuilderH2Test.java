package org.upyog.cdwm.repository;

import static org.junit.jupiter.api.Assertions.*;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.embedded.EmbeddedDatabase;
import org.springframework.jdbc.datasource.embedded.EmbeddedDatabaseBuilder;
import org.springframework.jdbc.datasource.embedded.EmbeddedDatabaseType;
import org.upyog.cdwm.config.CNDConfiguration;
import org.upyog.cdwm.repository.querybuilder.CNDServiceQueryBuilder;
import org.upyog.cdwm.repository.row_mapper.CNDApplicationDetailRowmapper;
import org.upyog.cdwm.web.models.CNDApplicationDetail;
import org.upyog.cdwm.web.models.CNDServiceSearchCriteria;

class CNDQueryBuilderH2Test {

    @Test
    void queryBuilderAndRowMapper_workOnH2PostgreSqlMode() {
        EmbeddedDatabase db = new EmbeddedDatabaseBuilder()
                .setType(EmbeddedDatabaseType.H2)
                .build();
        try {
            JdbcTemplate jdbcTemplate = new JdbcTemplate(db);
            jdbcTemplate.execute("SET MODE PostgreSQL");
            jdbcTemplate.execute(
                    "CREATE TABLE ug_cnd_application_details (" +
                    "application_id VARCHAR(64) PRIMARY KEY, tenant_id VARCHAR(64), " +
                    "application_number VARCHAR(64), application_type VARCHAR(50), " +
                    "vehicle_type VARCHAR(50), locality VARCHAR(64), type_of_construction VARCHAR(255), " +
                    "deposit_centre_details TEXT, applicant_detail_id VARCHAR(64), " +
                    "requested_pickup_date DATE, address_detail_id VARCHAR(64), " +
                    "application_status VARCHAR(50), additional_details VARCHAR(255), " +
                    "house_area BIGINT, construction_from_date DATE, construction_to_date DATE, " +
                    "property_type VARCHAR(255), total_waste_quantity DECIMAL(10,2), no_of_trips INTEGER, " +
                    "vehicle_id VARCHAR(64), vendor_id VARCHAR(64), pickup_date DATE, " +
                    "completed_on TIMESTAMP, applicant_mobile_number VARCHAR(50), " +
                    "created_by VARCHAR(64), last_modified_by VARCHAR(64), " +
                    "created_time BIGINT, last_modified_time BIGINT, created_by_usertype VARCHAR(50), " +
                    "user_uuid VARCHAR(64), address_id BIGINT, alternate_mobile_no VARCHAR(50))");

            jdbcTemplate.update(
                    "INSERT INTO ug_cnd_application_details (application_id, tenant_id, application_number, " +
                    "applicant_detail_id, user_uuid, address_id, alternate_mobile_no, created_time) " +
                    "VALUES ('app-1', 'pb.amritsar', 'CND-001', 'app-det-1', 'uuid-123', 42, 'enc-alt', 1000)");

            CNDConfiguration config = new CNDConfiguration() {
                @Override
                public Integer getDefaultOffset() {
                    return 0;
                }

                @Override
                public Integer getDefaultLimit() {
                    return 10;
                }

                @Override
                public Integer getMaxSearchLimit() {
                    return 50;
                }
            };

            CNDServiceQueryBuilder qb = new CNDServiceQueryBuilder(config);
            List<Object> params = new ArrayList<>();
            CNDServiceSearchCriteria criteria = CNDServiceSearchCriteria.builder()
                    .tenantId("pb.amritsar")
                    .userUuids(Collections.singletonList("uuid-123"))
                    .build();

            String sql = qb.getCNDApplicationQuery(criteria, params);
            List<CNDApplicationDetail> results = jdbcTemplate.query(
                    sql, new CNDApplicationDetailRowmapper(), params.toArray());

            assertNotNull(results);
            assertEquals(1, results.size());
            assertEquals("uuid-123", results.get(0).getUserUuid());
            assertEquals(42L, results.get(0).getAddressId());
            assertEquals("enc-alt", results.get(0).getAlternateMobileNo());
        } finally {
            db.shutdown();
        }
    }
}
