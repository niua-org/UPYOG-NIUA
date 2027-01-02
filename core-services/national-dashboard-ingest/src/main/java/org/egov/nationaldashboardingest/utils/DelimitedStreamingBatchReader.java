package org.egov.nationaldashboardingest.utils;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.apache.commons.lang3.math.NumberUtils;
import org.egov.nationaldashboardingest.config.ApplicationProperties;
import org.egov.nationaldashboardingest.web.models.Data;
import org.egov.nationaldashboardingest.web.models.IngestRowData;
import org.egov.tracer.model.CustomException;
import org.springframework.stereotype.Component;

import lombok.RequiredArgsConstructor;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

/**
 * Memory-efficient streaming reader component for processing large delimited
 * text files (such as CSV, Pipe-separated PSV, or Tab-separated TSV files)
 * line-by-line.
 * <p>
 * Bypasses spreadsheet row count limits (1,048,576 rows) and cell character
 * caps (32,767 chars). Supports automatic un-flattening of dot-notation column
 * headers (e.g., {@code "cess.usageCategory.RESIDENTIAL"}) into nested UPYOG
 * {@link Data} DTOs.
 * </p>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class DelimitedStreamingBatchReader {

    private final ObjectMapper objectMapper;
    private final ApplicationProperties applicationProperties;

    /**
     * Reads a delimited text file line-by-line in memory-efficient streaming
     * batches, triggering the supplied consumer callback for each batch.
     *
     * @param textFile local delimited text file to read
     * @param customDelimiter optional caller-specified delimiter (e.g. "|",
     * ","). Auto-detected if blank.
     * @param batchProcessor callback consumer receiving batches of parsed
     * {@link IngestRowData}
     * @return total number of data rows parsed and dispatched
     */
    public int processDelimitedFileInBatches(File textFile, String customDelimiter, Consumer<List<IngestRowData>> batchProcessor) {
        int totalRowsProcessed = 0;
        List<IngestRowData> currentBatch = new ArrayList<>();
        int batchSize = (applicationProperties != null && applicationProperties.getBatchSize() > 0)
                ? applicationProperties.getBatchSize() : 100;

        try (BufferedReader reader = new BufferedReader(new InputStreamReader(new FileInputStream(textFile), StandardCharsets.UTF_8))) {
            String headerLine = reader.readLine();
            if (StringUtils.isBlank(headerLine)) {
                log.warn("Delimited text file {} is empty.", textFile.getName());
                return 0;
            }

            // Step 1: Detect delimiter
            String delimiter = resolveDelimiter(headerLine, customDelimiter);
            String regexDelimiter = java.util.regex.Pattern.quote(delimiter);

            // Step 2: Parse headers
            String[] headers = headerLine.split(regexDelimiter, -1);
            List<ColumnHeaderMeta> headerMetaList = parseHeaders(headers);

            log.info("Processing delimited file [{}] with delimiter [{}] and {} headers",
                    textFile.getName(), delimiter, headers.length);

            // Step 3: Stream data rows
            String line;
            int lineNumber = 1;
            while ((line = reader.readLine()) != null) {
                lineNumber++;
                if (StringUtils.isBlank(line)) {
                    continue;
                }

                IngestRowData rowData = parseDataRow(line, regexDelimiter, headerMetaList, lineNumber);
                if (rowData != null) {
                    currentBatch.add(rowData);
                    totalRowsProcessed++;

                    if (currentBatch.size() == batchSize) {
                        batchProcessor.accept(new ArrayList<>(currentBatch));
                        currentBatch.clear();
                    }
                }
            }

            // Dispatch final remaining batch
            if (!currentBatch.isEmpty()) {
                batchProcessor.accept(new ArrayList<>(currentBatch));
                currentBatch.clear();
            }

            log.info("Finished streaming delimited file [{}]. Total data rows processed: {}", textFile.getName(), totalRowsProcessed);

        } catch (Exception e) {
            log.error("Error reading delimited text file in batches: {}", textFile.getName(), e);
            throw new CustomException("EG_DS_FLATTEN_ERR",
                    "Failed to read delimited file rows: " + e.getMessage());
        }

        return totalRowsProcessed;
    }

    /**
     * Resolves effective delimiter character.
     */
    private String resolveDelimiter(String headerLine, String customDelimiter) {
        if (StringUtils.isNotBlank(customDelimiter)) {
            return customDelimiter;
        }
        if (headerLine.contains("|")) {
            return "|";
        }
        if (headerLine.contains("\t")) {
            return "\t";
        }
        if (headerLine.contains(";")) {
            return ";";
        }
        return ",";
    }

    /**
     * Header metadata structure for tracking scalar vs bucketed dot-notation
     * metric headers.
     */
    private static class ColumnHeaderMeta {

        int index;
        String rawHeader;
        HeaderType type;
        String metricName;
        String groupByField;
        String bucketName;

        enum HeaderType {
            DATE, MODULE, STATE, ULB, WARD, REGION, METRICS_JSON, SCALAR_METRIC, BUCKET_METRIC, UUID
        }
    }

    /**
     * Analyzes line 1 column headers to classify standard demographics vs
     * dynamic metric columns.
     */
    private List<ColumnHeaderMeta> parseHeaders(String[] headers) {
        List<ColumnHeaderMeta> metaList = new ArrayList<>();
        for (int i = 0; i < headers.length; i++) {
            ColumnHeaderMeta meta = new ColumnHeaderMeta();
            meta.index = i;
            meta.rawHeader = headers[i].trim();
            classifyHeader(meta);
            metaList.add(meta);
        }
        return metaList;
    }

    private void classifyHeader(ColumnHeaderMeta meta) {
        String lower = meta.rawHeader.toLowerCase();
        ColumnHeaderMeta.HeaderType known = resolveKnownHeaderType(lower);
        if (known != null) {
            meta.type = known;
            return;
        }
        classifyMetricHeader(meta);
    }

    private static ColumnHeaderMeta.HeaderType resolveKnownHeaderType(String lower) {
        return switch (lower) {
            case "date" -> ColumnHeaderMeta.HeaderType.DATE;
            case "module" -> ColumnHeaderMeta.HeaderType.MODULE;
            case "state" -> ColumnHeaderMeta.HeaderType.STATE;
            case "ward" -> ColumnHeaderMeta.HeaderType.WARD;
            case "region" -> ColumnHeaderMeta.HeaderType.REGION;
            case "ulb", "tenantid" -> ColumnHeaderMeta.HeaderType.ULB;
            case "uuid", "useruuid", "user_uuid", "user.uuid", "userinfo.uuid" -> ColumnHeaderMeta.HeaderType.UUID;
            case "metrics", "payload_json", "metrics_json" -> ColumnHeaderMeta.HeaderType.METRICS_JSON;
            default -> null;
        };
    }

    private void classifyMetricHeader(ColumnHeaderMeta meta) {
        String[] parts = meta.rawHeader.split("\\.");
        if (parts.length >= 3) {
            meta.type = ColumnHeaderMeta.HeaderType.BUCKET_METRIC;
            meta.metricName = parts[0].trim();
            meta.groupByField = parts[1].trim();
            meta.bucketName = parts[2].trim();
        } else if (parts.length == 2) {
            meta.type = ColumnHeaderMeta.HeaderType.BUCKET_METRIC;
            meta.metricName = parts[0].trim();
            meta.groupByField = "usageCategory";
            meta.bucketName = parts[1].trim();
        } else {
            meta.type = ColumnHeaderMeta.HeaderType.SCALAR_METRIC;
            meta.metricName = meta.rawHeader;
        }
    }

    /**
     * Parses a single data line into an {@link IngestRowData} object and
     * un-flattens metric fields.
     */
    private IngestRowData parseDataRow(String line, String regexDelimiter, List<ColumnHeaderMeta> headerMetaList, int lineNumber) {
        try {
            String[] tokens = line.split(regexDelimiter, -1);

            RowParseContext rowContext = new RowParseContext();
            for (ColumnHeaderMeta meta : headerMetaList) {
                if (meta.index >= tokens.length) {
                    continue;
                }
                String val = tokens[meta.index].trim();
                applyHeaderValue(meta, val, rowContext);
            }

            mergeGroupedBucketsIntoMetrics(rowContext);

            if (StringUtils.isBlank(rowContext.date) || StringUtils.isBlank(rowContext.module)) {
                return null;
            }
            return IngestRowData.builder()
                    .requestInfo(buildRowRequestInfo(rowContext))
                    .data(buildDataFromContext(rowContext))
                    .build();

        } catch (Exception e) {
            log.warn("Skipping line {}: unable to parse delimited record - {}", lineNumber, e.getMessage());
            return null;
        }
    }

    private void applyHeaderValue(ColumnHeaderMeta meta, String val, RowParseContext ctx) throws Exception {
        if (meta.type == null) {
            log.warn("Ignoring delimited header type [null] for column [{}]", meta.rawHeader);
            return;
        }
        if (applyDemographicValue(meta.type, val, ctx)) {
            return;
        }
        if (applyMetricsJsonValue(meta.type, val, ctx)) {
            return;
        }
        if (applyScalarMetricValue(meta, val, ctx)) {
            return;
        }
        if (applyBucketMetricValue(meta, val, ctx)) {
            return;
        }
        log.warn("Ignoring delimited header type [{}] for column [{}]", meta.type, meta.rawHeader);
    }

    private static boolean applyDemographicValue(ColumnHeaderMeta.HeaderType type, String val, RowParseContext ctx) {
        return switch (type) {
            case DATE -> {
                ctx.date = val;
                yield true;
            }
            case MODULE -> {
                ctx.module = val;
                yield true;
            }
            case STATE -> {
                ctx.state = val;
                yield true;
            }
            case ULB -> {
                ctx.ulb = val;
                yield true;
            }
            case WARD -> {
                ctx.ward = val;
                yield true;
            }
            case REGION -> {
                ctx.region = val;
                yield true;
            }
            case UUID -> {
                ctx.uuid = val;
                yield true;
            }
            default -> false;
        };
    }

    private boolean applyMetricsJsonValue(ColumnHeaderMeta.HeaderType type, String val, RowParseContext ctx) {
        if (type != ColumnHeaderMeta.HeaderType.METRICS_JSON) {
            return false;
        }
        if (StringUtils.isNotBlank(val) && val.startsWith("{")) {
            try {
                Map<String, Object> parsedJson = objectMapper.readValue(val, HashMap.class);
                ctx.metricsMap.putAll(parsedJson);
            } catch (JsonProcessingException e) {
                throw new CustomException("EG_DS_FLATTEN_ERR", "Invalid metrics JSON in delimited column value");
            }
        }
        return true;
    }

    private boolean applyScalarMetricValue(ColumnHeaderMeta meta, String val, RowParseContext ctx) {
        if (meta.type != ColumnHeaderMeta.HeaderType.SCALAR_METRIC || StringUtils.isBlank(val)) {
            return false;
        }
        ctx.metricsMap.put(meta.metricName, parseValue(val));
        return true;
    }

    private boolean applyBucketMetricValue(ColumnHeaderMeta meta, String val, RowParseContext ctx) {
        if (meta.type != ColumnHeaderMeta.HeaderType.BUCKET_METRIC || StringUtils.isBlank(val)) {
            return false;
        }
        Object parsedVal = parseValue(val);
        Map<String, Object> bucketItem = new LinkedHashMap<>();
        bucketItem.put("name", meta.bucketName);
        bucketItem.put("value", parsedVal);
        ctx.groupedBucketsMap
                .computeIfAbsent(meta.metricName, k -> new LinkedHashMap<>())
                .computeIfAbsent(meta.groupByField, k -> new ArrayList<>())
                .add(bucketItem);
        return true;
    }

    private static void mergeGroupedBucketsIntoMetrics(RowParseContext rowContext) {
        for (Map.Entry<String, Map<String, List<Map<String, Object>>>> metricEntry : rowContext.groupedBucketsMap
                .entrySet()) {
            List<Map<String, Object>> groupList = new ArrayList<>();
            for (Map.Entry<String, List<Map<String, Object>>> groupEntry : metricEntry.getValue().entrySet()) {
                Map<String, Object> groupObj = new LinkedHashMap<>();
                groupObj.put("groupBy", groupEntry.getKey());
                groupObj.put("buckets", groupEntry.getValue());
                groupList.add(groupObj);
            }
            rowContext.metricsMap.put(metricEntry.getKey(), groupList);
        }
    }

    private static Data buildDataFromContext(RowParseContext rowContext) {
        return Data.builder()
                .date(rowContext.date)
                .module(rowContext.module)
                .state(rowContext.state)
                .ulb(rowContext.ulb)
                .ward(rowContext.ward)
                .region(rowContext.region)
                .metrics(rowContext.metricsMap)
                .build();
    }

    private org.egov.common.contract.request.RequestInfo buildRowRequestInfo(RowParseContext rowContext) {
        if (StringUtils.isBlank(rowContext.uuid)) {
            return null;
        }
        org.egov.common.contract.request.User user = org.egov.common.contract.request.User.builder()
                .uuid(rowContext.uuid)
                .tenantId(StringUtils.isNotBlank(rowContext.ulb) ? rowContext.ulb : rowContext.state)
                .build();
        return org.egov.common.contract.request.RequestInfo.builder()
                .apiId("org.egov.nationaldashboardingest")
                .ver("1.0")
                .ts(System.currentTimeMillis())
                .msgId(java.util.UUID.randomUUID().toString())
                .userInfo(user)
                .build();
    }

    private static final class RowParseContext {
        String date = "";
        String module = "";
        String state = "";
        String ulb = "";
        String ward = "";
        String region = "";
        String uuid = "";
        final HashMap<String, Object> metricsMap = new HashMap<>();
        final Map<String, Map<String, List<Map<String, Object>>>> groupedBucketsMap = new LinkedHashMap<>();
    }

    /**
     * Converts string token to integer, double, boolean, or string.
     */
    private Object parseValue(String val) {
        if (NumberUtils.isCreatable(val)) {
            try {
                if (val.contains(".")) {
                    return Double.parseDouble(val);
                } else {
                    long l = Long.parseLong(val);
                    if (l >= Integer.MIN_VALUE && l <= Integer.MAX_VALUE) {
                        return (int) l;
                    }
                    return l;
                }
            } catch (Exception e) {
                return val;
            }
        }
        if ("true".equalsIgnoreCase(val) || "false".equalsIgnoreCase(val)) {
            return Boolean.parseBoolean(val);
        }
        return val;
    }
}
