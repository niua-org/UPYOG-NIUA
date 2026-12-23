package org.egov.pg.validator;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.egov.common.contract.request.RequestInfo;
import org.egov.common.contract.request.User;
import org.egov.pg.config.AppProperties;
import org.egov.pg.constants.PgConstants;
import org.egov.pg.models.Bill;
import org.egov.pg.models.BillDetail;
import org.egov.pg.models.TaxAndPayment;
import org.egov.pg.models.Transaction;
import org.egov.pg.repository.TransactionRepository;
import org.egov.pg.service.GatewayService;
import org.egov.pg.service.PaymentsService;
import org.egov.pg.web.models.TransactionCriteria;
import org.egov.pg.web.models.TransactionRequest;
import org.egov.tracer.model.CustomException;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.mockito.Mock;
import org.mockito.junit.MockitoJUnitRunner;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.never;

@RunWith(MockitoJUnitRunner.class)
public class TransactionValidatorTest {

    @Mock
    private TransactionRepository transactionRepository;

    @Mock
    private GatewayService gatewayService;
    
    @Mock
    private PaymentsService paymentsService;
    
    @Mock
    private AppProperties props;

    private TransactionValidator validator;
    private List<Bill> bills;
    private Transaction txn;

    @Before
    public void setUp() {
        validator = new TransactionValidator(gatewayService, transactionRepository, paymentsService, props);
        TaxAndPayment taxAndPayment = TaxAndPayment.builder()
                .amountPaid(new BigDecimal("100"))
                .taxAmount(new BigDecimal("100"))
                .build();
        txn = Transaction.builder().txnAmount("100")
                .txnStatus(Transaction.TxnStatusEnum.PENDING)
                .billId("ORDER0012")
                .module("PT")
                .txnAmount("100")
                .productInfo("Property Tax Payment")
                .gateway("ABCD123")
                .consumerCode("PT-21055")
                .taxAndPayments(Collections.singletonList(taxAndPayment))
                .build();
        BillDetail billDetail = BillDetail.builder().amountPaid(new BigDecimal(100)).build();
        bills = Collections.singletonList(Bill.builder().billDetails(Collections.singletonList(billDetail))
                .build());
    }

    @Test
    public void validateCreateTxnSuccess() {
        User user = User.builder().userName("").name("XYZ").uuid("").tenantId("").mobileNumber("9999999999").build();
        RequestInfo requestInfo = RequestInfo.builder().userInfo(user).build();
        TransactionRequest transactionRequest = new TransactionRequest(requestInfo, txn);


        when(transactionRepository.fetchTransactions(any(TransactionCriteria.class))).thenReturn(Collections.emptyList());
        when(gatewayService.isGatewayActive(txn.getGateway())).thenReturn(true);

        validator.validateCreateTxn(transactionRequest);

        verify(gatewayService).isGatewayActive(txn.getGateway());
        verify(transactionRepository).fetchTransactions(any(TransactionCriteria.class));
    }

    /**
     * Txn Amount lesser than bill amount but partial payment is enabled
     */
    @Test
    public void validateCreateTxnByValidatingProvReceipt() {
        User user = User.builder().userName("").name("XYZ").uuid("").tenantId("").mobileNumber("9999999999").build();
        RequestInfo requestInfo = RequestInfo.builder().userInfo(user).build();
        TransactionRequest transactionRequest = new TransactionRequest(requestInfo, txn);

        when(transactionRepository.fetchTransactions(any(TransactionCriteria.class))).thenReturn(Collections.emptyList());
        when(gatewayService.isGatewayActive(txn.getGateway())).thenReturn(true);


        validator.validateCreateTxn(transactionRequest);

    }

    /**
     * Duplicate order id and module combination
     */
    @Test(expected = CustomException.class)
    public void validateCreateTxnDuplicateOrder() {
        User user = User.builder().userName("").name("XYZ").uuid("").tenantId("").mobileNumber("9999999999").build();
        RequestInfo requestInfo = RequestInfo.builder().userInfo(user).build();
        TransactionRequest transactionRequest = new TransactionRequest(requestInfo, txn);

        when(transactionRepository.fetchTransactions(any(TransactionCriteria.class))).thenReturn(Collections.singletonList(txn));
        when(gatewayService.isGatewayActive(txn.getGateway())).thenReturn(true);

        validator.validateCreateTxn(transactionRequest);

    }

