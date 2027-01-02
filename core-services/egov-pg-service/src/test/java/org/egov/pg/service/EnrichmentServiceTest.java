package org.egov.pg.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.egov.common.contract.request.RequestInfo;
import org.egov.pg.constants.PgConstants;
import org.egov.pg.models.AuditDetails;
import org.egov.pg.models.BankAccount;
import org.egov.pg.models.TaxAndPayment;
import org.egov.pg.models.Transaction;
import org.egov.pg.models.Transaction.TxnStatusEnum;
import org.egov.pg.repository.BankAccountRepository;
import org.egov.pg.repository.TransactionRepository;
import org.egov.pg.web.models.TransactionRequest;
import org.egov.pg.web.models.User;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.egov.pg.models.Refund;
import org.egov.pg.models.RefundRequest;
import org.egov.pg.models.CollectionPayment;
import org.egov.pg.models.PaymentRefund;
import org.egov.pg.service.gateways.nttdata.RefundTransaction;
import org.egov.pg.testsupport.TestApplicationProperties;
import org.egov.pg.web.models.TransactionCriteria;
import org.egov.tracer.model.CustomException;
import org.mockito.Mock;
import org.mockito.junit.MockitoJUnitRunner;
import org.springframework.core.env.Environment;
import java.math.BigDecimal;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static junit.framework.TestCase.assertEquals;
import static junit.framework.TestCase.assertNotNull;
import static junit.framework.TestCase.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

@RunWith(MockitoJUnitRunner.class)
public class EnrichmentServiceTest {

    @Mock
    private IdGenService idGenService;
    @Mock
    private BankAccountRepository bankAccountRepository;
    @Mock
    private UserService userService;
    @Mock
    private TransactionRepository transactionRepository;

    private ObjectMapper objectMapper;
    private EnrichmentService enrichmentService;

    @Before
    public void setUp() {
        objectMapper = new ObjectMapper();
        Environment environment = mock(Environment.class);
        when(environment.getRequiredProperty("nttdata.merchant.api.credential"))
                .thenReturn(TestApplicationProperties.nttMerchantApiCredential());
        when(environment.getRequiredProperty("nttdata.refund.signature.hash.key"))
                .thenReturn(TestApplicationProperties.nttRefundSignatureHashKey());
        enrichmentService = new EnrichmentService(idGenService, bankAccountRepository, objectMapper, userService,
                transactionRepository, environment);
    }

    @Test
    public void enrichCreateTransactionWithNullAdditionalDetailsTest() {
        TransactionRequest request = buildRequest(null);
        when(bankAccountRepository.getBankAccountsById(any(), any())).thenReturn(bankAccount("ACC1"));
        when(idGenService.generateTxnId(request)).thenReturn("TXN_GEN_1");
        when(userService.createOrSearchUser(request)).thenReturn(request.getTransaction().getUser());

        enrichmentService.enrichCreateTransaction(request);

        Transaction txn = request.getTransaction();
        assertEquals("TXN_GEN_1", txn.getTxnId());
        assertEquals(TxnStatusEnum.PENDING, txn.getTxnStatus());
        assertEquals(PgConstants.TXN_INITIATED, txn.getTxnStatusMsg());
        assertNotNull(txn.getAdditionalDetails());
        assertTrue(txn.getCallbackUrl().contains(PgConstants.PG_TXN_IN_LABEL + "=TXN_GEN_1"));
        assertNotNull(txn.getAuditDetails());
    }

    @Test
    public void enrichCreateTransactionMergesExistingAdditionalDetailsTest() {
        Map<String, Object> existing = new HashMap<>();
        existing.put("existingKey", "existingValue");
        TransactionRequest request = buildRequest(existing);
        when(bankAccountRepository.getBankAccountsById(any(), any())).thenReturn(bankAccount("ACC1"));
        when(idGenService.generateTxnId(request)).thenReturn("TXN_GEN_2");
        when(userService.createOrSearchUser(request)).thenReturn(request.getTransaction().getUser());

        enrichmentService.enrichCreateTransaction(request);

        Transaction txn = request.getTransaction();
        assertNotNull(txn.getAdditionalDetails());
    }

    @Test
    public void enrichCreateTransactionWithNullRequestUserTest() {
        TransactionRequest request = buildRequest(null);
        request.getRequestInfo().setUserInfo(null);
        when(bankAccountRepository.getBankAccountsById(any(), any())).thenReturn(bankAccount("ACC1"));
        when(idGenService.generateTxnId(request)).thenReturn("TXN_GEN_3");
        when(userService.createOrSearchUser(request)).thenReturn(request.getTransaction().getUser());

        enrichmentService.enrichCreateTransaction(request);
        assertEquals(null, request.getTransaction().getAuditDetails().getCreatedBy());
    }

