package org.upyog.tp.service;

import org.egov.common.contract.request.RequestInfo;
import org.upyog.tp.web.models.treePruning.TreePruningBookingDetail;
import org.upyog.tp.web.models.treePruning.TreePruningBookingRequest;
import org.upyog.tp.web.models.treePruning.TreePruningBookingSearchCriteria;

import digit.models.coremodels.PaymentRequest;

import java.util.List;

/**
 * Service interface for creating, searching, counting, and updating Tree Pruning bookings.
 */
public interface TreePruningService {

    /**
     * Creates a new Tree Pruning booking request.
     *
     * @param treePruningBookingRequest the booking creation request
     * @return the created {@link TreePruningBookingDetail}
     */
    public TreePruningBookingDetail createNewTreePruningBookingRequest(TreePruningBookingRequest treePruningBookingRequest);

    /**
     * Searches Tree Pruning bookings and returns summary projections.
     *
     * @param requestInfo                      the request info
     * @param treePruningBookingSearchCriteria the search criteria
     * @return list of matching booking summaries
     */
    public List<TreePruningBookingDetail> getTreePruningBookingDetails(RequestInfo requestInfo, TreePruningBookingSearchCriteria treePruningBookingSearchCriteria);

    /**
     * Searches tree pruning booking details with full address enrichment and batch decryption.
     *
     * @param requestInfo                      the request info
     * @param treePruningBookingSearchCriteria the search criteria
     * @return list of enriched booking details
     */
    public List<TreePruningBookingDetail> getTreePruningBookingDetailSearch(RequestInfo requestInfo, TreePruningBookingSearchCriteria treePruningBookingSearchCriteria);

    /**
     * Returns the total count of bookings matching the scoped search criteria.
     *
     * @param treePruningBookingSearchCriteria the search criteria
     * @param requestInfo                      the request info
     * @return matching booking count
     */
    public Integer getApplicationsCount(TreePruningBookingSearchCriteria treePruningBookingSearchCriteria, RequestInfo requestInfo);

    /**
     * Updates a booking's payment status from a Kafka payment event.
     *
     * @param paymentRequest    the payment event payload
     * @param applicationStatus the target application status
     */
    public void updateTreePruningBooking(PaymentRequest paymentRequest, String applicationStatus);

    /**
     * Updates a booking's workflow and status from an employee update request.
     *
     * @param treePruningRequest the booking update request
     * @param applicationStatus  optional target application status
     * @return the updated {@link TreePruningBookingDetail}
     */
    public TreePruningBookingDetail updateTreePruningBooking(TreePruningBookingRequest treePruningRequest, String applicationStatus);

}
