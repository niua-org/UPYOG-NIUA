package org.egov.nationaldashboardingest.validators;

import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.apache.commons.lang3.math.NumberUtils;
import org.egov.common.contract.request.RequestInfo;
import org.egov.mdms.model.MasterDetail;
import org.egov.mdms.model.MdmsCriteria;
import org.egov.mdms.model.MdmsCriteriaReq;
import org.egov.mdms.model.ModuleDetail;
import org.egov.nationaldashboardingest.config.ApplicationProperties;
import org.egov.nationaldashboardingest.repository.ElasticSearchRepository;
import org.egov.nationaldashboardingest.repository.IngestDataRepository;
import org.egov.nationaldashboardingest.utils.IngestConstants;
import org.egov.nationaldashboardingest.utils.JsonProcessorUtil;
import org.egov.nationaldashboardingest.web.models.AckEntity;
import org.egov.nationaldashboardingest.web.models.Data;
import org.egov.nationaldashboardingest.web.models.IngestAckData;
import org.egov.nationaldashboardingest.web.models.IngestRequest;
import org.egov.nationaldashboardingest.web.models.MasterData;
import org.egov.nationaldashboardingest.web.models.MasterDataRequest;
import org.egov.tracer.model.CustomException;
import org.egov.tracer.model.ServiceCallException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestTemplate;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.JsonNodeType;
import com.jayway.jsonpath.JsonPath;

import lombok.extern.slf4j.Slf4j;

@Slf4j
@Component
public class IngestValidator {

    private static final Pattern SPECIAL_CHARACTERS_PATTERN =
            Pattern.compile("[^a-z0-9._()/&:,\\- ]", Pattern.CASE_INSENSITIVE);

    private static final DateTimeFormatter INGEST_DATE_FORMATTER = DateTimeFormatter.ofPattern("dd-MM-yyyy");

    private static final String FIELD_GROUP_BY = "groupBy";
    private static final String FIELD_BUCKETS = "buckets";
    private static final String FIELD_VALUE = "value";
    private static final String MDMS_MODULE_TENANT = "tenant";
    private static final String MDMS_MODULE_COMMON_MASTERS = "common-masters";
    private static final String MDMS_TENANT_ID = "pg";
    private static final String MDMS_ACTIVE_FILTER = "[?(@.active==true)]";
    private static final String LOG_URI_PREFIX = "URI: ";
    private static final String LOG_ERROR_PREFIX = "the error is : ";
    private static final String LOG_EXCEPTION_FETCH = "Exception while fetching from searcher: ";
    private static final String ES_QUERY_AND = " AND ";
    private static final String TYPE_ARRAY_DELIMITER = "::";
    private static final String NEWLINE = "\n";
    private static final String COLON = ":";

    public static final String MDMS_NATIONALTENANTS_PATH = "$.MdmsRes.tenant.nationalInfo";
    public static final String MDMS_PROPERTYTYPE_PATH = "$.MdmsRes.tenant.propertyType";
    public static final String MDMS_PAYMENTCHANNEL_PATH = "$.MdmsRes.common-masters.PaymentChannel";
    public static final String MDMS_NATIONALTENANTUSER_PATH = "$.MdmsRes.tenant.nationalInfoUser";

    private final ApplicationProperties applicationProperties;
    private final ObjectMapper objectMapper;
    private final JsonProcessorUtil jsonProcessorUtil;
    private final ElasticSearchRepository repository;
    private final IngestDataRepository dataRepository;
    private final String mdmsHost;
    private final String mdmsEndpoint;
    private final RestTemplate restTemplate;

    public IngestValidator(
            ApplicationProperties applicationProperties,
            ObjectMapper objectMapper,
            JsonProcessorUtil jsonProcessorUtil,
            ElasticSearchRepository repository,
            IngestDataRepository dataRepository,
            RestTemplate restTemplate,
            @Value("${egov.mdms.host}") String mdmsHost,
            @Value("${egov.mdms.search.endpoint}") String mdmsEndpoint) {
        this.applicationProperties = applicationProperties;
        this.objectMapper = objectMapper;
        this.jsonProcessorUtil = jsonProcessorUtil;
        this.repository = repository;
        this.dataRepository = dataRepository;
        this.restTemplate = restTemplate;
        this.mdmsHost = mdmsHost;
        this.mdmsEndpoint = mdmsEndpoint;
    }

