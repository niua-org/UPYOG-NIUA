package org.egov.access.persistence.repository;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.egov.access.domain.model.ActionContainer;
import org.egov.tracer.model.CustomException;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.mockito.Mock;
import org.mockito.junit.MockitoJUnitRunner;
import org.springframework.web.client.RestTemplate;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

@RunWith(MockitoJUnitRunner.class)
public class MdmsRepositoryTest {

    @Mock
    private RestTemplate restTemplate;

    private MdmsRepository mdmsRepository;

    @Before
    public void setUp() {
        mdmsRepository = new MdmsRepository(new ObjectMapper(), restTemplate,
                "http://mdms/", "ACCESSCONTROL-ROLEACTIONS", "ACCESSCONTROL-ACTIONS",
                "roleactions", "actions", "[*]['id','url']");
    }

    @Test
    public void fetchRoleActionDataBuildsUriMap() {
        Map<String, Object> mdmsRes = sampleMdmsResponse();
        when(restTemplate.postForObject(eq("http://mdms/"), any(), eq(Map.class))).thenReturn(mdmsRes);

        Map<String, ActionContainer> result = mdmsRepository.fetchRoleActionData("pb");

        assertThat(result).containsKey("CITIZEN");
        assertThat(result.get("CITIZEN").getUris()).contains("/pgr/receivingmode");
        assertThat(result.get("CITIZEN").getRegexUris()).contains("/pgr/{id}");
    }

    @Test
    public void fetchRoleActionDataThrowsWhenMdmsResponseMissing() {
        when(restTemplate.postForObject(eq("http://mdms/"), any(), eq(Map.class))).thenReturn(null);
        assertThatThrownBy(() -> mdmsRepository.fetchRoleActionData("pb"))
                .isInstanceOf(CustomException.class);
    }

    @Test
    public void fetchRoleActionDataThrowsWhenModulesEmpty() {
        when(restTemplate.postForObject(eq("http://mdms/"), any(), eq(Map.class)))
                .thenReturn(Map.of("MdmsRes", new HashMap<String, Object>()));
        assertThatThrownBy(() -> mdmsRepository.fetchRoleActionData("pb"))
                .isInstanceOf(CustomException.class);
    }

    @Test
    public void fetchRoleActionDataSkipsUnknownActionIdsAndPlainUris() {
        Map<String, Object> roleAction = Map.of("rolecode", "CITIZEN", "actionid", 99);
        Map<String, Object> action = Map.of("id", 1L, "url", "/plain/path");
        Map<String, List<Object>> roleActionsModule = Map.of("roleactions", List.of(
                Map.of("rolecode", "CITIZEN", "actionid", 1), roleAction));
        Map<String, List<Object>> actionsModule = Map.of("actions", List.of(action));
        Map<String, Map<String, List<Object>>> mdmsRes = Map.of(
                "ACCESSCONTROL-ROLEACTIONS", roleActionsModule,
                "ACCESSCONTROL-ACTIONS", actionsModule);
        when(restTemplate.postForObject(eq("http://mdms/"), any(), eq(Map.class)))
                .thenReturn(Map.of("MdmsRes", mdmsRes));

        Map<String, ActionContainer> result = mdmsRepository.fetchRoleActionData("pb");

        assertThat(result.get("CITIZEN").getUris()).contains("/plain/path");
        assertThat(result.get("CITIZEN").getRegexUris()).isEmpty();
    }

    @Test
    public void fetchRoleActionDataThrowsWhenMdmsResNull() {
        when(restTemplate.postForObject(eq("http://mdms/"), any(), eq(Map.class)))
                .thenReturn(Map.of("other", "value"));
        assertThatThrownBy(() -> mdmsRepository.fetchRoleActionData("pb"))
                .isInstanceOf(CustomException.class);
    }

