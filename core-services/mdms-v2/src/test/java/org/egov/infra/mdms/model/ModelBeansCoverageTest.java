package org.egov.infra.mdms.model;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import net.minidev.json.JSONArray;
import org.egov.common.contract.models.AuditDetails;
import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/** Exercises Lombok-generated APIs on MDMS model types for JaCoCo. */
class ModelBeansCoverageTest {

    private final ObjectMapper objectMapper = new ObjectMapper();

    @Test
    void configCriteria_roundTrip() {
        ConfigCriteria criteria = ConfigCriteria.builder()
                .tenantId("pg")
                .configType("FORM")
                .environment("PROD")
                .themeType("LOGIN")
                .businessService("CONFIG")
                .module("MDMS")
                .status("DRAFT")
                .isActive(false)
                .offset(0)
                .limit(10)
                .build();
        assertThat(criteria.getTenantId()).isEqualTo("pg");
        criteria.setLimit(20);
        assertThat(criteria.toString()).contains("pg");
    }

    @Test
    void config_andRelatedRequests_roundTrip() throws Exception {
        Map<String, Object> configMap = Map.of("k", "v");
        Config config = Config.builder()
                .id("id")
                .tenantId("pg")
                .configType("FORM")
                .themeType("LOGIN")
                .themeName("n")
                .status("DRAFT")
                .workflowId("wf")
                .configData(configMap)
                .isActive(true)
                .createdBy("c")
                .createdTime(1L)
                .lastModifiedBy("m")
                .lastModifiedTime(2L)
                .environment("PROD")
                .businessService("CONFIG")
                .module("MDMS")
                .additionalDetails(configMap)
                .build();
        assertThat(config.getConfigData()).containsEntry("k", "v");

        ConfigStaging staging = ConfigStaging.builder().id("s").tenantId("pg").build();
        assertThat(staging.getId()).isEqualTo("s");

        ConfigStagingRequest stagingRequest = new ConfigStagingRequest();
        stagingRequest.setConfigStaging(staging);
        assertThat(stagingRequest.getConfigStaging()).isNotNull();

        ConfigWorkflowRequest workflowRequest = new ConfigWorkflowRequest();
        workflowRequest.setConfig(config);
        assertThat(workflowRequest.getConfig().getTenantId()).isEqualTo("pg");

        ConfigResponse response = ConfigResponse.builder().configs(List.of(config)).config(config).build();
        assertThat(response.getConfigs()).hasSize(1);
        assertThat(response.getConfig()).isEqualTo(config);

        String json = objectMapper.writeValueAsString(config);
        Config deserialized = objectMapper.readValue(json, Config.class);
        assertThat(deserialized.getConfigData()).containsKey("k");
    }

    @Test
    void mdmsRequests_andResponses_roundTrip() throws Exception {
        JsonNode data = objectMapper.readTree("{\"a\":1}");
        AuditDetails audit = AuditDetails.builder()
                .createdBy("c")
                .createdTime(1L)
                .lastModifiedBy("m")
                .lastModifiedTime(2L)
                .build();
        Mdms mdms = new Mdms();
        mdms.setId("1");
        mdms.setTenantId("pg");
        mdms.setUniqueIdentifier("u");
        mdms.setSchemaCode("s");
        mdms.setIsActive(true);
        mdms.setData(data);
        mdms.setAuditDetails(audit);

        MdmsRequest request = new MdmsRequest();
        request.setMdms(mdms);
        assertThat(request.getMdms().getTenantId()).isEqualTo("pg");

        Map<String, Map<String, JSONArray>> mdmsRes = Map.of("pg", Map.of("s", new JSONArray()));
        MdmsResponse response = MdmsResponse.builder().mdmsRes(mdmsRes).build();
        MdmsResponseV2 responseV2 = MdmsResponseV2.builder().mdms(List.of(mdms)).build();
        assertThat(response.getMdmsRes()).containsKey("pg");
        assertThat(responseV2.getMdms()).hasSize(1);

        MdmsCriteria criteria = MdmsCriteria.builder().tenantId("pg").build();
        MdmsCriteriaV2 criteriaV2 = MdmsCriteriaV2.builder().tenantId("pg").build();
        MdmsCriteriaReq req = MdmsCriteriaReq.builder().requestInfo(null).mdmsCriteria(criteria).build();
        MdmsCriteriaReqV2 reqV2 = MdmsCriteriaReqV2.builder().requestInfo(null).mdmsCriteria(criteriaV2).build();
        assertThat(req.getMdmsCriteria().getTenantId()).isEqualTo("pg");
        assertThat(reqV2.getMdmsCriteria().getTenantId()).isEqualTo("pg");

        MdmsTenantMasterCriteria tenantMaster = new MdmsTenantMasterCriteria();
        tenantMaster.setTenantId("pg");
        assertThat(tenantMaster.getTenantId()).isEqualTo("pg");

        MdmsDataRedisWrapper wrapper = MdmsDataRedisWrapper.builder()
                .tenantSchemaCode("pg.s")
                .schemaCodeData(new LinkedHashMap<>())
                .build();
        assertThat(wrapper.getSchemaCodeData()).isNotNull();
    }

    @Test
    void schemaModels_andWorkflow_roundTrip() throws Exception {
        JsonNode definition = objectMapper.readTree("{\"type\":\"object\"}");
        SchemaDefinition schema = SchemaDefinition.builder()
                .id("1")
                .tenantId("pg")
                .code("code")
                .description("d")
                .isActive(true)
                .definition(definition)
                .build();
        SchemaDefinitionRequest definitionRequest = new SchemaDefinitionRequest();
        definitionRequest.setSchemaDefinition(schema);
        SchemaDefinitionResponse definitionResponse = SchemaDefinitionResponse.builder()
                .schemaDefinitions(List.of(schema))
                .build();
        SchemaDefCriteria defCriteria = SchemaDefCriteria.builder().tenantId("pg").build();
        SchemaDefSearchRequest searchRequest = SchemaDefSearchRequest.builder()
                .requestInfo(null)
                .schemaDefCriteria(defCriteria)
                .build();
        SchemaDeleteRequest deleteRequest = SchemaDeleteRequest.builder()
                .tenantId("pg")
                .code("code")
                .operation("DELETE")
                .build();
        assertThat(searchRequest.getSchemaDefCriteria().getTenantId()).isEqualTo("pg");
        assertThat(definitionResponse.getSchemaDefinitions()).hasSize(1);
        assertThat(deleteRequest.getCode()).isEqualTo("code");

        MasterDetail master = MasterDetail.builder().name("m").filter("[*]").build();
        ModuleDetail module = ModuleDetail.builder().moduleName("mod").masterDetails(List.of(master)).build();
        assertThat(module.getMasterDetails()).hasSize(1);

        assertThat(Operation.CREATE).isNotNull();

        WorkflowProcessInstance process = new WorkflowProcessInstance();
        process.setBusinessId("biz");
        process.setTenantId("pg");
        process.setAction("APPROVE");
        WorkflowRequest workflowRequest = new WorkflowRequest();
        workflowRequest.setProcessInstances(List.of(process));
        assertThat(workflowRequest.getProcessInstances()).hasSize(1);
        assertThat(process.getBusinessId()).isEqualTo("biz");
    }

    @Test
    void jsonArray_helperType_usableInMaps() {
        JSONArray array = new JSONArray();
        array.add(Map.of("x", 1));
        Map<String, JSONArray> holder = Map.of("tenant", new JSONArray());
        assertThat(holder).containsKey("tenant");
        assertThat(array).hasSize(1);
    }
}