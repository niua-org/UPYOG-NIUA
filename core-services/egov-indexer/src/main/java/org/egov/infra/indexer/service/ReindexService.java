package org.egov.infra.indexer.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.jayway.jsonpath.JsonPath;
import lombok.extern.slf4j.Slf4j;
import org.egov.IndexerApplicationRunnerImpl;
import org.egov.infra.indexer.bulkindexer.BulkIndexer;
import org.egov.infra.indexer.models.IndexJob;
import org.egov.infra.indexer.models.IndexJob.StatusEnum;
import org.egov.infra.indexer.models.IndexJobWrapper;
import org.egov.infra.indexer.producer.IndexerProducer;
import org.egov.infra.indexer.util.IndexerUtils;
import org.egov.infra.indexer.util.ResponseInfoFactory;
import org.egov.infra.indexer.web.contract.Index;
import org.egov.infra.indexer.web.contract.Mapping;
import org.egov.infra.indexer.web.contract.Mapping.ConfigKeyEnum;
import org.egov.infra.indexer.web.contract.ReindexRequest;
import org.egov.infra.indexer.web.contract.ReindexResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.util.CollectionUtils;

import java.util.*;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

@Service
@Slf4j
public class ReindexService {

	private final BulkIndexer bulkIndexer;

	private final IndexerApplicationRunnerImpl runner;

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

	@Value("${egov.infra.indexer.host}")
	private String esHostUrl;

	@Value("${egov.core.no.of.index.threads}")
	private Integer noOfIndexThreads;

	@Value("${egov.core.index.thread.poll.ms}")
	private Long indexThreadPollInterval;

	@Value("${egov.infra.indexer.legacy.version}")
	private Boolean isLegacyVersionES;

	private final ScheduledExecutorService scheduler = Executors.newScheduledThreadPool(5);
	private final ScheduledExecutorService schedulerofChildThreads = Executors.newScheduledThreadPool(1);

	private static final java.util.concurrent.atomic.AtomicLong recordsIndexed = new java.util.concurrent.atomic.AtomicLong();

	public ReindexService(BulkIndexer bulkIndexer, IndexerApplicationRunnerImpl runner, IndexerUtils indexerUtils,
			ResponseInfoFactory factory, IndexerProducer indexerProducer) {
		this.bulkIndexer = bulkIndexer;
		this.runner = runner;
		this.indexerUtils = indexerUtils;
		this.factory = factory;
		this.indexerProducer = indexerProducer;
	}
	
	/**
	 * Creates a reindex job by creating its entry into the eg_indexer_job table and on success returns response with estimated time for job, total records etc
	 * 
	 * @param reindexRequest
	 * @return
	 */
	public ReindexResponse createReindexJob(ReindexRequest reindexRequest) {
		Map<String, Mapping> mappingsMap = runner.getMappingMaps();
		ReindexResponse reindexResponse = null;
		String uri = indexerUtils.getESSearchURL(reindexRequest);
		Object response = bulkIndexer.getESResponse(uri, null, null);
		Integer total = JsonPath.read(response, "$.hits.total");
		StringBuilder url = new StringBuilder();
		Index index = mappingsMap.get(reindexRequest.getReindexTopic()).getIndexes().get(0);
		if (Boolean.TRUE.equals(this.isLegacyVersionES)) {
			url.append(esHostUrl).append(index.getName()).append("/").append(index.getType()).append("/_search");
		} else {
			url.append(esHostUrl).append(index.getName()).append("/_search");
		}
		reindexResponse = ReindexResponse.builder().totalRecordsToBeIndexed(total)
				.estimatedTime(indexerUtils.fetchEstimatedTime(total))
				.message("Please hit the 'url' for the newly indexed data after the mentioned 'estimated time'.")
				.url(url.toString())
				.responseInfo(factory.createResponseInfoFromRequestInfo(reindexRequest.getRequestInfo(), true)).build();
		IndexJob job = IndexJob.builder().jobId(UUID.randomUUID().toString()).jobStatus(StatusEnum.INPROGRESS)
				.typeOfJob(ConfigKeyEnum.REINDEX).oldIndex(reindexRequest.getIndex() + "/" + reindexRequest.getType())
				.requesterId(reindexRequest.getRequestInfo().getUserInfo().getUuid())
				.newIndex(index.getName() + "/" + index.getType()).totalTimeTakenInMS(0L)
				.tenantId(reindexRequest.getTenantId()).recordsToBeIndexed(total).totalRecordsIndexed(0)
				.auditDetails(
						indexerUtils.getAuditDetails(reindexRequest.getRequestInfo().getUserInfo().getUuid(), true))
				.build();
		reindexRequest.setJobId(job.getJobId());
		reindexRequest.setStartTime(System.currentTimeMillis());
		reindexRequest.setTotalRecords(total);
		IndexJobWrapper wrapper = IndexJobWrapper.builder().requestInfo(reindexRequest.getRequestInfo()).job(job)
				.build();
		indexerProducer.producer(reindexTopic, reindexRequest);
		indexerProducer.producer(persisterCreate, wrapper);
		reindexResponse.setJobId(job.getJobId());

		return reindexResponse;
	}

