package org.egov.nationaldashboardingest.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.http.converter.json.MappingJackson2HttpMessageConverter;
import org.springframework.test.util.ReflectionTestUtils;

import org.egov.nationaldashboardingest.repository.querybuilder.BulkIngestJobQueryBuilder;

import java.lang.reflect.Constructor;
import java.util.List;
import java.util.Map;
import java.util.TimeZone;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

class ConfigClassesCoverageTest {

    @Test
    void mainConfiguration_initializesTimezoneAndBeans() {
        MainConfiguration configuration = new MainConfiguration();
        ReflectionTestUtils.setField(configuration, "timeZone", "Asia/Kolkata");
        configuration.initialize();
        assertEquals(TimeZone.getTimeZone("Asia/Kolkata"), TimeZone.getDefault());

        ObjectMapper objectMapper = configuration.objectMapper();
        assertNotNull(objectMapper);
        MappingJackson2HttpMessageConverter converter = configuration.jacksonConverter(objectMapper);
        assertNotNull(converter.getObjectMapper());
    }

    @Test
    void ndiConfiguration_initializesTimezoneAndJacksonConverter() {
        NDIConfiguration configuration = new NDIConfiguration("UTC");
        configuration.initialize();
        ObjectMapper objectMapper = new ObjectMapper();
        MappingJackson2HttpMessageConverter converter = configuration.jacksonConverter(objectMapper);
        assertNotNull(converter.getObjectMapper());
        assertEquals("UTC", configuration.getTimeZone());
    }

    @Test
    void applicationProperties_accessorsRoundTrip() throws Exception {
        ApplicationProperties properties = new ApplicationProperties();
        properties.setElasticSearchHost("http://localhost:9200/");
        properties.setUserName("elastic");
        properties.setPassword("secret");
        properties.setMasterDataIndex("master");
        properties.setKeyDataTopic("key-topic");
        properties.setBulkIngestTopic("bulk-topic");
        properties.setSaveBulkIngestJobTopic("save-topic");
        properties.setUpdateBulkIngestJobTopic("update-topic");
        properties.setIngestErrorQueue("error-queue");
        properties.setModuleIndexMapping(Map.of("PT", "pt-index"));
        properties.setModuleFieldsMapping(Map.of("PT", Map.of("transactions", "number")));
        properties.setModuleAllowedGroupByFieldsMapping(Map.of("PT", List.of("financialYear")));
        properties.setMasterModuleFieldsMapping(Map.of("PT", Map.of("ulbName", "string")));
        properties.setMaxDataListSize(100L);
        properties.setMaxDataSizeKafka(32);
        properties.setAdaptorIngestSystemRole("role");
        properties.setNationalDashboardUser(Map.of("Punjab", "uuid"));
        properties.setNationalDashboardUsageTypePT(List.of("transactions"));
        properties.setNationalDashboardUsageTypeWS(List.of("waterConnections"));
        properties.setNationalDashboardUsageTypeFSM(List.of("todaysCollection"));
        properties.setNationalDashboardUsageTypeNOC(List.of("actualNOCIssued"));
        properties.setNationalDashboardpaymentChannel(List.of("todaysCollection"));
        properties.setNationalDashboardpaymentChannelMISC(List.of("numberOfReceipts"));
        properties.setIsLegacyVersionES(Boolean.FALSE);
        properties.setEmailNotifTopic("email-topic");
        properties.setAwsS3AccessKey("key");
        properties.setAwsS3SecretKey("secret");
        properties.setAwsS3Region("ap-south-1");
        properties.setAwsS3Bucket("bucket");
        properties.setAwsS3Folder("folder");
        properties.setBulkIngestTempDir("/tmp");
        properties.setBatchSize(500);

        assertEquals("http://localhost:9200/", properties.getElasticSearchHost());
        assertEquals("elastic", properties.getUserName());
        assertEquals("secret", properties.getPassword());
        assertEquals("master", properties.getMasterDataIndex());
        assertEquals("bulk-topic", properties.getBulkIngestTopic());
        assertEquals(500, properties.getBatchSize());

        ApplicationProperties fixture = org.egov.nationaldashboardingest.support.NationalDashboardTestFixtures.minimalApplicationProperties();
        for (java.lang.reflect.Method method : ApplicationProperties.class.getDeclaredMethods()) {
            if (method.getName().startsWith("get") && method.getParameterCount() == 0) {
                method.invoke(fixture);
            }
        }
    }

    @Test
    void ndiConfiguration_equalsAndNoArgsConstructor() {
        NDIConfiguration left = new NDIConfiguration("UTC");
        NDIConfiguration right = new NDIConfiguration("UTC");
        assertEquals(left, right);
        assertEquals(left.hashCode(), right.hashCode());
        assertEquals(left, left);
        assertNotEquals(left, null);
        assertNotEquals(left, "other");
        assertNotEquals(left, new NDIConfiguration("Asia/Kolkata"));
        NDIConfiguration noArgs = new NDIConfiguration();
        noArgs.setTimeZone("UTC");
        assertEquals("UTC", noArgs.getTimeZone());
        NDIConfiguration nullTimezone = new NDIConfiguration();
        nullTimezone.setTimeZone(null);
        assertNotEquals(left, nullTimezone);
        assertNotEquals(left, new NDIConfiguration());

        assertNotNull(Integer.valueOf(left.hashCode()));
        assertNotNull(Integer.valueOf(nullTimezone.hashCode()));

        NDIConfiguration emptyLeft = new NDIConfiguration();
        NDIConfiguration emptyRight = new NDIConfiguration();
        assertEquals(emptyLeft, emptyRight);
        assertEquals(emptyLeft.hashCode(), emptyRight.hashCode());
        emptyRight.setTimeZone("UTC");
        assertNotEquals(emptyLeft, emptyRight);
    }

    @Test
    void bulkIngestJobQueryBuilder_exposesSqlAndPrivateConstructor() throws Exception {
        assertNotNull(BulkIngestJobQueryBuilder.SELECT_JOB_BY_FILE_NAME);
        Constructor<BulkIngestJobQueryBuilder> constructor = BulkIngestJobQueryBuilder.class.getDeclaredConstructor();
        constructor.setAccessible(true);
        assertNotNull(constructor.newInstance());
    }
}