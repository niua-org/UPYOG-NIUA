package org.egov.infra.indexer.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.jayway.jsonpath.JsonPath;
import lombok.extern.slf4j.Slf4j;
import org.egov.IndexerApplicationRunnerImpl;
import org.egov.infra.indexer.custom.pgr.PGRIndexObject;
import org.egov.infra.indexer.custom.pgr.ServiceResponse;
import org.egov.infra.indexer.custom.pt.PTCustomDecorator;
import org.egov.infra.indexer.custom.pt.PropertyResponse;
import org.egov.infra.indexer.models.IndexJob;
import org.egov.infra.indexer.models.IndexJob.StatusEnum;
import org.egov.infra.indexer.models.IndexJobWrapper;
import org.egov.infra.indexer.producer.IndexerProducer;
import org.egov.infra.indexer.util.IndexerUtils;
import org.egov.infra.indexer.util.ResponseInfoFactory;
import org.egov.infra.indexer.web.contract.Index;
import org.egov.infra.indexer.web.contract.LegacyIndexRequest;
import org.egov.infra.indexer.web.contract.LegacyIndexResponse;
import org.egov.infra.indexer.web.contract.Mapping;
import org.egov.infra.indexer.web.contract.Mapping.ConfigKeyEnum;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.util.CollectionUtils;
import org.springframework.web.client.RestTemplate;

import java.util.*;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

@Service
@Slf4j
public class LegacyIndexService {

    private final IndexerApplicationRunnerImpl runner;

    private final RestTemplate restTemplate;

    private final IndexerUtils indexerUtils;

    private final ResponseInfoFactory factory;

    private final IndexerProducer indexerProducer;

    @Value("${egov.core.reindex.topic.name}")
    private String reindexTopic;

    @Value("${egov.core.legacyindex.topic.name}")
    private String legacyIndexTopic;

    @Value("${egov.indexer.persister.create.topic}")
    private String persisterCreate;

    @Value("${egov.indexer.persister.update.topic}")
    private String persisterUpdate;

    @Value("${reindex.pagination.size.default}")
    private Integer defaultPageSizeForReindex;

    @Value("${legacyindex.pagination.size.default}")
    private Integer defaultPageSizeForLegacyindex;

    @Value("${egov.service.host}")
    private String serviceHost;

    @Value("${egov.indexer.pgr.legacyindex.topic.name}")
    private String pgrLegacyTopic;

    @Value("${egov.indexer.pt.legacyindex.topic.name}")
    private String ptLegacyTopic;

    @Value("${egov.infra.indexer.host}")
    private String esHostUrl;

    private final PTCustomDecorator ptCustomDecorator;

    @Value("${egov.core.no.of.index.threads}")
    private Integer noOfIndexThreads;

    @Value("${egov.core.index.thread.poll.ms}")
    private Long indexThreadPollInterval;

    @Value("${egov.infra.indexer.legacy.version}")
    private Boolean isLegacyVersionES;


    private final ScheduledExecutorService scheduler = Executors.newScheduledThreadPool(5);

    public LegacyIndexService(IndexerApplicationRunnerImpl runner, RestTemplate restTemplate,
            IndexerUtils indexerUtils, ResponseInfoFactory factory, IndexerProducer indexerProducer,
            PTCustomDecorator ptCustomDecorator) {
        this.runner = runner;
        this.restTemplate = restTemplate;
        this.indexerUtils = indexerUtils;
        this.factory = factory;
        this.indexerProducer = indexerProducer;
        this.ptCustomDecorator = ptCustomDecorator;
    }

