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

class WorkflowQueryBuilderTest {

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
        ReflectionTestUtils.setField(builder, "isFuzzyEnabled", false);
    }

    @Test
    void getProcessInstanceIdsWithHistoryAndAssigneeIncludesPagination() {
        ProcessInstanceSearchCriteria criteria = baseCriteria();
        criteria.setHistory(true);
        criteria.setAssignee("user-1");
        criteria.setLimit(5);
        criteria.setOffset(2);

        List<Object> params = new ArrayList<>();
        String sql = builder.getProcessInstanceIds(criteria, params);

        assertThat(sql).contains("pi_outer.tenantid=?");
        assertThat(sql).contains("asg_inner.assignee = ?");
        assertThat(sql).contains("OFFSET ?");
        assertThat(params).contains("tenant-1", "user-1", 2, 5);
    }

    @Test
    void getProcessInstanceIdsWithoutHistoryAddsLatestRecordPredicate() {
        ProcessInstanceSearchCriteria criteria = baseCriteria();
        criteria.setHistory(false);
        criteria.setBusinessIds(List.of("BIZ-1"));
        criteria.setStatus(List.of("st-1"));

        String sql = builder.getProcessInstanceIds(criteria, new ArrayList<>());

        assertThat(sql).contains("max(lastmodifiedTime)");
        assertThat(sql).contains("pi_outer.businessId IN");
    }

    @Test
    void getProcessInstanceIdsUsesFuzzyBusinessIdWhenEnabled() {
        ReflectionTestUtils.setField(builder, "isFuzzyEnabled", true);
        ProcessInstanceSearchCriteria criteria = baseCriteria();
        criteria.setHistory(true);
        criteria.setBusinessIds(List.of("BIZ"));

        List<Object> params = new ArrayList<>();
        String sql = builder.getProcessInstanceIds(criteria, params);

        assertThat(sql).contains("LIKE ANY");
        assertThat(params).contains("%BIZ%");
    }

    @Test
    void getProcessInstanceSearchQueryByIdOrdersByLastModified() {
        List<Object> params = new ArrayList<>();
        String sql = builder.getProcessInstanceSearchQueryById(List.of("id-1", "id-2"), params);

        assertThat(sql).contains("pi.id IN (");
        assertThat(params).containsExactly("id-1", "id-2");
    }

    @Test
    void getInboxIdQueryAssignedToMeCountBranch() {
        ProcessInstanceSearchCriteria criteria = inboxCriteria();
        criteria.setIsAssignedToMeCount(true);

        String sql = builder.getInboxIdQuery(criteria, new ArrayList<>(), true);

        assertThat(sql).contains("asg_inner.assignee = ?");
        assertThat(sql).contains("OFFSET ?");
    }

    @Test
    void getInboxIdQueryTenantSpecificStatusOrClause() {
        ProcessInstanceSearchCriteria criteria = inboxCriteria();
        criteria.setTenantSpecifiStatus(List.of("tenant-1:OPEN"));
        criteria.setStatus(List.of("OPEN"));

        String sql = builder.getInboxIdQuery(criteria, new ArrayList<>(), false);

        assertThat(sql).contains("pi_outer.tenantid || ':' || pi_outer.status");
    }

    @Test
    void getInboxIdQueryBparegModuleUsesStatusesIrrespectiveOfTenant() {
        ProcessInstanceSearchCriteria criteria = inboxCriteria();
        criteria.setModuleName("BPAREG");
        criteria.setStatusesIrrespectiveOfTenant(List.of("PENDING"));

        String sql = builder.getInboxIdQuery(criteria, new ArrayList<>(), false);

        assertThat(sql).contains("pi_outer.status IN");
    }

    @Test
    void getInboxIdQueryNearingSlaAddsBetweenClause() {
        ProcessInstanceSearchCriteria criteria = inboxCriteria();
        criteria.setIsNearingSlaCount(true);
        criteria.setSlotPercentageSlaLimit(5000L);

        List<Object> params = new ArrayList<>();
        String sql = builder.getInboxIdQuery(criteria, params, false);

        assertThat(sql).contains("BETWEEN ? AND ?");
        assertThat(params).contains(0L, 5000L);
    }

    @Test
    void getInboxCountWrapsStatusCountWhenRequested() {
        ProcessInstanceSearchCriteria criteria = inboxCriteria();

        String statusCount = builder.getInboxCount(criteria, new ArrayList<>(), true);
        String plainCount = builder.getInboxCount(criteria, new ArrayList<>(), false);

        assertThat(statusCount).contains("GROUP BY cq.applicationStatus");
        assertThat(plainCount).contains("select count(DISTINCT id)");
    }

    @Test
    void getProcessInstanceCountSupportsStatusAndPlainWrappers() {
        ProcessInstanceSearchCriteria criteria = baseCriteria();
        criteria.setHistory(true);
        criteria.setModuleName("TL");
        criteria.setBusinessService("TL");

        String statusSql = builder.getProcessInstanceCount(criteria, new ArrayList<>(), true);
        String plainSql = builder.getProcessInstanceCount(criteria, new ArrayList<>(), false);

        assertThat(statusSql).contains("GROUP BY cq.applicationStatus");
        assertThat(plainSql).contains("select count(DISTINCT wf_id)");
    }

    @Test
    void getInboxApplicationsBusinessIdsQueryAddsOptionalFilters() {
        ProcessInstanceSearchCriteria criteria = new ProcessInstanceSearchCriteria();
        criteria.setTenantId("t1");
        criteria.setAssignee("creator");
        criteria.setBusinessService("TL");

        ArrayList<Object> params = new ArrayList<>();
        String sql = builder.getInboxApplicationsBusinessIdsQuery(criteria, params);

        assertThat(sql).contains("tenantid = ?");
        assertThat(params).containsExactly("t1", "creator", "TL");
    }

    @Test
    void escalatedApplicationsQueryHonoursUserAndPagination() {
        ProcessInstanceSearchCriteria criteria = baseCriteria();
        criteria.setIsEscalatedCount(false);
        criteria.setLimit(3);
        RequestInfo requestInfo = new RequestInfo();
        User user = new User();
        user.setUuid("emp-1");
        requestInfo.setUserInfo(user);

        String ranked = builder.getAutoEscalatedApplicationsRankedQuery(criteria, new ArrayList<>());
        String finalQuery = builder.getAutoEscalatedApplicationsFinalQuery(requestInfo, criteria, new ArrayList<>());
        String count = builder.getEscalatedApplicationsCount(requestInfo, criteria, new ArrayList<>());

        assertThat(ranked).contains("eg_wf_processinstance_v2");
        assertThat(finalQuery).contains("AND asg = ?");
        assertThat(count).contains("select count(DISTINCT businessid)");
    }

    @Test
    void dashboardQueriesApplyFiltersAndPagination() {
        ProcessInstanceSearchCriteria criteria = baseCriteria();
        criteria.setHistory(false);
        criteria.setStatus(List.of("APPLY"));
        criteria.setCreatedByUUID("creator");
        criteria.setFromDate(1L);
        criteria.setToDate(9L);
        criteria.setLimit(100);

        String ids = builder.getDashboardProcessInstanceIds(criteria, new ArrayList<>(), true);
        String count = builder.getDashboardProcessInstanceCount(criteria, new ArrayList<>());
        String byId = builder.getDashboardProcessInstanceSearchQueryById(List.of("x"), new ArrayList<>());

        assertThat(ids).contains("pi_outer.createdby = ?");
        assertThat(count).contains("select count(DISTINCT id)");
        assertThat(byId).contains("ORDER BY pi.createdtime DESC");
    }

    @Test
    void paginationCapsLimitToMaxSearchLimit() {
        config.setMaxSearchLimit(5);
        ProcessInstanceSearchCriteria criteria = baseCriteria();
        criteria.setHistory(true);
        criteria.setLimit(999);

        List<Object> params = new ArrayList<>();
        builder.getProcessInstanceIds(criteria, params);

        assertThat(params.get(params.size() - 1)).isEqualTo(5);
    }

    @Test
    void assignedOnlyConfigSkipsTenantSpecificBranch() {
        config.setAssignedOnly(true);
        ProcessInstanceSearchCriteria criteria = inboxCriteria();
        criteria.setTenantSpecifiStatus(List.of("t:OPEN"));

        String sql = builder.getInboxIdQuery(criteria, new ArrayList<>(), false);
        assertThat(sql).contains("asg_inner.assignee = ?");
        assertThat(sql).doesNotContain("OR (pi_outer.tenantid");
    }

    private static ProcessInstanceSearchCriteria baseCriteria() {
        ProcessInstanceSearchCriteria criteria = new ProcessInstanceSearchCriteria();
        criteria.setTenantId("tenant-1");
        criteria.setAssignee("assignee-1");
        criteria.setBusinessService("TL");
        criteria.setModuleName("TL");
        return criteria;
    }

    private static ProcessInstanceSearchCriteria inboxCriteria() {
        return baseCriteria();
    }
}