    public void verifyCrossStateRequest(Data data, RequestInfo requestInfo) {
        String uuid = requestInfo.getUserInfo().getUuid();

        Map<String, String> userUUID = applicationProperties.getNationalDashboardUser();
        if (!userUUID.get("SUPERUUID").equalsIgnoreCase(uuid) && !userUUID.get(data.getState()).contains(uuid)) {
            throw new CustomException("EG_CROSS_STATE_DATA_INGEST", "Employee of one state cannot insert data of another State!!");
        }
    }

    public void verifyCrossStateMasterDataRequest(MasterDataRequest masterDataRequest) {
        String employeeUlb = masterDataRequest.getRequestInfo().getUserInfo().getTenantId();
        String ulbPresentInRequest = masterDataRequest.getMasterData().getUlb();
        Set<String> roles = new HashSet<>();
        masterDataRequest.getRequestInfo().getUserInfo().getRoles()
                .forEach(role -> roles.add(role.getCode()));
        if (roles.contains(applicationProperties.getAdaptorIngestSystemRole())) {
            return;
        }
        if (ulbPresentInRequest.contains(".")) {
            if (!employeeUlb.equals(ulbPresentInRequest)) {
                throw new CustomException("EG_MASTER_DATA_INGEST_ERR",
                        "Employee of ulb: " + employeeUlb + " cannot insert data for ulb: " + ulbPresentInRequest);
            }
        } else if (!employeeUlb.contains(ulbPresentInRequest.toLowerCase())) {
            throw new CustomException("EG_MASTER_DATA_INGEST_ERR",
                    "Employee of ulb: " + employeeUlb + " cannot insert data for ulb: " + ulbPresentInRequest);
        }
    }

    public void verifyDataStructure(Data ingestData) {
        validateDateFormat(ingestData.getDate());
        validateStringNotNumeric(ingestData.getUlb());
        validateStringNotNumeric(ingestData.getWard());
        validateStringNotNumeric(ingestData.getRegion());
        validateStringNotNumeric(ingestData.getState());

        normalizeWardAndState(ingestData);

        Set<String> configuredFieldsForModule = getConfiguredModuleFields(ingestData.getModule());

        try {
            JsonNode metricsData = readMetricsNode(ingestData);
            List<String> keyNames = new ArrayList<>();
            jsonProcessorUtil.enrichKeyNamesInList(metricsData, keyNames);

            Map<String, JsonNodeType> keyVsTypeMap = buildKeyTypeMap(metricsData, keyNames, configuredFieldsForModule,
                    ingestData.getModule());
            validateMetricTypesForModule(ingestData.getModule(), metricsData, keyVsTypeMap);
        } catch (JsonProcessingException e) {
            throw new CustomException("EG_PAYLOAD_READ_ERR", "Error occured while processing ingest data");
        }
    }

    private void normalizeWardAndState(Data ingestData) {
        if (ingestData.getWard().contains(COLON)) {
            ingestData.setWard(ingestData.getWard().replace(COLON, " "));
        }
        ingestData.setState(toCamelCase(ingestData.getState()));
    }

    private Set<String> getConfiguredModuleFields(String module) {
        if (!applicationProperties.getModuleFieldsMapping().containsKey(module)) {
            throw new CustomException("EG_DS_VALIDATE_ERR",
                    "Field mapping has not been configured for module code: " + module);
        }
        return applicationProperties.getModuleFieldsMapping().get(module).keySet();
    }

    private JsonNode readMetricsNode(Data ingestData) throws JsonProcessingException {
        String seedData = objectMapper.writeValueAsString(ingestData);
        JsonNode incomingData = objectMapper.readValue(seedData, JsonNode.class);
        return incomingData.get(IngestConstants.METRICS);
    }

    private Map<String, JsonNodeType> buildKeyTypeMap(JsonNode metricsData, List<String> keyNames,
            Set<String> configuredFieldsForModule, String module) {
        Map<String, JsonNodeType> keyVsTypeMap = new HashMap<>();
        for (String inputKeyName : keyNames) {
            keyVsTypeMap.put(inputKeyName, metricsData.get(inputKeyName).getNodeType());
            if (!configuredFieldsForModule.contains(inputKeyName)) {
                throw new CustomException("EG_DS_VALIDATE_ERR",
                        "The metric: " + inputKeyName + " was not configured in field mapping for module: " + module);
            }
        }
        return keyVsTypeMap;
    }

