package org.egov.pg.service.jobs.earlyReconciliation;

import jakarta.annotation.PostConstruct;
import lombok.extern.slf4j.Slf4j;
import org.egov.common.contract.request.RequestInfo;
import org.egov.common.contract.request.User;
import org.egov.pg.config.AppProperties;
import org.egov.pg.constants.PgConstants;
import org.egov.pg.models.Transaction;
import org.egov.pg.repository.TransactionRepository;
import org.egov.pg.service.TransactionService;
import org.egov.pg.web.models.TransactionCriteria;
import org.quartz.Job;
import org.quartz.JobExecutionContext;
import org.springframework.stereotype.Component;

import java.util.Collections;
import java.util.List;
import java.util.concurrent.TimeUnit;

/**
 * Updates all transactions in pending state and created in the last 15 minutes
 */
@Component
@Slf4j
public class EarlyReconciliationJob implements Job {

    private final AppProperties appProperties;
    private final TransactionService transactionService;
    private final TransactionRepository transactionRepository;
    private RequestInfo requestInfo;

    public EarlyReconciliationJob(AppProperties appProperties, TransactionService transactionService,
                                  TransactionRepository transactionRepository) {
        this.appProperties = appProperties;
        this.transactionService = transactionService;
        this.transactionRepository = transactionRepository;
    }

    @PostConstruct
    public void init() {
        User userInfo = User.builder()
                .uuid(appProperties.getEgovPgReconciliationSystemUserUuid())
                .type("SYSTEM")
                .roles(Collections.emptyList()).id(0L).build();

        requestInfo = new RequestInfo();
        requestInfo.setUserInfo(userInfo);
    }

    @Override
    public void execute(JobExecutionContext jobExecutionContext) {
        int startTime = appProperties.getEarlyReconcileJobRunInterval() * 2;
        int endTime = startTime - appProperties.getEarlyReconcileJobRunInterval();

        List<Transaction> pendingTxns = transactionRepository.fetchTransactionsByTimeRange(TransactionCriteria.builder()
                        .txnStatus(Transaction.TxnStatusEnum.PENDING).build(),
                System.currentTimeMillis() - TimeUnit.MINUTES.toMillis(startTime),
                System.currentTimeMillis() - TimeUnit.MINUTES.toMillis(endTime));

        log.info("Attempting to reconcile {} pending transactions", pendingTxns.size());

        for (Transaction txn : pendingTxns) {
            log.info(transactionService.updateTransaction(requestInfo, Collections.singletonMap(PgConstants.PG_TXN_IN_LABEL, txn
                    .getTxnId())).toString());
        }

    }

}