    /**
     * Invalid Gateway, inactive or not available
     */
    @Test(expected = CustomException.class)
    public void validateCreateTxnInvalidGateway() {
        User user = User.builder().userName("").name("XYZ").uuid("").tenantId("").mobileNumber("9999999999").build();
        RequestInfo requestInfo = RequestInfo.builder().userInfo(user).build();
        TransactionRequest transactionRequest = new TransactionRequest(requestInfo, txn);

        when(gatewayService.isGatewayActive(txn.getGateway())).thenReturn(false);

        validator.validateCreateTxn(transactionRequest);

        verify(gatewayService).isGatewayActive(txn.getGateway());
        verify(transactionRepository, never()).fetchTransactions(any(TransactionCriteria.class));
    }


    @Test
    public void validateUpdateTxnSuccess() {
        Transaction txnStatus = Transaction.builder().txnId("PT_001")
                .txnAmount("100")
                .billId("ORDER0012")
                .txnStatus(Transaction.TxnStatusEnum.PENDING)
                .productInfo("Property Tax Payment")
                .gateway("PAYTM")
                .build();

        when(gatewayService.getTxnId(any(Map.class))).thenReturn(Optional.of("PB_PG_001"));
        when(transactionRepository.fetchTransactions(any(TransactionCriteria.class))).thenReturn(Collections.singletonList
                (txnStatus));

        validator.validateUpdateTxn(Collections.singletonMap("transactionId", "PB_PG_001"));

    }

    /**
     * Transaction Id not found in the request params
     */
    @Test(expected = CustomException.class)
    public void validateUpdateTxnIdNotFound() {

        when(gatewayService.getTxnId(any(Map.class))).thenReturn(Optional.empty());

        validator.validateUpdateTxn(Collections.singletonMap("transactionId", "PB_PG_001"));
    }

    /**
     * Invalid Transaction id, not available in our store
     */
    @Test(expected = CustomException.class)
    public void validateUpdateTxnInvalidId() {

        when(gatewayService.getTxnId(any(Map.class))).thenReturn(Optional.of("PB_PG_001"));
        when(transactionRepository.fetchTransactions(any(TransactionCriteria.class))).thenReturn(Collections.emptyList());

        validator.validateUpdateTxn(Collections.singletonMap("transactionId", "PB_PG_001"));
    }

    @Test
    public void skipGatewayWhenAmountIsZero() {
        Transaction zeroTxn = Transaction.builder().txnAmount("0").build();
        org.junit.Assert.assertTrue(validator.skipGateway(zeroTxn));
        org.junit.Assert.assertFalse(validator.skipGateway(txn));
    }

    @Test
    public void shouldGenerateReceiptOnMatchingSuccessAmount() {
        Transaction prev = Transaction.builder().txnAmount("100").txnStatus(Transaction.TxnStatusEnum.PENDING).build();
        Transaction updated = Transaction.builder().txnAmount("100").txnStatus(Transaction.TxnStatusEnum.SUCCESS).build();

        org.junit.Assert.assertTrue(validator.shouldGenerateReceipt(prev, updated));
        org.junit.Assert.assertEquals(PgConstants.TXN_SUCCESS, updated.getTxnStatusMsg());
    }

    @Test
    public void shouldNotGenerateReceiptWhenAmountMismatch() {
        Transaction prev = Transaction.builder().txnAmount("100").txnStatus(Transaction.TxnStatusEnum.PENDING).build();
        Transaction updated = Transaction.builder().txnAmount("50").txnStatus(Transaction.TxnStatusEnum.SUCCESS).build();

        org.junit.Assert.assertFalse(validator.shouldGenerateReceipt(prev, updated));
        org.junit.Assert.assertEquals(Transaction.TxnStatusEnum.FAILURE, updated.getTxnStatus());
    }

