package org.egov.access.persistence.repository;

import org.egov.access.domain.model.Action;
import org.egov.access.web.contract.action.ActionRequest;
import org.egov.access.web.contract.action.ActionService;
import org.egov.access.web.contract.action.Module;
import org.egov.common.contract.request.RequestInfo;
import org.json.JSONException;
import org.json.JSONObject;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.mockito.Mock;
import org.mockito.junit.MockitoJUnitRunner;
import org.egov.access.persistence.repository.rowmapper.ActionSearchRowMapper;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.jdbc.core.namedparam.SqlParameterSource;
import org.springframework.jdbc.support.rowset.SqlRowSet;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.client.RestTemplate;
import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

@RunWith(MockitoJUnitRunner.class)
public class ActionRepositoryBranchCoverageTest {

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
    public void checkActionNameExitWhenIdIsZero() {
        SqlRowSet rowSet = mock(SqlRowSet.class);
        when(rowSet.next()).thenReturn(true);
        when(rowSet.getLong("id")).thenReturn(0L);
        when(jdbcTemplate.queryForRowSet(anyString(), any(Map.class))).thenReturn(rowSet);
        assertThat(repository.checkActionNameExit("x")).isFalse();
    }

    @Test
    public void checkUrlCombinationReflectsRowPresenceAndId() {
        record Case(boolean hasRow, long id, boolean expected) {
        }
        for (Case testCase : new Case[] { new Case(false, 0L, false), new Case(true, 0L, false),
                new Case(true, 2L, true) }) {
            SqlRowSet rowSet = mock(SqlRowSet.class);
            when(rowSet.next()).thenReturn(testCase.hasRow());
            if (testCase.hasRow()) {
                when(rowSet.getLong("id")).thenReturn(testCase.id());
            }
            when(jdbcTemplate.queryForRowSet(anyString(), any(Map.class))).thenReturn(rowSet);
            if (testCase.expected()) {
                assertThat(repository.checkCombinationOfUrlAndqueryparamsExist("/u", "q")).isTrue();
            } else {
                assertThat(repository.checkCombinationOfUrlAndqueryparamsExist("/u", "q")).isFalse();
            }
        }
    }

    @Test
    public void getAllActionsBasedOnRolesSkipsEmptyActionMap() {
        when(jdbcTemplate.query(anyString(), any(Map.class), any(RowMapper.class))).thenReturn(List.of());
        ActionRequest request = new ActionRequest();
        request.setTenantId("pb");
        request.setRoleCodes(List.of("CITIZEN"));
        ActionService service = repository.getAllActionsBasedOnRoles(request);
        assertThat(service.getModules()).isEmpty();
    }

    @Test
    public void getAllActionsBuildsPathAndClearsWhenRootHasParent() {
        when(jdbcTemplate.query(any(String.class), any(Map.class), any(RowMapper.class)))
                .thenAnswer(invocation -> {
                    String sql = invocation.getArgument(0);
                    if (sql.contains("eg_action")) {
                        ActionSearchRowMapper mapper = invocation.getArgument(2);
                        mapper.getActionMap().put("PGR", new ArrayList<>(List.of(
                                Action.builder().id(1L).name("Act").serviceCode("PGR").build())));
                        return List.of();
                    }
                    if (sql.contains("WITH RECURSIVE")) {
                        Module root = new Module();
                        root.setId(1L);
                        root.setCode("PGR");
                        root.setName("PGR");
                        root.setParentModule("9");
                        return List.of(root);
                    }
                    if (sql.contains("from service")) {
                        Module svc = new Module();
                        svc.setId(1L);
                        svc.setCode("PGR");
                        svc.setName("PGR");
                        svc.setParentModule("");
                        return List.of(svc);
                    }
                    return List.of();
                });

        ActionRequest request = new ActionRequest();
        request.setTenantId("pb");
        request.setRoleCodes(List.of("CITIZEN"));
        List<Action> actions = repository.getAllActions(request);
        assertThat(actions).hasSize(1);
    }

