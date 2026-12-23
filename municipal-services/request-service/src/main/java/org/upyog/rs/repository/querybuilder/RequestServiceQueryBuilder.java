package org.upyog.rs.repository.querybuilder;

import java.util.Collections;
import java.util.List;

import org.springframework.stereotype.Component;
import org.springframework.util.ObjectUtils;
import org.upyog.rs.config.RequestServiceConfiguration;
import org.upyog.rs.web.models.mobileToilet.MobileToiletBookingSearchCriteria;
import org.upyog.rs.web.models.waterTanker.WaterTankerBookingSearchCriteria;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@Component
@RequiredArgsConstructor
public class RequestServiceQueryBuilder {

    private final RequestServiceConfiguration requestServiceConfiguration;

    private static final String WATER_TANKER_BOOKING_DETAILS_SEARCH_QUERY_WITH_PROFILE = (
            "SELECT ursbd.booking_id, booking_no,applicant_uuid, mobile_number, locality_code, tanker_type, water_type, tanker_quantity, water_quantity, description, " +
                    "delivery_date, delivery_time, extra_charge, vendor_id, vehicle_id, driver_id, vehicle_type,payment_receipt_filestore_id, " +
                    "vehicle_capacity,address_detail_id, booking_status, ursbd.createdby, ursbd.lastModifiedby, ursbd.createdtime, " +
                    "ursbd.lastmodifiedtime, ursbd.tenant_id, ursbd.user_uuid, ursbd.address_id, ursbd.alternate_mobile_no, ursbd.additional_info " +
                    "FROM public.upyog_rs_water_tanker_booking_details ursbd"
    );

    private static final String MOBILE_TOILET_BOOKING_DETAILS_SEARCH_QUERY_WITH_PROFILE = (
            "SELECT urmt.booking_id, booking_no, applicant_uuid, no_of_mobile_toilet, mobile_number, locality_code, " +
                    "description, delivery_from_date, delivery_to_date, delivery_from_time, delivery_to_time, vendor_id, " +
                    "vehicle_id, driver_id, vehicle_type, vehicle_capacity,address_detail_id, payment_receipt_filestore_id,booking_status, urmt.createdby, " +
                    "urmt.lastModifiedby, urmt.createdtime, urmt.lastmodifiedtime, urmt.tenant_id, urmt.user_uuid, urmt.address_id, urmt.alternate_mobile_no, urmt.additional_info " +
                    "FROM public.upyog_rs_mobile_toilet_booking_details urmt"
    );

    private static final String PAGINATION_OFFSET_CLAUSE = "WHERE offset_ > ? AND offset_ <= ?";

    private static final String PAGINATION_WRAPPER =
            "SELECT * FROM (SELECT *, ROW_NUMBER() OVER (ORDER BY createdtime DESC) AS offset_ FROM ({}) result) result_offset " +
                    PAGINATION_OFFSET_CLAUSE;

    private static final String WATER_TANKER_BOOKING_COUNT =
            "SELECT count(ursbd.booking_id) FROM upyog_rs_water_tanker_booking_details ursbd";

    private static final String MOBILE_TOILET_BOOKING_COUNT =
            "SELECT count(urmt.booking_id) FROM upyog_rs_mobile_toilet_booking_details urmt";


