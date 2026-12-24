package org.egov.access.persistence.repository;

import org.egov.access.web.contract.action.ActionRequest;
import org.egov.access.web.contract.action.Module;
import org.egov.mdms.model.MdmsCriteria;
import org.egov.mdms.model.MdmsCriteriaReq;
import org.egov.mdms.model.MasterDetail;
import org.egov.mdms.model.ModuleDetail;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.mockito.Mock;
import org.mockito.junit.MockitoJUnitRunner;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.client.RestTemplate;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

@RunWith(MockitoJUnitRunner.class)
public class ActionRepositoryPrivateMethodsTest {

    @Mock
    private NamedParameterJdbcTemplate jdbcTemplate;
    @Mock
    private RestTemplate restTemplate;

    private ActionRepository repository;

    @Before
    public void setUp() {
        repository = new ActionRepository(jdbcTemplate, restTemplate,
                "", "", "", "http://mdms/", "$.role", "$.actions", "ram", "atm", "am", "ramaster", "amaster", "$.test.");
    }

    @Test
    public void getCompletePathBuildsHierarchy() {
        Module parent = new Module();
        parent.setId(1L);
        parent.setName("Root");
        parent.setParentModule("");
        Module child = new Module();
        child.setId(2L);
        child.setName("Child");
        child.setParentModule("1");
        List<Module> modules = List.of(parent, child);

        String path = ReflectionTestUtils.invokeMethod(repository, "getCompletePath", child, "Child", modules);
        assertThat(path).contains("Root");
    }

    @Test
    public void prepareListOfRootModulesAttachesActions() {
        Module root = new Module();
        root.setCode("PGR");
        root.setParentModule("");
        Map<String, List<org.egov.access.domain.model.Action>> actionMap = new HashMap<>();
        actionMap.put("PGR", List.of());

        @SuppressWarnings("unchecked")
        List<Module> roots = ReflectionTestUtils.invokeMethod(repository, "prepareListOfRootModules",
                List.of(root), actionMap);
        assertThat(roots).hasSize(1);
    }

    @Test
    public void removeMainModuleDoesnotExistActionsPrunesEmptyRoots() {
        Module emptyRoot = new Module();
        emptyRoot.setSubModules(new ArrayList<>());
        emptyRoot.setActionList(null);
        List<Module> modules = new ArrayList<>(List.of(emptyRoot));

        ReflectionTestUtils.invokeMethod(repository, "removeMainModuleDoesnotExistActions", modules);
        assertThat(modules).isEmpty();
    }

    @Test
    public void getPathResolvesServiceCode() {
        Module module = new Module();
        module.setCode("PGR");
        module.setName("PGR");
        module.setParentModule("");
        String path = ReflectionTestUtils.invokeMethod(repository, "getPath", "PGR", List.of(module));
        assertThat(path).isEqualTo("PGR");
    }

    @Test
    public void resolveEnabledFlagHandlesStringValue() throws Exception {
        org.json.JSONObject jsonObject = new org.json.JSONObject();
        jsonObject.put("enabled", "true");
        boolean enabled = ReflectionTestUtils.invokeMethod(repository, "resolveEnabledFlag", jsonObject);
        assertThat(enabled).isTrue();
    }

    @Test
    public void getCompletePathMergesNestedAncestors() {
        Module grandParent = new Module();
        grandParent.setId(1L);
        grandParent.setName("Root");
        grandParent.setParentModule("");
        Module parent = new Module();
        parent.setId(2L);
        parent.setName("Mid");
        parent.setParentModule("1");
        Module child = new Module();
        child.setId(3L);
        child.setName("Leaf");
        child.setParentModule("2");
        String path = ReflectionTestUtils.invokeMethod(repository, "getCompletePath", child, "Leaf",
                List.of(grandParent, parent, child));
        assertThat(path).contains("Root");
    }

    @Test
    public void getMdmsActionCriteriaUsesCustomActionMaster() {
        ActionRequest request = new ActionRequest();
        request.setActionMaster("actions-test");
        MdmsCriteriaReq actionmcq = new MdmsCriteriaReq();
        List<MasterDetail> masterDetails = new ArrayList<>();
        List<ModuleDetail> moduleDetails = new ArrayList<>();
        MdmsCriteria actionmc = new MdmsCriteria();

        ReflectionTestUtils.invokeMethod(repository, "getMdmsActionCriteria", request, "filter", actionmcq,
                masterDetails, moduleDetails, actionmc);
        assertThat(moduleDetails).isNotEmpty();
    }
}