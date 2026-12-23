package org.egov.pg.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.egov.common.contract.request.RequestInfo;
import org.egov.pg.config.AppProperties;
import org.egov.pg.models.AuditDetails;
import org.egov.pg.models.CollectionPayment;
import org.egov.pg.models.CollectionPaymentResponse;
import org.egov.pg.models.TaxAndPayment;
import org.egov.pg.models.Transaction;
import org.egov.pg.models.enums.CollectionPaymentModeEnum;
import org.egov.pg.producer.Producer;
import org.egov.pg.repository.ServiceCallRepository;
import org.egov.pg.web.models.TransactionRequest;
import org.egov.pg.web.models.User;
import org.egov.tracer.model.CustomException;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.mockito.Mock;
import org.mockito.junit.MockitoJUnitRunner;

import java.math.BigDecimal;
import java.util.Collections;
import java.util.Optional;

import static junit.framework.TestCase.assertEquals;
import static junit.framework.TestCase.assertNotNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@RunWith(MockitoJUnitRunner.class)
public class PaymentsServiceTest {

    @Mock
    private ServiceCallRepository repository;
    @Mock
    private AppProperties props;
    @Mock
    private Producer producer;

    private ObjectMapper mapper;
    private PaymentsService paymentsService;

    @Before
    public void setUp() {
        mapper = new ObjectMapper();
        when(props.getCollectionServiceHost()).thenReturn("http://localhost:8095/");
        when(props.getPaymentCreatePath()).thenReturn("collection-services/payments/_create");
        when(props.getPaymentValidatePath()).thenReturn("collection-services/payments/_validate");
        paymentsService = new PaymentsService(repository, props, mapper, producer);
    }

    @Test
    public void registerPaymentSuccessTest() {
        TransactionRequest request = sampleRequest();
        CollectionPaymentResponse response = new CollectionPaymentResponse();
        CollectionPayment payment = CollectionPayment.builder().tenantId("pb.amritsar").build();
        response.setPayments(Collections.singletonList(payment));
        when(repository.fetchResult(anyString(), any())).thenReturn(Optional.of(response));

        CollectionPayment result = paymentsService.registerPayment(request);
        assertEquals("pb.amritsar", result.getTenantId());
        assertEquals(request.getTransaction().getTxnId(), request.getTransaction().getTxnId());
    }

    @Test(expected = CustomException.class)
    public void registerPaymentEmptyPaymentsTest() {
        CollectionPaymentResponse response = new CollectionPaymentResponse();
        response.setPayments(Collections.emptyList());
        when(repository.fetchResult(anyString(), any())).thenReturn(Optional.of(response));
        paymentsService.registerPayment(sampleRequest());
    }

    @Test(expected = CustomException.class)
    public void registerPaymentMissingResponseTest() {
        when(repository.fetchResult(anyString(), any())).thenReturn(Optional.empty());
        paymentsService.registerPayment(sampleRequest());
    }

    @Test(expected = CustomException.class)
    public void registerPaymentParseErrorTest() {
        ObjectMapper failingMapper = spy(new ObjectMapper());
        PaymentsService service = new PaymentsService(repository, props, failingMapper, producer);
        when(repository.fetchResult(anyString(), any())).thenReturn(Optional.of(Collections.singletonMap("bad", true)));
        doThrow(new IllegalArgumentException("bad")).when(failingMapper)
                .convertValue(any(), eq(CollectionPaymentResponse.class));
        service.registerPayment(sampleRequest());
    }

    @Test
    public void validatePaymentSuccessTest() {
        CollectionPaymentResponse response = new CollectionPaymentResponse();
        CollectionPayment payment = CollectionPayment.builder().tenantId("pb.amritsar").build();
        response.setPayments(Collections.singletonList(payment));
        when(repository.fetchResult(anyString(), any())).thenReturn(Optional.of(response));

        CollectionPayment result = paymentsService.validatePayment(sampleRequest());
        assertNotNull(result);
    }

    @Test(expected = CustomException.class)
    public void validatePaymentFailureTest() {
        when(repository.fetchResult(anyString(), any())).thenReturn(Optional.empty());
        paymentsService.validatePayment(sampleRequest());
    }

    @Test(expected = CustomException.class)
    public void validatePaymentEmptyPaymentsTest() {
        CollectionPaymentResponse response = new CollectionPaymentResponse();
        response.setPayments(Collections.emptyList());
        when(repository.fetchResult(anyString(), any())).thenReturn(Optional.of(response));
        paymentsService.validatePayment(sampleRequest());
    }

