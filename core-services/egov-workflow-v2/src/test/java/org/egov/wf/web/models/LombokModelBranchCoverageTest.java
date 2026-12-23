package org.egov.wf.web.models;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;

import org.egov.common.contract.response.ResponseInfo;
import org.egov.wf.web.models.user.UserDetailResponse;
import org.egov.wf.web.models.user.UserSearchRequest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

/**
 * Covers {@code equals}/{@code hashCode} branches and helper methods on API models.
 */
class LombokModelBranchCoverageTest {

    private static final Map<Class<?>, List<String>> EQUALS_FIELDS = Map.ofEntries(
            Map.entry(Action.class, List.of("tenantId", "currentState", "action")),
            Map.entry(BusinessService.class, List.of("tenantId", "businessService")),
            Map.entry(Document.class, List.of("id")),
            Map.entry(ProcessInstance.class, List.of("id")),
            Map.entry(State.class, List.of("tenantId", "businessServiceId", "state")));

    static Stream<Class<?>> dataModelTypes() {
        return Stream.of(BusinessServiceRequest.class, BusinessServiceSearchCriteria.class, Escalation.class,
                EscalationSearchCriteria.class, DashboardProcessInstance.class,
                DashboardProcessInstanceResponse.class, ProcessInstanceSearchCriteria.class, ProcessStateAndAction.class,
                StatusCountRequest.class);
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("dataModelTypes")
    void dataModelEqualsBranches(Class<?> type) throws Exception {
        Object left = newInstance(type);
        Object right = newInstance(type);
        assertThat(left).isEqualTo(right);
        assertThat(left.hashCode()).isEqualTo(right.hashCode());
        for (var field : type.getDeclaredFields()) {
            if (field.isSynthetic() || java.lang.reflect.Modifier.isStatic(field.getModifiers())) {
                continue;
            }
            field.setAccessible(true);
            Object sample = sampleValue(field.getType());
            if (sample == null) {
                continue;
            }
            left = newInstance(type);
            right = newInstance(type);
            field.set(left, sample);
            assertThat(left).isNotEqualTo(right);
            field.set(right, sample);
            assertThat(left).isEqualTo(right);
        }
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("limitedEqualsTypes")
    void limitedEqualsModelBranches(Class<?> type, List<String> fields) throws Exception {
        for (String fieldName : fields) {
            var field = type.getDeclaredField(fieldName);
            field.setAccessible(true);
            Object sample = sampleValue(field.getType());
            Object left = newInstance(type);
            Object right = newInstance(type);
            field.set(left, sample);
            assertThat(left).isNotEqualTo(right);
            field.set(right, sample);
            assertThat(left).isEqualTo(right);
        }
    }

    static Stream<org.junit.jupiter.params.provider.Arguments> limitedEqualsTypes() {
        return EQUALS_FIELDS.entrySet().stream()
                .map(e -> org.junit.jupiter.params.provider.Arguments.of(e.getKey(), e.getValue()));
    }

    @Test
    void businessServiceResponseAddItem() {
        var response = BusinessServiceResponse.builder().businessServices(new ArrayList<>()).build();
        response.addBusinessServiceItem(BusinessService.builder().tenantId("t").businessService("BS").build());
        assertThat(response.getBusinessServices()).hasSize(1);
    }

    @Test
    void errorModelsExposeParamsHelper() {
        Error error = Error.builder().code("C").message("M").build();
        error.addParamsItem("p1");
        assertThat(error.getParams()).containsExactly("p1");
        ErrorRes errorRes = new ErrorRes();
        errorRes.addErrorsItem(error);
        assertThat(errorRes.getErrors()).containsExactly(error);
    }

    @Test
    void processInstanceSearchCriteriaCustomMethods() {
        var criteria = new ProcessInstanceSearchCriteria();
        assertThat(criteria.isNull()).isTrue();
        criteria.setBusinessIds(List.of("BIZ"));
        assertThat(criteria.isNull()).isFalse();
        criteria.setCreatedBy("uuid");
        assertThat(criteria.getCreatedByUUID()).isEqualTo("uuid");
    }

    private static Object newInstance(Class<?> type) throws Exception {
        if (Escalation.class.equals(type)) {
            return Escalation.builder().status("S").moduleName("M").action("A").businessService("BS").build();
        }
        if (EscalationSearchCriteria.class.equals(type)) {
            return EscalationSearchCriteria.builder().tenantId("t").status("S").businessService("BS").build();
        }
        if (BusinessServiceResponse.class.equals(type)) {
            return BusinessServiceResponse.builder()
                    .responseInfo(new ResponseInfo())
                    .businessServices(new ArrayList<>())
                    .build();
        }
        return type.getDeclaredConstructor().newInstance();
    }

    private static Object sampleValue(Class<?> fieldType) {
        if (fieldType == String.class) {
            return "sample";
        }
        if (fieldType == Boolean.class || fieldType == boolean.class) {
            return true;
        }
        if (fieldType == Integer.class || fieldType == int.class) {
            return 7;
        }
        if (fieldType == Long.class || fieldType == long.class) {
            return 8L;
        }
        if (List.class.isAssignableFrom(fieldType)) {
            return new ArrayList<>(List.of("x"));
        }
        if (Set.class.isAssignableFrom(fieldType)) {
            return Set.of("x");
        }
        if (ResponseInfo.class.equals(fieldType)) {
            return new ResponseInfo();
        }
        try {
            return fieldType.getDeclaredConstructor().newInstance();
        } catch (ReflectiveOperationException e) {
            return null;
        }
    }
}
