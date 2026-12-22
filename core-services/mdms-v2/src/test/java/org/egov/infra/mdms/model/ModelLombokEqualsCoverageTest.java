package org.egov.infra.mdms.model;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import net.minidev.json.JSONArray;
import org.egov.common.contract.models.AuditDetails;
import org.egov.common.contract.request.RequestInfo;
import org.egov.common.contract.response.ResponseInfo;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

import static org.assertj.core.api.Assertions.assertThat;

/** Drives Lombok equals/hashCode branches via per-field inequality checks. */
class ModelLombokEqualsCoverageTest {

    private static final ObjectMapper MAPPER = new ObjectMapper();
    private static final JsonNode SHARED_MDMS_DATA;
    private static final AuditDetails SHARED_AUDIT;

    static {
        try {
            SHARED_MDMS_DATA = MAPPER.readTree("{\"a\":1}");
        } catch (Exception exception) {
            throw new ExceptionInInitializerError(exception);
        }
        SHARED_AUDIT = AuditDetails.builder()
                .createdBy("c")
                .createdTime(1L)
                .lastModifiedBy("m")
                .lastModifiedTime(2L)
                .build();
    }

    @Test
    void lombokDataClasses_exerciseEqualsBranches() throws Exception {
        exercise(Config.class, () -> Config.builder().tenantId("pg").configType("FORM").id("1").build());
        exercise(ConfigCriteria.class, () -> ConfigCriteria.builder().tenantId("pg").configType("FORM").build());
        exercise(ConfigStaging.class, () -> ConfigStaging.builder().tenantId("pg").id("1").build());
        exercise(ConfigStagingRequest.class, ConfigStagingRequest::new);
        exercise(ConfigWorkflowRequest.class, ConfigWorkflowRequest::new);
        exercise(Mdms.class, this::sampleMdms);
        exercise(MdmsRequest.class, MdmsRequest::new);
        exercise(MdmsResponse.class, MdmsResponse::new);
        exercise(MdmsResponseV2.class, MdmsResponseV2::new);
        exercise(MdmsCriteria.class, () -> MdmsCriteria.builder().tenantId("pg").build());
        exercise(MdmsCriteriaV2.class, () -> MdmsCriteriaV2.builder().tenantId("pg").build());
        exercise(MdmsCriteriaReq.class, () -> MdmsCriteriaReq.builder().build());
        exercise(MdmsCriteriaReqV2.class, () -> MdmsCriteriaReqV2.builder().build());
        exercise(MdmsDataRedisWrapper.class, MdmsDataRedisWrapper::new);
        exercise(SchemaDefinition.class, () -> SchemaDefinition.builder().tenantId("pg").code("c").build());
        exercise(SchemaDefinitionRequest.class, SchemaDefinitionRequest::new);
        exercise(SchemaDefinitionResponse.class, SchemaDefinitionResponse::new);
        exercise(SchemaDefCriteria.class, () -> SchemaDefCriteria.builder().tenantId("pg").build());
        exercise(SchemaDefSearchRequest.class, SchemaDefSearchRequest::new);
        exercise(SchemaDeleteRequest.class, () -> SchemaDeleteRequest.builder().tenantId("pg").code("c").build());
        exercise(MasterDetail.class, MasterDetail::new);
        exercise(ModuleDetail.class, ModuleDetail::new);
        exercise(WorkflowRequest.class, WorkflowRequest::new);
        exercise(WorkflowProcessInstance.class, WorkflowProcessInstance::new);
    }

    @Test
    void classesWithoutLombokEquals_stillInvokeObjectEquals() {
        ConfigResponse response = ConfigResponse.builder().statusMessage("ok").build();
        assertThat(response.equals(response)).isTrue();
        assertThat(response.equals(null)).isFalse();
        assertThat(response.getStatusMessage()).isEqualTo("ok");

        MdmsTenantMasterCriteria criteria = MdmsTenantMasterCriteria.builder()
                .tenantId("pg")
                .schemaCode("s")
                .build();
        assertThat(criteria.getTenantId()).isEqualTo("pg");
        assertThat(criteria.toString()).contains("pg");
    }

