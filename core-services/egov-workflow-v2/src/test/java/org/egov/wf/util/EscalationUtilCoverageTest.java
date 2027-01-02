package org.egov.wf.util;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.egov.tracer.model.CustomException;
import org.egov.wf.service.BusinessMasterService;
import org.egov.wf.web.models.BusinessService;
import org.egov.wf.web.models.Escalation;
import org.egov.wf.web.models.State;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class EscalationUtilCoverageTest {

    @Mock
    private BusinessMasterService businessMasterService;

    private EscalationUtil escalationUtil;

    @BeforeEach
    void setUp() {
        escalationUtil = new EscalationUtil(businessMasterService);
    }

    @Test
    void getProcessInstancesBuildsFromBusinessIds() {
        Escalation escalation = Escalation.builder().action("ACT").businessService("BS").moduleName("MOD").build();
        var list = escalationUtil.getProcessInstances("pb", List.of("B1", "B2"), escalation);
        assertThat(list).hasSize(2);
        assertThat(list.get(0).getBusinessId()).isEqualTo("B1");
        assertThat(list.get(0).getEscalated()).isTrue();
    }

    @Test
    void getStatusUuidHappyPath() {
        State state = State.builder().uuid("uuid-1").state("ACTIVE").tenantId("pb").businessServiceId("BS").build();
        when(businessMasterService.search(any())).thenReturn(List.of(BusinessService.builder().states(List.of(state)).build()));

        assertThat(escalationUtil.getStatusUUID("ACTIVE", "pb", "BS")).isEqualTo("uuid-1");
    }

    @Test
    void getEscalationsFromConfigParsesMdms() {
        Map<String, Object> row = new HashMap<>();
        row.put("businessService", "TL");
        row.put("state", "ACTIVE");
        row.put("action", "ESCALATE");
        row.put("module", "TL");
        row.put("topic", "topic");
        row.put("stateSLA", 1.0d);
        row.put("businessSLA", 2.0d);
        Map<String, Object> mdms = Map.of("MdmsRes", Map.of("Workflow", Map.of("AutoEscalation", List.of(row))));

        List<Escalation> escalations = escalationUtil.getEscalationsFromConfig("TL", mdms);
        assertThat(escalations).hasSize(1);
        assertThat(escalations.get(0).getTopic()).isEqualTo("topic");
    }

    @Test
    void getEscalationsFromConfigRejectsNullSlas() {
        Map<String, Object> row = new HashMap<>();
        row.put("businessService", "TL");
        row.put("state", "ACTIVE");
        row.put("action", "ESCALATE");
        row.put("module", "TL");
        row.put("topic", "topic");
        Map<String, Object> mdms = Map.of("MdmsRes", Map.of("Workflow", Map.of("AutoEscalation", List.of(row))));

        assertThatThrownBy(() -> escalationUtil.getEscalationsFromConfig("TL", mdms)).isInstanceOf(CustomException.class);
    }

    @Test
    void getTenantIdsFromMdms() {
        Map<String, Object> mdms = Map.of("MdmsRes", Map.of("tenant", Map.of("tenants", List.of(Map.of("code", "pb")))));
        assertThat(escalationUtil.getTenantIds(mdms)).contains("pb");
    }
}
