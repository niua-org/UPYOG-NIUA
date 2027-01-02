package upyog.repository.impl;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import upyog.kafka.Producer;
import upyog.repository.EstateRepository;
import upyog.repository.builder.AllotmentQueryBuilder;
import upyog.repository.builder.AssetQueryBuilder;
import upyog.repository.rowmapper.AllotmentRowmapper;
import upyog.repository.rowmapper.AssetRowMapper;
import upyog.web.models.Allotment;
import upyog.web.models.AllotmentSearchCriteria;
import upyog.web.models.Asset;
import upyog.web.models.AssetSearchCriteria;

import java.util.ArrayList;
import java.util.List;

/**
 * JDBC and Kafka repository implementation for estate assets and allotments.
 */
@Repository
@Slf4j
@RequiredArgsConstructor
public class EstateRepositoryImpl implements EstateRepository {

    private final Producer producer;
    private final JdbcTemplate jdbcTemplate;
    private final AssetQueryBuilder assetQueryBuilder;
    private final AssetRowMapper assetRowMapper;
    private final AllotmentQueryBuilder allotmentQueryBuilder;
    private final AllotmentRowmapper allotmentRowmapper;

    /** {@inheritDoc} */
    @Override
    public void save(String topic, Object value) {
        log.info("Publishing event to Kafka topic: {}", topic);
        producer.push(topic, value);
    }

    @Override
    public List<Asset> searchAssets(AssetSearchCriteria criteria) {
        List<Object> preparedStmtList = new ArrayList<>();
        String query = assetQueryBuilder.getAssetSearchQuery(criteria, preparedStmtList);
        List<Asset> assets = jdbcTemplate.query(query, preparedStmtList.toArray(), assetRowMapper);
        return assets != null ? assets : new ArrayList<>();
    }

    @Override
    public List<Allotment> searchAllotments(AllotmentSearchCriteria criteria) {
        List<Object> preparedStmtList = new ArrayList<>();
        String query = allotmentQueryBuilder.getAllotmentSearchQuery(criteria, preparedStmtList);
        List<Allotment> allotments = jdbcTemplate.query(query, preparedStmtList.toArray(), allotmentRowmapper);
        return allotments != null ? allotments : new ArrayList<>();
    }

    /** {@inheritDoc} */
    @Override
    public long countAllotments(AllotmentSearchCriteria criteria) {
        List<Object> preparedStmtList = new ArrayList<>();
        String query = allotmentQueryBuilder.getAllotmentCountQuery(criteria, preparedStmtList);
        Long count = jdbcTemplate.queryForObject(query, preparedStmtList.toArray(), Long.class);
        return count != null ? count : 0L;
    }
}