	/**
	 * Method to start the index thread for indexing activity
	 * 
	 * @param reindexRequest
	 * @return
	 */
	public Boolean beginReindex(ReindexRequest reindexRequest) {
		indexThread(reindexRequest);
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
	private void indexThread(ReindexRequest reindexRequest) {
		final Runnable legacyIndexer = () -> runReindexJob(reindexRequest);
		scheduler.schedule(legacyIndexer, indexThreadPollInterval, TimeUnit.MILLISECONDS);
	}

	void runReindexJob(ReindexRequest reindexRequest) {
		increaseMaxResultWindow(reindexRequest, reindexRequest.getTotalRecords());
		String uri = indexerUtils.getESSearchURL(reindexRequest);
		int from = 0;
		int size = reindexRequest.getBatchSize() == null ? defaultPageSizeForReindex : reindexRequest.getBatchSize();
		boolean morePages;
		do {
			ReindexPageOutcome outcome = processReindexPage(reindexRequest, uri, from, size);
			if (outcome == ReindexPageOutcome.FAILED) {
				return;
			}
			if (outcome == ReindexPageOutcome.FINISHED) {
				morePages = false;
			} else {
				publishReindexProgress(reindexRequest, from);
				from += size;
				morePages = true;
			}
		} while (morePages);
		publishReindexCompleted(reindexRequest);
	}

	private ReindexPageOutcome processReindexPage(ReindexRequest reindexRequest, String uri, int from, int size) {
		Object request = indexerUtils.getESSearchBody(from, size);
		Object response = bulkIndexer.getESResponse(uri, request, "POST");
		if (null == response) {
			publishReindexFailed(reindexRequest, from);
			log.info("Porcess failed! for data from: " + from + "and size: " + size);
			return ReindexPageOutcome.FAILED;
		}
		List<Object> hits = JsonPath.read(response, "$.hits.hits");
		if (CollectionUtils.isEmpty(hits)) {
			return ReindexPageOutcome.FINISHED;
		}
		List<Object> modifiedHits = collectValidHits(hits);
		Map<String, Object> requestToReindex = new HashMap<>();
		requestToReindex.put("hits", modifiedHits);
		childThreadExecutor(reindexRequest, requestToReindex, modifiedHits.size());
		return ReindexPageOutcome.CONTINUE;
	}

	List<Object> collectValidHits(List<Object> hits) {
		List<Object> modifiedHits = new ArrayList<>();
		hits.forEach(hit -> {
			if (!isHitAnInvalidRecord(JsonPath.read(hit, "$._source"))) {
				modifiedHits.add(JsonPath.read(hit, "$._source"));
			}
		});
		return modifiedHits;
	}

	private void publishReindexProgress(ReindexRequest reindexRequest, int from) {
		publishReindexJobUpdate(reindexRequest, from, StatusEnum.INPROGRESS, null);
	}

	private void publishReindexCompleted(ReindexRequest reindexRequest) {
		publishReindexJobUpdate(reindexRequest, reindexRequest.getTotalRecords(), StatusEnum.COMPLETED,
				reindexRequest.getTotalRecords());
	}

	private void publishReindexFailed(ReindexRequest reindexRequest, int from) {
		publishReindexJobUpdate(reindexRequest, from, StatusEnum.FAILED, from);
	}

	private void publishReindexJobUpdate(ReindexRequest reindexRequest, int totalRecordsIndexed, StatusEnum status,
			Integer completedTotal) {
		long elapsed = System.currentTimeMillis() - reindexRequest.getStartTime();
		IndexJob.IndexJobBuilder jobBuilder = IndexJob.builder().jobId(reindexRequest.getJobId())
				.auditDetails(
						indexerUtils.getAuditDetails(reindexRequest.getRequestInfo().getUserInfo().getUuid(), false))
				.totalTimeTakenInMS(elapsed).jobStatus(status);
		if (completedTotal != null) {
			jobBuilder.totalRecordsIndexed(completedTotal);
		} else {
			jobBuilder.totalRecordsIndexed(totalRecordsIndexed);
		}
		IndexJobWrapper wrapper = IndexJobWrapper.builder().requestInfo(reindexRequest.getRequestInfo())
				.job(jobBuilder.build()).build();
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
	public void childThreadExecutor(ReindexRequest reindexRequest, Object requestToReindex,
			Integer resultSize) {
		final Runnable childThreadJob = new Runnable() {
			boolean threadRun = true;

			public void run() {
				if (threadRun) {
					try {
						indexerProducer.producer(reindexRequest.getReindexTopic(), requestToReindex);
						recordsIndexed.addAndGet(resultSize);
						log.info("Records indexed: {}", recordsIndexed.get());
					} catch (Exception e) {
						log.error("Error while indexing records: " + e.getMessage());
						threadRun = false;
					}
					threadRun = false;
				}
			}
		};
		schedulerofChildThreads.scheduleAtFixedRate(childThreadJob, 0, indexThreadPollInterval + 50,
				TimeUnit.MILLISECONDS);

	}

	/**
	 * Utility method to check if the list of records fetched contains any invalid
	 * record
	 * 
	 * @param hit
	 * @return
	 */
	public boolean isHitAnInvalidRecord(Object hit) {
		ObjectMapper mapper = indexerUtils.getObjectMapper();
		boolean isInvalidRecord = false;
		if (null == hit) {
			isInvalidRecord = true;
			return isInvalidRecord;
		} else {
			if (hit.toString().equalsIgnoreCase("null")) {
				isInvalidRecord = true;
				return isInvalidRecord;
			}
		}
		Map<String, Object> map = mapper.convertValue(hit, Map.class);
		Set<String> keySet = map.keySet();
		if (keySet.size() == 2) {
			if (keySet.contains("from") && keySet.contains("size"))
				isInvalidRecord = true;
			else {
				isInvalidRecord = false;
			}
		} else {
			isInvalidRecord = false;
		}
		return isInvalidRecord;
	}

	/**
	 * Method to increase max_result_window property of the index so that es starts returning records more than 10000.
	 * 
	 * @param reindexRequest
	 * @param totalRecords
	 */
	public void increaseMaxResultWindow(ReindexRequest reindexRequest, Integer totalRecords) {
		String uri = indexerUtils.getESSettingsURL(reindexRequest);
		Object body = indexerUtils.getESSettingsBody(totalRecords);
		Object response = bulkIndexer.getESResponse(uri, body, "PUT");
		if (response.toString().equals("OK")) {
			log.info("Max window set to " + (totalRecords + 50000) + " for index: " + reindexRequest.getIndex());
		}
	}

}
