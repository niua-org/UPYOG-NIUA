package org.egov.wf.repository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.egov.common.contract.request.RequestInfo;
import org.egov.wf.repository.querybuilder.WorkflowQueryBuilder;
import org.egov.wf.repository.rowmapper.WorkflowRowMapper;
import org.egov.wf.web.models.DashboardProcessInstanceResponse;
import org.egov.wf.web.models.ProcessInstance;
import org.egov.wf.web.models.ProcessInstanceSearchCriteria;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.ResultSetExtractor;
import org.springframework.jdbc.core.RowMapper;

@ExtendWith(MockitoExtension.class)
class WorKflowRepositoryCoverageTest {

    @Mock
    private WorkflowQueryBuilder queryBuilder;
    @Mock
    private JdbcTemplate jdbcTemplate;
    @Mock
    private WorkflowRowMapper rowMapper;

    private WorKflowRepository repository;

    @BeforeEach
    void setUp() {
        repository = new WorKflowRepository(queryBuilder, jdbcTemplate, rowMapper);
    }

    @Test
    void getInboxStatusCount_delegatesToQueryForList() {
        when(queryBuilder.getInboxCount(any(), any(), anyBoolean())).thenReturn("status-count-sql");
        List<Map<String, Object>> rows = List.of(new LinkedHashMap<>());
        when(jdbcTemplate.queryForList(anyString(), any(Object[].class))).thenReturn(rows);

        assertThat(repository.getInboxStatusCount(criteria())).isSameAs(rows);
    }

    @Test
    void getProcessInstancesStatusCount_delegatesToQueryForList() {
        when(queryBuilder.getProcessInstanceCount(any(), any(), anyBoolean())).thenReturn("pi-status-count-sql");
        List<Map<String, Object>> rows = List.of(new LinkedHashMap<>());
        when(jdbcTemplate.queryForList(anyString(), any(Object[].class))).thenReturn(rows);

        assertThat(repository.getProcessInstancesStatusCount(criteria())).isSameAs(rows);
    }

    @Test
    void getDashboardApplicationCount_returnsQueryForObjectResult() {
        when(queryBuilder.getDashboardProcessInstanceCount(any(), any())).thenReturn("dash-count-sql");
        when(jdbcTemplate.queryForObject(anyString(), any(Object[].class), any(Class.class))).thenReturn(9);

        assertThat(repository.getDashboardApplicationCount(criteria())).isEqualTo(9);
    }

    @Test
    void getDashboardApplications_returnsEmptyWhenNoIds() {
        when(queryBuilder.getDashboardProcessInstanceIds(any(), any(), anyBoolean())).thenReturn("dash-ids-sql");
        when(jdbcTemplate.query(anyString(), any(Object[].class), any(RowMapper.class))).thenReturn(List.of());

        assertThat(repository.getDashboardApplications(criteria())).isEmpty();
    }

    @Test
    void getDashboardApplications_mapsRowsWithRowMapper() {
        when(queryBuilder.getDashboardProcessInstanceIds(any(), any(), anyBoolean())).thenReturn("dash-ids-sql");
        when(queryBuilder.getDashboardProcessInstanceSearchQueryById(any(), any())).thenReturn("dash-details-sql");

        ProcessInstance instance = ProcessInstance.builder()
                .id("pi-1")
                .tenantId("pb")
                .businessService("TL")
                .businessId("B-1")
                .action("FORWARD")
                .moduleName("TL")
                .build();

        stubJdbcQueryBySql("dash-ids-sql", List.of("pi-1"), List.of(instance));

        List<ProcessInstance> result = repository.getDashboardApplications(criteria());
        assertThat(result).containsExactly(instance);
    }

    @Test
    void getDashboardApplicationsWithCount_returnsEmptyWhenNoIds() {
        when(queryBuilder.getDashboardProcessInstanceIds(any(), any(), anyBoolean())).thenReturn("dash-all-ids");
        when(jdbcTemplate.query(anyString(), any(Object[].class), any(RowMapper.class))).thenReturn(List.of());

        DashboardProcessInstanceResponse response = repository.getDashboardApplicationsWithCount(criteria());
        assertThat(response.getTotalCount()).isZero();
        assertThat(response.getProcessInstances()).isEmpty();
    }

    @Test
    void getDashboardApplicationsWithCount_returnsEmptyPageWhenOffsetBeyondTotal() {
        ProcessInstanceSearchCriteria criteria = criteria();
        criteria.setOffset(5);
        criteria.setLimit(10);

        when(queryBuilder.getDashboardProcessInstanceIds(any(), any(), anyBoolean())).thenReturn("dash-all-ids");
        when(jdbcTemplate.query(anyString(), any(Object[].class), any(RowMapper.class)))
                .thenReturn(Arrays.asList("id-1", "id-2"));

        DashboardProcessInstanceResponse response = repository.getDashboardApplicationsWithCount(criteria);
        assertThat(response.getTotalCount()).isEqualTo(2);
        assertThat(response.getProcessInstances()).isEmpty();
    }

    @Test
    void getDashboardApplicationsWithCount_slicesIdsAndMapsDashboardInstances() {
        ProcessInstanceSearchCriteria criteria = criteria();
        criteria.setOffset(1);
        criteria.setLimit(1);

        ProcessInstance instance = ProcessInstance.builder()
                .id("pi-2")
                .tenantId("pb")
                .businessService("TL")
                .businessId("B-2")
                .action("APPROVE")
                .moduleName("TL")
                .build();

        when(queryBuilder.getDashboardProcessInstanceIds(any(), any(), anyBoolean())).thenReturn("dash-all-ids");
        when(queryBuilder.getDashboardProcessInstanceSearchQueryById(any(), any())).thenReturn("dash-page-sql");
        stubJdbcQueryBySql("dash-all-ids", List.of("id-1", "id-2", "id-3"), List.of(instance));

        DashboardProcessInstanceResponse response = repository.getDashboardApplicationsWithCount(criteria);
        assertThat(response.getTotalCount()).isEqualTo(3);
        assertThat(response.getProcessInstances()).hasSize(1);
        assertThat(response.getProcessInstances().get(0).getId()).isEqualTo("pi-2");
    }

    @Test
    void fetchEscalatedApplicationsBusinessIdsFromDb_invokesJdbcQuery() {
        when(queryBuilder.getAutoEscalatedApplicationsFinalQuery(any(), any(), any()))
                .thenReturn("escalated-sql");
        when(jdbcTemplate.query(anyString(), any(Object[].class), any(RowMapper.class))).thenReturn(List.of("BIZ-99"));

        List<String> ids = repository.fetchEscalatedApplicationsBusinessIdsFromDb(new RequestInfo(), criteria());
        assertThat(ids).containsExactly("BIZ-99");
    }

  private void stubJdbcQueryBySql(String idQuery, List<String> ids, List<ProcessInstance> instances) {
        when(jdbcTemplate.query(anyString(), any(Object[].class), any(RowMapper.class))).thenAnswer(invocation -> {
            if (idQuery.equals(invocation.getArgument(0))) {
                return ids;
            }
            return instances;
        });
        when(jdbcTemplate.query(anyString(), any(Object[].class), any(ResultSetExtractor.class))).thenAnswer(invocation -> {
            if (idQuery.equals(invocation.getArgument(0))) {
                return ids;
            }
            return instances;
        });
    }

    private ProcessInstanceSearchCriteria criteria() {
        ProcessInstanceSearchCriteria criteria = new ProcessInstanceSearchCriteria();
        criteria.setTenantId("pb.amritsar");
        criteria.setStatus(new ArrayList<>(List.of("OPEN")));
        return criteria;
    }
}
