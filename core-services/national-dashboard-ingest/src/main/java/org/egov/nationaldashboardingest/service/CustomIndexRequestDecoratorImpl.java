package org.egov.nationaldashboardingest.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.egov.nationaldashboardingest.utils.IngestConstants;
import org.egov.nationaldashboardingest.utils.IngestUtil;
import org.egov.nationaldashboardingest.utils.JsonProcessorUtil;
import org.egov.nationaldashboardingest.web.models.Data;
import org.egov.nationaldashboardingest.web.models.MasterData;
import org.egov.tracer.model.CustomException;
import org.springframework.stereotype.Service;
import org.springframework.util.CollectionUtils;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Slf4j
@Service
@RequiredArgsConstructor
public class CustomIndexRequestDecoratorImpl implements CustomIndexRequestDecorator {

    private static final String GROUP_BY = "groupBy";
    private static final String BUCKETS = "buckets";
    private static final String VALUE = "value";
    private static final String NAME = "name";
    private static final String TIMESTAMP = "timestamp";
    private static final String USAGE_CATEGORY = "usageCategory";
    private static final String USAGE_TYPE = "usageType";
    private static final String METRIC_NAME_FOR_SUFFIX = "For";
    private static final String LOG_BASE_STRUCTURE_PREFIX = "Base structure - ";
    private static final String LOG_FLATTENING_DURATION_PREFIX = "Flattening incoming request took: ";

    private final ObjectMapper objectMapper;
    private final JsonProcessorUtil jsonProcessorUtil;
    private final IngestUtil ingestUtil;

    @Override
    public List<JsonNode> createFlattenedIndexRequest(Data ingestData) {
        long startTime = System.currentTimeMillis();
        List<JsonNode> finalDocumentsToBeIndexed = new ArrayList<>();
        try {
            JsonNode incomingData = parseIngestPayload(ingestData);
            JsonNode metricsData = incomingData.get(IngestConstants.METRICS);
            List<String> keyNames = collectMetricKeyNames(metricsData);
            log.info(keyNames.toString());

            ObjectNode baseDocumentStructure = objectMapper.createObjectNode();
            ingestUtil.enrichMetaDataInBaseDocumentStructureForDataIngest(baseDocumentStructure, ingestData);
            baseDocumentStructure.put(TIMESTAMP, System.currentTimeMillis());
            log.info(LOG_BASE_STRUCTURE_PREFIX + baseDocumentStructure);

            HashMap<String, HashMap<String, HashMap<String, Object>>> flattenedValuesToBeInserted = new HashMap<>();
            populateFlattenedValues(metricsData, keyNames, flattenedValuesToBeInserted, true);
            buildFlattenedJsonDocuments(finalDocumentsToBeIndexed, baseDocumentStructure, flattenedValuesToBeInserted);

            addScalarMetricsToBaseDocument(baseDocumentStructure, metricsData, keyNames);
            finalDocumentsToBeIndexed.add(baseDocumentStructure);

            log.info(finalDocumentsToBeIndexed.toString());
        } catch (JsonProcessingException e) {
            throw new CustomException("EG_PAYLOAD_READ_ERR", "Error occured while processing ingest data");
        }

        logFlatteningDuration(startTime);
        return finalDocumentsToBeIndexed;
    }

    @Override
    public List<JsonNode> createFlattenedIndexRequestForCommon(Data ingestData) {
        long startTime = System.currentTimeMillis();
        List<JsonNode> finalDocumentsToBeIndexed = new ArrayList<>();
        try {
            JsonNode incomingData = parseIngestPayload(ingestData);
            JsonNode metricsData = incomingData.get(IngestConstants.METRICS);
            List<String> keyNames = collectMetricKeyNames(metricsData);
            log.info(keyNames.toString());

            ObjectNode baseDocumentStructure = objectMapper.createObjectNode();
            ingestUtil.enrichMetaDataInBaseDocumentStructureForDataIngest(baseDocumentStructure, ingestData);
            addScalarMetricsToBaseDocument(baseDocumentStructure, metricsData, keyNames);
            log.info(LOG_BASE_STRUCTURE_PREFIX + baseDocumentStructure);

            HashMap<String, HashMap<String, HashMap<String, Object>>> flattenedValuesToBeInserted = new HashMap<>();
            populateFlattenedValues(metricsData, keyNames, flattenedValuesToBeInserted, false);
            buildFlattenedJsonDocuments(finalDocumentsToBeIndexed, baseDocumentStructure, flattenedValuesToBeInserted);

            if (CollectionUtils.isEmpty(finalDocumentsToBeIndexed)) {
                finalDocumentsToBeIndexed.add(baseDocumentStructure);
            }
            log.info(finalDocumentsToBeIndexed.toString());
        } catch (JsonProcessingException e) {
            throw new CustomException("EG_PAYLOAD_READ_ERR", "Error occured while processing ingest data");
        }

        logFlatteningDuration(startTime);
        return finalDocumentsToBeIndexed;
    }