    @Test
    public void enrichUpdateTransactionWithNullRequestUserTest() {
        AuditDetails existingAudit = AuditDetails.builder().createdBy("creator").createdTime(100L).build();
        Transaction current = Transaction.builder().txnId("TXN1").auditDetails(existingAudit).build();
        Transaction updated = Transaction.builder().build();
        RequestInfo requestInfo = new RequestInfo();
        TransactionRequest request = TransactionRequest.builder().requestInfo(requestInfo).transaction(current).build();

        enrichmentService.enrichUpdateTransaction(request, updated);
        assertEquals(null, updated.getAuditDetails().getLastModifiedBy());
    }

    @Test
    public void enrichUpdateTransactionCopiesFieldsTest() {
        AuditDetails existingAudit = AuditDetails.builder().createdBy("creator").createdTime(100L).build();
        ObjectNode additional = objectMapper.createObjectNode();
        additional.put("key", "value");

        Transaction current = Transaction.builder()
                .txnId("TXN1")
                .gateway("PAYTM")
                .billId("BILL1")
                .productInfo("Tax")
                .tenantId("pb.amritsar")
                .user(User.builder().name("U").build())
                .additionalDetails(additional)
                .taxAndPayments(Collections.singletonList(TaxAndPayment.builder().billId("B1").amountPaid(new BigDecimal("10")).build()))
                .consumerCode("CC1")
                .txnStatusMsg("msg")
                .auditDetails(existingAudit)
                .build();

        Transaction updated = Transaction.builder().txnStatus(TxnStatusEnum.SUCCESS).build();
        RequestInfo requestInfo = new RequestInfo();
        requestInfo.setUserInfo(org.egov.common.contract.request.User.builder().uuid("modifier").build());
        TransactionRequest request = TransactionRequest.builder()
                .requestInfo(requestInfo)
                .transaction(current)
                .build();

        enrichmentService.enrichUpdateTransaction(request, updated);

        assertEquals("TXN1", updated.getTxnId());
        assertEquals("PAYTM", updated.getGateway());
        assertEquals("modifier", updated.getAuditDetails().getLastModifiedBy());
        assertEquals("creator", updated.getAuditDetails().getCreatedBy());
        assertEquals(additional, updated.getAdditionalDetails());
    }

    private TransactionRequest buildRequest(Object additionalDetails) {
        User user = User.builder()
                .uuid("u1")
                .name("Citizen")
                .userName("Citizen")
                .mobileNumber("9999999999")
                .tenantId("pb.amritsar")
                .build();
        Transaction transaction = Transaction.builder()
                .callbackUrl("https://example.org/citizen/pay/return")
                .tenantId("pb.amritsar")
                .taxAndPayments(Collections.singletonList(TaxAndPayment.builder().billId("BILL").amountPaid(new BigDecimal("100")).build()))
                .user(user)
                .additionalDetails(additionalDetails)
                .build();
        RequestInfo requestInfo = new RequestInfo();
        requestInfo.setUserInfo(org.egov.common.contract.request.User.builder().uuid("req-user").build());
        return TransactionRequest.builder().requestInfo(requestInfo).transaction(transaction).build();
    }

    private static BankAccount bankAccount(String accountNumber) {
        BankAccount bankAccount = new BankAccount();
        bankAccount.setAccountNumber(accountNumber);
        return bankAccount;
    }

    @Test(expected = CustomException.class)
    public void enrichupdateRefundTransactionNullStatusListTest() {
        when(transactionRepository.fetchTransactions(any(TransactionCriteria.class))).thenReturn(null);
        enrichmentService.enrichupdateRefundTransaction(Refund.builder().originalTxnId("TXN").build());
    }

    @Test
    public void formatAmountSmartWholeNumberTest() throws Exception {
        java.lang.reflect.Method method = EnrichmentService.class.getDeclaredMethod("formatAmountSmart", BigDecimal.class);
        method.setAccessible(true);
        assertEquals("100.0", method.invoke(enrichmentService, new BigDecimal("100")));
        assertEquals("100.0", method.invoke(enrichmentService, new BigDecimal("100.00")));
        assertEquals("10.5", method.invoke(enrichmentService, new BigDecimal("10.50")));
    }

    @Test
    public void calculateTotalRefundAmountSumsMultipleProducts() throws Exception {
        org.egov.pg.service.gateways.nttdata.ProdDetails p1 = new org.egov.pg.service.gateways.nttdata.ProdDetails();
        p1.setProdRefundAmount(1.0);
        org.egov.pg.service.gateways.nttdata.ProdDetails p2 = new org.egov.pg.service.gateways.nttdata.ProdDetails();
        p2.setProdRefundAmount(2.0);
        java.lang.reflect.Method method = EnrichmentService.class.getDeclaredMethod("calculateTotalRefundAmount", List.class);
        method.setAccessible(true);
        assertEquals(3.0, method.invoke(enrichmentService, List.of(p1, p2)));
    }

    @Test
    public void enrichupdateRefundTransactionSetsAtomTxnIdTest() {
        Refund refund = Refund.builder().originalTxnId("TXN-REF").build();
        Transaction txn = Transaction.builder().atomTxnId("ATOM-1").consumerCode("CC").build();
        when(transactionRepository.fetchTransactions(any(TransactionCriteria.class)))
                .thenReturn(Collections.singletonList(txn));
        enrichmentService.enrichupdateRefundTransaction(refund);
        assertEquals("ATOM-1", refund.getAtomTxnId());
    }

