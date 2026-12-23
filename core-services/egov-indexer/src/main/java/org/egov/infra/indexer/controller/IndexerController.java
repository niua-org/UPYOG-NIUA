package org.egov.infra.indexer.controller;

import jakarta.validation.Valid;

import org.egov.infra.indexer.producer.IndexerProducer;
import org.egov.infra.indexer.service.LegacyIndexService;
import org.egov.infra.indexer.service.ReindexService;
import org.egov.infra.indexer.validator.Validator;
import org.egov.infra.indexer.web.contract.LegacyIndexRequest;
import org.egov.infra.indexer.web.contract.LegacyIndexResponse;
import org.egov.infra.indexer.web.contract.ReindexRequest;
import org.egov.infra.indexer.web.contract.ReindexResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * REST endpoints for ad-hoc Kafka indexing and for starting reindex and legacy-index jobs.
 */
@RestController
@RequestMapping("/index-operations")
public class IndexerController {

	public static final Logger logger = LoggerFactory.getLogger(IndexerController.class);

	private final IndexerProducer indexerProducer;

	private final ReindexService reindexService;

	private final LegacyIndexService legacyIndexService;

	private final Validator validator;

	/**
	 * @param indexerProducer publishes records to Kafka topics used by the indexer
	 * @param reindexService orchestrates reindex batch jobs
	 * @param legacyIndexService orchestrates legacy-index batch jobs
	 * @param validator validates index-operation request payloads
	 */
	public IndexerController(IndexerProducer indexerProducer, ReindexService reindexService,
			LegacyIndexService legacyIndexService, Validator validator) {
		this.indexerProducer = indexerProducer;
		this.reindexService = reindexService;
		this.legacyIndexService = legacyIndexService;
		this.validator = validator;
	}

	/**
	 * Pushes arbitrary JSON to a Kafka topic for core indexing consumers.
	 *
	 * @param topic Kafka topic key from the path
	 * @param indexJson payload to publish
	 * @return the same payload with HTTP 200 on success or 500 when publishing fails
	 */
	@PostMapping("/{key}/_index")
	public ResponseEntity<Object> produceIndexJson(@PathVariable("key") String topic,
			@RequestBody Object indexJson) {
		try {
			indexerProducer.producer(topic, indexJson);
		} catch (Exception e) {
			logger.error("Error while pushing record to topic: {}", e.getMessage());
			return new ResponseEntity<>(indexJson, HttpStatus.INTERNAL_SERVER_ERROR);
		}
		return new ResponseEntity<>(indexJson, HttpStatus.OK);
	}

	/**
	 * Validates and enqueues a reindex job (Elasticsearch backfill from configured sources).
	 *
	 * @param reindexRequest job definition and pagination hints
	 * @return accepted job metadata
	 */
	@PostMapping("/_reindex")
	public ResponseEntity<ReindexResponse> reIndexData(@Valid @RequestBody ReindexRequest reindexRequest) {
		validator.validaterReindexRequest(reindexRequest);
		ReindexResponse response = reindexService.createReindexJob(reindexRequest);
		return new ResponseEntity<>(response, HttpStatus.OK);

	}

	/**
	 * Validates and enqueues a legacy-index job (historical service APIs to Elasticsearch).
	 *
	 * @param legacyIndexRequest job definition and API pagination details
	 * @return accepted job metadata
	 */
	@PostMapping("/_legacyindex")
	public ResponseEntity<LegacyIndexResponse> legacyIndexData(@Valid @RequestBody LegacyIndexRequest legacyIndexRequest) {
		validator.validaterLegacyindexRequest(legacyIndexRequest);
		LegacyIndexResponse response = legacyIndexService.createLegacyindexJob(legacyIndexRequest);
		return new ResponseEntity<>(response, HttpStatus.OK);

	}
}