    @Override
    public List<String> createFlattenedMasterDataRequest(MasterData masterData) {
        long startTime = System.currentTimeMillis();
        List<String> finalDocumentsToBeIndexed = new ArrayList<>();
        try {
            JsonNode incomingData = parseIngestPayload(masterData);
            JsonNode metricsData = incomingData.get(IngestConstants.METRICS);
            List<String> keyNames = collectMetricKeyNames(metricsData);
            log.info(keyNames.toString());

            ObjectNode baseDocumentStructure = objectMapper.createObjectNode();
            ingestUtil.enrichMetaDataInBaseDocumentStructureForMasterDataIngest(baseDocumentStructure, masterData);
            addScalarMetricsToBaseDocument(baseDocumentStructure, metricsData, keyNames);
            log.info(LOG_BASE_STRUCTURE_PREFIX + baseDocumentStructure);

            HashMap<String, HashMap<String, HashMap<String, Object>>> flattenedValuesToBeInserted = new HashMap<>();
            populateFlattenedValues(metricsData, keyNames, flattenedValuesToBeInserted, false);
            buildFlattenedStringDocuments(finalDocumentsToBeIndexed, baseDocumentStructure, flattenedValuesToBeInserted);

            if (CollectionUtils.isEmpty(finalDocumentsToBeIndexed)) {
                finalDocumentsToBeIndexed.add(baseDocumentStructure.toString());
            }
            log.info(finalDocumentsToBeIndexed.toString());
        } catch (JsonProcessingException e) {
            throw new CustomException("EG_PAYLOAD_READ_ERR", "Error occured while processing ingest data");
        }

        logFlatteningDuration(startTime);
        return finalDocumentsToBeIndexed;
    }

    private JsonNode parseIngestPayload(Object payload) throws JsonProcessingException {
        String seedData = objectMapper.writeValueAsString(payload);
        return objectMapper.readValue(seedData, JsonNode.class);
    }

    private List<String> collectMetricKeyNames(JsonNode metricsData) {
        List<String> keyNames = new ArrayList<>();
        jsonProcessorUtil.enrichKeyNamesInList(metricsData, keyNames);
        return keyNames;
    }

    private void addScalarMetricsToBaseDocument(ObjectNode baseDocumentStructure, JsonNode metricsData, List<String> keyNames) {
        keyNames.forEach(name -> addScalarMetricToBaseDocument(baseDocumentStructure, metricsData, name));
    }

    private void addScalarMetricToBaseDocument(ObjectNode baseDocumentStructure, JsonNode metricsData, String name) {
        if (!(metricsData.get(name) instanceof ArrayNode)) {
            Object convertedValue = jsonProcessorUtil.convertJsonNodeToNativeType(metricsData.get(name));
            jsonProcessorUtil.addAppropriateBoxedTypeValueToBaseDocument(baseDocumentStructure, name, convertedValue);
        }
    }

    private void populateFlattenedValues(JsonNode metricsData, List<String> keyNames,
            HashMap<String, HashMap<String, HashMap<String, Object>>> flattenedValuesToBeInserted,
            boolean camelCaseUsageBuckets) {
        keyNames.forEach(name -> accumulateFlattenedValuesForMetric(metricsData, flattenedValuesToBeInserted, name, camelCaseUsageBuckets));
    }

    private void accumulateFlattenedValuesForMetric(JsonNode metricsData,
            HashMap<String, HashMap<String, HashMap<String, Object>>> flattenedValuesToBeInserted,
            String name, boolean camelCaseUsageBuckets) {
        if (!(metricsData.get(name) instanceof ArrayNode)) {
            return;
        }
        for (JsonNode currentNode : metricsData.get(name)) {
            String groupByMetric = currentNode.get(GROUP_BY).asText();
            String groupByMetricInCamelCase = ingestUtil.convertFieldNameToCamelCase(groupByMetric);
            flattenedValuesToBeInserted.computeIfAbsent(groupByMetricInCamelCase, key -> new HashMap<>());
            String flattenedFieldName = name + METRIC_NAME_FOR_SUFFIX + ingestUtil.capitalizeFieldName(groupByMetric);
            for (JsonNode bucketNode : currentNode.get(BUCKETS)) {
                String bucketKey = resolveBucketKey(currentNode, bucketNode, camelCaseUsageBuckets);
                flattenedValuesToBeInserted.get(groupByMetricInCamelCase)
                        .computeIfAbsent(bucketKey, key -> new HashMap<>())
                        .put(flattenedFieldName, jsonProcessorUtil.convertJsonNodeToNativeType(bucketNode.get(VALUE)));
            }
        }
    }

    private String resolveBucketKey(JsonNode currentNode, JsonNode bucketNode, boolean camelCaseUsageBuckets) {
        String groupBy = currentNode.get(GROUP_BY).asText();
        String bucketName = bucketNode.get(NAME).asText();
        if (camelCaseUsageBuckets
                && (groupBy.equalsIgnoreCase(USAGE_CATEGORY) || groupBy.equalsIgnoreCase(USAGE_TYPE))) {
            return toCamelCase(bucketName);
        }
        return bucketName;
    }

