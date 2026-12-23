package org.egov.wf.web.models;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.stream.Stream;

import org.egov.wf.web.models.user.UserDetailResponse;
import org.egov.wf.web.models.user.UserSearchRequest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

/**
 * Smoke-instantiates API models and exercises custom behaviour where present.
 */
class WebModelsCoverageTest {

    static Stream<Class<?>> modelClasses() {
        return Stream.of(Action.class, AuditDetails.class, BusinessService.class, BusinessServiceRequest.class,
                BusinessServiceResponse.class, BusinessServiceSearchCriteria.class, Document.class, Error.class,
                ErrorRes.class, Escalation.class, EscalationResponse.class, EscalationSearchCriteria.class,
                DashboardProcessInstance.class, DashboardProcessInstanceResponse.class, ProcessInstance.class,
                ProcessInstanceRequest.class, ProcessInstanceResponse.class, ProcessInstanceSearchCriteria.class,
                ProcessStateAndAction.class, RequestInfoWrapper.class, State.class, StatusCountRequest.class,
                UserDetailResponse.class, UserSearchRequest.class);
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("modelClasses")
    void modelsExposeEqualityAndStringForm(Class<?> type) throws Exception {
        Object instance = newInstance(type);
        assertThat(instance).isEqualTo(instance);
        assertThat(instance.hashCode()).isEqualTo(instance.hashCode());
        assertThat(instance.toString()).isNotEmpty();
        assertThat(instance).isNotEqualTo(null);
        assertThat(instance).isNotEqualTo("other");
    }

    @Test
    void processInstanceSearchCriteriaNullCheckAndCreatedByAlias() {
        ProcessInstanceSearchCriteria criteria = new ProcessInstanceSearchCriteria();
        assertThat(criteria.isNull()).isTrue();
        criteria.setBusinessIds(List.of("BIZ-1"));
        assertThat(criteria.isNull()).isFalse();
        criteria.setCreatedBy("uuid-1");
        assertThat(criteria.getCreatedByUUID()).isEqualTo("uuid-1");
    }

    private static Object newInstance(Class<?> type) throws Exception {
        try {
            return type.getDeclaredConstructor().newInstance();
        } catch (NoSuchMethodException ex) {
            if (Escalation.class.equals(type)) {
                return Escalation.builder().status("ACTIVE").moduleName("mod").action("ACT").businessService("bs")
                        .build();
            }
            if (EscalationSearchCriteria.class.equals(type)) {
                return EscalationSearchCriteria.builder().tenantId("t").status("ACTIVE").businessService("bs").build();
            }
            if (BusinessServiceResponse.class.equals(type)) {
                return BusinessServiceResponse.builder().build();
            }
            throw ex;
        }
    }
}