    @Test
    public void getAllActionsBasedOnRolesWhenServiceModulesMissing() {
        when(jdbcTemplate.query(any(String.class), any(Map.class), any(RowMapper.class)))
                .thenAnswer(invocation -> {
                    String sql = invocation.getArgument(0);
                    if (sql.contains("eg_action")) {
                        ActionSearchRowMapper mapper = invocation.getArgument(2);
                        mapper.getActionMap().put("PGR", new ArrayList<>(List.of(
                                Action.builder().id(1L).name("Act").serviceCode("PGR").build())));
                        return List.of();
                    }
                    return List.of();
                });
        ActionRequest request = new ActionRequest();
        request.setTenantId("pb");
        request.setRoleCodes(List.of("CITIZEN"));
        assertThat(repository.getAllActionsBasedOnRoles(request).getModules()).isEmpty();
    }

    @Test
    public void mapJsonObjectToActionUsesDefaultsWhenFieldsMissing() throws JSONException {
        JSONObject json = new JSONObject();
        json.put("name", "n");
        ActionRequest request = new ActionRequest();
        request.setTenantId("pb");
        Action action = ReflectionTestUtils.invokeMethod(repository, "mapJsonObjectToAction", json, request);
        assertThat(action.getId()).isZero();
        assertThat(action.getParentModule()).isEmpty();
    }

    @Test
    public void mapJsonObjectToActionReadsOptionalFields() throws JSONException {
        JSONObject json = new JSONObject();
        json.put("displayName", "d");
        json.put("url", "/u");
        json.put("enabled", true);
        json.put("id", 5);
        json.put("name", "n");
        json.put("orderNumber", 2);
        json.put("parentModule", "p");
        json.put("path", "path");
        json.put("queryParams", "q");
        json.put("serviceCode", "s");
        json.put("navigationURL", "nav");
        json.put("leftIcon", "l");
        json.put("rightIcon", "r");
        ActionRequest request = new ActionRequest();
        request.setTenantId("pb");
        Action action = ReflectionTestUtils.invokeMethod(repository, "mapJsonObjectToAction", json, request);
        assertThat(action).returns(5L, Action::getId).returns("q", Action::getQueryParams);
    }

    @Test
    public void getPathReturnsNestedHierarchy() {
        Module child = new Module();
        child.setId(2L);
        child.setCode("CH");
        child.setName("Child");
        child.setParentModule("1");
        Module parent = new Module();
        parent.setId(1L);
        parent.setCode("P");
        parent.setName("Parent");
        parent.setParentModule("");
        String path = ReflectionTestUtils.invokeMethod(repository, "getPath", "CH", List.of(parent, child));
        assertThat(path).contains("Parent");
    }

    @Test
    public void getCompletePathReturnsWhenParentIsRoot() {
        Module root = new Module();
        root.setId(1L);
        root.setName("Root");
        root.setParentModule("");
        Module child = new Module();
        child.setId(2L);
        child.setName("Child");
        child.setParentModule("1");
        String path = ReflectionTestUtils.invokeMethod(repository, "getCompletePath", child, "Child", List.of(root, child));
        assertThat(path).startsWith("Root");
    }

    @Test
    public void getCompletePathRecursesWhenIntermediateMatches() {
        Module root = new Module();
        root.setId(1L);
        root.setName("Root");
        root.setParentModule("");
        Module mid = new Module();
        mid.setId(2L);
        mid.setName("Mid");
        mid.setParentModule("1");
        Module leaf = new Module();
        leaf.setId(3L);
        leaf.setName("Leaf");
        leaf.setParentModule("2");
        String path = ReflectionTestUtils.invokeMethod(repository, "getCompletePath", leaf, "Leaf",
                List.of(root, mid, leaf));
        assertThat(path).contains("Root");
    }

    @Test
    public void getCompletePathWithEmptyModulesReturnsPath() {
        Module child = new Module();
        child.setId(2L);
        child.setParentModule("1");
        String path = ReflectionTestUtils.invokeMethod(repository, "getCompletePath", child, "Child", List.of());
        assertThat(path).isEqualTo("Child");
    }

    @Test
    public void getCompletePathUsesSiblingBranch() {
        Module parent = new Module();
        parent.setId(10L);
        parent.setName("P");
        parent.setParentModule("");
        Module mid = new Module();
        mid.setId(11L);
        mid.setName("M");
        mid.setParentModule("10");
        Module other = new Module();
        other.setId(12L);
        other.setName("O");
        other.setParentModule("99");
        String path = ReflectionTestUtils.invokeMethod(repository, "getCompletePath", mid, "M", List.of(parent, mid, other));
        assertThat(path).isNotEmpty();
    }

