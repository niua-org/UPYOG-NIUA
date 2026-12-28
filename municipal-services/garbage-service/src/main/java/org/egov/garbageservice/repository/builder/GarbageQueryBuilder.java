package org.egov.garbageservice.repository.builder;

import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.egov.garbageservice.util.GrbgConstants;
import org.egov.garbageservice.web.models.garbage.GarbageSearchCriteria;
import org.springframework.stereotype.Component;
import org.springframework.util.CollectionUtils;

import java.util.List;

/**
 * Query builder targeting the consolidated relational database schema:
 * ug_gc_application, ug_gc_specification, ug_gc_document, and ug_gc_connection_log.
 */
@Component
@Slf4j
public class GarbageQueryBuilder {

    private static final String SELECT_COLUMNS = "SELECT "
            + "app.id as app_id, app.owner_uuid as app_owner_uuid, app.tenant_uuid as app_tenant_uuid, "
            + "app.application_no as app_application_no, app.parent_application_no as app_parent_application_no, "
            + "app.old_garbage_no as app_old_garbage_no, app.garbage_no as app_garbage_no, "
            + "app.property_id as app_property_id, app.floor_no as app_floor_no, app.status as app_status, "
            + "app.connection_status as app_connection_status, app.arrears as app_arrears, app.tenant as app_tenant, "
            + "app.business_service as app_business_service, app.channel as app_channel, app.due_date as app_due_date, "
            + "app.payment_status as app_payment_status, app.payment_amount as app_payment_amount, app.approval_date as app_approval_date, "
            + "app.additional_detail as app_additional_detail, app.created_by as app_created_by, app.created_time as app_created_time, "
            + "app.last_modified_by as app_last_modified_by, app.last_modified_time as app_last_modified_time, "
            + "spec.id as spec_id, spec.garbage_id as spec_garbage_id, spec.old_garbage_no as spec_old_garbage_no, "
            + "spec.collection_type as spec_collection_type, spec.property_type as spec_property_type, "
            + "spec.sub_category as spec_sub_category, spec.sub_category_type as spec_sub_category_type, "
            + "spec.category as spec_category, spec.no_of_units as spec_no_of_units, spec.special_category as spec_special_category, "
            + "spec.floor_no as spec_floor_no, spec.is_inheritance as spec_is_inheritance, "
            + "doc.document_detail_id as doc_document_detail_id, doc.garbage_id as doc_garbage_id, "
            + "doc.document_type as doc_document_type, doc.file_store_id as doc_file_store_id, "
            + "doc.created_by as doc_created_by, doc.created_time as doc_created_time, "
            + "doc.last_modified_by as doc_last_modified_by, doc.last_modified_time as doc_last_modified_time, "
            + "clog.id as clog_id, clog.garbage_id as clog_garbage_id, clog.application_no as clog_application_no, "
            + "clog.request_no as clog_request_no, clog.status as clog_status, clog.reason as clog_reason, "
            + "clog.request_type as clog_request_type, clog.scope as clog_scope, clog.property_id as clog_property_id, "
            + "clog.workflow_status as clog_workflow_status, clog.requested_by_uuid as clog_requested_by_uuid, "
            + "clog.approved_by_uuid as clog_approved_by_uuid, clog.approved_time as clog_approved_time, "
            + "clog.rejection_reason as clog_rejection_reason, "
            + "clog.reason_details as clog_reason_details, "
            + "clog.effective_from as clog_effective_from, clog.effective_to as clog_effective_to, "
            + "clog.fee_charged as clog_fee_charged, clog.created_by as clog_created_by, clog.created_time as clog_created_time, "
            + "clog.last_modified_by as clog_last_modified_by, clog.last_modified_time as clog_last_modified_time ";

    private static final String JOINS = "LEFT OUTER JOIN ug_gc_specification spec ON spec.garbage_id = app.id "
            + "LEFT OUTER JOIN ug_gc_document doc ON doc.garbage_id = app.id "
            + "LEFT OUTER JOIN ug_gc_connection_log clog ON clog.garbage_id = app.id ";

    private static final String COUNT_QUERY = "SELECT count(DISTINCT app.id) FROM ug_gc_application app "
            + "LEFT OUTER JOIN ug_gc_specification spec ON spec.garbage_id = app.id ";