    /**
     * Creates a legacy index job by making an entry into the eg_indexer_job and returns response with job identifiers.
     *
     * @param legacyindexRequest
     * @return
     */
    public LegacyIndexResponse createLegacyindexJob(LegacyIndexRequest legacyindexRequest) {
        Map<String, Mapping> mappingsMap = runner.getMappingMaps();
        LegacyIndexResponse legacyindexResponse = null;
        StringBuilder url = new StringBuilder();
        Index index = mappingsMap.get(legacyindexRequest.getLegacyIndexTopic()).getIndexes().get(0);
        if (Boolean.TRUE.equals(this.isLegacyVersionES)) {
            url.append(esHostUrl).append(index.getName()).append("/").append(index.getType()).append("/_search");
        } else {
            url.append(esHostUrl).append(index.getName()).append("/_search");
        }
        legacyindexResponse = LegacyIndexResponse.builder()
                .message("Please hit the 'url' after the legacy index job is complete.").url(url.toString())
                .responseInfo(factory.createResponseInfoFromRequestInfo(legacyindexRequest.getRequestInfo(), true))
                .build();
        IndexJob job = IndexJob.builder().jobId(UUID.randomUUID().toString()).jobStatus(StatusEnum.INPROGRESS)
                .typeOfJob(ConfigKeyEnum.LEGACYINDEX)
                .requesterId(legacyindexRequest.getRequestInfo().getUserInfo().getUuid())
                .newIndex(index.getName() + "/" + index.getType()).tenantId(legacyindexRequest.getTenantId())
                .totalRecordsIndexed(0).totalTimeTakenInMS(0L)
                .auditDetails(
                        indexerUtils.getAuditDetails(legacyindexRequest.getRequestInfo().getUserInfo().getUuid(), true))
                .build();
        legacyindexRequest.setJobId(job.getJobId());
        legacyindexRequest.setStartTime(System.currentTimeMillis());
        IndexJobWrapper wrapper = IndexJobWrapper.builder().requestInfo(legacyindexRequest.getRequestInfo()).job(job)
                .build();
        beginLegacyIndex(legacyindexRequest);
        indexerProducer.producer(persisterCreate, wrapper);

        legacyindexResponse.setJobId(job.getJobId());

        return legacyindexResponse;
    }

    /**
     * Method to start the index thread for indexing activity
     *
     * @param reindexRequest
     * @return
     */
    public Boolean beginLegacyIndex(LegacyIndexRequest legacyIndexRequest) {
        indexThread(legacyIndexRequest);
        return true;
    }

    /**
     * Index thread which performs the indexing job. It operates as follows: 1.
     * Based on the Request, it makes API calls in batches to the external service
     * 2. With every batch fetched, data is sent to child threads for processing 3.
     * Child threads perform primary data transformation if required and then hand
     * it over to another esIndexer method 4. The esIndexer method performs checks
     * and transformations pas per the config and then posts the data to es in bulk
     * 5. The process repeats until all the records are indexed.
     *
     * @param reindexRequest
     */
    private void indexThread(LegacyIndexRequest legacyIndexRequest) {
        final Runnable legacyIndexer = () -> runLegacyIndexJob(legacyIndexRequest);
        scheduler.schedule(legacyIndexer, indexThreadPollInterval, TimeUnit.MILLISECONDS);
    }

    void runLegacyIndexJob(LegacyIndexRequest legacyIndexRequest) {
        log.info("JobStarted: " + legacyIndexRequest.getJobId());
        ObjectMapper mapper = indexerUtils.getObjectMapper();
        LegacyIndexLoopState state = new LegacyIndexLoopState(legacyIndexRequest, defaultPageSizeForLegacyindex);
        boolean morePages = true;
        while (morePages) {
            if (state.shouldStopForMaxRecords()) {
                morePages = false;
            } else {
                LegacyIndexPageOutcome outcome = fetchLegacyIndexPage(legacyIndexRequest, mapper, state);
                if (outcome == LegacyIndexPageOutcome.FAILED) {
                    return;
                }
                if (outcome == LegacyIndexPageOutcome.FINISHED) {
                    morePages = false;
                } else {
                    publishLegacyJobProgress(legacyIndexRequest, state.count);
                    state.advanceOffset();
                }
            }
        }
        publishLegacyJobCompleted(legacyIndexRequest, state.count);
    }

    private LegacyIndexPageOutcome fetchLegacyIndexPage(LegacyIndexRequest legacyIndexRequest, ObjectMapper mapper,
            LegacyIndexLoopState state) {
        String uri = indexerUtils.buildPagedUriForLegacyIndex(legacyIndexRequest.getApiDetails(), state.offset,
                state.size);
        Object request = buildLegacyIndexRequestBody(legacyIndexRequest);
        try {
            Object response = restTemplate.postForObject(uri, request, Map.class);
            if (null == response) {
                log.info("Request: " + request);
                log.info("URI: " + uri);
                publishLegacyJobFailed(legacyIndexRequest, state.count);
                return LegacyIndexPageOutcome.FAILED;
            }
            return handleLegacyIndexResponse(legacyIndexRequest, mapper, state, response);
        } catch (Exception e) {
            log.info("JOBFAILED!!! Offset: " + state.offset + " Size: " + state.size);
            log.info("Request: " + request);
            log.info("URI: " + uri);
            log.error("Legacy-index Exception: ", e);
            publishLegacyJobFailed(legacyIndexRequest, state.count);
            return LegacyIndexPageOutcome.FAILED;
        }
    }

