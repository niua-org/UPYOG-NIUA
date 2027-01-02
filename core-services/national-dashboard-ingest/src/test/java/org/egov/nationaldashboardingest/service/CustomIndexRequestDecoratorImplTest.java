package org.egov.nationaldashboardingest.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.egov.nationaldashboardingest.support.NationalDashboardTestFixtures;
import org.egov.nationaldashboardingest.utils.IngestUtil;
import org.egov.nationaldashboardingest.utils.JsonProcessorUtil;
import org.egov.nationaldashboardingest.web.models.Data;
import org.egov.nationaldashboardingest.web.models.MasterData;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class CustomIndexRequestDecoratorImplTest {

    private CustomIndexRequestDecoratorImpl decorator;

    @BeforeEach
    void setUp() {
        decorator = new CustomIndexRequestDecoratorImpl(new ObjectMapper(), new JsonProcessorUtil(), new IngestUtil());
    }

    @Test
    void flattensMetricMasterAndCommonRequests() {
        Data data = NationalDashboardTestFixtures.sampleMetricData();
        List<JsonNode> docs = decorator.createFlattenedIndexRequest(data);
        assertFalse(docs.isEmpty());

        Data common = NationalDashboardTestFixtures.sampleMetricData();
        common.setModule("COMMON");
        assertFalse(decorator.createFlattenedIndexRequestForCommon(common).isEmpty());

        MasterData master = NationalDashboardTestFixtures.masterDataRequest().getMasterData();
        List<String> masterDocs = decorator.createFlattenedMasterDataRequest(master);
        assertEquals(1, masterDocs.size());

        assertEquals("Foo", CustomIndexRequestDecoratorImpl.toCamelCase("foo"));
    }

    @Test
    void usageBucketCamelCaseBranch() {
        Map<String, Object> metrics = new HashMap<>();
        List<Map<String, Object>> usage = List.of(Map.of(
                "groupBy", "usageCategory",
                "buckets", List.of(Map.of("name", "residential plot", "value", 2))));
        metrics.put("todaysCollection", usage);
        metrics.put("transactions", 1);

        Data data = Data.builder()
                .date("01-01-2024")
                .module("PT")
                .ward("W1")
                .ulb("pb.amritsar")
                .region("North")
                .state("Punjab")
                .metrics(new HashMap<>(metrics))
                .build();
        assertTrue(decorator.createFlattenedIndexRequest(data).size() >= 2);
    }
}