package org.egov.infra.indexer.bulkindexer;

import java.util.Map;

import org.egov.infra.indexer.util.IndexerUtils;
import org.egov.infra.indexer.web.contract.Index;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestTemplate;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.jayway.jsonpath.JsonPath;

import lombok.extern.slf4j.Slf4j;

@Service
@Slf4j
public class BulkIndexer {

	private static final String AUTHORIZATION_HEADER = "Authorization";

	private final RestTemplate restTemplate;

	private final IndexerUtils indexerUtils;

	public BulkIndexer(RestTemplate restTemplate, IndexerUtils indexerUtils) {
		this.restTemplate = restTemplate;
		this.indexerUtils = indexerUtils;
	}

	/**
	 * Methods that makes a REST API call to /_bulk API of the ES. This method
	 * triggers the listener orchestration method in case the ES cluster is down.
	 *
	 * @param url
	 * @param indexJson
	 * @param index
	 * @throws Exception
	 */
	public void indexJsonOntoES(String url, String indexJson, Index index) throws Exception {
		ObjectMapper mapper = new ObjectMapper();
		try {
			log.debug("Record being indexed onto {}: {}", index != null ? index.getName() : "unknown-index", indexJson);
			final HttpHeaders headers = new HttpHeaders();
			headers.setContentType(MediaType.APPLICATION_JSON);
			headers.add(AUTHORIZATION_HEADER, indexerUtils.getESEncodedCredentials());
			log.debug("ES request content type: {}", headers.getContentType());
			final HttpEntity<String> entity = new HttpEntity<>(indexJson, headers);
			Object response = restTemplate.postForObject(url, entity, Map.class);
			if (url.contains("_bulk") && JsonPath.read(mapper.writeValueAsString(response), "$.errors").equals(true)) {
				log.info("Indexing FAILED!!!!");
				log.info("Response from ES: {}", response);
			}
		} catch (final ResourceAccessException e) {
			log.error("ES is DOWN, Pausing kafka listener.......");
			indexerUtils.orchestrateListenerOnESHealth();
		} catch (Exception e) {
			log.error("Exception while trying to index to ES. Note: ES is not Down.", e);
		}
	}

	/**
	 * Fetches mapping from es for a given index and type.
	 *
	 * @param url
	 * @return
	 */
	public Object getIndexMappingfromES(String url) {
		Object response = null;
		try {
			log.debug("URI: {}", url);
			response = restTemplate.getForObject(url, Map.class);
		} catch (final ResourceAccessException e) {
			log.error("ES is DOWN, Pausing kafka listener.......");
			indexerUtils.orchestrateListenerOnESHealth();
		} catch (Exception e) {
			log.error("Exception while trying to fetch index mapping from ES. Note: ES is not Down.", e);
			return response;
		}
		log.debug("Mapping from ES: {}", response);
		return response;

	}

	/**
	 * A common method to make API called ES for data retrieval, it can be used to
	 * get data from ES, modify settings of an index etc
	 *
	 * @param url
	 * @param body
	 * @param httpMethod
	 * @return
	 */
	public Object getESResponse(String url, Object body, String httpMethod) {
		Object response = null;
		if (null != body) {
			final HttpHeaders headers = new HttpHeaders();
			headers.add(AUTHORIZATION_HEADER, indexerUtils.getESEncodedCredentials());
			final HttpEntity<Object> entity = new HttpEntity<>(body, headers);
			if (httpMethod.equals("POST")) {
				try {
					response = restTemplate.postForObject(url, entity, Map.class);
				} catch (Exception e) {
					log.error("POST: Exception while fetching from es: {}", e.getMessage());
				}
			} else if (httpMethod.equals("PUT")) {
				try {
					restTemplate.put(url, entity);
					response = "OK";
				} catch (Exception e) {
					log.error("PUT: Exception while updating settings on es: {}", e.getMessage());
				}
			}
		} else {
			try {
				final HttpHeaders headers = new HttpHeaders();
				headers.add(AUTHORIZATION_HEADER, indexerUtils.getESEncodedCredentials());
				final HttpEntity<Void> entity = new HttpEntity<>(headers);
				response = restTemplate.exchange(url, HttpMethod.GET, entity, Map.class);
			} catch (Exception e) {
				log.error("GET: Exception while fetching from es: {}", e.getMessage());
			}
		}
		return response;
	}

}