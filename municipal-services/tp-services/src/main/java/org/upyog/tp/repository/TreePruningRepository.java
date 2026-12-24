package org.upyog.tp.repository;

import java.util.List;
import org.upyog.tp.web.models.treePruning.TreePruningBookingDetail;
import org.upyog.tp.web.models.treePruning.TreePruningBookingRequest;
import org.upyog.tp.web.models.treePruning.TreePruningBookingSearchCriteria;

/**
 * Repository interface for persisting and querying Tree Pruning booking records.
 */
public interface TreePruningRepository {

    /**
     * Persists a new Tree Pruning booking request via Kafka.
     *
     * @param treePruningBookingRequest the booking request to save
     */
    void saveTreePruningBooking(TreePruningBookingRequest treePruningBookingRequest);

    /**
     * Retrieves Tree Pruning booking details matching the given search criteria.
     *
     * @param treePruningBookingSearchCriteria the search criteria
     * @return list of matching booking details
     */
    List<TreePruningBookingDetail> getTreePruningBookingDetails(TreePruningBookingSearchCriteria treePruningBookingSearchCriteria);

    /**
     * Counts the total number of Tree Pruning bookings matching the given search criteria.
     *
     * @param criteria the search criteria
     * @return total matching booking count
     */
    Integer getApplicationsCount(TreePruningBookingSearchCriteria criteria);

    /**
     * Updates an existing Tree Pruning booking record via Kafka.
     *
     * @param treePruningBookingRequest the booking request containing updated details
     */
    void updateTreePruningBooking(TreePruningBookingRequest treePruningBookingRequest);
}