    /**
     * Builds the application search SQL and appends bind values to params.
     * Scheduler calls return every matching row. Other calls page distinct applications first.
     *
     * @param criteria search filters
     * @param params bind values, appended in query order
     * @return SQL text
     */
    public String buildSearchQuery(GarbageSearchCriteria criteria, List<Object> params) {
        String orderDirection = "ASC".equalsIgnoreCase(criteria.getOrderBy()) ? "ASC" : "DESC";

        if (Boolean.TRUE.equals(criteria.getIsSchedulerCall())) {
            StringBuilder query = new StringBuilder(SELECT_COLUMNS)
                    .append("FROM ug_gc_application app ")
                    .append(JOINS);
            buildWhereClause(query, criteria, params);
            query.append(" ORDER BY app.created_time ").append(orderDirection).append(", clog.created_time DESC");
            return query.toString();
        }

        StringBuilder innerWhere = new StringBuilder();
        buildWhereClause(innerWhere, criteria, params);

        long limit = criteria.getLimit() != null ? criteria.getLimit() : 50;
        long offset = criteria.getOffset() != null ? criteria.getOffset() : 0;
        params.add(limit);
        params.add(offset);

        return SELECT_COLUMNS
                + "FROM (SELECT app.id FROM ug_gc_application app "
                + "LEFT OUTER JOIN ug_gc_specification spec ON spec.garbage_id = app.id "
                + innerWhere
                + " GROUP BY app.id, app.created_time "
                + " ORDER BY app.created_time " + orderDirection + " LIMIT ? OFFSET ?) paged_app "
                + "INNER JOIN ug_gc_application app ON app.id = paged_app.id "
                + JOINS
                + " ORDER BY app.created_time " + orderDirection + ", clog.created_time DESC";
    }

    /**
     * Builds the distinct-application count SQL and appends bind values to params.
     *
     * @param criteria search filters
     * @param params bind values, appended in query order
     * @return SQL text
     */
    public String buildCountQuery(GarbageSearchCriteria criteria, List<Object> params) {
        StringBuilder query = new StringBuilder(COUNT_QUERY);
        buildWhereClause(query, criteria, params);
        return query.toString();
    }