    private Mdms sampleMdms() {
        Mdms mdms = new Mdms();
        mdms.setId("1");
        mdms.setTenantId("pg");
        mdms.setSchemaCode("s");
        mdms.setData(SHARED_MDMS_DATA);
        mdms.setUniqueIdentifier("uid");
        mdms.setIsActive(true);
        mdms.setAuditDetails(SHARED_AUDIT);
        return mdms;
    }

    private static <T> void exercise(Class<T> type, Supplier<T> factory) throws Exception {
        T left = factory.get();
        T right = factory.get();
        assertThat(left).isEqualTo(right);
        assertThat(left.hashCode()).isEqualTo(right.hashCode());
        assertThat(left).isNotEqualTo(null);
        assertThat(left).isNotEqualTo("other-type");

        for (Field field : type.getDeclaredFields()) {
            if (field.isSynthetic()
                    || Modifier.isStatic(field.getModifiers())
                    || Modifier.isTransient(field.getModifiers())) {
                continue;
            }
            Object replacement = replacementValue(field.getType(), readField(field, left));
            if (replacement == Skip.SKIP) {
                continue;
            }
            T mutated = factory.get();
            field.setAccessible(true);
            field.set(mutated, replacement);
            assertThat(left).isNotEqualTo(mutated);

            Object current = readField(field, left);
            if (current != null) {
                T nullField = factory.get();
                field.set(nullField, null);
                assertThat(left).isNotEqualTo(nullField);
            }
        }
        T allNull = factory.get();
        for (Field field : type.getDeclaredFields()) {
            if (field.isSynthetic()
                    || Modifier.isStatic(field.getModifiers())
                    || Modifier.isTransient(field.getModifiers())) {
                continue;
            }
            field.setAccessible(true);
            field.set(allNull, null);
        }
        T allNullAgain = factory.get();
        for (Field field : type.getDeclaredFields()) {
            if (field.isSynthetic()
                    || Modifier.isStatic(field.getModifiers())
                    || Modifier.isTransient(field.getModifiers())) {
                continue;
            }
            field.setAccessible(true);
            field.set(allNullAgain, null);
        }
        assertThat(allNull).isEqualTo(allNullAgain);
        assertThat(allNull.hashCode()).isEqualTo(allNullAgain.hashCode());
    }

    private static Object readField(Field field, Object target) throws IllegalAccessException {
        field.setAccessible(true);
        return field.get(target);
    }

    private static Object replacementValue(Class<?> type, Object current) throws Exception {
        if (type == String.class) {
            return "x".equals(current) ? "y" : "x";
        }
        if (type == Boolean.class || type == boolean.class) {
            return Boolean.TRUE.equals(current) ? Boolean.FALSE : Boolean.TRUE;
        }
        if (type == Integer.class || type == int.class) {
            return Integer.valueOf(1).equals(current) ? 2 : 1;
        }
        if (type == Long.class || type == long.class) {
            return Long.valueOf(1L).equals(current) ? 2L : 1L;
        }
        if (type == JsonNode.class) {
            return MAPPER.readTree("{\"b\":2}");
        }
        if (Map.class.isAssignableFrom(type)) {
            return new HashMap<>(Map.of("k", "v"));
        }
        if (List.class.isAssignableFrom(type)) {
            return List.of("v");
        }
        if (type == JSONArray.class) {
            JSONArray array = new JSONArray();
            array.add(1);
            return array;
        }
        if (type == RequestInfo.class || type == ResponseInfo.class || type == AuditDetails.class) {
            return type.getDeclaredConstructor().newInstance();
        }
        if (type.isEnum()) {
            Object[] constants = type.getEnumConstants();
            return constants.length > 1 ? constants[1] : constants[0];
        }
        if (type.getName().startsWith("org.egov.infra.mdms.model")) {
            try {
                return type.getDeclaredConstructor().newInstance();
            } catch (Exception ignored) {
                return Skip.SKIP;
            }
        }
        return Skip.SKIP;
    }

    private enum Skip {
        SKIP
    }
}