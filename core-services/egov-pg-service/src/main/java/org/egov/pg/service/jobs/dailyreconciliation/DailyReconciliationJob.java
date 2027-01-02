package org.egov.pg.service.jobs.dailyreconciliation;

import jakarta.annotation.PostConstruct;
import lombok.extern.slf4j.Slf4j;
import org.egov.common.contract.request.RequestInfo;
import org.egov.pg.config.AppProperties;
import org.egov.pg.service.jobs.ReconciliationJobSupport;
import org.egov.pg.models.Transaction;
import org.egov.pg.repository.TransactionRepository;
import org.egov.pg.service.TransactionService;
import org.egov.pg.web.models.TransactionCriteria;
import org.quartz.Job;
import org.quartz.JobExecutionContext;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.concurrent.TimeUnit;

/**
 * Daily Reconciliation of pending transactions
 */
@Component
@Slf4j
public class DailyReconciliationJob implements Job {

    private final AppProperties appProperties;
    private final TransactionService transactionService;
    private final TransactionRepository transactionRepository;
    private RequestInfo requestInfo;

    public DailyReconciliationJob(AppProperties appProperties, TransactionService transactionService,
                                  TransactionRepository transactionRepository) {
        this.appProperties = appProperties;
        this.transactionService = transactionService;
        this.transactionRepository = transactionRepository;
    }

    @PostConstruct
    public void init() {
        requestInfo = ReconciliationJobSupport.systemRequestInfo(appProperties);
    }

    @Override
    public void execute(JobExecutionContext jobExecutionContext) {
        List<Transaction> pendingTxns = transactionRepository.fetchTransactionsByTimeRange(TransactionCriteria.builder()
                        .txnStatus(Transaction.TxnStatusEnum.PENDING).build(), 0L,
                System.currentTimeMillis() - TimeUnit.MINUTES.toMillis(appProperties.getEarlyReconcileJobRunInterval() * 2));

        log.info("Attempting to reconcile {} pending transactions", pendingTxns.size());
        ReconciliationJobSupport.reconcilePendingTransactions(requestInfo, transactionService, pendingTxns);
    }
}