    private void validateMetricTypesForModule(String module, JsonNode metricsData,
            Map<String, JsonNodeType> keyVsTypeMap) {
        Map<String, String> moduleFieldMapping = applicationProperties.getModuleFieldsMapping().get(module);
        keyVsTypeMap.forEach((key, type) -> {
            String fieldConfig = moduleFieldMapping.get(key);
            if (fieldConfig.contains(TYPE_ARRAY_DELIMITER)) {
                validateArrayMetricField(module, metricsData, key, type, fieldConfig);
            } else if (!type.toString().equalsIgnoreCase(fieldConfig)) {
                throw new CustomException("EG_DS_VALIDATE_ERR",
                        "The type of data input does not match with the type of data provided in configuration for key: "
                                + key);
            }
        });
    }

    private void validateArrayMetricField(String module, JsonNode metricsData, String key, JsonNodeType type,
            String fieldConfig) {
        String valueType = fieldConfig.split(TYPE_ARRAY_DELIMITER)[1];
        if (!(metricsData.get(key) instanceof ArrayNode)) {
            throw new CustomException("EG_DS_VALIDATE_ERR",
                    "Key: " + key + " is configured as type array but received value of type: " + type);
        }
        for (JsonNode childNode : metricsData.get(key)) {
            validateGroupByField(module, childNode);
            validateBucketValues(childNode, key, valueType);
        }
    }

    private void validateGroupByField(String module, JsonNode childNode) {
        String inputGroupByField = childNode.get(FIELD_GROUP_BY).asText();
        if (!applicationProperties.getModuleAllowedGroupByFieldsMapping().containsKey(module)) {
            throw new CustomException("EG_DS_VALIDATE_ERR",
                    "Allowed groupBy fields mapping are mandatory for array type fields. It has not been configured for module: "
                            + module);
        }
        if (!applicationProperties.getModuleAllowedGroupByFieldsMapping().get(module).contains(inputGroupByField)) {
            throw new CustomException("EG_DS_VALIDATE_ERR",
                    "Group by field provided in input: " + inputGroupByField
                            + " is not configured for module: " + module
                            + ". Please note that the field name provided against groupBy metric in ingest payload should exactly match the field name provided in allowed fields configuration.");
        }
    }

    private void validateBucketValues(JsonNode childNode, String key, String valueType) {
        for (JsonNode bucketNode : childNode.get(FIELD_BUCKETS)) {
            if (!bucketNode.get(FIELD_VALUE).getNodeType().toString().equalsIgnoreCase(valueType)) {
                throw new CustomException("EG_DS_VALIDATE_ERR",
                        "Children values of the array: " + key + " should only contain values of type: " + valueType);
            }
        }
    }

    private void validateStringNotNumeric(String s) {
        if (s.length() == 1 && (s.equals("-") || s.equals("."))) {
            throw new CustomException("EG_DS_ERR",
                    "Cannot have a string of length 1 containing separator( . OR - ) as ingest input.");
        }

        boolean hasNewLine = s.contains(NEWLINE);
        StringBuilder temp = new StringBuilder(s);
        String normalized = hasNewLine ? s.replace(NEWLINE, "") : s;
        Matcher matcher = SPECIAL_CHARACTERS_PATTERN.matcher(normalized);
        String restored = temp.toString();
        if (matcher.find()) {
            throw new CustomException("EG_DS_ERR", "Special characters are not allowed in input.");
        }

        if (NumberUtils.isParsable(restored)) {
            throw new CustomException("EG_DS_ERR",
                    "Received numeric value: " + restored + ". Please provide String value strictly.");
        }
    }

    private void validateDateFormat(String date) {
        if (!isValidSystemDefinedDateFormat(date)) {
            throw new CustomException("EG_DS_ERR", "Date should be strictly in dd-MM-yyyy format.");
        }
        try {
            LocalDate inpDate = LocalDate.parse(date, INGEST_DATE_FORMATTER);
            if (inpDate.isAfter(LocalDate.now(ZoneId.systemDefault()))) {
                throw new CustomException("EG_DS_ERR", "Future date values are not allowed.");
            }
        } catch (DateTimeParseException e) {
            throw new CustomException("EG_DS_ERR", "Date should be strictly in dd-MM-yyyy format.");
        }
    }

    private boolean isValidSystemDefinedDateFormat(String date) {
        if (!date.contains("-")) {
            return false;
        }
        String[] dateArr = date.split("-");
        if (dateArr.length != 3) {
            return false;
        }
        return dateArr[0].length() == 2 && dateArr[1].length() == 2 && dateArr[2].length() == 4;
    }

