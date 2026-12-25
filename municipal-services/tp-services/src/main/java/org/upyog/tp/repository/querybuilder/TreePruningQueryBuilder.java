package org.upyog.tp.repository.querybuilder;

import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import org.egov.tracer.model.CustomException;
import org.springframework.stereotype.Component;
import org.springframework.util.ObjectUtils;
import org.springframework.util.StringUtils;
import org.upyog.tp.config.TreePruningConfiguration;
import org.upyog.tp.constant.TreePruningConstants;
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

        // Track WHERE emission explicitly because parameterless predicates (e.g. applicant_uuid IS NOT NULL)
        // leave preparedStmtList empty and would otherwise cause duplicate WHERE clauses when tenantId is omitted.
        boolean hasWhere = false;

        if (!ObjectUtils.isEmpty(criteria.getTenantId())) {
            hasWhere = addClauseIfRequired(query, hasWhere);
            query.append(" uptbd.tenant_id = ? ");
            preparedStmtList.add(criteria.getTenantId());
        }
        hasWhere = addClauseIfRequired(query, hasWhere);
        query.append(" uptbd.applicant_uuid IS NOT NULL ");
        if (!ObjectUtils.isEmpty(criteria.getBookingNo())) {
            hasWhere = addClauseIfRequired(query, hasWhere);

            String bookingNosPlaceholders = String.join(",", Collections.nCopies(criteria.getBookingNo().split(",").length, "?"));
            query.append(" uptbd.booking_no IN (").append(bookingNosPlaceholders).append(")");

            String[] bookingNumbers = criteria.getBookingNo().split(",");
            Collections.addAll(preparedStmtList, bookingNumbers);
        }

        if (!ObjectUtils.isEmpty(criteria.getMobileNumber())) {
            hasWhere = addClauseIfRequired(query, hasWhere);
            query.append(" uptbd.mobile_number = ? ");
            preparedStmtList.add(criteria.getMobileNumber());
        }

        if (!ObjectUtils.isEmpty(criteria.getUserUuids())) {
            hasWhere = addClauseIfRequired(query, hasWhere);
            String placeholders = String.join(",", Collections.nCopies(criteria.getUserUuids().size(), "?"));
            query.append(" uptbd.applicant_uuid IN (").append(placeholders).append(") ");
            preparedStmtList.addAll(criteria.getUserUuids());
        }

        Set<String> localities = collectLocalities(criteria);
        if (!localities.isEmpty()) {
            hasWhere = addClauseIfRequired(query, hasWhere);
            String placeholders = String.join(",", Collections.nCopies(localities.size(), "?"));
            query.append(" uptbd.locality_code IN (").append(placeholders).append(") ");
            preparedStmtList.addAll(localities);
        }

        if (!ObjectUtils.isEmpty(criteria.getStatus())) {
            hasWhere = addClauseIfRequired(query, hasWhere);
            query.append(" uptbd.booking_status = ? ");
            preparedStmtList.add(criteria.getStatus());
        }

        if (StringUtils.hasText(criteria.getFromDate())) {
            hasWhere = addClauseIfRequired(query, hasWhere);
            query.append(" uptbd.application_date >= ? ");
            preparedStmtList.add(parseDateToEpochMillis(criteria.getFromDate(), false));
        }

        if (StringUtils.hasText(criteria.getToDate())) {
            hasWhere = addClauseIfRequired(query, hasWhere);
            query.append(" uptbd.application_date <= ? ");
            preparedStmtList.add(parseDateToEpochMillis(criteria.getToDate(), true));
        }

        if (criteria.isCountCall()) {
            return query.toString();
        }

        return addPaginationWrapper(query.toString(), preparedStmtList, criteria);

    }

    /**
     * Collects distinct non-blank locality codes from {@code localityCode} (comma-separated)
     * and {@code localityCodes}.
     */
    private Set<String> collectLocalities(TreePruningBookingSearchCriteria criteria) {
        Set<String> localities = new LinkedHashSet<>();
        if (StringUtils.hasText(criteria.getLocalityCode())) {
            for (String token : criteria.getLocalityCode().split(",")) {
                if (StringUtils.hasText(token)) {
                    localities.add(token.trim());
                }
            }
        }
        if (!ObjectUtils.isEmpty(criteria.getLocalityCodes())) {
            for (String item : criteria.getLocalityCodes()) {
                if (StringUtils.hasText(item)) {
                    for (String token : item.split(",")) {
                        if (StringUtils.hasText(token)) {
                            localities.add(token.trim());
                        }
                    }
                }
            }
        }
        return localities;
    }

    /**
     * Appends {@code WHERE} for the first predicate or {@code AND} for subsequent predicates.
     *
     * @param query    the SQL query builder
     * @param hasWhere whether a {@code WHERE} clause has already been appended
     * @return {@code true} indicating a {@code WHERE} clause is now present
     */
    private boolean addClauseIfRequired(StringBuilder query, boolean hasWhere) {
        if (!hasWhere) {
            query.append(" WHERE ");
        } else {
            query.append(" AND ");
        }
        return true;
    }

    /**
     * Parses a date filter value (epoch milliseconds or ISO {@code yyyy-MM-dd}) into epoch milliseconds.
     *
     * @param value    the raw date filter string
     * @param endOfDay {@code true} to resolve ISO dates to end-of-day UTC ({@code 23:59:59.999})
     * @return epoch milliseconds
     */
    private long parseDateToEpochMillis(String value, boolean endOfDay) {
        String trimmed = value.trim();
        if (trimmed.matches("\\d+")) {
            return Long.parseLong(trimmed);
        }
        try {
            LocalDate date = LocalDate.parse(trimmed);
            return endOfDay
                    ? date.plusDays(1).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli() - 1
                    : date.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli();
        } catch (Exception e) {
            throw new CustomException(TreePruningConstants.INVALID_DATE, "Invalid date filter value: " + trimmed);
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
