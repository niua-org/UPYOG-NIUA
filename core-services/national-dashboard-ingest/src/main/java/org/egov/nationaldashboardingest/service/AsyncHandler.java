package org.egov.nationaldashboardingest.service;

import com.fasterxml.jackson.databind.JsonNode;
import lombok.RequiredArgsConstructor;
import org.egov.nationaldashboardingest.producer.Producer;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Map;

@Service
@RequiredArgsConstructor
public class AsyncHandler {

    private final Producer producer;

    @Async
    public void pushDataToKafkaConnector(Map<String, List<JsonNode>> indexNameVsDocumentsToBeIndexed) {
        indexNameVsDocumentsToBeIndexed.keySet().forEach(indexName -> {
            for (JsonNode jsonNode : indexNameVsDocumentsToBeIndexed.get(indexName)) {
                producer.push(indexName, jsonNode);
            }
        });
    }
}