    public void verifyMasterDataStructure(MasterData masterData) {
        validateStringNotNumeric(masterData.getModule());
        validateStringNotNumeric(masterData.getRegion());
        validateStringNotNumeric(masterData.getState());
        validateStringNotNumeric(masterData.getUlb());
        validateFinancialYear(masterData.getFinancialYear());

        if (!applicationProperties.getModuleFieldsMapping().containsKey(masterData.getModule())) {
            throw new CustomException("EG_DS_VALIDATE_ERR",
                    "Master field mapping has not been configured for module code: " + masterData.getModule());
        }
        Set<String> configuredFieldsForModule = applicationProperties.getMasterModuleFieldsMapping()
                .get(masterData.getModule()).keySet();

        try {
            String seedData = objectMapper.writeValueAsString(masterData);
            JsonNode incomingData = objectMapper.readValue(seedData, JsonNode.class);
            List<String> keyNames = new ArrayList<>();
            JsonNode metricsData = incomingData.get(IngestConstants.METRICS);
            jsonProcessorUtil.enrichKeyNamesInList(metricsData, keyNames);

            Map<String, JsonNodeType> keyVsTypeMap = buildMasterKeyTypeMap(metricsData, keyNames,
                    configuredFieldsForModule, masterData.getModule());
            ensureAllMasterFieldsPresent(keyNames, configuredFieldsForModule, masterData.getModule());
            validateMasterMetricTypes(masterData.getModule(), metricsData, keyVsTypeMap);
        } catch (JsonProcessingException e) {
            throw new CustomException("EG_PAYLOAD_READ_ERR", "Error occured while processing ingest data");
        }
    }

    private Map<String, JsonNodeType> buildMasterKeyTypeMap(JsonNode metricsData, List<String> keyNames,
            Set<String> configuredFieldsForModule, String module) {
        Map<String, JsonNodeType> keyVsTypeMap = new HashMap<>();
        for (String inputKeyName : keyNames) {
            keyVsTypeMap.put(inputKeyName, metricsData.get(inputKeyName).getNodeType());
            if (!configuredFieldsForModule.contains(inputKeyName)) {
                throw new CustomException("EG_DS_VALIDATE_ERR",
                        "The metric: " + inputKeyName + " was not configured in master field mapping for module: "
                                + module);
            }
        }
        return keyVsTypeMap;
    }

    private void ensureAllMasterFieldsPresent(List<String> keyNames, Set<String> configuredFieldsForModule,
            String module) {
        if (keyNames.size() >= configuredFieldsForModule.size()) {
            return;
        }
        List<String> absentFields = new ArrayList<>();
        configuredFieldsForModule.forEach(field -> {
            if (!keyNames.contains(field)) {
                absentFields.add(field);
            }
        });
        throw new CustomException("EG_DS_VALIDATE_ERR",
                "Received less number of fields than the number of fields configured in master field mapping for module: "
                        + module + ". List of absent fields: " + absentFields);
    }

    private void validateMasterMetricTypes(String module, JsonNode metricsData, Map<String, JsonNodeType> keyVsTypeMap) {
        Map<String, String> masterFieldMapping = applicationProperties.getMasterModuleFieldsMapping().get(module);
        keyVsTypeMap.forEach((key, type) -> {
            String fieldConfig = masterFieldMapping.get(key);
            if (fieldConfig.contains(TYPE_ARRAY_DELIMITER)) {
                validateMasterArrayMetricField(metricsData, key, type, fieldConfig);
            } else if (!type.toString().equalsIgnoreCase(fieldConfig)) {
                throw new CustomException("EG_DS_VALIDATE_ERR",
                        "The type of data input does not match with the type of data provided in configuration for key: "
                                + key);
            }
        });
    }

    private void validateMasterArrayMetricField(JsonNode metricsData, String key, JsonNodeType type,
            String fieldConfig) {
        String valueType = fieldConfig.split(TYPE_ARRAY_DELIMITER)[1];
        if (!(metricsData.get(key) instanceof ArrayNode)) {
            throw new CustomException("EG_DS_VALIDATE_ERR",
                    "Key: " + key + " is configured as type array but received value of type: " + type);
        }
        for (JsonNode childNode : metricsData.get(key)) {
            for (JsonNode bucketNode : childNode.get(FIELD_BUCKETS)) {
                if (!bucketNode.get(FIELD_VALUE).getNodeType().toString().equalsIgnoreCase(valueType)) {
                    throw new CustomException("EG_DS_VALIDATE_ERR",
                            "Children values of the array: " + key + " should only contain values of type: " + valueType);
                }
            }
        }
    }