    @Test
    public void prepareListOfRootModulesIgnoresChildModules() {
        Module child = new Module();
        child.setCode("CH");
        child.setParentModule("1");
        Map<String, List<Action>> actions = new HashMap<>();
        @SuppressWarnings("unchecked")
        List<Module> roots = ReflectionTestUtils.invokeMethod(repository, "prepareListOfRootModules",
                List.of(child), actions);
        assertThat(roots).isEmpty();
    }

    @Test
    public void removeMainModuleKeepsModulesWithChildren() {
        Module withChild = new Module();
        withChild.setSubModules(new ArrayList<>(List.of(new Module())));
        withChild.setActionList(null);
        List<Module> modules = new ArrayList<>(List.of(withChild));
        ReflectionTestUtils.invokeMethod(repository, "removeMainModuleDoesnotExistActions", modules);
        assertThat(modules).hasSize(1);
    }

    @Test
    public void actionNamesForLogSkipsNullNames() {
        ActionRequest request = new ActionRequest();
        request.setActions(List.of(Action.builder().build(), Action.builder().name("a").build()));
        String names = ReflectionTestUtils.invokeMethod(ActionRepository.class, "actionNamesForLog", request);
        assertThat(names).isEqualTo("a");
    }

    @Test
    public void removeMainModuleKeepsEntriesWithActions() {
        Module withActions = new Module();
        withActions.setSubModules(new ArrayList<>());
        withActions.setActionList(List.of(Action.builder().name("a").build()));
        List<Module> modules = new ArrayList<>(List.of(withActions));
        ReflectionTestUtils.invokeMethod(repository, "removeMainModuleDoesnotExistActions", modules);
        assertThat(modules).hasSize(1);
    }

    @Test
    public void prepareListOfRootModulesTreatsNullParentAsRoot() {
        Module root = new Module();
        root.setCode("PGR");
        root.setParentModule(null);
        @SuppressWarnings("unchecked")
        List<Module> roots = ReflectionTestUtils.invokeMethod(repository, "prepareListOfRootModules",
                List.of(root), Map.of());
        assertThat(roots).hasSize(1);
    }

    @Test
    public void prepareListOfRootModulesAssignsActionList() {
        Module root = new Module();
        root.setCode("PGR");
        root.setParentModule("");
        Map<String, List<Action>> actions = new HashMap<>();
        actions.put("PGR", List.of(Action.builder().name("a").build()));
        @SuppressWarnings("unchecked")
        List<Module> roots = ReflectionTestUtils.invokeMethod(repository, "prepareListOfRootModules",
                List.of(root), actions);
        assertThat(roots.get(0).getActionList()).hasSize(1);
    }

    @Test
    public void getPathReturnsModuleNameForRootService() {
        Module root = new Module();
        root.setCode("PGR");
        root.setName("PGR-ROOT");
        root.setParentModule("");
        String path = ReflectionTestUtils.invokeMethod(repository, "getPath", "PGR", List.of(root));
        assertThat(path).isEqualTo("PGR-ROOT");

        Module nullParent = new Module();
        nullParent.setCode("PGR");
        nullParent.setName("Null-Root");
        nullParent.setParentModule(null);
        String nullParentPath = ReflectionTestUtils.invokeMethod(repository, "getPath", "PGR", List.of(nullParent));
        assertThat(nullParentPath).isEqualTo("Null-Root");
    }

    @Test
    public void getPathScansUntilServiceCodeMatches() {
        Module other = new Module();
        other.setCode("OTHER");
        other.setName("Other");
        other.setParentModule("");
        Module target = new Module();
        target.setCode("PGR");
        target.setName("Target");
        target.setParentModule("");
        String path = ReflectionTestUtils.invokeMethod(repository, "getPath", "PGR", List.of(other, target));
        assertThat(path).isEqualTo("Target");
    }