    private void buildWhereClause(StringBuilder query, GarbageSearchCriteria criteria, List<Object> params) {
        query.append(" WHERE 1=1 ");

        if (StringUtils.isNotBlank(criteria.getTenantId())) {
            if (criteria.getTenantId().split("\\.").length == 1) {
                query.append(" AND app.tenant LIKE ? ");
                params.add(criteria.getTenantId() + "%");
            } else {
                query.append(" AND app.tenant = ? ");
                params.add(criteria.getTenantId());
            }
        }

        List<String> appNos = criteria.getResolvedApplicationNumbers();
        if (!CollectionUtils.isEmpty(appNos)) {
            query.append(" AND (app.application_no IN (")
                    .append(createQueryPlaceholders(appNos.size()))
                    .append(") OR EXISTS (SELECT 1 FROM ug_gc_connection_log cl_search WHERE cl_search.garbage_id = app.id AND cl_search.request_no IN (")
                    .append(createQueryPlaceholders(appNos.size()))
                    .append("))) ");
            params.addAll(appNos);
            params.addAll(appNos);
        }

        List<String> grbgNos = criteria.getResolvedGarbageNumbers();
        if (!CollectionUtils.isEmpty(grbgNos)) {
            query.append(" AND (app.garbage_no IN (")
                    .append(createQueryPlaceholders(grbgNos.size()))
                    .append(") OR app.old_garbage_no IN (")
                    .append(createQueryPlaceholders(grbgNos.size()))
                    .append(") OR spec.old_garbage_no IN (")
                    .append(createQueryPlaceholders(grbgNos.size()))
                    .append(")) ");
            params.addAll(grbgNos);
            params.addAll(grbgNos);
            params.addAll(grbgNos);
        }

        List<String> propIds = criteria.getResolvedPropertyIds();
        if (!CollectionUtils.isEmpty(propIds)) {
            query.append(" AND app.property_id IN (")
                    .append(createQueryPlaceholders(propIds.size()))
                    .append(") ");
            params.addAll(propIds);
        }

        List<String> ownerUuids = criteria.getResolvedOwnerUuids();
        List<String> tenantUuids = criteria.getResolvedTenantUuids();

        String resolvedOwnerType = criteria.getResolvedOwnerType();
        if (GrbgConstants.PROPERTY_TYPE_OWNER.equalsIgnoreCase(resolvedOwnerType)) {
            if (!CollectionUtils.isEmpty(ownerUuids)) {
                query.append(" AND (app.owner_uuid IN (")
                        .append(createQueryPlaceholders(ownerUuids.size()))
                        .append(") OR app.created_by IN (")
                        .append(createQueryPlaceholders(ownerUuids.size()))
                        .append(")) ");
                params.addAll(ownerUuids);
                params.addAll(ownerUuids);
            }
        } else if (GrbgConstants.PROPERTY_TYPE_TENANT.equalsIgnoreCase(resolvedOwnerType)) {
            if (!CollectionUtils.isEmpty(tenantUuids)) {
                query.append(" AND app.tenant_uuid IN (")
                        .append(createQueryPlaceholders(tenantUuids.size()))
                        .append(") ");
                params.addAll(tenantUuids);
            }
            query.append(" AND (spec.property_type = '").append(GrbgConstants.PROPERTY_TYPE_TENANT).append("' OR app.tenant_uuid IS NOT NULL OR app.parent_application_no IS NOT NULL) ");
        } else {
            if (!CollectionUtils.isEmpty(ownerUuids) && !CollectionUtils.isEmpty(tenantUuids)) {
                query.append(" AND (app.owner_uuid IN (")
                        .append(createQueryPlaceholders(ownerUuids.size()))
                        .append(") OR app.tenant_uuid IN (")
                        .append(createQueryPlaceholders(tenantUuids.size()))
                        .append(")) ");
                params.addAll(ownerUuids);
                params.addAll(tenantUuids);
            } else if (!CollectionUtils.isEmpty(ownerUuids)) {
                query.append(" AND app.owner_uuid IN (")
                        .append(createQueryPlaceholders(ownerUuids.size()))
                        .append(") ");
                params.addAll(ownerUuids);
            } else if (!CollectionUtils.isEmpty(tenantUuids)) {
                query.append(" AND app.tenant_uuid IN (")
                        .append(createQueryPlaceholders(tenantUuids.size()))
                        .append(") ");
                params.addAll(tenantUuids);
            }
        }

        if (!CollectionUtils.isEmpty(criteria.getStatus())) {
            query.append(" AND app.status IN (")
                    .append(createQueryPlaceholders(criteria.getStatus().size()))
                    .append(") ");
            params.addAll(criteria.getStatus());
        }

        List<String> connectionStatuses = criteria.getResolvedConnectionStatuses();
        if (!CollectionUtils.isEmpty(connectionStatuses)) {
            query.append(" AND app.connection_status IN (")
                    .append(createQueryPlaceholders(connectionStatuses.size()))
                    .append(") ");
            params.addAll(connectionStatuses);
        }

        List<String> paymentStatuses = criteria.getResolvedPaymentStatuses();
        if (!CollectionUtils.isEmpty(paymentStatuses)) {
            query.append(" AND app.payment_status IN (")
                    .append(createQueryPlaceholders(paymentStatuses.size()))
                    .append(") ");
            params.addAll(paymentStatuses);
        }

        if (StringUtils.isNotBlank(criteria.getChannel())) {
            query.append(" AND app.channel = ? ");
            params.add(criteria.getChannel());
        }

        if (StringUtils.isNotBlank(criteria.getBusinessService())) {
            query.append(" AND app.business_service = ? ");
            params.add(criteria.getBusinessService());
        }

        if (criteria.getFromDate() != null) {
            query.append(" AND app.created_time >= ? ");
            params.add(criteria.getFromDate());
        }

        if (criteria.getToDate() != null) {
            query.append(" AND app.created_time <= ? ");
            params.add(criteria.getToDate());
        }

        if (!CollectionUtils.isEmpty(criteria.getCreatedBy())) {
            query.append(" AND app.created_by IN (")
                    .append(createQueryPlaceholders(criteria.getCreatedBy().size()))
                    .append(") ");
            params.addAll(criteria.getCreatedBy());
        }
    }

    private String createQueryPlaceholders(int count) {
        StringBuilder builder = new StringBuilder();
        for (int i = 0; i < count; i++) {
            builder.append("?");
            if (i < count - 1) {
                builder.append(",");
            }
        }
        return builder.toString();
    }
}
