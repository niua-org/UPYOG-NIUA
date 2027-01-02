package upyog.repository.builder;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.util.CollectionUtils;
import org.springframework.util.StringUtils;
import upyog.config.EstateConfiguration;
import upyog.util.EstateUtil;
import upyog.web.models.AllotmentSearchCriteria;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.stream.Collectors;

/**
 * Builds parameterized SQL queries for searching and counting estate allotments.
 */
@Component
@RequiredArgsConstructor
public class AllotmentQueryBuilder {

    private final EstateConfiguration estateConfiguration;

    private static final String BASE_SEARCH_QUERY = "SELECT " +
            "allotment_id, allotment_no, due_date, estate_no, tenant_id, user_uuid, " +
            "allotee_name, mobile_number, alternate_contact_no, email_id, agreement_start_date, agreement_end_date, " +
            "duration, rate, monthly_rent, advance_payment, allotment_date, " +
            "advance_payment_date, eoffice_file_no, asset_reference_no, property_type, " +
            "citizen_request_letter, allotment_letter, signed_deed, billing_cycle, status, " +
            "createdby, lastmodifiedby, createdtime, lastmodifiedtime, additional_details " +
            "FROM ug_em_allotment_details";

    private static final String BASE_COUNT_QUERY = "SELECT COUNT(*) FROM ug_em_allotment_details";

    /**
     * Builds the paginated allotment search query for the given criteria.
     *
     * @param criteria         the search criteria
     * @param preparedStmtList list populated with prepared statement parameters
     * @return the constructed SQL query
     */
    public String getAllotmentSearchQuery(AllotmentSearchCriteria criteria, List<Object> preparedStmtList) {
        StringBuilder query = new StringBuilder(BASE_SEARCH_QUERY);
        appendWhereClause(query, criteria, preparedStmtList);
        query.append(" ORDER BY createdtime DESC");

        Integer limit = criteria != null ? criteria.getLimit() : null;
        Integer offset = criteria != null ? criteria.getOffset() : null;
        return EstateUtil.addPaginationWrapper(query.toString(), preparedStmtList, limit, offset, estateConfiguration);
    }

    /**
     * Builds the allotment count query for the given criteria.
     *
     * @param criteria         the search criteria
     * @param preparedStmtList list populated with prepared statement parameters
     * @return the constructed SQL count query
     */
    public String getAllotmentCountQuery(AllotmentSearchCriteria criteria, List<Object> preparedStmtList) {
        StringBuilder query = new StringBuilder(BASE_COUNT_QUERY);
        appendWhereClause(query, criteria, preparedStmtList);
        return query.toString();
    }

    /**
     * Builds query to search allotment by allotment ID and tenant ID.
     *
     * @param allotmentId      the allotment ID
     * @param tenantId         the tenant ID
     * @param preparedStmtList list populated with prepared statement parameters
     * @return the constructed SQL query
     */
    public String getAllotmentByIdQuery(String allotmentId, String tenantId, List<Object> preparedStmtList) {
        StringBuilder query = new StringBuilder(BASE_SEARCH_QUERY);
        query.append(" WHERE allotment_id = ? AND tenant_id = ?");
        preparedStmtList.add(allotmentId);
        preparedStmtList.add(tenantId);
        query.append(" ORDER BY createdtime DESC");
        return query.toString();
    }

    /**
     * Builds query to search allotments by estate number.
     *
     * @param estateNo         the estate number
     * @param preparedStmtList list populated with prepared statement parameters
     * @return the constructed SQL query
     */
    public String getAllotmentsByEstateNoQuery(String estateNo, List<Object> preparedStmtList) {
        StringBuilder query = new StringBuilder(BASE_SEARCH_QUERY);
        query.append(" WHERE estate_no = ?");
        preparedStmtList.add(estateNo);
        query.append(" ORDER BY createdtime DESC");
        return query.toString();
    }