    @SuppressWarnings("java:S5411")
    /**
     * Builds the parameterized SQL query for searching water tanker bookings.
     *
     * @param criteria         search criteria for filtering water tanker bookings
     * @param preparedStmtList list to populate with query bind parameters
     * @return the constructed SQL query string
     */
    public String getWaterTankerQuery(WaterTankerBookingSearchCriteria criteria, List<Object> preparedStmtList) {

        StringBuilder query;

        if (!criteria.isCountCall()) {
            query = new StringBuilder(WATER_TANKER_BOOKING_DETAILS_SEARCH_QUERY_WITH_PROFILE);
        } else {
            query = new StringBuilder(WATER_TANKER_BOOKING_COUNT);
        }

        if (!ObjectUtils.isEmpty(criteria.getTenantId())) {
            addClauseIfRequired(query, preparedStmtList);
            query.append(" ursbd.tenant_id LIKE ? ");
            preparedStmtList.add("%" + criteria.getTenantId() + "%");
        }
        addClauseIfRequired(query, preparedStmtList);
        query.append(" ursbd.applicant_uuid IS NOT NULL ");
        if (!ObjectUtils.isEmpty(criteria.getBookingNo())) {
            addClauseIfRequired(query, preparedStmtList);
            
            // Create a comma-separated string of placeholders
            String bookingNosPlaceholders = String.join(",", Collections.nCopies(criteria.getBookingNo().split(",").length, "?"));
            
            query.append(" ursbd.booking_no IN (").append(bookingNosPlaceholders).append(")");

            // Add the booking numbers to the preparedStmtList
            String[] bookingNumbers = criteria.getBookingNo().split(",");
            Collections.addAll(preparedStmtList, bookingNumbers);
        }

        if (!ObjectUtils.isEmpty(criteria.getMobileNumber())) {
            addClauseIfRequired(query, preparedStmtList);
            query.append(" ursbd.mobile_number = ? ");
            preparedStmtList.add(criteria.getMobileNumber());
        }

        if (!ObjectUtils.isEmpty(criteria.getUserUuids())) {
            addClauseIfRequired(query, preparedStmtList);
            String placeholders = String.join(",", Collections.nCopies(criteria.getUserUuids().size(), "?"));
            query.append(" ursbd.user_uuid IN (").append(placeholders).append(")");
            preparedStmtList.addAll(criteria.getUserUuids());
        }

        if(!ObjectUtils.isEmpty(criteria.getLocalityCode())){
            addClauseIfRequired(query, preparedStmtList);
            query.append(" ursbd.locality_code = ? ");
            preparedStmtList.add(criteria.getLocalityCode());
        }

        if (!ObjectUtils.isEmpty(criteria.getStatus())) {
            addClauseIfRequired(query, preparedStmtList);
            query.append(" ursbd.booking_status = ? ");
            preparedStmtList.add(criteria.getStatus());
        } else {
            // Exclude inactive bookings when no explicit status filter is requested
            addClauseIfRequired(query, preparedStmtList);
            query.append(" ursbd.booking_status <> 'INACTIVE' ");
        }

        // Return count query directly without applying pagination
        if (criteria.isCountCall()) {
            return query.toString();
        }

        // Apply pagination for non-count queries
        return addPaginationWrapper(query.toString(), preparedStmtList, criteria);

    }

