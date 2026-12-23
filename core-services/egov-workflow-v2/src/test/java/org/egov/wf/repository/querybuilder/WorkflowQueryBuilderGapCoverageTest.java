package org.egov.wf.repository.querybuilder;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;

import org.egov.common.contract.request.RequestInfo;
import org.egov.common.contract.request.User;
import org.egov.wf.config.WorkflowConfig;
import org.egov.wf.web.models.ProcessInstanceSearchCriteria;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

class WorkflowQueryBuilderGapCoverageTest {

    private WorkflowConfig config;
    private WorkflowQueryBuilder builder;

    @BeforeEach
    void setUp() {
        config = new WorkflowConfig();
        config.setDefaultLimit(10);
        config.setDefaultOffset(0);
        config.setMaxSearchLimit(50);
        config.setAssignedOnly(false);
        builder = new WorkflowQueryBuilder(config);
        ReflectionTestUtils.setField(builder, "isFuzzyEnabled", true);
    }

    @Test
    void searchQueryWithoutPaginationCoversOptionalClauses() {
        ProcessInstanceSearchCriteria criteria = baseCriteria();
        criteria.setHistory(false);
        criteria.setBusinessService("BS");
        criteria.setTenantSpecifiStatus(List.of("pb:ACTIVE"));
        criteria.setStatus(List.of("ACTIVE"));
        criteria.setIsNearingSlaCount(true);
        criteria.setSlotPercentageSlaLimit(99L);
        criteria.setAssignee("user-1");

        List<Object> params = new ArrayList<>();
        String sql = builder.getProcessInstanceCount(criteria, params, false);

        assertThat(sql).contains("lastmodifiedTime").contains("CONCAT").contains("BETWEEN").contains("asg.assignee");
        assertThat(params).isNotEmpty();
    }

    @Test
    void processInstanceIdsUsesFuzzyBusinessIdMatch() {
        ProcessInstanceSearchCriteria criteria = baseCriteria();
        criteria.setHistory(true);
        criteria.setBusinessIds(List.of("BIZ"));

        String sql = builder.getProcessInstanceIds(criteria, new ArrayList<>());

        assertThat(sql).contains("LIKE ANY");
    }

    @Test
    void inboxIdQueryTenantSpecificStatusBranch() {
        ProcessInstanceSearchCriteria criteria = baseCriteria();
        criteria.setAssignee("user-1");
        criteria.setIsAssignedToMeCount(false);
        criteria.setTenantSpecifiStatus(List.of("pb:ST1"));
        criteria.setStatus(List.of("ST1"));

        List<Object> params = new ArrayList<>();
        String sql = builder.getInboxIdQuery(criteria, params, false);

        assertThat(sql).contains("pi_outer.status");
        assertThat(params.size()).isGreaterThan(2);
    }

    @Test
    void inboxIdQueryBparegModuleBranch() {
        ProcessInstanceSearchCriteria criteria = baseCriteria();
        criteria.setModuleName("BPAREG");
        criteria.setAssignee("user-1");
        criteria.setStatusesIrrespectiveOfTenant(List.of("PENDING"));
        criteria.setIsAssignedToMeCount(false);

        List<Object> params = new ArrayList<>();
        String sql = builder.getInboxIdQuery(criteria, params, true);

        assertThat(sql).contains("LIMIT").contains("pi_outer.status IN");
    }

    @Test
    void inboxIdCountWrapsQuery() {
        ProcessInstanceSearchCriteria criteria = baseCriteria();
        criteria.setIsAssignedToMeCount(true);
        criteria.setAssignee("user-1");

        String sql = builder.getInboxIdCount(criteria, new ArrayList<>());

        assertThat(sql).contains("count(DISTINCT id)");
    }

    @Test
    void autoEscalatedFinalQueryWithAssigneeFilter() {
        ProcessInstanceSearchCriteria criteria = baseCriteria();
        criteria.setBusinessIds(List.of("B1"));
        criteria.setBusinessService("TL");
        criteria.setIsEscalatedCount(false);
        criteria.setLimit(5);
        criteria.setOffset(0);

        RequestInfo requestInfo = RequestInfo.builder()
                .userInfo(User.builder().uuid("emp-uuid").build())
                .build();

        String sql = builder.getAutoEscalatedApplicationsFinalQuery(requestInfo, criteria, new ArrayList<>());

        assertThat(sql).contains("asg = ?").contains("LIMIT");
    }