    Object buildLegacyIndexRequestBody(LegacyIndexRequest legacyIndexRequest) {
        if (null != legacyIndexRequest.getApiDetails().getRequest()) {
            return legacyIndexRequest.getApiDetails().getRequest();
        }
        HashMap<String, Object> map = new HashMap<>();
        map.put("RequestInfo", legacyIndexRequest.getRequestInfo());
        return map;
    }

    private LegacyIndexPageOutcome handleLegacyIndexResponse(LegacyIndexRequest legacyIndexRequest, ObjectMapper mapper,
            LegacyIndexLoopState state, Object response) {
        List<Object> searchResponse = JsonPath.read(response, legacyIndexRequest.getApiDetails().getResponseJsonPath());
        if (CollectionUtils.isEmpty(searchResponse)) {
            state.finalizeCountOnEmptyPage();
            log.info("Size Count FINAL: " + state.count);
            state.markCompleted();
            return LegacyIndexPageOutcome.FINISHED;
        }
        childThreadExecutor(legacyIndexRequest, mapper, response);
        state.presentCount = searchResponse.size();
        state.count += state.size;
        log.info("Size of res: " + searchResponse.size() + " and Count: " + state.count + " and offset: "
                + state.offset);
        return LegacyIndexPageOutcome.CONTINUE;
    }

    private void publishLegacyJobProgress(LegacyIndexRequest legacyIndexRequest, int count) {
        publishLegacyJobUpdate(legacyIndexRequest, count, StatusEnum.INPROGRESS);
    }

    private void publishLegacyJobCompleted(LegacyIndexRequest legacyIndexRequest, int count) {
        publishLegacyJobUpdate(legacyIndexRequest, count, StatusEnum.COMPLETED);
    }

    private void publishLegacyJobFailed(LegacyIndexRequest legacyIndexRequest, int count) {
        publishLegacyJobUpdate(legacyIndexRequest, count, StatusEnum.FAILED);
    }

    private void publishLegacyJobUpdate(LegacyIndexRequest legacyIndexRequest, int count, StatusEnum status) {
        IndexJob job = IndexJob.builder().jobId(legacyIndexRequest.getJobId())
                .auditDetails(indexerUtils.getAuditDetails(
                        legacyIndexRequest.getRequestInfo().getUserInfo().getUuid(), false))
                .totalRecordsIndexed(count)
                .totalTimeTakenInMS(System.currentTimeMillis() - legacyIndexRequest.getStartTime())
                .jobStatus(status).build();
        IndexJobWrapper wrapper = IndexJobWrapper.builder().requestInfo(legacyIndexRequest.getRequestInfo()).job(job)
                .build();
        indexerProducer.producer(persisterUpdate, wrapper);
    }

    /**
     * Child threads which perform the primary data transformation and pass it on to
     * the esIndexer method
     *
     * @param reindexRequest
     * @param mapper
     * @param requestToReindex
     * @param resultSize
     */
    public void childThreadExecutor(LegacyIndexRequest legacyIndexRequest, ObjectMapper mapper, Object response) {
        try {
            if (legacyIndexRequest.getLegacyIndexTopic().equals(pgrLegacyTopic)) {
                ServiceResponse serviceResponse = mapper.readValue(mapper.writeValueAsString(response),
                        ServiceResponse.class);
                indexerProducer.producer(legacyIndexRequest.getLegacyIndexTopic(), serviceResponse);
            } else {
                if (legacyIndexRequest.getLegacyIndexTopic().equals(ptLegacyTopic)) {
                    PropertyResponse propertyResponse = mapper.readValue(mapper.writeValueAsString(response), PropertyResponse.class);
                    propertyResponse.setProperties(ptCustomDecorator.transformData(propertyResponse.getProperties()));
                    indexerProducer.producer(legacyIndexRequest.getLegacyIndexTopic(), propertyResponse);
                } else {
                    indexerProducer.producer(legacyIndexRequest.getLegacyIndexTopic(), response);
                }
            }
        } catch (Exception e) {
            log.error("Error occurred while processing legacy index", e);
        }
    }

}
