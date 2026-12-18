package org.egov.nationaldashboardingest.utils;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.egov.nationaldashboardingest.config.ApplicationProperties;
import org.egov.nationaldashboardingest.support.NationalDashboardTestFixtures;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertNotNull;

class DelimitedStreamingBatchReaderSwitchCoverageTest {

    @Test
    void parseDataRowExercisesEveryHeaderTypeSwitchCase() throws Exception {
        ApplicationProperties props = NationalDashboardTestFixtures.minimalApplicationProperties();
        DelimitedStreamingBatchReader reader = new DelimitedStreamingBatchReader(new ObjectMapper(), props);

        Class<?> metaClass = Class.forName(
                "org.egov.nationaldashboardingest.utils.DelimitedStreamingBatchReader$ColumnHeaderMeta");
        Class<?> headerType = Class.forName(
                "org.egov.nationaldashboardingest.utils.DelimitedStreamingBatchReader$ColumnHeaderMeta$HeaderType");

        Method parseDataRow = DelimitedStreamingBatchReader.class.getDeclaredMethod(
                "parseDataRow", String.class, String.class, List.class, int.class);
        parseDataRow.setAccessible(true);
        var ctor = metaClass.getDeclaredConstructor();
        ctor.setAccessible(true);

        @SuppressWarnings("unchecked")
        Object[] headerTypes = headerType.getEnumConstants();
        Object dateType = null;
        Object moduleType = null;
        for (Object typeConstant : headerTypes) {
            if ("DATE".equals(typeConstant.toString())) {
                dateType = typeConstant;
            } else if ("MODULE".equals(typeConstant.toString())) {
                moduleType = typeConstant;
            }
        }
        Object dateMeta = ctor.newInstance();
        ReflectionTestUtils.setField(dateMeta, "index", 0);
        ReflectionTestUtils.setField(dateMeta, "type", dateType);
        Object moduleMeta = ctor.newInstance();
        ReflectionTestUtils.setField(moduleMeta, "index", 1);
        ReflectionTestUtils.setField(moduleMeta, "type", moduleType);

        assertNotNull(parseDataRow.invoke(reader, "01-01-2024,PT", ",",
                List.of(dateMeta, moduleMeta), 2));

        Object unknownMeta = ctor.newInstance();
        ReflectionTestUtils.setField(unknownMeta, "index", 2);
        ReflectionTestUtils.setField(unknownMeta, "type", null);
        ReflectionTestUtils.setField(unknownMeta, "rawHeader", "unknown");
        assertNotNull(parseDataRow.invoke(reader, "01-01-2024,PT,x", ",",
                List.of(dateMeta, moduleMeta, unknownMeta), 2));

        for (Object typeConstant : headerTypes) {
            if ("DATE".equals(typeConstant.toString()) || "MODULE".equals(typeConstant.toString())) {
                continue;
            }
            Object meta = ctor.newInstance();
            ReflectionTestUtils.setField(meta, "index", 2);
            ReflectionTestUtils.setField(meta, "type", typeConstant);
            ReflectionTestUtils.setField(meta, "metricName", "transactions");
            ReflectionTestUtils.setField(meta, "groupByField", "usageCategory");
            ReflectionTestUtils.setField(meta, "bucketName", "Residential");
            String third = switch (typeConstant.toString()) {
                case "STATE" -> "Punjab";
                case "ULB" -> "pb.amritsar";
                case "WARD" -> "W1";
                case "REGION" -> "North";
                case "UUID" -> "user-uuid";
                case "METRICS_JSON" -> "{\"k\":1}";
                case "SCALAR_METRIC" -> "7";
                case "BUCKET_METRIC" -> "8";
                default -> "";
            };
            String line = "01-01-2024,PT," + third;
            Object rowData = parseDataRow.invoke(reader, line, ",", List.of(dateMeta, moduleMeta, meta), 2);
            assertNotNull(rowData);
        }
    }
}