    private void validateFinancialYear(String financialYear) {
        if (!financialYear.contains("-")) {
            throw new CustomException("EG_MASTER_DATA_VALIDATE_ERR",
                    "Financial year is not given in correct format. Correct format is YYYY-YY");
        }
        String fromYear = financialYear.split("-")[0];
        String toYear = financialYear.split("-")[1];
        if (!NumberUtils.isParsable(fromYear) || !NumberUtils.isParsable(toYear)) {
            throw new CustomException("EG_MASTER_DATA_VALIDATE_ERR", "Financial year is not given in proper format.");
        }
    }

    public Boolean verifyTenant(RequestInfo requestInfo, List<Data> ingestData) {
        int validCounts = 0;
        String mdmsUrl = mdmsHost + mdmsEndpoint;
        List<Map<String, String>> jsonOutput = fetchNationalTenantsFromMdms(requestInfo, mdmsUrl);

        for (Data data : ingestData) {
            String tenant = data.getUlb();
            data.setState(toCamelCase(data.getState()));
            String state = data.getState();
            if (isTenantMatchingMigratedList(tenant, state, jsonOutput)) {
                validCounts++;
            }
        }
        return validCounts == ingestData.size();
    }

    private List<Map<String, String>> fetchNationalTenantsFromMdms(RequestInfo requestInfo, String mdmsUrl) {
        MasterDetail mstrDetail = MasterDetail.builder().name("nationalInfo").filter(MDMS_ACTIVE_FILTER).build();
        ModuleDetail moduleDetail = ModuleDetail.builder().moduleName(MDMS_MODULE_TENANT)
                .masterDetails(Arrays.asList(mstrDetail)).build();
        MdmsCriteria mdmsCriteria = MdmsCriteria.builder().moduleDetails(Arrays.asList(moduleDetail))
                .tenantId(MDMS_TENANT_ID).build();
        MdmsCriteriaReq mdmsConfig = MdmsCriteriaReq.builder().requestInfo(requestInfo).mdmsCriteria(mdmsCriteria)
                .build();
        return postMdmsAndExtractList(mdmsUrl, mdmsConfig, MDMS_NATIONALTENANTS_PATH);
    }

    private boolean isTenantMatchingMigratedList(String tenant, String state, List<Map<String, String>> jsonOutput) {
        for (Map<String, String> migratedTenants : jsonOutput) {
            if (tenant.equals(migratedTenants.get("code")) && state.equals(migratedTenants.get("stateName"))) {
                return true;
            }
        }
        return false;
    }

    public Boolean verifyUsage(Data ingestData, Set<String> usageList) {
        Set<String> usageCategory = new HashSet<>();
        HashMap<String, Object> map = ingestData.getMetrics();
        List<String> keyToFetch = resolveUsageKeysForModule(ingestData.getModule());
        boolean isUsageCategoryInvalid = keyToFetch.isEmpty();

        if (!keyToFetch.isEmpty()) {
            collectUsageCategories(map, keyToFetch, usageCategory);
            isUsageCategoryInvalid = allUsagesValid(usageCategory, usageList);
        }
        return isUsageCategoryInvalid;
    }

    private List<String> resolveUsageKeysForModule(String module) {
        log.info("Processing usage type for module: {}", module);
        Set<String> validModules = new HashSet<>(Arrays.asList("COMMON", "PGR", "TL", "OBPS", "MCOLLECT", "SV",
                "FINANCE", "PTR", "EWASTE", "ECHALLAN", "ADV", "CHB"));
        if (module != null && validModules.contains(module)) {
            return Collections.emptyList();
        }
        if (module != null && module.equals("PT")) {
            return applicationProperties.getNationalDashboardUsageTypePT();
        }
        if (module != null && module.equals("WS")) {
            return applicationProperties.getNationalDashboardUsageTypeWS();
        }
        if (module != null && module.equals("FIRENOC")) {
            return applicationProperties.getNationalDashboardUsageTypeNOC();
        }
        if (module != null && module.equals("FSM")) {
            return applicationProperties.getNationalDashboardUsageTypeFSM();
        }
        return Collections.emptyList();
    }

