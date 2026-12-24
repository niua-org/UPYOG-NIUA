package org.egov.wf.util;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.egov.common.contract.request.RequestInfo;
import org.egov.common.contract.request.Role;
import org.egov.common.contract.request.User;
import org.egov.wf.config.WorkflowConfig;
import org.egov.wf.repository.BusinessServiceRepository;
import org.egov.wf.web.models.Action;
import org.egov.wf.web.models.AuditDetails;
import org.egov.wf.web.models.BusinessService;
import org.egov.wf.web.models.ProcessInstance;
import org.egov.wf.web.models.ProcessInstanceSearchCriteria;
import org.egov.wf.web.models.ProcessStateAndAction;
import org.egov.wf.web.models.State;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.fasterxml.jackson.databind.ObjectMapper;

@ExtendWith(MockitoExtension.class)
class WorkflowUtilCoverageTest {

    @Mock
    private WorkflowConfig config;

    @Mock
    private BusinessServiceRepository businessServiceRepository;

    private WorkflowUtil workflowUtil;

    @BeforeEach
    void setUp() {
        workflowUtil = new WorkflowUtil(new ObjectMapper(), config, businessServiceRepository);
    }

    @Test
    void getAuditDetailsCreateAndUpdate() {
        var created = workflowUtil.getAuditDetails("user-1", true);
        assertThat(created.getCreatedBy()).isEqualTo("user-1");
        assertThat(created.getLastModifiedBy()).isEqualTo("user-1");
        assertThat(created.getCreatedTime()).isNotNull();

        var updated = workflowUtil.getAuditDetails("user-2", false);
        assertThat(updated.getCreatedBy()).isNull();
        assertThat(updated.getLastModifiedBy()).isEqualTo("user-2");
    }

    @Test
    void rolesAllowedAndStateToRoleMap() {
        Action action = Action.builder().roles(List.of("EMPLOYEE")).currentState("A").nextState("B").build();
        Action noTransition = Action.builder().roles(List.of("ADMIN")).currentState("A").nextState("A").build();
        State state = State.builder().uuid("st-1").actions(List.of(action, noTransition)).build();
        State emptyActions = State.builder().uuid("st-2").actions(new ArrayList<>()).build();
        BusinessService service = BusinessService.builder().tenantId("pb").states(List.of(state, emptyActions)).build();

        assertThat(workflowUtil.rolesAllowedInService(service)).containsExactly("EMPLOYEE", "ADMIN");
        Map<String, Set<String>> map = workflowUtil.getStateToRoleMap(List.of(service));
        assertThat(map.get("st-1")).containsExactlyInAnyOrder("EMPLOYEE", "ADMIN");
        assertThat(map.get("st-2")).isEmpty();
    }

    @Test
    void tenantAndRoleMapsFromRequestInfo() {
        RequestInfo requestInfo = RequestInfo.builder()
                .userInfo(User.builder()
                        .roles(List.of(
                                Role.builder().code("R1").tenantId("pb").build(),
                                Role.builder().code("R1").tenantId("pb.amritsar").build(),
                                Role.builder().code("R2").tenantId("pb").build()))
                        .build())
                .build();

        Map<String, List<String>> tenantToRoles = workflowUtil.getTenantIdToUserRolesMap(requestInfo);
        assertThat(tenantToRoles.get("pb")).containsExactly("R1", "R2");
        assertThat(tenantToRoles.get("pb.amritsar")).containsExactly("R1");

        Map<String, List<String>> roleToTenant = workflowUtil.getRoleToTenantId(requestInfo);
        assertThat(roleToTenant.get("R1")).containsExactlyInAnyOrder("pb", "pb.amritsar");
        assertThat(roleToTenant.get("R2")).containsExactly("pb");
    }

    @Test
    void enrichStatusesTenantLevelRoleWithMatchingTenantKey() {
        when(config.getStateLevelTenantId()).thenReturn("pb");
        Map<String, Map<String, List<String>>> roleMapping = new HashMap<>();
        roleMapping.put("TL_CEMP", Map.of("pb.amritsar", List.of("UUID1", "UUID2")));
        when(businessServiceRepository.getRoleTenantAndStatusMapping()).thenReturn(roleMapping);

        RequestInfo requestInfo = RequestInfo.builder()
                .userInfo(User.builder()
                        .roles(List.of(Role.builder().code("TL_CEMP").tenantId("pb.amritsar").build()))
                        .build())
                .build();
        ProcessInstanceSearchCriteria criteria = new ProcessInstanceSearchCriteria();
        workflowUtil.enrichStatusesInSearchCriteria(requestInfo, criteria);

        assertThat(criteria.getTenantSpecifiStatus()).containsExactly("pb.amritsar:UUID1", "pb.amritsar:UUID2");
    }

