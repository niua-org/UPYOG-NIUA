package org.egov.pg.service;

import org.egov.common.contract.request.RequestInfo;
import org.egov.pg.config.AppProperties;
import org.egov.pg.models.IdGenerationResponse;
import org.egov.pg.models.IdResponse;
import org.egov.pg.models.Refund;
import org.egov.pg.models.RefundRequest;
import org.egov.pg.models.Transaction;
import org.egov.pg.repository.IdGenRepository;
import org.egov.pg.repository.TransactionRepository;
import org.egov.pg.web.models.TransactionRequest;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.mockito.Mock;
import org.mockito.junit.MockitoJUnitRunner;

import java.util.Collections;

import static junit.framework.TestCase.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

@RunWith(MockitoJUnitRunner.class)
public class IdGenServiceTest {

    @Mock
    private IdGenRepository idGenRepository;
    @Mock
    private TransactionRepository transactionRepository;
    @Mock
    private AppProperties appProperties;

    private IdGenService idGenService;

    @Before
    public void setUp() {
        when(appProperties.getIdGenName()).thenReturn("pg.txnid");
        when(appProperties.getIdGenFormat()).thenReturn("PG_[SEQ]");
        when(appProperties.getIdGenRefundName()).thenReturn("pg.refundid");
        when(appProperties.getIdGenRefundFormat()).thenReturn("PG_RF_[SEQ]");
        idGenService = new IdGenService(idGenRepository, transactionRepository, appProperties);
    }

    @Test
    public void generateTxnIdTest() {
        Transaction transaction = Transaction.builder().tenantId("pb.amritsar").build();
        TransactionRequest request = TransactionRequest.builder()
                .requestInfo(new RequestInfo())
                .transaction(transaction)
                .build();

        IdResponse idResponse = new IdResponse("PG_TXN_99");
        IdGenerationResponse response = new IdGenerationResponse(null, Collections.singletonList(idResponse));
        when(idGenRepository.getId(any(RequestInfo.class), eq("pb.amritsar"), eq("pg.txnid"), eq("PG_[SEQ]"), eq(1)))
                .thenReturn(response);

        String txnId = idGenService.generateTxnId(request);
        assertEquals("PG_TXN_99", txnId);
    }

    @Test
    public void generateRefundIdTest() {
        Refund refund = Refund.builder().tenantId("pb.amritsar").build();
        RefundRequest refundRequest = new RefundRequest(new RequestInfo(), refund);
        IdResponse idResponse = new IdResponse("PG_RF_99");
        IdGenerationResponse response = new IdGenerationResponse(null, Collections.singletonList(idResponse));
        when(idGenRepository.getId(any(RequestInfo.class), eq("pb.amritsar"), eq("pg.refundid"), eq("PG_RF_[SEQ]"), eq(1)))
                .thenReturn(response);

        assertEquals("PG_RF_99", idGenService.generateRefundId(refundRequest));
    }
}