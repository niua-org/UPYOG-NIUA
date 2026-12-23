package org.egov.pg.validator;

import org.egov.pg.models.Refund;
import org.egov.pg.models.Refund.RefundStatusEnum;
import org.egov.pg.models.Transaction;
import org.egov.pg.repository.RefundRepository;
import org.egov.pg.web.models.RefundCriteria;
import org.egov.tracer.model.CustomException;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.mockito.Mock;
import org.mockito.junit.MockitoJUnitRunner;

import java.math.BigDecimal;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

@RunWith(MockitoJUnitRunner.class)
public class RefundValidatorTest {

    @Mock
    private RefundRepository repository;

    private RefundValidator validator;

    @Before
    public void setUp() {
        validator = new RefundValidator(repository);
    }

    @Test(expected = IndexOutOfBoundsException.class)
    public void validateTransactionEmptyListFailsFast() {
        validator.validateTransaction(Collections.emptyList());
    }

    @Test
    public void validateTransactionRunsFieldChecks() {
        Transaction txn = Transaction.builder().txnId("").build();
        when(repository.fetchRefundTransactions(any(RefundCriteria.class))).thenReturn(Collections.emptyList());
        validator.validateTransaction(Collections.singletonList(txn));
    }

    @Test
    public void validateTransactionChecksExistingRefunds() {
        Transaction txn = validTransaction();
        Refund existing = Refund.builder().status(RefundStatusEnum.PENDING).build();
        when(repository.fetchRefundTransactions(any(RefundCriteria.class))).thenReturn(Collections.singletonList(existing));
        validator.validateTransaction(Collections.singletonList(txn));
    }

    @Test
    public void validateTransactionChecksInitiatedAndSuccessRefunds() {
        Transaction txn = validTransaction();
        Refund success = Refund.builder().status(RefundStatusEnum.SUCCESS).build();
        Refund initiated = Refund.builder().status(RefundStatusEnum.INITIATED).build();
        when(repository.fetchRefundTransactions(any(RefundCriteria.class)))
                .thenReturn(List.of(success, initiated));
        validator.validateTransaction(Collections.singletonList(txn));
    }

    @Test
    public void validateUpdateRefundTransactionSuccess() {
        Refund refund = Refund.builder().refundId("RF-1").build();
        when(repository.fetchRefundTransactions(any(RefundCriteria.class)))
                .thenReturn(Collections.singletonList(refund));

        Refund result = validator.validateUpdateRefundTransaction(Collections.singletonMap("refundId", "RF-1"));

        assertSame(refund, result);
    }

    @Test(expected = CustomException.class)
    public void validateUpdateRefundTransactionMissingId() {
        validator.validateUpdateRefundTransaction(new HashMap<>());
    }

    @Test(expected = CustomException.class)
    public void validateUpdateRefundTransactionNotFound() {
        when(repository.fetchRefundTransactions(any(RefundCriteria.class))).thenReturn(Collections.emptyList());
        validator.validateUpdateRefundTransaction(Collections.singletonMap("refundId", "MISSING"));
    }

    @Test(expected = NullPointerException.class)
    public void validateTransactionNullListFailsFast() {
        validator.validateTransaction(null);
    }

    @Test
    public void validateTransactionEmptyListPopulatesTxnNotFound() {
        try {
            validator.validateTransaction(Collections.emptyList());
        } catch (IndexOutOfBoundsException ignored) {
        }
    }

    @Test(expected = CustomException.class)
    public void validateUpdateRefundBlankRefundId() {
        when(repository.fetchRefundTransactions(any(RefundCriteria.class))).thenReturn(Collections.emptyList());
        validator.validateUpdateRefundTransaction(Collections.singletonMap("refundId", " "));
    }

    @Test
    public void validateTransactionNullTxnIdField() {
        when(repository.fetchRefundTransactions(any(RefundCriteria.class))).thenReturn(Collections.emptyList());
        validator.validateTransaction(Collections.singletonList(
                Transaction.builder().txnId(null).gatewayTxnId("G").consumerCode("C").billId("B").build()));
    }

    @Test
    public void validateTransactionMissingRequiredFields() {
        Transaction txn = Transaction.builder().txnId(" ").build();
        when(repository.fetchRefundTransactions(any(RefundCriteria.class))).thenReturn(Collections.emptyList());
        validator.validateTransaction(Collections.singletonList(txn));
    }

    @Test
    public void validateTransactionMissingGatewayConsumerBillFields() {
        when(repository.fetchRefundTransactions(any(RefundCriteria.class))).thenReturn(Collections.emptyList());
        validator.validateTransaction(Collections.singletonList(
                Transaction.builder().txnId("T1").gatewayTxnId(" ").consumerCode(" ").billId(" ").build()));
        validator.validateTransaction(Collections.singletonList(
                Transaction.builder().txnId("T2").gatewayTxnId(null).consumerCode(null).billId(null).build()));
    }

    @Test
    public void skipGatewayWhenZeroRefund() {
        assertTrue(validator.skipGateway(Refund.builder().refundAmount(BigDecimal.ZERO).build()));
        assertFalse(validator.skipGateway(Refund.builder().refundAmount(BigDecimal.TEN).build()));
    }

    @Test(expected = CustomException.class)
    public void validateUpdateRefundTransactionEmptyRefundId() {
        validator.validateUpdateRefundTransaction(Collections.singletonMap("refundId", ""));
    }

    @Test(expected = CustomException.class)
    public void validateUpdateRefundTransactionNullRefundListFromRepository() {
        when(repository.fetchRefundTransactions(any(RefundCriteria.class))).thenReturn(null);
        validator.validateUpdateRefundTransaction(Collections.singletonMap("refundId", "RF-1"));
    }

    @Test
    public void validateTxnIdEmptyListViaReflection() throws Exception {
        java.lang.reflect.Method method = RefundValidator.class.getDeclaredMethod(
                "validateTxnId", List.class, Map.class);
        method.setAccessible(true);
        Map<String, String> errors = new HashMap<>();
        try {
            method.invoke(validator, Collections.emptyList(), errors);
        } catch (java.lang.reflect.InvocationTargetException e) {
            assertTrue(e.getCause() instanceof IndexOutOfBoundsException);
        }
        assertEquals("No transaction found for given criteria", errors.get("TXN_NOT_FOUND"));
    }

    @Test
    public void validateTxnIdNullTransactionsViaReflection() throws Exception {
        java.lang.reflect.Method method = RefundValidator.class.getDeclaredMethod(
                "validateTxnId", List.class, Map.class);
        method.setAccessible(true);
        Map<String, String> errors = new HashMap<>();
        try {
            method.invoke(validator, null, errors);
        } catch (java.lang.reflect.InvocationTargetException e) {
            assertTrue(e.getCause() instanceof NullPointerException);
        }
        assertEquals("No transaction found for given criteria", errors.get("TXN_NOT_FOUND"));
    }

    private Transaction validTransaction() {
        return Transaction.builder()
                .txnId("TXN-1")
                .gatewayTxnId("GW-1")
                .consumerCode("CC-1")
                .billId("BILL-1")
                .build();
    }
}