    @Test(expected = CustomException.class)
    public void validateCreateTxnInvalidUserDetails() {
        RequestInfo requestInfo = RequestInfo.builder().userInfo(null).build();
        TransactionRequest transactionRequest = new TransactionRequest(requestInfo, txn);
        validator.validateCreateTxn(transactionRequest);
    }

    @Test(expected = CustomException.class)
    public void validateCreateTxnInvalidTxnAmount() {
        User user = User.builder().userName("u").name("XYZ").uuid("uuid").tenantId("pb").mobileNumber("9999999999").build();
        RequestInfo requestInfo = RequestInfo.builder().userInfo(user).build();
        Transaction badAmountTxn = Transaction.builder()
                .txnAmount("50")
                .billId("ORDER0012")
                .module("PT")
                .productInfo("Property Tax Payment")
                .gateway("ABCD123")
                .consumerCode("PT-21055")
                .taxAndPayments(txn.getTaxAndPayments())
                .build();
        TransactionRequest transactionRequest = new TransactionRequest(requestInfo, badAmountTxn);

        when(transactionRepository.fetchTransactions(any(TransactionCriteria.class))).thenReturn(Collections.emptyList());
        when(gatewayService.isGatewayActive(badAmountTxn.getGateway())).thenReturn(true);

        validator.validateCreateTxn(transactionRequest);
    }

    @Test
    public void validateCreateTxnCallsPaymentValidationWhenNoErrorsTest() {
        User user = User.builder().userName("u").name("XYZ").uuid("uuid").tenantId("pb").mobileNumber("9999999999").build();
        RequestInfo requestInfo = RequestInfo.builder().userInfo(user).build();
        TransactionRequest transactionRequest = new TransactionRequest(requestInfo, txn);
        when(transactionRepository.fetchTransactions(any(TransactionCriteria.class))).thenReturn(Collections.emptyList());
        when(gatewayService.isGatewayActive(txn.getGateway())).thenReturn(true);
        validator.validateCreateTxn(transactionRequest);
        org.mockito.Mockito.verify(paymentsService).validatePayment(transactionRequest);
    }

    @Test(expected = CustomException.class)
    public void validateCreateTxnPendingBillBlocksCreateTest() {
        User user = User.builder().userName("u").name("XYZ").uuid("uuid").tenantId("pb").mobileNumber("9999999999").build();
        RequestInfo requestInfo = RequestInfo.builder().userInfo(user).build();
        TransactionRequest transactionRequest = new TransactionRequest(requestInfo, txn);
        Transaction pending = Transaction.builder().billId("ORDER0012").txnStatus(Transaction.TxnStatusEnum.PENDING).build();
        when(transactionRepository.fetchTransactions(any(TransactionCriteria.class)))
                .thenReturn(Collections.singletonList(pending));
        when(gatewayService.isGatewayActive(txn.getGateway())).thenReturn(true);
        when(props.getEarlyReconcileJobRunInterval()).thenReturn(5);
        validator.validateCreateTxn(transactionRequest);
    }

    @Test(expected = CustomException.class)
    public void validateCreateTxnSuccessBillBlocksCreateTest() {
        User user = User.builder().userName("u").name("XYZ").uuid("uuid").tenantId("pb").mobileNumber("9999999999").build();
        RequestInfo requestInfo = RequestInfo.builder().userInfo(user).build();
        TransactionRequest transactionRequest = new TransactionRequest(requestInfo, txn);
        Transaction success = Transaction.builder().billId("ORDER0012").txnStatus(Transaction.TxnStatusEnum.SUCCESS).build();
        when(transactionRepository.fetchTransactions(any(TransactionCriteria.class)))
                .thenReturn(Collections.singletonList(success));
        when(gatewayService.isGatewayActive(txn.getGateway())).thenReturn(true);
        validator.validateCreateTxn(transactionRequest);
    }