    /**
     * Appends parameterized {@code WHERE} predicates for all non-blank search filters.
     */
    private void appendWhereClause(StringBuilder query, AllotmentSearchCriteria criteria, List<Object> preparedStmtList) {
        if (criteria == null) {
            return;
        }
        List<String> conditions = new ArrayList<>();

        if (StringUtils.hasText(criteria.getAllotmentId())) {
            conditions.add("allotment_id = ?");
            preparedStmtList.add(criteria.getAllotmentId());
        }
        if (StringUtils.hasText(criteria.getTenantId())) {
            conditions.add("tenant_id = ?");
            preparedStmtList.add(criteria.getTenantId());
        }
        if (StringUtils.hasText(criteria.getAssetNo())) {
            conditions.add("estate_no = ?");
            preparedStmtList.add(criteria.getAssetNo());
        }
        if (StringUtils.hasText(criteria.getAllotmentNo())) {
            conditions.add("allotment_no = ?");
            preparedStmtList.add(criteria.getAllotmentNo());
        }
        if (StringUtils.hasText(criteria.getStatus())) {
            conditions.add("status = ?");
            preparedStmtList.add(criteria.getStatus());
        }
        if (!CollectionUtils.isEmpty(criteria.getUserUuids())) {
            if (StringUtils.hasText(criteria.getMobileNumber())) {
                // Temporary legacy fallback: include un-backfilled rows matching mobile_number until backfill completes
                conditions.add("(user_uuid IN (" + createPlaceholders(criteria.getUserUuids().size())
                        + ") OR ((user_uuid IS NULL OR user_uuid = '') AND mobile_number = ?))");
                preparedStmtList.addAll(criteria.getUserUuids());
                preparedStmtList.add(criteria.getMobileNumber());
            } else {
                conditions.add("user_uuid IN (" + createPlaceholders(criteria.getUserUuids().size()) + ")");
                preparedStmtList.addAll(criteria.getUserUuids());
            }
        } else if (StringUtils.hasText(criteria.getUserUuid())) {
            conditions.add("user_uuid = ?");
            preparedStmtList.add(criteria.getUserUuid());
        } else if (StringUtils.hasText(criteria.getMobileNumber())) {
            conditions.add("(user_uuid IS NULL OR user_uuid = '') AND mobile_number = ?");
            preparedStmtList.add(criteria.getMobileNumber());
        }
        if (StringUtils.hasText(criteria.getCreatedBy())) {
            conditions.add("createdby = ?");
            preparedStmtList.add(criteria.getCreatedBy());
        }

        // Filter by asset locality via EXISTS to avoid duplicating allotment rows when joining asset metadata
        List<String> localityCodes = criteria.getLocalityCodes();
        if (!CollectionUtils.isEmpty(localityCodes)) {
            conditions.add("EXISTS (SELECT 1 FROM ug_em_asset_details a WHERE a.estate_no = ug_em_allotment_details.estate_no AND a.locality_code IN ("
                    + createPlaceholders(localityCodes.size()) + "))");
            preparedStmtList.addAll(localityCodes);
        }

        List<String> localities = parseCommaSeparated(criteria.getLocality());
        if (!localities.isEmpty()) {
            conditions.add("EXISTS (SELECT 1 FROM ug_em_asset_details a WHERE a.estate_no = ug_em_allotment_details.estate_no AND a.locality IN ("
                    + createPlaceholders(localities.size()) + "))");
            preparedStmtList.addAll(localities);
        }

        if (!conditions.isEmpty()) {
            query.append(" WHERE ").append(String.join(" AND ", conditions));
        }
    }

    /**
     * Splits a comma-separated filter string into trimmed, distinct non-blank tokens.
     */
    private List<String> parseCommaSeparated(String raw) {
        if (!StringUtils.hasText(raw)) {
            return Collections.emptyList();
        }
        return Arrays.stream(raw.split(","))
                .map(String::trim)
                .filter(StringUtils::hasText)
                .distinct()
                .collect(Collectors.toList());
    }

    /**
     * Generates a comma-separated list of {@code ?} JDBC placeholders for {@code IN (...)} clauses.
     */
    private String createPlaceholders(int count) {
        return String.join(", ", Collections.nCopies(count, "?"));
    }
}
