package org.egov.garbageservice.repository.impl;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.introspect.Annotated;
import com.fasterxml.jackson.databind.introspect.JacksonAnnotationIntrospector;
import lombok.extern.slf4j.Slf4j;
import org.egov.garbageservice.config.GarbageServiceConfig;
import org.egov.garbageservice.kafka.Producer;
import org.egov.garbageservice.repository.GarbageRepository;
import org.egov.garbageservice.repository.builder.GarbageQueryBuilder;
import org.egov.garbageservice.repository.rowmapper.GarbageRowMapper;
import org.egov.garbageservice.web.models.garbage.*;
import org.egov.garbageservice.web.models.user.*;
import org.egov.garbageservice.web.models.workflow.*;
import org.egov.garbageservice.web.models.billing.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.util.ArrayList;
import java.util.List;

/**
 * Implementation of GarbageRepository executing JDBC queries against consolidated tables
 * and publishing persistence events to Kafka topics.
 */
@Repository
@Slf4j
public class GarbageRepositoryImpl implements GarbageRepository {

    private final Producer producer;
    private final GarbageQueryBuilder queryBuilder;
    private final GarbageRowMapper rowMapper;
    private final JdbcTemplate jdbcTemplate;
    private final GarbageServiceConfig config;
    private final ObjectMapper persisterMapper;

    @Autowired
    public GarbageRepositoryImpl(Producer producer, GarbageQueryBuilder queryBuilder,
                                 GarbageRowMapper rowMapper, JdbcTemplate jdbcTemplate,
                                 GarbageServiceConfig config, ObjectMapper objectMapper) {
        this.producer = producer;
        this.queryBuilder = queryBuilder;
        this.rowMapper = rowMapper;
        this.jdbcTemplate = jdbcTemplate;
        this.config = config;
        this.persisterMapper = objectMapper.copy()
                .setSerializationInclusion(JsonInclude.Include.ALWAYS)
                .setAnnotationIntrospector(new JacksonAnnotationIntrospector() {
                    /** Keeps null fields so the persister writes every column. */
                    @Override
                    public JsonInclude.Value findPropertyInclusion(Annotated a) {
                        return JsonInclude.Value.construct(JsonInclude.Include.ALWAYS, JsonInclude.Include.ALWAYS);
                    }
                });
    }

    private Object toPersisterPayload(Object payload) {
        try {
            String json = persisterMapper.writeValueAsString(payload);
            return persisterMapper.readValue(json, Object.class);
        } catch (Exception e) {
            log.warn("Failed to convert persister payload with full null inclusion, sending raw payload: {}", e.getMessage());
            return payload;
        }
    }

    /** {@inheritDoc} */
    @Override
    public void saveGarbageApplication(GarbageRequest garbageRequest) {
        log.info("Publishing save-garbage-application event for applications count: {}",
                garbageRequest.getGarbageApplications() != null ? garbageRequest.getGarbageApplications().size() : 0);
        producer.push(config.getSaveGarbageApplicationTopic(), toPersisterPayload(garbageRequest));
    }

    /** {@inheritDoc} */
    @Override
    public void updateGarbageApplication(GarbageRequest garbageRequest) {
        log.info("Publishing update-garbage-application event for applications count: {}",
                garbageRequest.getGarbageApplications() != null ? garbageRequest.getGarbageApplications().size() : 0);
        producer.push(config.getUpdateGarbageApplicationTopic(), toPersisterPayload(garbageRequest));
    }

    /** {@inheritDoc} */
    @Override
    public void saveConnectionLog(GarbageConnectionLog connectionLog) {
        log.info("Publishing save-garbage-connection-log for requestNo: {}", connectionLog.getRequestNo());
        producer.push(config.getSaveConnectionLogTopic(), toPersisterPayload(connectionLog));
    }

    /** {@inheritDoc} */
    @Override
    public void updateConnectionLog(GarbageConnectionLog connectionLog) {
        log.info("Publishing update-garbage-connection-log for requestNo: {}, workflowStatus: {}",
                connectionLog.getRequestNo(), connectionLog.getWorkflowStatus());
        producer.push(config.getUpdateConnectionLogTopic(), toPersisterPayload(connectionLog));
    }

    /** {@inheritDoc} */
    @Override
    public void saveMonthlyBill(GarbageMonthlyRentPayment monthlyRentPayment) {
        log.info("Publishing save-garbage-monthly-bill for billNo: {}", monthlyRentPayment.getBillNo());
        producer.push(config.getMonthlyRentPaymentSaveTopic(), toPersisterPayload(monthlyRentPayment));
    }

    /** {@inheritDoc} */
    @Override
    public void saveBillGenerate(GarbageBillGenerate billGenerate) {
        log.info("Publishing save-garbage-scheduler-log for garbageId: {}", billGenerate.getGarbageId());
        producer.push(config.getSchedulerLogTopic(), toPersisterPayload(billGenerate));
    }

    /** {@inheritDoc} */
    @Override
    public List<GarbageApplication> getGarbageApplications(GarbageSearchCriteria criteria) {
        List<Object> params = new ArrayList<>();
        String query = queryBuilder.buildSearchQuery(criteria, params);
        log.info("Executing getGarbageApplications query: {}", query);
        return jdbcTemplate.query(query, rowMapper, params.toArray());
    }