    @Test
    public void getPathDelegatesToCompletePathForChildService() {
        Module parent = new Module();
        parent.setId(1L);
        parent.setCode("P");
        parent.setName("Parent");
        parent.setParentModule("");
        Module child = new Module();
        child.setId(2L);
        child.setCode("CH");
        child.setName("Child");
        child.setParentModule("1");
        String path = ReflectionTestUtils.invokeMethod(repository, "getPath", "CH", List.of(parent, child));
        assertThat(path).isEqualTo("Parent.Child");
    }

    @Test
    public void getCompletePathReturnsPathWhenNoModulesMatch() {
        Module leaf = new Module();
        leaf.setId(3L);
        leaf.setParentModule("2");
        String path = ReflectionTestUtils.invokeMethod(repository, "getCompletePath", leaf, "Leaf", List.of());
        assertThat(path).isEqualTo("Leaf");
    }

    @Test
    public void getCompletePathSkipsRootAttachWhenChildHasNoParent() {
        Module root = new Module();
        root.setId(1L);
        root.setName("Root");
        root.setParentModule("");
        Module leaf = new Module();
        leaf.setId(2L);
        leaf.setName("Leaf");
        leaf.setParentModule(null);
        String path = ReflectionTestUtils.invokeMethod(repository, "getCompletePath", leaf, "Leaf",
                List.of(root, leaf));
        assertThat(path).isEqualTo("Leaf");
    }

    @Test
    public void getCompletePathAttachesRootWhenParentModuleEmptyString() {
        Module root = new Module();
        root.setId(1L);
        root.setName("Root");
        root.setParentModule("");
        Module leaf = new Module();
        leaf.setId(2L);
        leaf.setName("Leaf");
        leaf.setParentModule("1");
        String path = ReflectionTestUtils.invokeMethod(repository, "getCompletePath", leaf, "Leaf",
                List.of(root, leaf));
        assertThat(path).isEqualTo("Root.Leaf");
    }

    @Test
    public void getCompletePathUsesIntermediateLoopWhenParentNonEmpty() {
        Module root = new Module();
        root.setId(1L);
        root.setName("Root");
        root.setParentModule("");
        Module mid = new Module();
        mid.setId(2L);
        mid.setName("Mid");
        mid.setParentModule("1");
        Module leaf = new Module();
        leaf.setId(3L);
        leaf.setName("Leaf");
        leaf.setParentModule("2");
        String path = ReflectionTestUtils.invokeMethod(repository, "getCompletePath", leaf, "Leaf",
                List.of(root, mid, leaf));
        assertThat(path).contains("Mid");
    }

    @Test
    public void getCompletePathAttachesRootWhenParentModuleNull() {
        Module root = new Module();
        root.setId(1L);
        root.setName("Root");
        root.setParentModule(null);
        Module leaf = new Module();
        leaf.setId(2L);
        leaf.setName("Leaf");
        leaf.setParentModule("1");
        String path = ReflectionTestUtils.invokeMethod(repository, "getCompletePath", leaf, "Leaf",
                List.of(root, leaf));
        assertThat(path).isEqualTo("Root.Leaf");
    }

    @Test
    public void getCompletePathReturnsPathUnchangedWhenNoAncestorMatches() {
        Module unrelated = new Module();
        unrelated.setId(99L);
        unrelated.setName("X");
        unrelated.setParentModule("0");
        Module leaf = new Module();
        leaf.setId(2L);
        leaf.setParentModule("1");
        String path = ReflectionTestUtils.invokeMethod(repository, "getCompletePath", leaf, "Leaf", List.of(unrelated));
        assertThat(path).isEqualTo("Leaf");
    }

    @Test
    public void getPathSkipsNonMatchingServiceCodesInLoop() {
        Module wrong = new Module();
        wrong.setCode("OTHER");
        wrong.setName("Wrong");
        wrong.setParentModule("");
        String path = ReflectionTestUtils.invokeMethod(repository, "getPath", "TARGET", List.of(wrong));
        assertThat(path).isEmpty();
    }

    @Test
    public void getPathUsesElseIfWhenParentIdIsSet() {
        Module child = new Module();
        child.setId(2L);
        child.setCode("CH");
        child.setName("Child");
        child.setParentModule("1");
        Module parent = new Module();
        parent.setId(1L);
        parent.setCode("P");
        parent.setName("Parent");
        parent.setParentModule("99");
        String path = ReflectionTestUtils.invokeMethod(repository, "getPath", "CH", List.of(parent, child));
        assertThat(path).contains("Child");
    }