    @Test
    public void shouldNotGenerateReceiptWhenAlreadyReceiptPresentTest() {
        Transaction prev = Transaction.builder()
                .txnStatus(Transaction.TxnStatusEnum.SUCCESS)
                .receipt("R1")
                .txnAmount("100")
                .build();
        Transaction updated = Transaction.builder().txnStatus(Transaction.TxnStatusEnum.SUCCESS).txnAmount("100").build();
        org.junit.Assert.assertFalse(validator.shouldGenerateReceipt(prev, updated));
    }

    @Test
    public void shouldGenerateReceiptFailureWhenGatewayNotSuccessTest() {
        Transaction prev = Transaction.builder().txnAmount("100").txnStatus(Transaction.TxnStatusEnum.PENDING).build();
        Transaction updated = Transaction.builder().txnAmount("100").txnStatus(Transaction.TxnStatusEnum.PENDING).build();
        org.junit.Assert.assertFalse(validator.shouldGenerateReceipt(prev, updated));
        org.junit.Assert.assertEquals(Transaction.TxnStatusEnum.FAILURE, updated.getTxnStatus());
        org.junit.Assert.assertEquals(PgConstants.TXN_FAILURE_GATEWAY, updated.getTxnStatusMsg());
    }

    @Test(expected = CustomException.class)
    public void validateCreateTxnInvalidUserNameTest() {
        User user = User.builder().userName(null).name("XYZ").uuid("uuid").tenantId("pb").mobileNumber("9999999999").build();
        TransactionRequest transactionRequest = new TransactionRequest(RequestInfo.builder().userInfo(user).build(), txn);
        validator.validateCreateTxn(transactionRequest);
    }

    @Test(expected = CustomException.class)
    public void validateCreateTxnMissingUuidTest() {
        User user = User.builder().userName("u").name("XYZ").uuid(null).tenantId("pb").mobileNumber("9999999999").build();
        validator.validateCreateTxn(new TransactionRequest(RequestInfo.builder().userInfo(user).build(), txn));
    }

    @Test(expected = CustomException.class)
    public void validateCreateTxnMissingTenantTest() {
        User user = User.builder().userName("u").name("XYZ").uuid("uuid").tenantId(null).mobileNumber("9999999999").build();
        validator.validateCreateTxn(new TransactionRequest(RequestInfo.builder().userInfo(user).build(), txn));
    }

    @Test(expected = CustomException.class)
    public void validateCreateTxnMissingMobileTest() {
        User user = User.builder().userName("u").name("XYZ").uuid("uuid").tenantId("pb").mobileNumber(null).build();
        validator.validateCreateTxn(new TransactionRequest(RequestInfo.builder().userInfo(user).build(), txn));
    }

    @Test(expected = CustomException.class)
    public void validateCreateTxnBlankNameTest() {
        User user = User.builder().userName("u").name("   ").uuid("uuid").tenantId("pb").mobileNumber("9999999999").build();
        validator.validateCreateTxn(new TransactionRequest(RequestInfo.builder().userInfo(user).build(), txn));
    }

    @Test
    public void shouldGenerateReceiptWhenSuccessWithoutPriorReceiptTest() {
        Transaction prev = Transaction.builder().txnStatus(Transaction.TxnStatusEnum.PENDING).txnAmount("100").build();
        Transaction updated = Transaction.builder().txnStatus(Transaction.TxnStatusEnum.SUCCESS).txnAmount("100").build();
        org.junit.Assert.assertTrue(validator.shouldGenerateReceipt(prev, updated));
    }

    @Test
    public void shouldGenerateReceiptWhenPriorSuccessReceiptBlankTest() {
        Transaction prev = Transaction.builder()
                .txnStatus(Transaction.TxnStatusEnum.SUCCESS)
                .receipt("   ")
                .txnAmount("100")
                .build();
        Transaction updated = Transaction.builder().txnStatus(Transaction.TxnStatusEnum.SUCCESS).txnAmount("100").build();
        org.junit.Assert.assertTrue(validator.shouldGenerateReceipt(prev, updated));
    }
}
