package org.egov.wf.repository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;

import java.util.HashMap;
import java.util.LinkedList;
import java.util.List;
import java.util.Map;

import org.egov.wf.config.WorkflowConfig;
import org.egov.wf.repository.querybuilder.BusinessServiceQueryBuilder;
import org.egov.wf.repository.rowmapper.BusinessServiceRowMapper;
import org.egov.wf.service.MDMSService;
import org.egov.wf.web.models.Action;
import org.egov.wf.web.models.BusinessService;
import org.egov.wf.web.models.BusinessServiceSearchCriteria;
import org.egov.wf.web.models.State;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.ResultSetExtractor;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class BusinessServiceRepositoryCoverageTest {

    @Mock
    private BusinessServiceQueryBuilder queryBuilder;
    @Mock
    private JdbcTemplate jdbcTemplate;
    @Mock
    private BusinessServiceRowMapper rowMapper;
    @Mock
    private WorkflowConfig config;
    @Mock
    private MDMSService mdmsService;

    private BusinessServiceRepository repository;

    @BeforeEach
    void setUp() {
        repository = new BusinessServiceRepository(queryBuilder, jdbcTemplate, rowMapper, config, mdmsService);
        when(config.getStateLevelTenantId()).thenReturn("pb");
    }

    @Test
    void getBusinessServices_queriesStateAndTenantServicesSeparately() {
        Map<String, Boolean> mapping = new HashMap<>();
        mapping.put("TL", true);
        mapping.put("PT", false);
        when(mdmsService.getStateLevelMapping()).thenReturn(mapping);
        when(queryBuilder.getBusinessServices(any(BusinessServiceSearchCriteria.class), any()))
                .thenReturn("bs-sql");

        BusinessService stateService = businessService("pb", "TL");
        BusinessService tenantService = businessService("pb.amritsar", "PT");
        when(jdbcTemplate.query(anyString(), any(Object[].class), any(ResultSetExtractor.class)))
                .thenReturn(List.of(stateService))
                .thenReturn(List.of(tenantService));

        BusinessServiceSearchCriteria criteria = new BusinessServiceSearchCriteria();
        criteria.setTenantId("pb.amritsar");
        criteria.setBusinessServices(List.of("TL", "PT"));

        List<BusinessService> results = repository.getBusinessServices(criteria);
        assertThat(results).containsExactly(stateService, tenantService);
    }

    @Test
    void getBusinessServices_treatsMissingMappingAsStateLevel() {
        when(mdmsService.getStateLevelMapping()).thenReturn(new HashMap<>());
        when(queryBuilder.getBusinessServices(any(BusinessServiceSearchCriteria.class), any()))
                .thenReturn("bs-sql");
        BusinessService stateService = businessService("pb", "NEW");
        when(jdbcTemplate.query(anyString(), any(Object[].class), any(ResultSetExtractor.class)))
                .thenReturn(List.of(stateService));

        BusinessServiceSearchCriteria criteria = new BusinessServiceSearchCriteria();
        criteria.setTenantId("pb.amritsar");
        criteria.setBusinessServices(List.of("NEW"));

        assertThat(repository.getBusinessServices(criteria)).containsExactly(stateService);
    }

    @Test
    void getRoleTenantAndStatusMapping_buildsRoleToTenantStatusMapAndFiltersByMdms() {
        Map<String, Boolean> mapping = new HashMap<>();
        mapping.put("TL", true);
        mapping.put("PT", false);
        when(mdmsService.getStateLevelMapping()).thenReturn(mapping);
        when(queryBuilder.getBusinessServices(any(BusinessServiceSearchCriteria.class), any()))
                .thenReturn("all-bs-sql");

        State state = State.builder()
                .uuid("state-uuid-1")
                .actions(List.of(Action.builder().roles(List.of("EMPLOYEE", "TL_ADMIN")).build()))
                .build();
        BusinessService includedState = BusinessService.builder()
                .tenantId("pb")
                .businessService("TL")
                .states(List.of(state))
                .build();
        BusinessService excludedTenant = BusinessService.builder()
                .tenantId("pb")
                .businessService("PT")
                .states(List.of(State.builder().uuid("tenant-wrong-level").build()))
                .build();
        BusinessService includedTenant = BusinessService.builder()
                .tenantId("pb.amritsar")
                .businessService("PT")
                .states(List.of(State.builder()
                        .uuid("tenant-uuid-1")
                        .actions(List.of(Action.builder().roles(List.of("CITIZEN")).build()))
                        .build()))
                .build();

        when(jdbcTemplate.query(anyString(), any(Object[].class), any(ResultSetExtractor.class)))
                .thenReturn(List.of(includedState, excludedTenant, includedTenant));

        Map<String, Map<String, List<String>>> roleMapping = repository.getRoleTenantAndStatusMapping();

        assertThat(roleMapping.get("EMPLOYEE").get("pb")).containsExactly("state-uuid-1");
        assertThat(roleMapping.get("CITIZEN").get("pb.amritsar")).containsExactly("tenant-uuid-1");
        assertThat(roleMapping.get("TL_ADMIN").get("pb")).containsExactly("state-uuid-1");
    }

    private BusinessService businessService(String tenantId, String code) {
        return BusinessService.builder()
                .tenantId(tenantId)
                .businessService(code)
                .states(new LinkedList<>())
                .build();
    }
}
