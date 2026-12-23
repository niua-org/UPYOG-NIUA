package org.upyog.tp.repository.querybuilder;

import java.util.Collections;
import java.util.List;

import org.springframework.stereotype.Component;
import org.springframework.util.ObjectUtils;
import org.upyog.tp.config.TreePruningConfiguration;
import org.upyog.tp.web.models.treePruning.TreePruningBookingSearchCriteria;

/**
 * Builds dynamic parameterized SQL queries for searching and counting Tree Pruning bookings.
 */
@Component
public class TreePruningQueryBuilder {

    private final TreePruningConfiguration treePruningConfiguration;

    /**
     * Constructs a {@link TreePruningQueryBuilder} with the given configuration.
     *
     * @param treePruningConfiguration the tree pruning configuration
     */
    public TreePruningQueryBuilder(TreePruningConfiguration treePruningConfiguration) {
        this.treePruningConfiguration = treePruningConfiguration;
    }

    private static final String TREE_PRUNING_BOOKING_DETAILS_SEARCH_QUERY_WITH_PROFILE = (
            "SELECT uptbd.booking_id, booking_no, applicant_uuid, mobile_number, locality_code, reason_for_pruning, " +
                    "latitude, longitude, payment_date, application_date, booking_createdby, payment_receipt_filestore_id, " +
                    "address_detail_id, booking_status, uptbd.additional_details, uptbd.createdby, uptbd.lastmodifiedby, uptbd.createdtime, " +
                    "uptbd.lastmodifiedtime, uptbd.tenant_id, " +
                    "doc.document_detail_id, doc.document_type, doc.filestore_id " +
                    "FROM public.upyog_rs_tree_pruning_booking_detail uptbd " +
                    "LEFT JOIN public.upyog_rs_tree_pruning_document_detail doc ON uptbd.booking_id = doc.booking_id"
    );

    private static final String PAGINATION_WRAPPER =
            "SELECT * FROM (SELECT *, ROW_NUMBER() OVER (ORDER BY createdtime DESC) AS offset_ FROM ({}) result) result_offset " +
                    "WHERE offset_ > ? AND offset_ <= ?";

    private static final String TREE_PRUNING_BOOKING_COUNT =
            "SELECT count(uptbd.booking_id) FROM upyog_rs_tree_pruning_booking_detail uptbd";


    /**
     * Builds the parameterized SQL query for searching or counting Tree Pruning bookings.
     *
     * @param criteria         the search criteria
     * @param preparedStmtList list populated with positional query parameters
     * @return the constructed SQL query string
     */
    public String getTreePruningQuery(TreePruningBookingSearchCriteria criteria, List<Object> preparedStmtList) {

        StringBuilder query;

        if (!criteria.isCountCall()) {
            query = new StringBuilder(TREE_PRUNING_BOOKING_DETAILS_SEARCH_QUERY_WITH_PROFILE);
        } else {
            query = new StringBuilder(TREE_PRUNING_BOOKING_COUNT);
        }

        if (!ObjectUtils.isEmpty(criteria.getTenantId())) {
            addClauseIfRequired(query, preparedStmtList);
            query.append(" uptbd.tenant_id = ? ");
            preparedStmtList.add(criteria.getTenantId());
        }
        addClauseIfRequired(query, preparedStmtList);
        query.append(" uptbd.applicant_uuid IS NOT NULL ");
        if (!ObjectUtils.isEmpty(criteria.getBookingNo())) {
            addClauseIfRequired(query, preparedStmtList);

            String bookingNosPlaceholders = String.join(",", Collections.nCopies(criteria.getBookingNo().split(",").length, "?"));
            query.append(" uptbd.booking_no IN (").append(bookingNosPlaceholders).append(")");

            String[] bookingNumbers = criteria.getBookingNo().split(",");
            Collections.addAll(preparedStmtList, bookingNumbers);
        }

        if (!ObjectUtils.isEmpty(criteria.getMobileNumber())) {
            addClauseIfRequired(query, preparedStmtList);
            query.append(" uptbd.mobile_number = ? ");
            preparedStmtList.add(criteria.getMobileNumber());
        }

        if (!ObjectUtils.isEmpty(criteria.getUserUuids())) {
            addClauseIfRequired(query, preparedStmtList);
            String placeholders = String.join(",", Collections.nCopies(criteria.getUserUuids().size(), "?"));
            query.append(" uptbd.applicant_uuid IN (").append(placeholders).append(") ");
            preparedStmtList.addAll(criteria.getUserUuids());
        }

        if(!ObjectUtils.isEmpty(criteria.getLocalityCode())){
            addClauseIfRequired(query, preparedStmtList);
            query.append(" uptbd.locality_code = ? ");
            preparedStmtList.add(criteria.getLocalityCode());
        }

        if (!ObjectUtils.isEmpty(criteria.getStatus())) {
            addClauseIfRequired(query, preparedStmtList);
            query.append(" uptbd.booking_status = ? ");
            preparedStmtList.add(criteria.getStatus());
        }

        if (criteria.isCountCall()) {
            return query.toString();
        }

        return addPaginationWrapper(query.toString(), preparedStmtList, criteria);

    }

    private void addClauseIfRequired(StringBuilder query, List<Object> preparedStmtList) {
        if (preparedStmtList.isEmpty()) {
            query.append(" WHERE ");
        } else {
            query.append(" AND ");
        }
    }

    private String addPaginationWrapper(String query, List<Object> preparedStmtList,
                                        TreePruningBookingSearchCriteria criteria) {

        int limit = treePruningConfiguration.getDefaultLimit();
        int offset = treePruningConfiguration.getDefaultOffset();
        String finalQuery = PAGINATION_WRAPPER.replace("{}", query);

        if (criteria.getLimit() == null && criteria.getOffset() == null) {
            limit = treePruningConfiguration.getMaxSearchLimit();
        }

        if (criteria.getLimit() != null && criteria.getLimit() <= treePruningConfiguration.getMaxSearchLimit()) {
            limit = criteria.getLimit();
        }

        if (criteria.getLimit() != null && criteria.getLimit() > treePruningConfiguration.getMaxSearchLimit()) {
            limit = treePruningConfiguration.getMaxSearchLimit();
        }

        if (criteria.getOffset() != null) {
            offset = criteria.getOffset();
        }

        if (limit == -1) {
            finalQuery = finalQuery.replace("WHERE offset_ > ? AND offset_ <= ?", "");
        } else {
            preparedStmtList.add(offset);
            preparedStmtList.add(offset+limit);
        }

        return finalQuery;

    }

}
