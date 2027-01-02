package org.egov.pg.service.jobs;

import org.egov.common.contract.request.RequestInfo;
import org.egov.common.contract.request.User;
import org.egov.pg.config.AppProperties;
import org.egov.pg.constants.PgConstants;
import org.egov.pg.models.Transaction;
import org.egov.pg.service.TransactionService;

import java.util.Collections;
import java.util.List;

public final class ReconciliationJobSupport {

    private ReconciliationJobSupport() {
    }

    public static RequestInfo systemRequestInfo(AppProperties appProperties) {
        User userInfo = User.builder()
                .uuid(appProperties.getEgovPgReconciliationSystemUserUuid())
                .type("SYSTEM")
                .roles(Collections.emptyList())
                .id(0L)
                .build();
        RequestInfo requestInfo = new RequestInfo();
        requestInfo.setUserInfo(userInfo);
        return requestInfo;
    }

    public static void reconcilePendingTransactions(RequestInfo requestInfo, TransactionService transactionService,
            List<Transaction> pendingTxns) {
        for (Transaction txn : pendingTxns) {
            transactionService.updateTransaction(requestInfo,
                    Collections.singletonMap(PgConstants.PG_TXN_IN_LABEL, txn.getTxnId()));
        }
    }
}