    /** {@inheritDoc} */
    @Override
    public Integer getApplicationsCount(GarbageSearchCriteria criteria) {
        List<Object> params = new ArrayList<>();
        String query = queryBuilder.buildCountQuery(criteria, params);
        log.info("Executing count query: {}", query);
        return jdbcTemplate.queryForObject(query, Integer.class, params.toArray());
    }

    /** {@inheritDoc} */
    @Override
    public List<GarbageConnectionLog> getConnectionLogs(String propertyId, String applicationNo) {
        StringBuilder query = new StringBuilder("SELECT * FROM ug_gc_connection_log WHERE 1=1 ");
        List<Object> params = new ArrayList<>();
        if (org.apache.commons.lang3.StringUtils.isNotBlank(propertyId)) {
            query.append(" AND property_id = ? ");
            params.add(propertyId);
        }
        if (org.apache.commons.lang3.StringUtils.isNotBlank(applicationNo)) {
            query.append(" AND application_no = ? ");
            params.add(applicationNo);
        }
        query.append(" ORDER BY created_time DESC");
        return jdbcTemplate.query(query.toString(), (rs, rowNum) -> {
            java.sql.Date effFrom = rs.getDate("effective_from");
            java.sql.Date effTo = rs.getDate("effective_to");
            return GarbageConnectionLog.builder()
                    .id(rs.getString("id"))
                    .garbageId(rs.getString("garbage_id"))
                    .applicationNo(rs.getString("application_no"))
                    .requestNo(rs.getString("request_no"))
                    .requestType(rs.getString("request_type"))
                    .scope(rs.getString("scope"))
                    .propertyId(rs.getString("property_id"))
                    .workflowStatus(rs.getString("workflow_status"))
                    .requestedByUuid(rs.getString("requested_by_uuid"))
                    .approvedByUuid(rs.getString("approved_by_uuid"))
                    .approvedTime(getNullableLong(rs, "approved_time"))
                    .rejectionReason(rs.getString("rejection_reason"))
                    .status(rs.getString("status"))
                    .reason(rs.getString("reason"))
                    .reasonDetails(rs.getString("reason_details"))
                    .effectiveFrom(effFrom != null ? effFrom.toLocalDate() : null)
                    .effectiveTo(effTo != null ? effTo.toLocalDate() : null)
                    .feeCharged(rs.getBigDecimal("fee_charged"))
                    .auditDetails(AuditDetails.builder()
                            .createdBy(rs.getString("created_by"))
                            .createdTime(getNullableLong(rs, "created_time"))
                            .lastModifiedBy(rs.getString("last_modified_by"))
                            .lastModifiedTime(getNullableLong(rs, "last_modified_time"))
                            .build())
                    .build();
        }, params.toArray());
    }

    /** {@inheritDoc} */
    @Override
    public List<GarbageMonthlyRentPayment> getMonthlyPayments(String applicationNo, String tenantId) {
        StringBuilder query = new StringBuilder("SELECT * FROM ug_gc_monthly_rent_payment WHERE application_no = ? ");
        List<Object> params = new ArrayList<>();
        params.add(applicationNo);
        if (org.apache.commons.lang3.StringUtils.isNotBlank(tenantId)) {
            query.append(" AND tenant = ? ");
            params.add(tenantId);
        }
        query.append(" ORDER BY period_from DESC, created_time DESC");
        return jdbcTemplate.query(query.toString(), (rs, rowNum) -> {
            java.sql.Date billDate = rs.getDate("bill_date");
            java.sql.Date periodFrom = rs.getDate("period_from");
            java.sql.Date periodTo = rs.getDate("period_to");
            return GarbageMonthlyRentPayment.builder()
                    .id(rs.getString("id"))
                    .garbageId(rs.getString("garbage_id"))
                    .applicationNo(rs.getString("application_no"))
                    .billNo(rs.getString("bill_no"))
                    .demandId(rs.getString("demand_id"))
                    .billDate(billDate != null ? billDate.toLocalDate() : null)
                    .periodFrom(periodFrom != null ? periodFrom.toLocalDate() : null)
                    .periodTo(periodTo != null ? periodTo.toLocalDate() : null)
                    .billAmount(rs.getBigDecimal("bill_amount"))
                    .paymentStatus(rs.getString("payment_status"))
                    .receiptNo(rs.getString("receipt_no"))
                    .paidAmount(rs.getBigDecimal("paid_amount"))
                    .paidDate(getNullableLong(rs, "paid_date"))
                    .paymentMode(rs.getString("payment_mode"))
                    .paidByUuid(rs.getString("paid_by_uuid"))
                    .penaltyAmount(rs.getBigDecimal("penalty_amount"))
                    .tenant(rs.getString("tenant"))
                    .auditDetails(AuditDetails.builder()
                            .createdBy(rs.getString("created_by"))
                            .createdTime(getNullableLong(rs, "created_time"))
                            .lastModifiedBy(rs.getString("last_modified_by"))
                            .lastModifiedTime(getNullableLong(rs, "last_modified_time"))
                            .build())
                    .build();
        }, params.toArray());
    }

    private Long getNullableLong(java.sql.ResultSet rs, String column) throws java.sql.SQLException {
        long val = rs.getLong(column);
        return rs.wasNull() ? null : val;
    }

}
