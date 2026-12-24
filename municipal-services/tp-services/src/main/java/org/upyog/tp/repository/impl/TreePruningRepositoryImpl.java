package org.upyog.tp.repository.impl;
import java.util.ArrayList;
import java.util.List;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.upyog.tp.config.TreePruningConfiguration;
import org.upyog.tp.kafka.Producer;
import org.upyog.tp.repository.TreePruningRepository;
import org.upyog.tp.repository.querybuilder.TreePruningQueryBuilder;
import org.upyog.tp.repository.rowMapper.GenericRowMapper;
import org.upyog.tp.web.models.treePruning.TreePruningBookingDetail;
import org.upyog.tp.web.models.treePruning.TreePruningBookingRequest;
import org.upyog.tp.web.models.treePruning.TreePruningBookingSearchCriteria;

import lombok.extern.slf4j.Slf4j;


/**
 * JDBC and Kafka implementation of {@link TreePruningRepository}.
 */
@Service
@Slf4j
public class TreePruningRepositoryImpl implements TreePruningRepository {

    private final Producer producer;
    private final TreePruningQueryBuilder queryBuilder;
    private final JdbcTemplate jdbcTemplate;
    private final TreePruningConfiguration treePruningConfiguration;

    /**
     * Constructs a {@link TreePruningRepositoryImpl} with required Kafka producer, query builder, and JDBC template.
     *
     * @param producer                 the Kafka producer
     * @param queryBuilder             the SQL query builder
     * @param jdbcTemplate             the JDBC template
     * @param treePruningConfiguration the service configuration
     */
    public TreePruningRepositoryImpl(Producer producer, TreePruningQueryBuilder queryBuilder,
                                       JdbcTemplate jdbcTemplate, TreePruningConfiguration treePruningConfiguration) {
        this.producer = producer;
        this.queryBuilder = queryBuilder;
        this.jdbcTemplate = jdbcTemplate;
        this.treePruningConfiguration = treePruningConfiguration;
    }

    /**
     * Publishes a new Tree Pruning booking request to Kafka for persistence.
     *
     * @param treePruningRequest the booking creation request
     */
    @Override
    public void saveTreePruningBooking(TreePruningBookingRequest treePruningRequest) {
        log.info("Saving tree pruning booking request data for booking no : "
                + treePruningRequest.getTreePruningBookingDetail().getBookingNo());
        pushTreePruningRequestToKafka(treePruningRequest);
    }

    private void pushTreePruningRequestToKafka(TreePruningBookingRequest treePruningRequest) {
        producer.push(treePruningConfiguration.getTreePruningApplicationWithProfileSaveTopic(), treePruningRequest);
    }


    /**
     * Queries Tree Pruning booking details matching the given search criteria.
     *
     * @param treePruningBookingSearchCriteria the search criteria
     * @return list of matching {@link TreePruningBookingDetail} records
     */
    @Override
    public List<TreePruningBookingDetail> getTreePruningBookingDetails(
            TreePruningBookingSearchCriteria treePruningBookingSearchCriteria) {
        List<Object> preparedStmtList = new ArrayList<>();
        String query = queryBuilder.getTreePruningQuery(treePruningBookingSearchCriteria, preparedStmtList);
        log.debug("Executing getTreePruningBookingDetails with {} query parameters", preparedStmtList.size());
        return jdbcTemplate.query(query, new GenericRowMapper<>(TreePruningBookingDetail.class),
                preparedStmtList.toArray());
    }

    /**
     * Counts Tree Pruning bookings matching the given search criteria.
     *
     * @param criteria the search criteria
     * @return matching booking count
     */
    @Override
    public Integer getApplicationsCount(TreePruningBookingSearchCriteria criteria) {
        List<Object> preparedStatement = new ArrayList<>();
        String query = queryBuilder.getTreePruningQuery(criteria, preparedStatement);

        if (query == null) {
            return 0;
        }

        log.debug("Executing getApplicationsCount with {} query parameters", preparedStatement.size());

        return jdbcTemplate.queryForObject(query, Integer.class, preparedStatement.toArray());
    }

    /**
     * Publishes an updated Tree Pruning booking request to Kafka for persistence.
     *
     * @param treePruningRequest the booking update request
     */
    @Override
    public void updateTreePruningBooking(TreePruningBookingRequest treePruningRequest) {
        log.info("Updating Tree Pruning request data for booking no : "
                + treePruningRequest.getTreePruningBookingDetail().getBookingNo());
        producer.push(treePruningConfiguration.getTreePruningApplicationUpdateTopic(), treePruningRequest);

    }

}
