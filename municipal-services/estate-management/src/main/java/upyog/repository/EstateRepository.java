package upyog.repository;

import upyog.web.models.Allotment;
import upyog.web.models.AllotmentSearchCriteria;
import upyog.web.models.Asset;
import upyog.web.models.AssetSearchCriteria;

import java.util.List;

/**
 * Persistence and event-publishing contract for estate assets and allotments.
 */
public interface EstateRepository {

    /**
     * Publishes a persistence payload to the specified Kafka topic.
     *
     * @param topic the target Kafka topic name
     * @param value the payload object to publish
     */
    void save(String topic, Object value);

    /**
     * Queries estate assets matching the given search criteria.
     *
     * @param criteria the asset search filters and pagination parameters
     * @return list of matching {@link Asset} records
     */
    List<Asset> searchAssets(AssetSearchCriteria criteria);

    /**
     * Queries estate allotments matching the given search criteria.
     *
     * @param criteria the allotment search filters and pagination parameters
     * @return list of matching {@link Allotment} summary records
     */
    List<Allotment> searchAllotments(AllotmentSearchCriteria criteria);

    /**
     * Counts estate allotments matching the given search criteria.
     *
     * @param criteria the allotment search filters
     * @return total number of matching allotments
     */
    long countAllotments(AllotmentSearchCriteria criteria);
}
