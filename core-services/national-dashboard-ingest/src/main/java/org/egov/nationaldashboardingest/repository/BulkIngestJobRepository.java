package org.egov.nationaldashboardingest.repository;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.egov.nationaldashboardingest.config.ApplicationProperties;
import org.egov.nationaldashboardingest.producer.Producer;
import org.egov.nationaldashboardingest.repository.querybuilder.BulkIngestJobQueryBuilder;
import org.egov.nationaldashboardingest.web.models.BulkIngestJob;
import org.egov.nationaldashboardingest.web.models.BulkIngestJobRequest;
import org.springframework.dao.EmptyResultDataAccessException;
import org.springframework.jdbc.core.BeanPropertyRowMapper;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Slf4j
@Repository
@RequiredArgsConstructor
public class BulkIngestJobRepository {

    private final JdbcTemplate jdbcTemplate;
    private final Producer producer;
    private final ApplicationProperties applicationProperties;

    public Optional<BulkIngestJob> findByFileName(String fileName) {
        try {
            BulkIngestJob job = jdbcTemplate.queryForObject(
                    BulkIngestJobQueryBuilder.SELECT_JOB_BY_FILE_NAME,
                    new BeanPropertyRowMapper<>(BulkIngestJob.class),
                    fileName);
            return Optional.ofNullable(job);
        } catch (EmptyResultDataAccessException e) {
            return Optional.empty();
        } catch (Exception e) {
            log.error("Error executing SELECT query for file: {}", fileName, e);
            return Optional.empty();
        }
    }

    public void save(BulkIngestJob job) {
        if (job == null) {
            log.error("Cannot save null BulkIngestJob record.");
            return;
        }

        BulkIngestJobRequest request = BulkIngestJobRequest.builder()
                .bulkIngestJob(job)
                .build();

        String topic = applicationProperties.getSaveBulkIngestJobTopic();
        log.info("Pushing bulk ingest job save event to Kafka persister topic: {}, jobId: {}", topic, job.getId());
        producer.push(topic, request);
    }

    public void updateJobStatus(String id, String status, int totalRowsProcessed, int failedRowsCount,
            long lastModifiedTime) {
        BulkIngestJob updatedJob = BulkIngestJob.builder()
                .id(id)
                .status(status)
                .totalRowsProcessed(totalRowsProcessed)
                .failedRowsCount(failedRowsCount)
                .lastModifiedTime(lastModifiedTime)
                .build();

        BulkIngestJobRequest request = BulkIngestJobRequest.builder()
                .bulkIngestJob(updatedJob)
                .build();

        String topic = applicationProperties.getUpdateBulkIngestJobTopic();
        log.info("Pushing bulk ingest job update event to Kafka persister topic: {}, jobId: {}, status: {}", topic, id,
                status);
        producer.push(topic, request);
    }
}