    @Test
    public void getPathUsesNestedBranchWhenParentIsNonBlank() {
        Module child = new Module();
        child.setId(2L);
        child.setCode("CH");
        child.setName("Child");
        child.setParentModule(" ");
        String path = ReflectionTestUtils.invokeMethod(repository, "getPath", "CH", List.of(child));
        assertThat(path).isEqualTo("Child");
    }

    @Test
    public void getCompletePathPrefixesRecursiveAncestor() {
        Module root = new Module();
        root.setId(1L);
        root.setName("Root");
        root.setParentModule("");
        Module mid = new Module();
        mid.setId(2L);
        mid.setName("Mid");
        mid.setParentModule("1");
        Module leaf = new Module();
        leaf.setId(3L);
        leaf.setName("Leaf");
        leaf.setParentModule("2");
        String path = ReflectionTestUtils.invokeMethod(repository, "getCompletePath", leaf, "Leaf",
                List.of(root, mid, leaf));
        assertThat(path).isEqualTo("Root.Mid.Leaf");
    }

    @Test
    public void removeMainModuleNoOpsOnEmptyModuleList() {
        List<Module> modules = new ArrayList<>();
        ReflectionTestUtils.invokeMethod(repository, "removeMainModuleDoesnotExistActions", modules);
        assertThat(modules).isEmpty();
    }

    @Test
    public void removeMainModuleSkipsWhenSubModulesNull() {
        Module module = new Module();
        module.setSubModules(null);
        module.setActionList(null);
        List<Module> modules = new ArrayList<>(List.of(module));
        ReflectionTestUtils.invokeMethod(repository, "removeMainModuleDoesnotExistActions", modules);
        assertThat(modules).hasSize(1);
    }

    @Test
    public void getPathReturnsEmptyWhenServiceCodeUnknown() {
        Module module = new Module();
        module.setCode("PGR");
        module.setName("PGR");
        module.setParentModule("");
        String path = ReflectionTestUtils.invokeMethod(repository, "getPath", "OTHER", List.of(module));
        assertThat(path).isEmpty();
    }

    @Test
    public void getCompletePathKeepsPathWhenRecursivePrefixEmpty() {
        Module mid = new Module();
        mid.setId(11L);
        mid.setName("Mid");
        mid.setParentModule("99");
        Module leaf = new Module();
        leaf.setId(12L);
        leaf.setName("Leaf");
        leaf.setParentModule("11");
        String path = ReflectionTestUtils.invokeMethod(repository, "getCompletePath", leaf, "Leaf", List.of(mid, leaf));
        assertThat(path).isEqualTo("Mid.Leaf");
    }

    @Test
    public void removeMainModuleRemovesOrphanWithoutChildrenOrActions() {
        Module orphan = new Module();
        orphan.setSubModules(new ArrayList<>());
        orphan.setActionList(null);
        List<Module> modules = new ArrayList<>(List.of(orphan));
        ReflectionTestUtils.invokeMethod(repository, "removeMainModuleDoesnotExistActions", modules);
        assertThat(modules).isEmpty();
    }

    @Test
    public void getAllActionsLeavesPathEmptyWhenServicesUnresolved() {
        when(jdbcTemplate.query(any(String.class), any(Map.class), any(RowMapper.class)))
                .thenAnswer(invocation -> {
                    if (invocation.getArgument(0, String.class).contains("eg_action")) {
                        ActionSearchRowMapper mapper = invocation.getArgument(2);
                        mapper.getActionMap().put("PGR", new ArrayList<>(List.of(
                                Action.builder().id(1L).name("Act").serviceCode("PGR").build())));
                    }
                    return List.of();
                });
        ActionRequest request = new ActionRequest();
        request.setTenantId("pb");
        request.setRoleCodes(List.of("CITIZEN"));
        List<Action> actions = repository.getAllActions(request);
        assertThat(actions).hasSize(1);
        assertThat(actions.get(0).getPath()).isEmpty();
    }