    @SuppressWarnings("unchecked")
    private void collectUsageCategories(HashMap<String, Object> map, List<String> keyToFetch, Set<String> usageCategory) {
        for (String key : keyToFetch) {
            List<HashMap<String, Object>> values = (List<HashMap<String, Object>>) map.get(key);
            if (values == null) {
                continue;
            }
            for (HashMap<String, Object> entry : values) {
                Object groupBy = entry.get(FIELD_GROUP_BY);
                if (!"usageCategory".equals(groupBy) && !"usageType".equals(groupBy)) {
                    continue;
                }
                List<HashMap<String, String>> buckets = (List<HashMap<String, String>>) entry.get(FIELD_BUCKETS);
                for (HashMap<String, String> bucket : buckets) {
                    usageCategory.add(toCamelCase(bucket.get("name")));
                }
            }
        }
    }

    private boolean allUsagesValid(Set<String> usageCategory, Set<String> usageList) {
        if (usageCategory.isEmpty()) {
            return false;
        }
        for (String uc : usageCategory) {
            if (!usageList.contains(uc)) {
                return false;
            }
        }
        return true;
    }

    public Boolean verifyPayment(Data ingestData, Set<String> paymentChannelList) {
        Set<String> paymentChannel = new HashSet<>();
        HashMap<String, Object> map = ingestData.getMetrics();
        String module = ingestData.getModule();
        log.info("Processing payment channel for module: {}", module);

        List<String> keyToFetch = resolvePaymentKeysForModule(module);
        boolean isPaymentChannelInvalid = keyToFetch.isEmpty();

        if (!keyToFetch.isEmpty()) {
            collectPaymentChannels(map, keyToFetch, paymentChannel);
            isPaymentChannelInvalid = allPaymentChannelsValid(paymentChannel, paymentChannelList);
        }
        return isPaymentChannelInvalid;
    }

    private List<String> resolvePaymentKeysForModule(String module) {
        if (module == null) {
            return Collections.emptyList();
        }
        Set<String> moduleWithoutPayment = new HashSet<>(Arrays.asList("COMMON", "PGR", "EWASTE"));
        Set<String> moduleWithPayment = new HashSet<>(Arrays.asList("PT", "FIRENOC", "TL", "FSM", "WS", "OBPS", "SV",
                "FINANCE", "PTR", "ECHALLAN", "ADV", "CHB"));
        if (moduleWithoutPayment.contains(module)) {
            return Collections.emptyList();
        }
        if (moduleWithPayment.contains(module)) {
            return applicationProperties.getNationalDashboardpaymentChannel();
        }
        if (module.equals("MCOLLECT")) {
            return applicationProperties.getNationalDashboardpaymentChannelMISC();
        }
        return Collections.emptyList();
    }

    @SuppressWarnings("unchecked")
    private void collectPaymentChannels(HashMap<String, Object> map, List<String> keyToFetch,
            Set<String> paymentChannel) {
        for (String key : keyToFetch) {
            List<HashMap<String, Object>> values = (List<HashMap<String, Object>>) map.get(key);
            if (values == null) {
                continue;
            }
            for (HashMap<String, Object> entry : values) {
                Object groupBy = entry.get(FIELD_GROUP_BY);
                if (!"paymentChannelType".equals(groupBy) && !"paymentMode".equals(groupBy)) {
                    continue;
                }
                List<HashMap<String, String>> buckets = (List<HashMap<String, String>>) entry.get(FIELD_BUCKETS);
                for (HashMap<String, String> bucket : buckets) {
                    paymentChannel.add(toCamelCase(bucket.get("name")));
                }
            }
        }
    }

    private boolean allPaymentChannelsValid(Set<String> paymentChannel, Set<String> paymentChannelList) {
        if (paymentChannel.isEmpty()) {
            return false;
        }
        for (String pc : paymentChannel) {
            if (!paymentChannelList.contains(pc)) {
                return false;
            }
        }
        return true;
    }