    private void buildFlattenedJsonDocuments(List<JsonNode> finalDocumentsToBeIndexed, ObjectNode baseDocumentStructure,
            HashMap<String, HashMap<String, HashMap<String, Object>>> flattenedValuesToBeInserted) {
        flattenedValuesToBeInserted.keySet()
                .forEach(groupByCategory -> appendJsonDocumentsForGroupByCategory(
                        finalDocumentsToBeIndexed, baseDocumentStructure, flattenedValuesToBeInserted, groupByCategory));
    }

    private void appendJsonDocumentsForGroupByCategory(List<JsonNode> finalDocumentsToBeIndexed,
            ObjectNode baseDocumentStructure,
            HashMap<String, HashMap<String, HashMap<String, Object>>> flattenedValuesToBeInserted,
            String groupByCategory) {
        ObjectNode currentStructure = baseDocumentStructure;
        Map<String, HashMap<String, Object>> bucketsByName = flattenedValuesToBeInserted.get(groupByCategory);
        bucketsByName.keySet().forEach(bucketName -> appendJsonDocumentForBucket(
                finalDocumentsToBeIndexed, currentStructure, groupByCategory, bucketName, bucketsByName.get(bucketName)));
    }

    private void appendJsonDocumentForBucket(List<JsonNode> finalDocumentsToBeIndexed, ObjectNode currentStructure,
            String groupByCategory, String bucketName, Map<String, Object> bucketFields) {
        currentStructure.put(groupByCategory, bucketName);
        bucketFields.forEach((flattenedFieldName, value) ->
                jsonProcessorUtil.addAppropriateBoxedTypeValueToBaseDocument(currentStructure, flattenedFieldName, value));
        try {
            finalDocumentsToBeIndexed.add(objectMapper.readTree(currentStructure.toString()));
        } catch (JsonProcessingException e) {
            throw new CustomException("EG_DS_FLATTEN_ERR", "Error while reading flattened data");
        }
        cleanBaseStructureForNextBucket(currentStructure, groupByCategory, bucketFields.keySet());
    }

    private void buildFlattenedStringDocuments(List<String> finalDocumentsToBeIndexed, ObjectNode baseDocumentStructure,
            HashMap<String, HashMap<String, HashMap<String, Object>>> flattenedValuesToBeInserted) {
        flattenedValuesToBeInserted.keySet()
                .forEach(groupByCategory -> appendStringDocumentsForGroupByCategory(
                        finalDocumentsToBeIndexed, baseDocumentStructure, flattenedValuesToBeInserted, groupByCategory));
    }

    private void appendStringDocumentsForGroupByCategory(List<String> finalDocumentsToBeIndexed,
            ObjectNode baseDocumentStructure,
            HashMap<String, HashMap<String, HashMap<String, Object>>> flattenedValuesToBeInserted,
            String groupByCategory) {
        ObjectNode currentStructure = baseDocumentStructure;
        Map<String, HashMap<String, Object>> bucketsByName = flattenedValuesToBeInserted.get(groupByCategory);
        bucketsByName.keySet().forEach(bucketName -> appendStringDocumentForBucket(
                finalDocumentsToBeIndexed, currentStructure, groupByCategory, bucketName, bucketsByName.get(bucketName)));
    }

    private void appendStringDocumentForBucket(List<String> finalDocumentsToBeIndexed, ObjectNode currentStructure,
            String groupByCategory, String bucketName, Map<String, Object> bucketFields) {
        currentStructure.put(groupByCategory, bucketName);
        bucketFields.forEach((flattenedFieldName, value) ->
                jsonProcessorUtil.addAppropriateBoxedTypeValueToBaseDocument(currentStructure, flattenedFieldName, value));
        finalDocumentsToBeIndexed.add(currentStructure.toString());
        cleanBaseStructureForNextBucket(currentStructure, groupByCategory, bucketFields.keySet());
    }

    private void cleanBaseStructureForNextBucket(ObjectNode currentStructure, String groupByCategory, Set<String> flattenedFieldNames) {
        flattenedFieldNames.forEach(currentStructure::remove);
        currentStructure.remove(groupByCategory);
    }

    private void logFlatteningDuration(long startTime) {
        log.info(LOG_FLATTENING_DURATION_PREFIX + (System.currentTimeMillis() - startTime) + " ms");
    }

    public static String toCamelCase(String str) {
        if (str == null || str.isEmpty()) {
            return str;
        }
        str = str.trim();
        StringBuilder converted = new StringBuilder();
        boolean convertNext = true;
        for (char ch : str.toCharArray()) {
            if (Character.isSpaceChar(ch)) {
                convertNext = true;
            } else if (convertNext) {
                ch = Character.toTitleCase(ch);
                convertNext = false;
            } else {
                ch = Character.toLowerCase(ch);
            }
            converted.append(ch);
        }
        return converted.toString();
    }
}