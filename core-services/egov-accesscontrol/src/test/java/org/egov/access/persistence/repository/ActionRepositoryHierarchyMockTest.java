package org.egov.access.persistence.repository;

import org.egov.access.domain.model.Action;
import org.egov.access.persistence.repository.rowmapper.ActionSearchRowMapper;
import org.egov.access.persistence.repository.rowmapper.ModuleSearchRowMapper;
import org.egov.access.web.contract.action.ActionRequest;
import org.egov.access.web.contract.action.Module;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.mockito.Mock;
import org.mockito.junit.MockitoJUnitRunner;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.jdbc.core.namedparam.SqlParameterSource;
import org.springframework.web.client.RestTemplate;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.Mockito.when;

@RunWith(MockitoJUnitRunner.class)
public class ActionRepositoryHierarchyMockTest {

    @Mock
    private NamedParameterJdbcTemplate jdbcTemplate;
    @Mock
    private RestTemplate restTemplate;

    private ActionRepository repository;

    @Before
    public void setUp() {
        repository = new ActionRepository(jdbcTemplate, restTemplate,
                "", "", "", "http://mdms/", "$.ra", "$.a", "ram", "atm", "am", "ramaster", "amaster", "$.test.");
    }

    @Test
    public void getAllActionsBasedOnRolesBuildsHierarchy() {
        Module root = module(10L, "PGR", "PGR", "");
        Module child = module(11L, "PgrComp", "Complaints", "10");
        stubJdbcHierarchy(root, child);

        ActionRequest request = request(false);
        assertThat(repository.getAllActionsBasedOnRoles(request).getModules()).isNotEmpty();
    }

    @Test
    public void getAllActionsBasedOnRolesWithoutEnabledFilter() {
        Module root = module(10L, "PGR", "Root", "");
        stubJdbcHierarchy(root, root);

        assertThat(repository.getAllActionsBasedOnRoles(request(null)).getModules()).isNotEmpty();
    }

    @Test
    public void getAllActionsMapsMultipleActionsInServiceBucket() {
        when(jdbcTemplate.query(any(String.class), any(Map.class), any(RowMapper.class)))
                .thenAnswer(invocation -> {
                    String sql = invocation.getArgument(0);
                    if (sql.contains("eg_action")) {
                        ActionSearchRowMapper mapper = invocation.getArgument(2);
                        mapper.getActionMap().put("PGR", new ArrayList<>(List.of(
                                Action.builder().id(1L).name("One").serviceCode("PGR").build(),
                                Action.builder().id(2L).name("Two").serviceCode("PGR").build())));
                    }
                    return List.of();
                });

        assertThat(repository.getAllActions(request(null))).hasSize(2);
    }

    @Test
    public void getAllActionsSetsPathAndClearsWhenChildMatches() {
        Module root = module(10L, "PGR", "Root", "99");
        Module other = module(11L, "PGR", "Root", "1");
        stubJdbcHierarchy(root, other);

        List<Action> actions = repository.getAllActions(request(null));
        assertThat(actions).hasSize(1);
        assertThat(actions.get(0).getPath()).isEmpty();
    }

    @Test
    public void getAllActionsBuildsPathWhenRootParentIsNull() {
        Module root = module(10L, "PGR", "Services", null);
        stubJdbcHierarchy(root, root);

        List<Action> actions = repository.getAllActions(request(null));
        assertThat(actions.get(0).getPath()).isEqualTo("Services.Act");
    }

    @Test
    public void getAllActionsBasedOnRolesWhenAllServicesQueryEmpty() {
        when(jdbcTemplate.query(any(String.class), any(Map.class), any(RowMapper.class)))
                .thenAnswer(invocation -> {
                    String sql = invocation.getArgument(0);
                    if (sql.contains("eg_action")) {
                        ActionSearchRowMapper mapper = invocation.getArgument(2);
                        mapper.getActionMap().put("PGR", new ArrayList<>(List.of(
                                Action.builder().id(1L).name("Act").serviceCode("PGR").build())));
                        return List.of();
                    }
                    if (sql.contains("from service")) {
                        return List.of(module(10L, "PGR", "PGR", ""));
                    }
                    if (sql.contains("WITH RECURSIVE")) {
                        return List.of();
                    }
                    return List.of();
                });

        assertThat(repository.getAllActionsBasedOnRoles(request(null)).getModules()).isEmpty();
    }

