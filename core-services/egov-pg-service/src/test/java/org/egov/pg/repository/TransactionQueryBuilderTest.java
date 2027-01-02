package org.egov.pg.repository;

import org.egov.pg.models.Transaction;
import org.egov.pg.web.models.TransactionCriteria;
import org.junit.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

public class TransactionQueryBuilderTest {

    @Test
    public void buildQueryWithCriteriaAndPagination() {
        TransactionCriteria criteria = TransactionCriteria.builder()
                .tenantId("pb")
                .txnId("TXN1")
                .txnStatus(Transaction.TxnStatusEnum.PENDING)
                .limit(10)
                .offset(5)
                .build();
        List<Object> params = new ArrayList<>();

        String query = TransactionQueryBuilder.getPaymentSearchQueryByCreatedTimeRange(criteria, params);

        assertTrue(query.contains("dump.txn_response"));
        assertTrue(query.contains("LEFT JOIN eg_pg_transactions_dump dump"));
        assertTrue(query.contains("WHERE"));
        assertTrue(query.contains("pg.tenant_id = ?"));
        assertTrue(query.contains("order by pg.created_time desc"));
        assertTrue(query.contains("limit ?"));
        assertTrue(query.contains("offset ?"));
        assertEquals(5, params.size());
    }

    @Test
    public void buildQueryWithTimeRangeAddsCreatedTimePredicates() {
        TransactionCriteria criteria = TransactionCriteria.builder().tenantId("pb").build();
        List<Object> params = new ArrayList<>();

        String query = TransactionQueryBuilder.getPaymentSearchQueryByCreatedTimeRange(criteria, 1000L, 2000L, params);

        assertTrue(query.contains("pg.created_time >= ?"));
        assertTrue(query.contains("pg.created_time <= ?"));
        assertEquals(3, params.size());
        assertEquals("pb", params.get(0));
        assertEquals(1000L, params.get(1));
        assertEquals(2000L, params.get(2));
    }

    @Test
    public void buildQueryAppendsTimeRangeWithAndWhenWherePresentTest() {
        TransactionCriteria criteria = TransactionCriteria.builder().tenantId("pb").txnId("TXN1").build();
        List<Object> params = new ArrayList<>();
        String query = TransactionQueryBuilder.getPaymentSearchQueryByCreatedTimeRange(criteria, 1L, 2L, params);
        assertTrue(query.contains("pg.tenant_id = ?"));
        assertTrue(query.contains("pg.created_time >= ?"));
        assertTrue(query.indexOf("WHERE") < query.indexOf("pg.created_time >="));
        assertEquals(4, params.size());
    }

    @Test
    public void buildQuerySupportsAllCriteriaFieldsTest() {
        TransactionCriteria criteria = TransactionCriteria.builder()
                .tenantId("pb")
                .txnId("TXN1")
                .userUuid("u1")
                .billId("B1")
                .txnStatus(Transaction.TxnStatusEnum.SUCCESS)
                .consumerCode("CC")
                .receipt("R1")
                .limit(0)
                .offset(3)
                .build();
        List<Object> params = new ArrayList<>();
        String query = TransactionQueryBuilder.getPaymentSearchQueryByCreatedTimeRange(criteria, params);
        assertTrue(query.contains("pg.user_uuid = ?"));
        assertTrue(query.contains("pg.bill_id = ?"));
        assertTrue(query.contains("pg.txn_status = ?"));
        assertTrue(query.contains("pg.consumer_code = ?"));
        assertTrue(query.contains("pg.receipt = ?"));
        assertTrue(query.contains("offset ?"));
        assertTrue(!query.contains("limit ?"));
    }

    @Test
    public void buildQueryWithoutCriteriaOmitsWhereClause() {
        TransactionCriteria criteria = new TransactionCriteria();
        List<Object> params = new ArrayList<>();

        String query = TransactionQueryBuilder.getPaymentSearchQueryByCreatedTimeRange(criteria, params);

        assertTrue(!query.contains(" WHERE "));
        assertTrue(query.contains("order by pg.created_time desc"));
    }

    @Test
    public void buildQueryWithTimeRangeOnlyAddsWhereClauseTest() {
        TransactionCriteria criteria = new TransactionCriteria();
        List<Object> params = new ArrayList<>();
        String query = TransactionQueryBuilder.getPaymentSearchQueryByCreatedTimeRange(criteria, 100L, 200L, params);
        assertTrue(query.contains(" WHERE "));
        assertTrue(query.contains("pg.created_time >= ?"));
        assertEquals(2, params.size());
    }
}