package org.egov.access.persistence.repository;

import org.egov.access.domain.model.Action;
import org.egov.access.web.contract.action.ActionRequest;
import org.egov.common.contract.request.RequestInfo;
import org.json.JSONObject;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.mockito.Mock;
import org.mockito.junit.MockitoJUnitRunner;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.client.RestTemplate;

import java.util.List;

import org.egov.tracer.model.CustomException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

@RunWith(MockitoJUnitRunner.class)
public class ActionRepositoryMdmsExtendedTest {

    @Mock
    private NamedParameterJdbcTemplate jdbcTemplate;
    @Mock
    private RestTemplate restTemplate;

    private ActionRepository repository;

    @Before
    public void setUp() {
        repository = new ActionRepository(jdbcTemplate, restTemplate,
                "[?(@.rolecode IN [$rolecode])]",
                "[?(@.id IN [$actionid] && @.enabled == $enabled)]",
                "[?(@.id IN [$actionid])]",
                "http://mdms/",
                "$.MdmsRes.ACCESSCONTROL.roleactions",
                "$.MdmsRes.ACCESSCONTROL.actions",
                "ACCESSCONTROL-ROLEACTIONS",
                "ACCESSCONTROL-ACTIONS-TEST",
                "ACCESSCONTROL-ACTIONS",
                "roleactions",
                "actions",
                "$.MdmsRes.ACCESSCONTROL-ACTIONS-TEST.");
    }

    @Test
    public void getAllMDMSActionsSplitsDottedTenantAndUsesActionMaster() throws Exception {
        when(restTemplate.postForObject(eq("http://mdms/"), any(), eq(String.class)))
                .thenReturn("{\"MdmsRes\":{\"ACCESSCONTROL\":{\"roleactions\":[{\"actionid\":1}]}}}")
                .thenReturn("{\"MdmsRes\":{\"ACCESSCONTROL-ACTIONS-TEST\":{\"custom\":[{\"id\":2,\"name\":\"X\",\"enabled\":true}]}}}");

        ActionRequest request = new ActionRequest();
        request.setRequestInfo(new RequestInfo());
        request.setTenantId("pb.amritsar");
        request.setRoleCodes(List.of("CITIZEN"));
        request.setEnabled(true);
        request.setActionMaster("custom");

        List<Action> actions = repository.getAllMDMSActions(request);
        assertThat(actions).hasSize(1);
        assertThat(actions.get(0).getName()).isEqualTo("X");
    }

    @Test
    public void getAllMDMSActionsThrowsWhenFirstResponseNull() {
        when(restTemplate.postForObject(eq("http://mdms/"), any(), eq(String.class))).thenReturn(null);

        ActionRequest request = new ActionRequest();
        request.setRequestInfo(new RequestInfo());
        request.setTenantId("pb");
        request.setRoleCodes(List.of("CITIZEN"));

        assertThatThrownBy(() -> repository.getAllMDMSActions(request))
                .isInstanceOf(CustomException.class);
    }

    @Test
    public void getAllMDMSActionsThrowsWhenFirstResponseBlank() {
        when(restTemplate.postForObject(eq("http://mdms/"), any(), eq(String.class))).thenReturn("   ");

        ActionRequest request = new ActionRequest();
        request.setRequestInfo(new RequestInfo());
        request.setTenantId("pb");
        request.setRoleCodes(List.of("CITIZEN"));

        assertThatThrownBy(() -> repository.getAllMDMSActions(request))
                .isInstanceOf(CustomException.class);
    }

    @Test
    public void getAllMDMSActionsThrowsWhenMdmsFailsOnFirstCall() {
        when(restTemplate.postForObject(eq("http://mdms/"), any(), eq(String.class)))
                .thenThrow(new RuntimeException("down"));

        ActionRequest request = new ActionRequest();
        request.setRequestInfo(new RequestInfo());
        request.setTenantId("pb");
        request.setRoleCodes(List.of("CITIZEN"));

        assertThatThrownBy(() -> repository.getAllMDMSActions(request))
                .isInstanceOf(CustomException.class)
                .hasMessageContaining("Failed to fetch role actions from MDMS");
    }

