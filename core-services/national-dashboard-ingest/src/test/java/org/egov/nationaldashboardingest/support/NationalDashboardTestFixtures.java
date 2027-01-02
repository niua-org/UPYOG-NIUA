package org.egov.nationaldashboardingest.support;

import org.egov.common.contract.request.RequestInfo;
import org.egov.common.contract.request.Role;
import org.egov.common.contract.request.User;
import org.egov.nationaldashboardingest.config.ApplicationProperties;
import org.egov.nationaldashboardingest.web.models.Data;
import org.egov.nationaldashboardingest.web.models.MasterData;
import org.egov.nationaldashboardingest.web.models.MasterDataRequest;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public final class NationalDashboardTestFixtures {

    private NationalDashboardTestFixtures() {
    }

    public static ApplicationProperties minimalApplicationProperties() {
        ApplicationProperties props = new ApplicationProperties();
        Map<String, String> nationalUser = new HashMap<>();
        nationalUser.put("SUPERUUID", "super-uuid");
        nationalUser.put("Punjab", "state-uuid");
        props.setNationalDashboardUser(nationalUser);
        props.setAdaptorIngestSystemRole("NATIONAL_DASHBOARD_INGEST");
        props.setMaxDataListSize(10L);
        props.setElasticSearchHost("http://localhost:9200");
        props.setMasterDataIndex("master-data-index");
        props.setUserName("elastic");
        props.setPassword("secret");
        props.setIsLegacyVersionES(false);
        props.setMaxDataSizeKafka(2);
        props.setModuleIndexMapping(Map.of("PT", "pt-index", "COMMON", "common-index"));
        props.setNationalDashboardUsageTypePT(List.of("todaysCollection"));
        props.setNationalDashboardpaymentChannel(List.of("todaysCollection"));
        props.setNationalDashboardpaymentChannelMISC(List.of("todaysCollection"));

        Map<String, String> ptFields = new HashMap<>();
        ptFields.put("transactions", "number");
        ptFields.put("todaysCollection", "array::number");
        Map<String, Map<String, String>> moduleFields = new HashMap<>();
        moduleFields.put("PT", ptFields);
        props.setModuleFieldsMapping(moduleFields);

        Map<String, String> ptMasterFields = new HashMap<>();
        ptMasterFields.put("ulbName", "string");
        ptMasterFields.put("budgetProposedForMunicipalCorporation", "number");
        Map<String, Map<String, String>> masterFields = new HashMap<>();
        masterFields.put("PT", ptMasterFields);
        props.setMasterModuleFieldsMapping(masterFields);
        Map<String, List<String>> groupBy = new HashMap<>();
        groupBy.put("PT", List.of("paymentChannelType"));
        props.setModuleAllowedGroupByFieldsMapping(groupBy);

        props.setModuleIndexMapping(Map.of("PT", "pt-national-dashboard", "COMMON", "common-national-dashboard"));
        props.setEmailNotifTopic("email-topic");
        props.setBulkIngestTopic("bulk-topic");
        props.setKeyDataTopic("key-topic");
        return props;
    }

    public static RequestInfo requestInfo(String uuid, String tenantId) {
        User user = User.builder().uuid(uuid).tenantId(tenantId).roles(new ArrayList<>()).build();
        return RequestInfo.builder().apiId("api").ver("1.0").msgId("msg").userInfo(user).build();
    }

    public static Data sampleMetricData() {
        Map<String, Object> metrics = new HashMap<>();
        metrics.put("transactions", 5);
        List<Object> todaysCollection = new ArrayList<>();
        HashMap<String, Object> collectionEntry = new HashMap<>();
        collectionEntry.put("groupBy", "paymentChannelType");
        List<HashMap<String, Object>> buckets = new ArrayList<>();
        HashMap<String, Object> bucket = new HashMap<>();
        bucket.put("name", "DIGITAL");
        bucket.put("value", 100);
        buckets.add(bucket);
        collectionEntry.put("buckets", buckets);
        todaysCollection.add(collectionEntry);
        metrics.put("todaysCollection", todaysCollection);

        return Data.builder()
                .date("01-01-2024")
                .module("PT")
                .ward("Ward 1")
                .ulb("pb.amritsar")
                .region("North")
                .state("Punjab")
                .metrics(new HashMap<>(metrics))
                .build();
    }

    public static MasterDataRequest masterDataRequest() {
        MasterData masterData = MasterData.builder()
                .financialYear("2023-24")
                .module("PT")
                .region("North")
                .state("Punjab")
                .ulb("amritsar")
                .metrics(new HashMap<>(Map.of("ulbName", "Amritsar", "budgetProposedForMunicipalCorporation", 100)))
                .build();
        return MasterDataRequest.builder()
                .requestInfo(requestInfo("super-uuid", "pb.amritsar"))
                .masterData(masterData)
                .build();
    }

    public static Role adaptorRole() {
        Role role = new Role();
        role.setCode("NATIONAL_DASHBOARD_INGEST");
        return role;
    }
}