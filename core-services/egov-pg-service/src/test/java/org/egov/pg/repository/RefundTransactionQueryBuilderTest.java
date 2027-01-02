package org.egov.pg.repository;

import org.egov.pg.models.Refund.RefundStatusEnum;
import org.egov.pg.web.models.RefundCriteria;
import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

public class RefundTransactionQueryBuilderTest {

    @Test
    public void buildSearchQueryWithFiltersLimitOffsetTest() {
        RefundCriteria criteria = RefundCriteria.builder()
                .tenantId("pb")
                .refundId("RF-1")
                .originalTxnId("TXN-1")
                .statuses(Arrays.asList(RefundStatusEnum.PENDING, RefundStatusEnum.INITIATED))
                .limit(10)
                .offset(5)
                .build();
        List<Object> params = new ArrayList<>();
        String sql = RefundTransactionQueryBuilder.getRefundSearchQueryByCreatedTimeRange(criteria, params);
        assertTrue(sql.contains("WHERE"));
        assertTrue(sql.contains("rf.status IN"));
        assertTrue(sql.contains("LIMIT"));
        assertTrue(sql.contains("OFFSET"));
        assertEquals(7, params.size());
    }

    @Test
    public void buildTimeRangeQueryIgnoredWhenPartialNullTest() {
        RefundCriteria criteria = RefundCriteria.builder().tenantId("pb").build();
        List<Object> params = new ArrayList<>();
        String sql = RefundTransactionQueryBuilder.getRefundSearchQueryByCreatedTimeRange(criteria, null, 200L, params);
        assertTrue(!sql.contains("rf.created_time >="));
        assertEquals(1, params.size());
    }

    @Test
    public void buildTimeRangeQueryIgnoredWhenOnlyStartTimeProvidedTest() {
        RefundCriteria criteria = RefundCriteria.builder().tenantId("pb").build();
        List<Object> params = new ArrayList<>();
        String sql = RefundTransactionQueryBuilder.getRefundSearchQueryByCreatedTimeRange(criteria, 100L, null, params);
        assertTrue(!sql.contains("rf.created_time >="));
        assertEquals(1, params.size());
    }

    @Test
    public void buildTimeRangeQueryTest() {
        RefundCriteria criteria = RefundCriteria.builder().tenantId("pb").build();
        List<Object> params = new ArrayList<>();
        String sql = RefundTransactionQueryBuilder.getRefundSearchQueryByCreatedTimeRange(criteria, 100L, 200L, params);
        assertTrue(sql.contains("rf.created_time >= ?"));
        assertTrue(sql.contains("rf.created_time <= ?"));
        assertEquals(3, params.size());
    }

    @Test
    public void buildQueryWithLimitOnlyTest() {
        RefundCriteria criteria = RefundCriteria.builder().limit(20).offset(0).build();
        List<Object> params = new ArrayList<>();
        String sql = RefundTransactionQueryBuilder.getRefundSearchQueryByCreatedTimeRange(criteria, params);
        assertTrue(sql.contains("LIMIT"));
        assertEquals(1, params.size());
    }

    @Test
    public void buildQueryWithEmptyStatusesSkipsInClauseTest() {
        RefundCriteria criteria = RefundCriteria.builder().statuses(new ArrayList<>()).build();
        List<Object> params = new ArrayList<>();
        String sql = RefundTransactionQueryBuilder.getRefundSearchQueryByCreatedTimeRange(criteria, params);
        assertTrue(!sql.contains("rf.status IN"));
    }

    @Test
    public void buildQueryWithOffsetOnlyTest() {
        RefundCriteria criteria = RefundCriteria.builder().offset(3).limit(0).build();
        List<Object> params = new ArrayList<>();
        String sql = RefundTransactionQueryBuilder.getRefundSearchQueryByCreatedTimeRange(criteria, params);
        assertTrue(sql.contains("OFFSET"));
        assertEquals(1, params.size());
    }

    @Test
    public void buildQueryWithoutOptionalFiltersTest() {
        RefundCriteria criteria = RefundCriteria.builder().build();
        List<Object> params = new ArrayList<>();
        String sql = RefundTransactionQueryBuilder.getRefundSearchQueryByCreatedTimeRange(criteria, params);
        assertTrue(sql.startsWith("SELECT rf.id"));
        assertTrue(params.isEmpty());
    }

    @Test
    public void buildQueryWithNullStatusesSkipsInClauseTest() {
        RefundCriteria criteria = RefundCriteria.builder().tenantId("pb").statuses(null).build();
        List<Object> params = new ArrayList<>();
        String sql = RefundTransactionQueryBuilder.getRefundSearchQueryByCreatedTimeRange(criteria, params);
        assertTrue(!sql.contains("rf.status IN"));
        assertEquals(1, params.size());
    }
}