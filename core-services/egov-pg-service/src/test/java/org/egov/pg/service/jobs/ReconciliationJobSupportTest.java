package org.egov.pg.service.jobs;

import org.egov.common.contract.request.RequestInfo;
import org.egov.pg.config.AppProperties;
import org.egov.pg.constants.PgConstants;
import org.egov.pg.models.Transaction;
import org.egov.pg.service.TransactionService;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.MockitoJUnitRunner;

import java.util.Collections;
import java.util.List;
import java.util.Map;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@RunWith(MockitoJUnitRunner.class)
public class ReconciliationJobSupportTest {

    @Mock
    private AppProperties appProperties;

    @Mock
    private TransactionService transactionService;

    @Test
    public void systemRequestInfoTest() {
        when(appProperties.getEgovPgReconciliationSystemUserUuid()).thenReturn("system-uuid");
        RequestInfo requestInfo = ReconciliationJobSupport.systemRequestInfo(appProperties);
        assertNotNull(requestInfo.getUserInfo());
        assertEquals("system-uuid", requestInfo.getUserInfo().getUuid());
    }

    @Test
    public void reconcilePendingTransactionsTest() {
        RequestInfo requestInfo = new RequestInfo();
        Transaction txn = Transaction.builder().txnId("TX1").build();
        @SuppressWarnings("unchecked")
        ArgumentCaptor<Map<String, String>> captor = ArgumentCaptor.forClass(Map.class);
        ReconciliationJobSupport.reconcilePendingTransactions(requestInfo, transactionService,
                List.of(txn));
        verify(transactionService).updateTransaction(eq(requestInfo), captor.capture());
        assertEquals("TX1", captor.getValue().get(PgConstants.PG_TXN_IN_LABEL));
    }
}