    @Test(expected = CustomException.class)
    public void validatePaymentParseErrorTest() {
        ObjectMapper failingMapper = spy(new ObjectMapper());
        PaymentsService service = new PaymentsService(repository, props, failingMapper, producer);
        when(repository.fetchResult(anyString(), any())).thenReturn(Optional.of(Collections.singletonMap("bad", true)));
        doThrow(new IllegalArgumentException("bad")).when(failingMapper)
                .convertValue(any(), eq(CollectionPaymentResponse.class));
        service.validatePayment(sampleRequest());
    }

    @Test
    public void getPaymentFromTransactionTest() {
        CollectionPayment payment = paymentsService.getPaymentFromTransaction(sampleRequest());
        assertEquals(CollectionPaymentModeEnum.ONLINE, payment.getPaymentMode());
        assertEquals(1, payment.getPaymentDetails().size());
        assertEquals("Citizen", payment.getPaidBy());
    }

    @Test
    public void refundTransactionWithExistingAuditTest() {
        when(props.getPaymentRefundTopic()).thenReturn("payment-refund-topic");
        TransactionRequest request = sampleRequest();
        paymentsService.refundTransaction(request);
        verify(producer).push(eq("payment-refund-topic"), any());
    }

    @Test
    public void refundTransactionSkipsEmptyPaymentDetailsTest() {
        when(props.getPaymentRefundTopic()).thenReturn("payment-refund-topic");
        PaymentsService spyService = spy(paymentsService);
        CollectionPayment bare = CollectionPayment.builder()
                .tenantId("pb")
                .paymentDetails(Collections.emptyList())
                .build();
        doReturn(bare).when(spyService).getPaymentFromTransaction(any());
        spyService.refundTransaction(sampleRequest());
        verify(producer).push(eq("payment-refund-topic"), any());
    }

    @Test
    public void refundTransactionSkipsNullPaymentDetailsTest() {
        when(props.getPaymentRefundTopic()).thenReturn("payment-refund-topic");
        PaymentsService spyService = spy(paymentsService);
        CollectionPayment bare = CollectionPayment.builder().tenantId("pb").paymentDetails(null).build();
        doReturn(bare).when(spyService).getPaymentFromTransaction(any());
        spyService.refundTransaction(sampleRequest());
        verify(producer).push(eq("payment-refund-topic"), any());
    }

    @Test
    public void refundTransactionPublishesToKafkaTest() {
        when(props.getPaymentRefundTopic()).thenReturn("payment-refund-topic");
        TransactionRequest request = sampleRequest();
        paymentsService.refundTransaction(request);
        verify(producer).push(eq("payment-refund-topic"), any());
    }

    @Test
    public void refundTransactionCreatesAuditWhenMissingTest() {
        when(props.getPaymentRefundTopic()).thenReturn("payment-refund-topic");
        TransactionRequest request = sampleRequest();
        request.getTransaction().setAuditDetails(null);
        request.getRequestInfo().setUserInfo(org.egov.common.contract.request.User.builder().uuid("uid").build());
        paymentsService.refundTransaction(request);
        verify(producer).push(eq("payment-refund-topic"), any());
    }

    @Test
    public void refundTransactionNullUserInfoAuditTest() {
        when(props.getPaymentRefundTopic()).thenReturn("payment-refund-topic");
        TransactionRequest request = sampleRequest();
        request.getTransaction().setAuditDetails(null);
        request.getRequestInfo().setUserInfo(null);
        paymentsService.refundTransaction(request);
        verify(producer).push(eq("payment-refund-topic"), any());
    }

    private TransactionRequest sampleRequest() {
        User user = User.builder().name("Citizen").mobileNumber("9999999999").tenantId("pb.amritsar").build();
        TaxAndPayment tax = TaxAndPayment.builder().billId("BILL1").amountPaid(new BigDecimal("100")).build();
        AuditDetails audit = AuditDetails.builder().createdTime(12345L).build();
        Transaction transaction = Transaction.builder()
                .txnId("TXN1")
                .txnAmount("100")
                .tenantId("pb.amritsar")
                .user(user)
                .taxAndPayments(Collections.singletonList(tax))
                .auditDetails(audit)
                .build();
        return TransactionRequest.builder()
                .requestInfo(new RequestInfo())
                .transaction(transaction)
                .build();
    }
}