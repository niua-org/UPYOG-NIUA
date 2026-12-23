package org.egov.pg.service.jobs.earlyReconciliation;

import org.egov.common.contract.request.RequestInfo;
import org.egov.pg.config.AppProperties;
import org.egov.pg.constants.PgConstants;
import org.egov.pg.models.Transaction;
import org.egov.pg.repository.TransactionRepository;
import org.egov.pg.service.TransactionService;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.mockito.Mock;
import org.mockito.junit.MockitoJUnitRunner;
import org.quartz.JobExecutionContext;

import java.util.Collections;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@RunWith(MockitoJUnitRunner.class)
public class EarlyReconciliationJobTest {

    @Mock
    private AppProperties appProperties;
    @Mock
    private TransactionService transactionService;
    @Mock
    private TransactionRepository transactionRepository;
    @Mock
    private JobExecutionContext jobExecutionContext;

    private EarlyReconciliationJob job;

    @Before
    public void setUp() {
        when(appProperties.getEarlyReconcileJobRunInterval()).thenReturn(15);
        when(appProperties.getEgovPgReconciliationSystemUserUuid()).thenReturn("uuid-1");
        job = new EarlyReconciliationJob(appProperties, transactionService, transactionRepository);
        job.init();
    }

    @Test
    public void executeReconcilesTransactionsInWindow() {
        Transaction pending = Transaction.builder().txnId("TXN2").build();
        when(transactionRepository.fetchTransactionsByTimeRange(any(), anyLong(), anyLong()))
                .thenReturn(Collections.singletonList(pending));
        when(transactionService.updateTransaction(any(RequestInfo.class), any()))
                .thenReturn(Collections.emptyList());

        job.execute(jobExecutionContext);

        verify(transactionService).updateTransaction(any(RequestInfo.class),
                eq(Collections.singletonMap(PgConstants.PG_TXN_IN_LABEL, "TXN2")));
    }
}