    @Test
    public void fetchRoleActionDataThrowsWhenRoleActionMasterMissing() {
        Map<String, List<Object>> roleActionsModule = new HashMap<>();
        roleActionsModule.put("roleactions", null);
        Map<String, List<Object>> actionsModule = Map.of("actions", List.of(Map.of("id", 1L, "url", "/u")));
        Map<String, Map<String, List<Object>>> mdmsRes = Map.of(
                "ACCESSCONTROL-ROLEACTIONS", roleActionsModule,
                "ACCESSCONTROL-ACTIONS", actionsModule);
        when(restTemplate.postForObject(eq("http://mdms/"), any(), eq(Map.class)))
                .thenReturn(Map.of("MdmsRes", mdmsRes));
        assertThatThrownBy(() -> mdmsRepository.fetchRoleActionData("pb"))
                .isInstanceOf(CustomException.class);
    }

    @Test
    public void fetchRoleActionDataThrowsWhenActionMasterMissing() {
        Map<String, List<Object>> roleActionsModule = Map.of("roleactions", List.of(Map.of("rolecode", "CITIZEN", "actionid", 1)));
        Map<String, List<Object>> actionsModule = new HashMap<>();
        actionsModule.put("actions", null);
        Map<String, Map<String, List<Object>>> mdmsRes = Map.of(
                "ACCESSCONTROL-ROLEACTIONS", roleActionsModule,
                "ACCESSCONTROL-ACTIONS", actionsModule);
        when(restTemplate.postForObject(eq("http://mdms/"), any(), eq(Map.class)))
                .thenReturn(Map.of("MdmsRes", mdmsRes));
        assertThatThrownBy(() -> mdmsRepository.fetchRoleActionData("pb"))
                .isInstanceOf(CustomException.class);
    }

    @Test
    public void fetchRoleActionDataThrowsWhenActionModuleMissing() {
        Map<String, List<Object>> roleActionsModule = Map.of("roleactions", List.of(Map.of("rolecode", "CITIZEN", "actionid", 1)));
        Map<String, Map<String, List<Object>>> mdmsRes = Map.of("ACCESSCONTROL-ROLEACTIONS", roleActionsModule);
        when(restTemplate.postForObject(eq("http://mdms/"), any(), eq(Map.class)))
                .thenReturn(Map.of("MdmsRes", mdmsRes));
        assertThatThrownBy(() -> mdmsRepository.fetchRoleActionData("pb"))
                .isInstanceOf(CustomException.class);
    }

    @Test
    public void fetchRoleActionDataThrowsWhenRoleActionModuleMissing() {
        Map<String, List<Object>> actionsModule = Map.of("actions", List.of(Map.of("id", 1L, "url", "/u")));
        Map<String, Map<String, List<Object>>> mdmsRes = Map.of(
                "ACCESSCONTROL-ACTIONS", actionsModule);
        when(restTemplate.postForObject(eq("http://mdms/"), any(), eq(Map.class)))
                .thenReturn(Map.of("MdmsRes", mdmsRes));
        assertThatThrownBy(() -> mdmsRepository.fetchRoleActionData("pb"))
                .isInstanceOf(CustomException.class);
    }

    private static Map<String, Object> sampleMdmsResponse() {
        Map<String, Object> roleAction = Map.of("rolecode", "CITIZEN", "actionid", 1);
        Map<String, Object> action = Map.of("id", 1L, "url", "/pgr/receivingmode");
        Map<String, Object> regexAction = Map.of("id", 2L, "url", "/pgr/{id}");

        Map<String, List<Object>> roleActionsModule = Map.of("roleactions", List.of(roleAction, Map.of("rolecode", "CITIZEN", "actionid", 2)));
        Map<String, List<Object>> actionsModule = Map.of("actions", List.of(action, regexAction));

        Map<String, Map<String, List<Object>>> mdmsRes = Map.of(
                "ACCESSCONTROL-ROLEACTIONS", roleActionsModule,
                "ACCESSCONTROL-ACTIONS", actionsModule);

        return Map.of("MdmsRes", mdmsRes);
    }
}