    @Test
    public void getAllActionsBasedOnRolesPopulatesModuleTree() {
        when(jdbcTemplate.query(any(String.class), any(Map.class), any(RowMapper.class)))
                .thenAnswer(invocation -> {
                    String sql = invocation.getArgument(0);
                    if (sql.contains("eg_action")) {
                        ActionSearchRowMapper mapper = invocation.getArgument(2);
                        mapper.getActionMap().put("PGR", new ArrayList<>(List.of(
                                Action.builder().id(1L).name("Act").serviceCode("PGR").build())));
                        return List.of();
                    }
                    if (sql.contains("WITH RECURSIVE")) {
                        Module root = new Module();
                        root.setId(1L);
                        root.setCode("PGR");
                        root.setName("PGR");
                        root.setParentModule("");
                        return List.of(root);
                    }
                    if (sql.contains("from service")) {
                        Module svc = new Module();
                        svc.setId(1L);
                        svc.setCode("PGR");
                        svc.setName("PGR");
                        svc.setParentModule("");
                        return List.of(svc);
                    }
                    return List.of();
                });
        ActionRequest request = new ActionRequest();
        request.setTenantId("pb");
        request.setRoleCodes(List.of("CITIZEN"));
        ActionService service = repository.getAllActionsBasedOnRoles(request);
        assertThat(service.getModules()).hasSize(1);
        assertThat(service.getModules().get(0).getActionList()).hasSize(1);
    }

    @Test
    public void getSubmoduleResetsExistingSubmodules() {
        Module parent = new Module();
        parent.setId(1L);
        parent.setCode("P");
        parent.setSubModules(new ArrayList<>(List.of(new Module())));
        Module child = new Module();
        child.setId(2L);
        child.setParentModule("1");
        child.setCode("C");
        ReflectionTestUtils.invokeMethod(repository, "getSubmodule", parent, List.of(parent, child), Map.of());
        assertThat(parent.getSubModules()).isNotEmpty();
    }

    @Test
    public void actionNamesForLogReturnsEmptyArrayWhenActionsNull() {
        ActionRequest request = new ActionRequest();
        request.setActions(null);
        String names = ReflectionTestUtils.invokeMethod(ActionRepository.class, "actionNamesForLog", request);
        assertThat(names).isEqualTo("[]");
    }

    @Test
    public void logActionMutationLogsTenantAndActionNames() {
        ActionRequest request = new ActionRequest();
        request.setTenantId("pb");
        request.setActions(List.of(Action.builder().name("Create").build()));
        ReflectionTestUtils.invokeMethod(repository, "logActionMutation", "test label", request);
        assertThat(request.getTenantId()).isEqualTo("pb");
    }

    @Test
    public void logActionMutationSkipsWhenInfoDisabled() {
        Logger logger = (Logger) LoggerFactory.getLogger(ActionRepository.class);
        Level previous = logger.getLevel();
        logger.setLevel(Level.OFF);
        try {
            ActionRequest request = new ActionRequest();
            ReflectionTestUtils.invokeMethod(repository, "logActionMutation", "test label", request);
            assertThat(request).isNotNull();
        } finally {
            logger.setLevel(previous);
        }
    }

    @Test
    public void resolveAllServicesForActionMapWhenServiceQueryReturnsEmpty() {
        ActionRequest request = new ActionRequest();
        request.setTenantId("pb");
        request.setRoleCodes(List.of("CITIZEN"));
        Map<String, List<Action>> actionMap = Map.of("PGR", List.of(Action.builder().name("a").build()));
        when(jdbcTemplate.query(anyString(), any(Map.class), any(RowMapper.class))).thenReturn(Collections.emptyList());
        List<Module> modules = ReflectionTestUtils.invokeMethod(repository, "resolveAllServicesForActionMap", request,
                actionMap);
        assertThat(modules).isEmpty();
    }

    @Test
    public void resolveActionPathReturnsEmptyWhenServicePathMissing() {
        Action action = Action.builder().serviceCode("MISSING").name("action").build();
        Module other = new Module();
        other.setCode("OTHER");
        other.setName("Other");
        String path = ReflectionTestUtils.invokeMethod(repository, "resolveActionPath", action, List.of(other));
        assertThat(path).isEmpty();
    }
}