    @Test
    void inboxBusinessIdsAndStatusCounts() {
        ProcessInstanceSearchCriteria criteria = baseCriteria();
        criteria.setAssignee("creator");
        criteria.setBusinessService("BS");

        ArrayList<Object> params = new ArrayList<>();
        String bizQuery = builder.getInboxApplicationsBusinessIdsQuery(criteria, params);
        assertThat(bizQuery).contains("businessid");

        assertThat(builder.getInboxCount(criteria, new ArrayList<>(), true)).contains("applicationStatus");
        assertThat(builder.getProcessInstanceCount(criteria, new ArrayList<>(), true)).contains("cq.applicationStatus");
    }

    @Test
    void inboxQueryWithAssignedOnlyConfig() {
        config.setAssignedOnly(true);
        ProcessInstanceSearchCriteria criteria = baseCriteria();
        criteria.setIsAssignedToMeCount(false);
        criteria.setAssignee("user-1");

        String sql = builder.getInboxIdQuery(criteria, new ArrayList<>(), false);
        assertThat(sql).contains("assignee");
    }

    @Test
    void dashboardQueriesIncludeCreatedByFilter() {
        ProcessInstanceSearchCriteria criteria = baseCriteria();
        criteria.setCreatedBy("creator-uuid");
        criteria.setStatus(List.of("APPLIED"));
        criteria.setFromDate(1L);
        criteria.setToDate(2L);
        criteria.setHistory(true);

        List<Object> params = new ArrayList<>();
        String countSql = builder.getDashboardProcessInstanceCount(criteria, params);
        String searchSql = builder.getDashboardProcessInstanceIds(criteria, new ArrayList<>(), true);

        assertThat(countSql).contains("count");
        assertThat(searchSql).contains("createdby").containsIgnoringCase("limit");
    }

    @Test
    void dashboardProcessInstanceIdsNonHistoryFuzzyPath() {
        ProcessInstanceSearchCriteria criteria = baseCriteria();
        criteria.setHistory(false);
        criteria.setBusinessIds(List.of("B1"));
        criteria.setIds(List.of("id-1"));
        criteria.setAssignee("user-1");
        criteria.setModuleName("TL");
        criteria.setBusinessService("BS");

        String sql = builder.getDashboardProcessInstanceIds(criteria, new ArrayList<>(), false);
        criteria.setCreatedByUUID("creator-1");
        sql = builder.getDashboardProcessInstanceIds(criteria, new ArrayList<>(), true);
        assertThat(sql).contains("LIKE ANY").contains("modulename").contains("createdby").contains("OFFSET");
    }

    @Test
    void dashboardCountAndSearchWithNullHistoryDoNotThrow() {
        ProcessInstanceSearchCriteria criteria = baseCriteria();
        criteria.setHistory(null);
        criteria.setTenantId("pb");

        List<Object> countParams = new ArrayList<>();
        String countSql = builder.getDashboardProcessInstanceCount(criteria, countParams);
        assertThat(countSql).contains("lastmodifiedTime").contains("tenantid");

        String searchSql = builder.getDashboardProcessInstanceIds(criteria, new ArrayList<>(), false);
        assertThat(searchSql).contains("AND pi_outer.tenantid");
    }

    @Test
    void dashboardSearchQueryById() {
        List<Object> params = new ArrayList<>();
        String sql = builder.getDashboardProcessInstanceSearchQueryById(List.of("a", "b"), params);
        assertThat(sql).contains("pi.id IN");
        assertThat(params).hasSize(2);
    }

    private static ProcessInstanceSearchCriteria baseCriteria() {
        ProcessInstanceSearchCriteria criteria = new ProcessInstanceSearchCriteria();
        criteria.setTenantId("pb.amritsar");
        criteria.setHistory(true);
        criteria.setLimit(10);
        criteria.setOffset(0);
        return criteria;
    }
}