    public Set<String> verifyPropertyType(RequestInfo requestInfo) {
        String mdmsUrl = mdmsHost + mdmsEndpoint;
        MasterDetail mstrDetail = MasterDetail.builder().name("propertyType").filter(MDMS_ACTIVE_FILTER).build();
        ModuleDetail moduleDetail = ModuleDetail.builder().moduleName(MDMS_MODULE_TENANT)
                .masterDetails(Arrays.asList(mstrDetail)).build();
        MdmsCriteria mdmsCriteria = MdmsCriteria.builder().moduleDetails(Arrays.asList(moduleDetail))
                .tenantId(MDMS_TENANT_ID).build();
        MdmsCriteriaReq mdmsConfig = MdmsCriteriaReq.builder().requestInfo(requestInfo).mdmsCriteria(mdmsCriteria)
                .build();
        List<Map<String, String>> jsonOutput = postMdmsAndExtractList(mdmsUrl, mdmsConfig, MDMS_PROPERTYTYPE_PATH);
        Set<String> usageList = new HashSet<>();
        for (Map<String, String> usageCat : jsonOutput) {
            usageList.add(usageCat.get("code"));
        }
        return usageList;
    }

    public Set<String> verifyPaymentChannel(RequestInfo requestInfo) {
        String mdmsUrl = mdmsHost + mdmsEndpoint;
        MasterDetail mstrDetail = MasterDetail.builder().name("PaymentChannel").filter(MDMS_ACTIVE_FILTER).build();
        ModuleDetail moduleDetail = ModuleDetail.builder().moduleName(MDMS_MODULE_COMMON_MASTERS)
                .masterDetails(Arrays.asList(mstrDetail)).build();
        MdmsCriteria mdmsCriteria = MdmsCriteria.builder().moduleDetails(Arrays.asList(moduleDetail))
                .tenantId(MDMS_TENANT_ID).build();
        MdmsCriteriaReq mdmsConfig = MdmsCriteriaReq.builder().requestInfo(requestInfo).mdmsCriteria(mdmsCriteria)
                .build();
        List<Map<String, String>> jsonOutput = postMdmsAndExtractList(mdmsUrl, mdmsConfig, MDMS_PAYMENTCHANNEL_PATH);
        Set<String> paymentChannelList = new HashSet<>();
        for (Map<String, String> paymentType : jsonOutput) {
            paymentChannelList.add(paymentType.get("code"));
        }
        return paymentChannelList;
    }

    private List<Map<String, String>> postMdmsAndExtractList(String mdmsUrl, MdmsCriteriaReq mdmsConfig,
            String jsonPath) {
        log.info(LOG_URI_PREFIX + mdmsUrl);
        try {
            log.info(objectMapper.writeValueAsString(mdmsConfig));
            Object response = restTemplate.postForObject(mdmsUrl, mdmsConfig, Map.class);
            return JsonPath.read(response, jsonPath);
        } catch (ResourceAccessException e) {
            Map<String, String> map = new HashMap<>();
            map.put(null, e.getMessage());
            throw new CustomException(map);
        } catch (HttpClientErrorException e) {
            log.info(LOG_ERROR_PREFIX + e.getResponseBodyAsString());
            throw new ServiceCallException(e.getResponseBodyAsString());
        } catch (Exception e) {
            log.error(LOG_EXCEPTION_FETCH, e);
            return Collections.emptyList();
        }
    }

    public IngestAckData verifyIfDataAlreadyIngested(List<Data> ingestData) {
        List<String> keyDataToSearch = new ArrayList<>();
        Set<String> uniquenessHash = new HashSet<>();
        IngestAckData hashedData = new IngestAckData();
        List<AckEntity> ackEntityList = new ArrayList<>();

        ingestData.forEach(data -> {
            if (data.getWard().contains(COLON)) {
                data.setWard(data.getWard().replace(COLON, " "));
            }
            StringBuilder currKeyData = new StringBuilder();
            currKeyData.append(data.getDate()).append(COLON).append(data.getModule()).append(COLON)
                    .append(data.getWard()).append(COLON).append(data.getUlb()).append(COLON).append(data.getRegion())
                    .append(COLON).append(data.getState());
            log.info("Current key data: " + currKeyData);
            if (uniquenessHash.contains(currKeyData.toString())) {
                throw new CustomException("EG_DS_SAME_RECORD_ERR", "Duplicate data found in the payload");
            }

            uniquenessHash.add(currKeyData.toString());
            keyDataToSearch.add(currKeyData.toString());
            ackEntityList.add(AckEntity.builder().datakey(currKeyData.toString()).uuid(UUID.randomUUID().toString())
                    .build());
        });
        Boolean isRecordPresent = dataRepository.findIfRecordExists(keyDataToSearch);
        if (Boolean.TRUE.equals(isRecordPresent)) {
            throw new CustomException("EG_DS_RECORD_ALREADY_INGESTED_ERR",
                    "Records for the given date and area details have already been ingested. No new data will be ingested.");
        }
        hashedData.setAckEntities(ackEntityList);

        return hashedData;
    }