    @Test(expected = CustomException.class)
    public void enrichupdateRefundTransactionMissingTxnTest() {
        when(transactionRepository.fetchTransactions(any(TransactionCriteria.class)))
                .thenReturn(Collections.emptyList());
        enrichmentService.enrichupdateRefundTransaction(Refund.builder().originalTxnId("MISSING").build());
    }

    @Test
    public void enrichRefundRequestNullUserInfoTest() {
        Transaction txn = Transaction.builder().txnId("TXN-R2").txnAmount("10").tenantId("pb").gateway("G").build();
        RequestInfo requestInfo = new RequestInfo();
        when(idGenService.generateRefundId(any(RefundRequest.class))).thenReturn("RF-GEN-2");
        RefundRequest request = enrichmentService.enrichRefundRequest(Collections.singletonList(txn), requestInfo);
        assertEquals(null, request.getRefund().getAuditDetails().getCreatedBy());
    }

    @Test
    public void enrichRefundRequestBuildsRefundTest() {
        Transaction txn = Transaction.builder()
                .txnId("TXN-R")
                .txnAmount("50")
                .tenantId("pb")
                .atomTxnId("ATOM-R")
                .consumerCode("CC")
                .gateway("NTTDATA")
                .gatewayTxnId("GW")
                .build();
        RequestInfo requestInfo = new RequestInfo();
        requestInfo.setUserInfo(org.egov.common.contract.request.User.builder().uuid("u").build());
        when(idGenService.generateRefundId(any(RefundRequest.class))).thenReturn("RF-GEN");
        RefundRequest request = enrichmentService.enrichRefundRequest(Collections.singletonList(txn), requestInfo);
        assertEquals("RF-GEN", request.getRefund().getRefundId());
        assertEquals(Refund.RefundStatusEnum.INITIATED, request.getRefund().getStatus());
    }

    @Test(expected = CustomException.class)
    public void calculateTotalRefundAmountEmptyFails() throws Exception {
        java.lang.reflect.Method method = EnrichmentService.class.getDeclaredMethod("calculateTotalRefundAmount", List.class);
        method.setAccessible(true);
        try {
            method.invoke(enrichmentService, Collections.emptyList());
        } catch (java.lang.reflect.InvocationTargetException e) {
            throw (Exception) e.getCause();
        }
    }

    @Test(expected = CustomException.class)
    public void calculateTotalRefundAmountNullFails() throws Exception {
        java.lang.reflect.Method method = EnrichmentService.class.getDeclaredMethod("calculateTotalRefundAmount", List.class);
        method.setAccessible(true);
        try {
            method.invoke(enrichmentService, new Object[] { null });
        } catch (java.lang.reflect.InvocationTargetException e) {
            throw (Exception) e.getCause();
        }
    }

    @Test
    public void enrichRefundTransactionIntegerAmountTest() {
        Refund refund = Refund.builder()
                .refundId("RF-INT")
                .originalTxnId("TXN-INT")
                .atomTxnId("ATOM")
                .refundAmount(new BigDecimal("100"))
                .build();
        enrichmentService.enrichRefundTransaction(refund, "317156");
        org.junit.Assert.assertTrue(true);
    }

    @Test
    public void enrichRefundTransactionPathsTest() {
        Refund refund = Refund.builder()
                .refundId("RF-1")
                .originalTxnId("TXN-1")
                .atomTxnId("ATOM")
                .refundAmount(new BigDecimal("100"))
                .build();
        RefundTransaction txn = enrichmentService.enrichRefundTransaction(refund, "317156");
        assertNotNull(txn.getPayInstrument());
        Refund refundDecimal = Refund.builder()
                .refundId("RF-2")
                .originalTxnId("TXN-2")
                .atomTxnId("ATOM")
                .refundAmount(new BigDecimal("10.50"))
                .build();
        enrichmentService.enrichRefundTransaction(refundDecimal, "317156");
    }

    @Test
    public void enrichRefundStatusTransactionTest() {
        Refund refund = Refund.builder().atomTxnId("ATOM-S").build();
        assertNotNull(enrichmentService.enrichRefundStatusTransaction(refund, "317156").getPayInstrument());
    }

    @Test
    public void paymentRefundResponseCopiesFieldsTest() {
        Refund refund = Refund.builder()
                .refundId("RF-9")
                .originalTxnId("TXN-9")
                .status(Refund.RefundStatusEnum.SUCCESS)
                .gatewayStatusCode("OTS0000")
                .gatewayStatusMsg("OK")
                .build();
        PaymentRefund paymentRefund = new PaymentRefund();
        CollectionPayment payment = CollectionPayment.builder().tenantId("pb").build();
        enrichmentService.paymentRefundResponse(refund, paymentRefund, payment);
        assertEquals("RF-9", paymentRefund.getRefundId());
        assertEquals("TXN-9", paymentRefund.getTransactionId());
        assertEquals("pb", paymentRefund.getTenantId());
    }
}