    @Test
    public void getAllMDMSActionsThrowsWhenMdmsReturnsBlankBody() {
        when(restTemplate.postForObject(eq("http://mdms/"), any(), eq(String.class))).thenReturn("   ");

        ActionRequest request = new ActionRequest();
        request.setRequestInfo(new RequestInfo());
        request.setTenantId("pb");
        request.setRoleCodes(List.of("CITIZEN"));

        assertThatThrownBy(() -> repository.getAllMDMSActions(request))
                .isInstanceOf(CustomException.class);
    }

    @Test
    public void getAllMDMSActionsRejectsUnsafeRoleCodes() {
        ActionRequest request = new ActionRequest();
        request.setRequestInfo(new RequestInfo());
        request.setTenantId("pb");
        request.setRoleCodes(List.of("CITIZEN'; DROP--"));

        assertThatThrownBy(() -> repository.getAllMDMSActions(request))
                .isInstanceOf(CustomException.class)
                .hasMessageContaining("Invalid role code");
    }

    @Test
    public void resolveEnabledFlagHandlesBooleanAndDefault() throws Exception {
        JSONObject withBoolean = new JSONObject();
        withBoolean.put("enabled", true);
        boolean boolResult = ReflectionTestUtils.invokeMethod(repository, "resolveEnabledFlag", withBoolean);
        assertThat(boolResult).isTrue();

        JSONObject missing = new JSONObject();
        boolean missingResult = ReflectionTestUtils.invokeMethod(repository, "resolveEnabledFlag", missing);
        assertThat(missingResult).isFalse();

        JSONObject otherType = new JSONObject();
        otherType.put("enabled", 1);
        boolean otherResult = ReflectionTestUtils.invokeMethod(repository, "resolveEnabledFlag", otherType);
        assertThat(otherResult).isFalse();
    }

    @Test
    public void getAllMDMSActionsWithNullTenantUsesEmptyString() throws Exception {
        when(restTemplate.postForObject(eq("http://mdms/"), any(), eq(String.class)))
                .thenReturn("{\"MdmsRes\":{\"ACCESSCONTROL\":{\"roleactions\":[{\"actionid\":1}]}}}")
                .thenReturn("{\"MdmsRes\":{\"ACCESSCONTROL\":{\"actions\":[{\"id\":1,\"name\":\"One\",\"enabled\":true}]}}}");

        ActionRequest request = new ActionRequest();
        request.setRequestInfo(new RequestInfo());
        request.setTenantId(null);
        request.setRoleCodes(List.of("CITIZEN"));
        request.setEnabled(true);

        assertThat(repository.getAllMDMSActions(request)).hasSize(1);
    }

    @Test
    public void getAllMDMSActionsWithPlainTenantAndEnabledFilter() throws Exception {
        when(restTemplate.postForObject(eq("http://mdms/"), any(), eq(String.class)))
                .thenReturn("{\"MdmsRes\":{\"ACCESSCONTROL\":{\"roleactions\":[{\"actionid\":1},{\"actionid\":2}]}}}")
                .thenReturn("{\"MdmsRes\":{\"ACCESSCONTROL\":{\"actions\":[{\"id\":1,\"name\":\"One\",\"enabled\":\"true\"},{\"id\":2,\"name\":\"Two\",\"enabled\":false}]}}}");

        ActionRequest request = new ActionRequest();
        request.setRequestInfo(new RequestInfo());
        request.setTenantId("");
        request.setRoleCodes(List.of("A", "B"));
        request.setEnabled(false);

        List<Action> actions = repository.getAllMDMSActions(request);
        assertThat(actions).hasSize(2);
    }

    @Test
    public void getSubmoduleAttachesChildren() {
        org.egov.access.web.contract.action.Module parent = new org.egov.access.web.contract.action.Module();
        parent.setId(1L);
        parent.setCode("PGR");
        parent.setSubModules(new java.util.ArrayList<>(List.of(new org.egov.access.web.contract.action.Module())));

        org.egov.access.web.contract.action.Module child = new org.egov.access.web.contract.action.Module();
        child.setId(2L);
        child.setParentModule("1");
        child.setCode("CH");

        java.util.Map<String, List<Action>> actionMap = new java.util.HashMap<>();
        actionMap.put("PGR", List.of(Action.builder().name("a").build()));

        org.egov.access.web.contract.action.Module result = ReflectionTestUtils.invokeMethod(repository,
                "getSubmodule", parent, List.of(parent, child), actionMap);
        assertThat(result.getSubModules()).isNotEmpty();
    }
}