    public void verifyIfMasterDataAlreadyIngested(MasterData masterData) {
        StringBuilder uri = new StringBuilder(applicationProperties.getElasticSearchHost() + "/");
        uri.append(applicationProperties.getMasterDataIndex());
        uri.append("/_search");
        uri.append("?q=financialYear").append(COLON).append(masterData.getFinancialYear()).append(ES_QUERY_AND)
                .append("module").append(COLON).append(masterData.getModule()).append(ES_QUERY_AND).append("region")
                .append(COLON).append(masterData.getRegion()).append(ES_QUERY_AND).append("state").append(COLON)
                .append(masterData.getState());
        log.info(uri.toString());
        Integer numOfRecordsFound = repository.findIfRecordAlreadyExists(uri);
        if (numOfRecordsFound > 0) {
            throw new CustomException("EG_IDX_ERR",
                    "Records for the given financial year and module for the given state and area details have already been ingested, input data will not be ingested.");
        }
    }

    public void validateMaxDataListSize(IngestRequest ingestRequest) {
        if (ingestRequest.getIngestData().size() > applicationProperties.getMaxDataListSize()) {
            throw new CustomException("EG_DS_INGEST_ERR",
                    "Ingest service supports bulk data ingest requests of max size: "
                            + applicationProperties.getMaxDataListSize());
        }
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

    public Map<String, Map<String, Object>> stateListMDMS(RequestInfo requestInfo) {
        String mdmsUrl = mdmsHost + mdmsEndpoint;

        MasterDetail mstrDetail = MasterDetail.builder().name("nationalInfoUser").filter(MDMS_ACTIVE_FILTER).build();
        MasterDetail mstrDetail1 = MasterDetail.builder().name("nationalInfo").filter(MDMS_ACTIVE_FILTER).build();

        ModuleDetail moduleDetail = ModuleDetail.builder().moduleName(MDMS_MODULE_TENANT)
                .masterDetails(Arrays.asList(mstrDetail)).build();
        MdmsCriteria mdmsCriteria = MdmsCriteria.builder().moduleDetails(Arrays.asList(moduleDetail))
                .tenantId(MDMS_TENANT_ID).build();
        MdmsCriteriaReq mdmsConfig = MdmsCriteriaReq.builder().requestInfo(requestInfo).mdmsCriteria(mdmsCriteria)
                .build();
        List<Map<String, String>> nationalinfouser = postMdmsAndExtractList(mdmsUrl, mdmsConfig,
                MDMS_NATIONALTENANTUSER_PATH);

        ModuleDetail moduleDetail1 = ModuleDetail.builder().moduleName(MDMS_MODULE_TENANT)
                .masterDetails(Arrays.asList(mstrDetail1)).build();
        MdmsCriteria mdmsCriteria1 = MdmsCriteria.builder().moduleDetails(Arrays.asList(moduleDetail1))
                .tenantId(MDMS_TENANT_ID).build();
        MdmsCriteriaReq mdmsConfig1 = MdmsCriteriaReq.builder().requestInfo(requestInfo).mdmsCriteria(mdmsCriteria1)
                .build();
        List<Map<String, String>> nationalinfo = postMdmsAndExtractList(mdmsUrl, mdmsConfig1, MDMS_NATIONALTENANTS_PATH);

        Map<String, Map<String, Object>> stateEmailMap = new HashMap<>();

        for (Map<String, String> state : nationalinfouser) {
            String stateCode = state.get("stateCode");
            String email = state.get("emailId");
            String nodalOfficer = state.get("NodalOfficerName");
            if (stateCode != null && email != null) {
                Map<String, Object> officerInfo = new HashMap<>();
                officerInfo.put("email", email);
                officerInfo.put("nodalOfficer", nodalOfficer);
                officerInfo.put("ULBs", new ArrayList<>());

                @SuppressWarnings("unchecked")
                List<String> ulbs = (List<String>) officerInfo.get("ULBs");
                for (Map<String, String> stateUlb : nationalinfo) {
                    String stateWithUlb = stateUlb.get("stateCode");
                    String ulb = stateUlb.get("code");
                    if (stateCode.equals(stateWithUlb) && ulb != null) {
                        ulbs.add(ulb);
                    }
                }
                stateEmailMap.put(stateCode, officerInfo);
            }
        }
        return stateEmailMap;
    }
}