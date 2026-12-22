package org.egov.access.persistence.repository;

import org.egov.access.domain.model.Action;
import org.egov.access.web.contract.action.ActionRequest;
import org.egov.common.contract.request.RequestInfo;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.mockito.Mock;
import org.mockito.junit.MockitoJUnitRunner;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.web.client.RestTemplate;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

@RunWith(MockitoJUnitRunner.class)
public class ActionRepositoryMdmsTest {

    @Mock
    private NamedParameterJdbcTemplate namedParameterJdbcTemplate;
    @Mock
    private RestTemplate restTemplate;

    private ActionRepository actionRepository;

    @Before
    public void setUp() {
        actionRepository = new ActionRepository(namedParameterJdbcTemplate, restTemplate,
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
    public void getAllMDMSActionsAllowsNullTenantId() throws Exception {
        when(restTemplate.postForObject(eq("http://mdms/"), any(), eq(String.class)))
                .thenReturn("{\"MdmsRes\":{\"ACCESSCONTROL\":{\"roleactions\":[{\"actionid\":1}]}}}")
                .thenReturn("{\"MdmsRes\":{\"ACCESSCONTROL\":{\"actions\":[{\"id\":1,\"name\":\"Test\",\"url\":\"/u\"}]}}}");

        ActionRequest request = new ActionRequest();
        request.setRequestInfo(new RequestInfo());
        request.setRoleCodes(List.of("CITIZEN"));

        assertThat(actionRepository.getAllMDMSActions(request)).hasSize(1);
    }

    @Test
    public void getAllMDMSActionsUsesSearchFilterWhenEnabledNotSet() throws Exception {
        when(restTemplate.postForObject(eq("http://mdms/"), any(), eq(String.class)))
                .thenReturn("{\"MdmsRes\":{\"ACCESSCONTROL\":{\"roleactions\":[{\"actionid\":1}]}}}")
                .thenReturn("{\"MdmsRes\":{\"ACCESSCONTROL\":{\"actions\":[{\"id\":1,\"name\":\"Test\",\"url\":\"/u\"}]}}}");

        ActionRequest request = new ActionRequest();
        request.setRequestInfo(new RequestInfo());
        request.setTenantId("pb");
        request.setRoleCodes(List.of("CITIZEN"));

        List<Action> actions = actionRepository.getAllMDMSActions(request);
        assertThat(actions).hasSize(1);
    }

    @Test
    public void getAllMDMSActionsJoinsMultipleRoleCodesInFilter() throws Exception {
        when(restTemplate.postForObject(eq("http://mdms/"), any(), eq(String.class)))
                .thenReturn("{\"MdmsRes\":{\"ACCESSCONTROL\":{\"roleactions\":[{\"actionid\":1},{\"actionid\":2}]}}}")
                .thenReturn("{\"MdmsRes\":{\"ACCESSCONTROL\":{\"actions\":[{\"id\":1,\"name\":\"One\",\"url\":\"/1\"},{\"id\":2,\"name\":\"Two\",\"url\":\"/2\"}]}}}");

        ActionRequest request = new ActionRequest();
        request.setRequestInfo(new RequestInfo());
        request.setTenantId("pb");
        request.setRoleCodes(List.of("CITIZEN", "EMPLOYEE"));

        List<Action> actions = actionRepository.getAllMDMSActions(request);
        assertThat(actions).hasSize(2);
    }

    @Test
    public void getAllMDMSActionsParsesMdmsPayload() throws Exception {
        when(restTemplate.postForObject(eq("http://mdms/"), any(), eq(String.class)))
                .thenReturn("{\"MdmsRes\":{\"ACCESSCONTROL\":{\"roleactions\":[{\"actionid\":1}]}}}")
                .thenReturn("{\"MdmsRes\":{\"ACCESSCONTROL\":{\"actions\":[{\"id\":1,\"name\":\"Test\",\"url\":\"/u\",\"enabled\":true}]}}}");

        ActionRequest request = new ActionRequest();
        request.setRequestInfo(new RequestInfo());
        request.setTenantId("pb");
        request.setRoleCodes(List.of("CITIZEN"));
        request.setEnabled(true);

        List<Action> actions = actionRepository.getAllMDMSActions(request);
        assertThat(actions).hasSize(1);
        assertThat(actions.get(0).getName()).isEqualTo("Test");
    }
}