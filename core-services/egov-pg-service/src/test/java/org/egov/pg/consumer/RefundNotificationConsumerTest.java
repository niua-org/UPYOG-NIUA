package org.egov.pg.consumer;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.egov.pg.config.AppProperties;
import org.egov.pg.models.CollectionPayment;
import org.egov.pg.models.CollectionPaymentRequest;
import org.egov.pg.models.Refund;
import org.egov.pg.models.RefundRequest;
import org.egov.pg.service.NotificationService;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.mockito.Mock;
import org.mockito.junit.MockitoJUnitRunner;

import java.util.HashMap;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@RunWith(MockitoJUnitRunner.class)
public class RefundNotificationConsumerTest {

    @Mock
    private NotificationService notificationService;
    @Mock
    private AppProperties appProperties;

    private ObjectMapper mapper;
    private RefundNotificationConsumer consumer;

    @Before
    public void setUp() {
        mapper = new ObjectMapper();
        consumer = new RefundNotificationConsumer();
        org.springframework.test.util.ReflectionTestUtils.setField(consumer, "notificationService", notificationService);
        org.springframework.test.util.ReflectionTestUtils.setField(consumer, "appProperties", appProperties);
        org.springframework.test.util.ReflectionTestUtils.setField(consumer, "mapper", mapper);
        when(appProperties.getUpdateRefundTxnsTopic()).thenReturn("update-pg-refund-txns");
    }

    @Test
    public void listenUpdateRefundTopicTest() {
        RefundRequest refundRequest = new RefundRequest();
        refundRequest.setRefund(Refund.builder().refundId("RF-1").build());
        HashMap<String, Object> record = mapper.convertValue(refundRequest, HashMap.class);

        consumer.listen(record, "update-pg-refund-txns");

        verify(notificationService).refundInitiateSmsNotification(any(RefundRequest.class), eq("update-pg-refund-txns"));
        verify(notificationService, never()).refundSuccessSmsNotification(any(), any());
    }

    @Test
    public void listenPaymentRefundTopicTest() {
        CollectionPaymentRequest paymentRequest = CollectionPaymentRequest.builder()
                .payment(CollectionPayment.builder().transactionNumber("TXN-1").build())
                .build();
        HashMap<String, Object> record = mapper.convertValue(paymentRequest, HashMap.class);

        consumer.listen(record, "payment-refund-txn");

        verify(notificationService).refundSuccessSmsNotification(any(CollectionPaymentRequest.class), eq("payment-refund-txn"));
    }

    @Test
    public void listenSwallowsErrorsTest() {
        CollectionPaymentRequest paymentRequest = CollectionPaymentRequest.builder()
                .payment(CollectionPayment.builder().build())
                .build();
        HashMap<String, Object> record = mapper.convertValue(paymentRequest, HashMap.class);
        doThrow(new RuntimeException("bad")).when(notificationService)
                .refundSuccessSmsNotification(any(), any());
        consumer.listen(record, "other-topic");
    }
}