    @SuppressWarnings("java:S5411")
    /**
     * Builds the parameterized SQL query for searching mobile toilet bookings.
     *
     * @param criteria         search criteria for filtering mobile toilet bookings
     * @param preparedStmtList list to populate with query bind parameters
     * @return the constructed SQL query string
     */
    public String getMobileToiletQuery(MobileToiletBookingSearchCriteria criteria, List<Object> preparedStmtList) {

        StringBuilder query;

        if (!criteria.isCountCall()) {
            query = new StringBuilder(MOBILE_TOILET_BOOKING_DETAILS_SEARCH_QUERY_WITH_PROFILE);
        } else {
            query = new StringBuilder(MOBILE_TOILET_BOOKING_COUNT);
        }

        if (!ObjectUtils.isEmpty(criteria.getTenantId())) {
            addClauseIfRequired(query, preparedStmtList);
            query.append(" urmt.tenant_id LIKE ? ");
            preparedStmtList.add("%" + criteria.getTenantId() + "%");
        }
        addClauseIfRequired(query, preparedStmtList);
        query.append(" urmt.applicant_uuid IS NOT NULL ");

        if (!ObjectUtils.isEmpty(criteria.getBookingNo())) {
            addClauseIfRequired(query, preparedStmtList);

            // Create a comma-separated string of placeholders
            String bookingNosPlaceholders = String.join(",",
                    Collections.nCopies(criteria.getBookingNo().split(",").length, "?")
            );

            query.append(" urmt.booking_no IN (").append(bookingNosPlaceholders).append(")");

            // Add the booking numbers to the preparedStmtList
            String[] bookingNumbers = criteria.getBookingNo().split(",");
            Collections.addAll(preparedStmtList, bookingNumbers);
        }

        if (!ObjectUtils.isEmpty(criteria.getMobileNumber())) {
            addClauseIfRequired(query, preparedStmtList);
            query.append(" urmt.mobile_number = ? ");
            preparedStmtList.add(criteria.getMobileNumber());
        }

        if (!ObjectUtils.isEmpty(criteria.getUserUuids())) {
            addClauseIfRequired(query, preparedStmtList);
            String placeholders = String.join(",", Collections.nCopies(criteria.getUserUuids().size(), "?"));
            query.append(" urmt.user_uuid IN (").append(placeholders).append(")");
            preparedStmtList.addAll(criteria.getUserUuids());
        }

        if(!ObjectUtils.isEmpty(criteria.getLocalityCode())){
            addClauseIfRequired(query, preparedStmtList);
            query.append(" urmt.locality_code = ? ");
            preparedStmtList.add(criteria.getLocalityCode());
        }

        if (!ObjectUtils.isEmpty(criteria.getStatus())) {
            addClauseIfRequired(query, preparedStmtList);
            query.append(" urmt.booking_status = ? ");
            preparedStmtList.add(criteria.getStatus());
        } else {
            // Exclude inactive bookings when no explicit status filter is requested
            addClauseIfRequired(query, preparedStmtList);
            query.append(" urmt.booking_status <> 'INACTIVE' ");
        }

        // Return count query directly without applying pagination
        if (criteria.isCountCall()) {
            return query.toString();
        }

        // Apply pagination for non-count queries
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
                                        WaterTankerBookingSearchCriteria criteria) {

        int limit = requestServiceConfiguration.getDefaultLimit();
        int offset = requestServiceConfiguration.getDefaultOffset();
        String finalQuery = PAGINATION_WRAPPER.replace("{}", query);

        if (criteria.getLimit() == null && criteria.getOffset() == null) {
            limit = requestServiceConfiguration.getMaxSearchLimit();
        }

        if (criteria.getLimit() != null && criteria.getLimit() <= requestServiceConfiguration.getMaxSearchLimit()) {
            limit = criteria.getLimit();
        }

        if (criteria.getLimit() != null && criteria.getLimit() > requestServiceConfiguration.getMaxSearchLimit()) {
            limit = requestServiceConfiguration.getMaxSearchLimit();
        }

        if (criteria.getOffset() != null)
            offset = criteria.getOffset();

        if (limit == -1) {
            finalQuery = finalQuery.replace(PAGINATION_OFFSET_CLAUSE, "");
        } else {
            preparedStmtList.add(offset);
            preparedStmtList.add(offset+limit);
        }

        return finalQuery;

    }

    private String addPaginationWrapper(String query, List<Object> preparedStmtList,
                                        MobileToiletBookingSearchCriteria criteria) {

        int limit = requestServiceConfiguration.getDefaultLimit();
        int offset = requestServiceConfiguration.getDefaultOffset();
        String finalQuery = PAGINATION_WRAPPER.replace("{}", query);

        if (criteria.getLimit() == null && criteria.getOffset() == null) {
            limit = requestServiceConfiguration.getMaxSearchLimit();
        }

        if (criteria.getLimit() != null && criteria.getLimit() <= requestServiceConfiguration.getMaxSearchLimit()) {
            limit = criteria.getLimit();
        }

        if (criteria.getLimit() != null && criteria.getLimit() > requestServiceConfiguration.getMaxSearchLimit()) {
            limit = requestServiceConfiguration.getMaxSearchLimit();
        }

        if (criteria.getOffset() != null)
            offset = criteria.getOffset();

        if (limit == -1) {
            finalQuery = finalQuery.replace(PAGINATION_OFFSET_CLAUSE, "");
        } else {
            preparedStmtList.add(offset);
            preparedStmtList.add(offset+limit);
        }

        return finalQuery;

    }



    }
