package org.egov.nationaldashboardingest.repository;

import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Map;

import org.egov.common.contract.request.RequestInfo;
import org.egov.nationaldashboardingest.config.ApplicationProperties;
import org.egov.nationaldashboardingest.producer.Producer;
import org.egov.nationaldashboardingest.utils.IngestConstants;
import org.egov.nationaldashboardingest.web.models.ProducerPOJO;
import org.egov.tracer.model.CustomException;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Repository;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestTemplate;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@Repository
@RequiredArgsConstructor
public class ElasticSearchRepository {

    private static final String PERSIST_NATIONAL_RECORDS_TOPIC = "persist-national-records";

    private final RestTemplate restTemplate;
    private final ObjectMapper objectMapper;
    private final ApplicationProperties applicationProperties;
    private final Producer producer;

    public void indexFlattenedDataToES(Map<String, List<String>> indexNameVsDocumentsToBeIndexed) {
        StringBuilder bulkRequestBody = new StringBuilder();

        indexNameVsDocumentsToBeIndexed.keySet().forEach(indexName -> {
            String actionMetaData;
            if (applicationProperties.getIsLegacyVersionES()) {
                actionMetaData = String.format("{ \"index\" : { \"_index\" : \"%s\", \"_type\" : \"_doc\" } }%n",
                        indexName);
            } else {
                actionMetaData = String.format("{ \"index\" : { \"_index\" : \"%s\" } }%n", indexName);
            }
            for (String document : indexNameVsDocumentsToBeIndexed.get(indexName)) {
                bulkRequestBody.append(actionMetaData);
                bulkRequestBody.append(document);
                bulkRequestBody.append("\n");
            }
        });

        try {
            HttpHeaders headers = getHttpHeaders();
            HttpEntity<Object> httpEntity = new HttpEntity<>(bulkRequestBody.toString(), headers);
            String uri = applicationProperties.getElasticSearchHost() + IngestConstants.BULK_ENDPOINT;
            Object response = restTemplate.postForEntity(uri, httpEntity, Map.class);
            String res = objectMapper.writeValueAsString(response);
            JsonNode responseNode = objectMapper.readValue(res, JsonNode.class);
            log.info("RESPONSE FROM ES: {}", responseNode);
            boolean errorWhileIndexingData = responseNode.get(IngestConstants.BODY).get(IngestConstants.ERRORS)
                    .asBoolean();
            if (errorWhileIndexingData) {
                throw new CustomException("EG_ES_IDX_ERR",
                        "Error occurred while indexing data onto ES. Please ensure input data fields are in accordance with index mapping.");
            }
        } catch (ResourceAccessException e) {
            log.error("ES is down");
            throw new CustomException("EG_ES_ERR", "Elastic search is down");
        } catch (Exception e) {
            log.error("Exception while indexing data onto ES.");
            throw new CustomException("EG_ES_IDX_ERR", e.getMessage());
        }
    }

    public Integer findIfRecordAlreadyExists(StringBuilder uri) {
        try {
            HttpHeaders headers = getHttpHeaders();
            HttpEntity<Object> httpEntity = new HttpEntity<>(null, headers);
            Object response = restTemplate.postForEntity(uri.toString(), httpEntity, Map.class);
            String res = objectMapper.writeValueAsString(response);
            JsonNode responseNode = objectMapper.readValue(res, JsonNode.class);
            log.info(responseNode.get(IngestConstants.BODY).toString());
            return responseNode.get(IngestConstants.BODY).get(IngestConstants.HITS).get(IngestConstants.TOTAL)
                    .asInt();
        } catch (ResourceAccessException e) {
            log.error("ES is down");
            throw new CustomException("EG_ES_ERR", "Elastic search is down");
        } catch (Exception e) {
            log.error("Exception while fetching data from ES.");
            throw new CustomException("EG_ES_IDX_ERR", e.getMessage());
        }
    }

    public void pushDataToKafkaConnector(Map<String, List<JsonNode>> indexNameVsDocumentsToBeIndexed) {
        indexNameVsDocumentsToBeIndexed.keySet().forEach(indexName -> publishRecordsToKafka(indexNameVsDocumentsToBeIndexed.get(indexName)));
    }

    private void publishRecordsToKafka(List<JsonNode> records) {
        int maxChunk = applicationProperties.getMaxDataSizeKafka();
        if (records.size() >= maxChunk) {
            for (int i = 0; i < records.size(); i += maxChunk) {
                int end = Math.min(i + maxChunk, records.size());
                List<JsonNode> partition = records.subList(i, end);
                producer.push(PERSIST_NATIONAL_RECORDS_TOPIC,
                        ProducerPOJO.builder().requestInfo(new RequestInfo()).records(partition).build());
            }
        } else {
            producer.push(PERSIST_NATIONAL_RECORDS_TOPIC,
                    ProducerPOJO.builder().requestInfo(new RequestInfo()).records(records).build());
        }
    }

    private HttpHeaders getHttpHeaders() {
        HttpHeaders headers = new HttpHeaders();
        headers.add("Authorization", getESEncodedCredentials());
        headers.setContentType(MediaType.APPLICATION_JSON);

        List<MediaType> mediaTypes = new ArrayList<>();
        mediaTypes.add(MediaType.APPLICATION_JSON);
        headers.setAccept(mediaTypes);
        return headers;
    }

    public String getESEncodedCredentials() {
        String credentials = applicationProperties.getUserName() + ":" + applicationProperties.getPassword();
        byte[] base64CredentialsBytes = Base64.getEncoder().encode(credentials.getBytes());
        return "Basic " + new String(base64CredentialsBytes);
    }
}