    @Test
    public void getAllActionsReturnsEmptyWhenNoMappedActions() {
        when(jdbcTemplate.query(any(String.class), any(Map.class), any(RowMapper.class))).thenReturn(List.of());
        assertThat(repository.getAllActions(request(null))).isEmpty();
    }

    @Test
    public void getAllActionsClearsPathWhenMatchedModuleHasEmptyParentRef() {
        Module root = module(10L, "PGR", "Root", "");
        stubJdbcHierarchy(root, root);
        List<Action> actions = repository.getAllActions(request(null));
        assertThat(actions.get(0).getPath()).isEmpty();
    }

    @Test
    public void getAllActionsSkipsPathClearingLoopWhenPathEmpty() {
        when(jdbcTemplate.query(any(String.class), any(Map.class), any(RowMapper.class)))
                .thenAnswer(invocation -> {
                    if (invocation.getArgument(0, String.class).contains("eg_action")) {
                        ActionSearchRowMapper mapper = invocation.getArgument(2);
                        mapper.getActionMap().put("UNKNOWN", new ArrayList<>(List.of(
                                Action.builder().id(1L).name("Act").serviceCode("UNKNOWN").build())));
                    }
                    return List.of();
                });
        assertThat(repository.getAllActions(request(null)).get(0).getPath()).isEmpty();
    }

    @Test
    public void getAllActionsDoesNotClearPathWhenFirstSegmentNameDiffers() {
        Module root = module(10L, "PGR", "PGR-Label", null);
        stubJdbcHierarchy(root, root);
        List<Action> actions = repository.getAllActions(request(null));
        assertThat(actions.get(0).getPath()).isEqualTo("PGR-Label.Act");
    }

    @Test
    public void getAllActionsRetainsPathWhenSegmentMatchesAndParentNull() {
        Module root = module(10L, "PGR", "Seg", null);
        Module noise = module(11L, "NOISE", "Noise", "1");
        when(jdbcTemplate.query(any(String.class), any(Map.class), any(RowMapper.class)))
                .thenAnswer(invocation -> {
                    String sql = invocation.getArgument(0);
                    if (sql.contains("eg_action")) {
                        ActionSearchRowMapper mapper = invocation.getArgument(2);
                        mapper.getActionMap().put("PGR", new ArrayList<>(List.of(
                                Action.builder().id(1L).name("Act").serviceCode("PGR").build())));
                        return List.of();
                    }
                    if (sql.contains("WITH RECURSIVE") || sql.contains("from service")) {
                        return List.of(root, noise);
                    }
                    return List.of();
                });
        assertThat(repository.getAllActions(request(null)).get(0).getPath()).isEqualTo("Seg.Act");
    }

    @Test
    public void getAllActionsBasedOnRolesWhenServiceListNonEmpty() {
        Module root = module(10L, "PGR", "PGR", "");
        Module child = module(11L, "PgrComp", "Complaints", "10");
        stubJdbcHierarchy(root, child);
        assertThat(repository.getAllActionsBasedOnRoles(request(false)).getModules()).isNotEmpty();
    }

    @Test
    public void getAllActionsWhenNoModulesStillReturnsActions() {
        when(jdbcTemplate.query(any(String.class), any(Map.class), any(RowMapper.class)))
                .thenAnswer(invocation -> {
                    String sql = invocation.getArgument(0);
                    if (sql.contains("eg_action")) {
                        ActionSearchRowMapper mapper = invocation.getArgument(2);
                        mapper.getActionMap().put("PGR", new ArrayList<>(List.of(
                                Action.builder().id(1L).name("Act").serviceCode("PGR").build())));
                    }
                    return List.of();
                });

        List<Action> actions = repository.getAllActions(request(null));
        assertThat(actions).hasSize(1);
        assertThat(actions.get(0).getPath()).isEmpty();
    }

    private void stubJdbcHierarchy(Module root, Module child) {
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
                        return List.of(root, child);
                    }
                    if (sql.contains("from service")) {
                        return List.of(root);
                    }
                    return List.of();
                });
    }

    private static ActionRequest request(Boolean enabled) {
        ActionRequest request = new ActionRequest();
        request.setTenantId("ap.public");
        request.setRoleCodes(List.of("CITIZEN"));
        request.setEnabled(enabled);
        return request;
    }

    private static Module module(long id, String code, String name, String parent) {
        Module module = new Module();
        module.setId(id);
        module.setCode(code);
        module.setName(name);
        module.setParentModule(parent);
        module.setSubModules(new ArrayList<>());
        return module;
    }
}