    @Test
    void enrichStatusesTenantRoleWithStateLevelConfigKey() {
        when(config.getStateLevelTenantId()).thenReturn("pb");
        Map<String, Map<String, List<String>>> roleMapping = new HashMap<>();
        roleMapping.put("TL_CEMP", Map.of("pb", List.of("UUID3")));
        when(businessServiceRepository.getRoleTenantAndStatusMapping()).thenReturn(roleMapping);

        RequestInfo requestInfo = RequestInfo.builder()
                .userInfo(User.builder()
                        .roles(List.of(Role.builder().code("TL_CEMP").tenantId("pb.amritsar").build()))
                        .build())
                .build();
        ProcessInstanceSearchCriteria criteria = new ProcessInstanceSearchCriteria();
        workflowUtil.enrichStatusesInSearchCriteria(requestInfo, criteria);

        assertThat(criteria.getTenantSpecifiStatus()).containsExactly("pb.amritsar:UUID3");
    }

    @Test
    void enrichStatusesStateLevelRoleSetsIrrespectiveOfTenant() {
        when(config.getStateLevelTenantId()).thenReturn("pb");
        Map<String, Map<String, List<String>>> roleMapping = new HashMap<>();
        roleMapping.put("PT_CEMP", Map.of("pb.amritsar", List.of("UUID4")));
        when(businessServiceRepository.getRoleTenantAndStatusMapping()).thenReturn(roleMapping);

        RequestInfo requestInfo = RequestInfo.builder()
                .userInfo(User.builder()
                        .roles(List.of(Role.builder().code("PT_CEMP").tenantId("pb").build()))
                        .build())
                .build();
        ProcessInstanceSearchCriteria criteria = new ProcessInstanceSearchCriteria();
        workflowUtil.enrichStatusesInSearchCriteria(requestInfo, criteria);

        assertThat(criteria.getStatus()).containsExactly("UUID4");
        assertThat(criteria.getStatusesIrrespectiveOfTenant()).containsExactly("UUID4");
    }

    @Test
    void enrichStatusesSkipsUnknownRole() {
        when(businessServiceRepository.getRoleTenantAndStatusMapping()).thenReturn(Map.of());
        RequestInfo requestInfo = RequestInfo.builder()
                .userInfo(User.builder().roles(List.of(Role.builder().code("X").tenantId("pb").build())).build())
                .build();
        ProcessInstanceSearchCriteria criteria = new ProcessInstanceSearchCriteria();
        workflowUtil.enrichStatusesInSearchCriteria(requestInfo, criteria);
        assertThat(criteria.getTenantSpecifiStatus()).isNull();
    }

    @Test
    void getAllRolesFromStateAndBusinessIds() {
        State state = State.builder()
                .actions(List.of(Action.builder().roles(List.of("R1", "R2")).build()))
                .build();
        assertThat(workflowUtil.getAllRolesFromState(state)).containsExactly("R1", "R2");
        assertThat(workflowUtil.getAllRolesFromState(State.builder().actions(null).build())).isEmpty();

        assertThat(workflowUtil.getBusinessIds(null)).isEmpty();
        ProcessStateAndAction psa = new ProcessStateAndAction();
        psa.setProcessInstanceFromRequest(ProcessInstance.builder().businessId("B1").build());
        assertThat(workflowUtil.getBusinessIds(List.of(psa))).containsExactly("B1");
    }

    @Test
    void getLatestProcessStateAndActionPicksNewest() {
        AuditDetails older = AuditDetails.builder().lastModifiedTime(1L).build();
        AuditDetails newer = AuditDetails.builder().lastModifiedTime(5L).build();
        ProcessInstance oldPi = ProcessInstance.builder().businessId("B1").auditDetails(older).build();
        ProcessInstance newPi = ProcessInstance.builder().businessId("B1").auditDetails(newer).build();
        ProcessStateAndAction olderPsa = new ProcessStateAndAction();
        olderPsa.setProcessInstanceFromRequest(oldPi);
        ProcessStateAndAction newerPsa = new ProcessStateAndAction();
        newerPsa.setProcessInstanceFromRequest(newPi);

        assertThat(workflowUtil.getLatestProcessStateAndAction("b1", List.of(olderPsa, newerPsa))).isSameAs(newerPsa);
    }

    @Test
    void tenantIdsAndBusinessServiceMaps() {
        User user = User.builder()
                .roles(List.of(
                        Role.builder().tenantId("pb").build(),
                        Role.builder().tenantId("pb.amritsar").build(),
                        Role.builder().tenantId("pb").build()))
                .build();
        assertThat(workflowUtil.getTenantIds(user)).containsExactlyInAnyOrder("pb", "pb.amritsar");

        BusinessService s1 = BusinessService.builder().tenantId("pb").build();
        BusinessService s2 = BusinessService.builder().tenantId("pb").build();
        BusinessService s3 = BusinessService.builder().tenantId("pb.amritsar").build();
        Map<String, List<BusinessService>> byTenant = workflowUtil.getTenantIdToBuisnessSevicesMap(List.of(s1, s2, s3));
        assertThat(byTenant.get("pb")).hasSize(2);
        assertThat(byTenant.get("pb.amritsar")).hasSize(1);

        State state = State.builder().uuid("u1").tenantId("pb").build();
        BusinessService svc = BusinessService.builder().states(List.of(state)).build();
        assertThat(workflowUtil.getStateUuidToTenantIdMap(List.of(svc))).containsEntry("u1", "pb");
    }
}
