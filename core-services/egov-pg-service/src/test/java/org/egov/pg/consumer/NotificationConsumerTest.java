package org.egov.pg.consumer;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.egov.pg.models.Transaction;
import org.egov.pg.service.NotificationService;
import org.egov.pg.web.models.TransactionRequest;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.MockitoJUnitRunner;

import java.util.HashMap;
import java.util.Map;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;

@RunWith(MockitoJUnitRunner.class)
public class NotificationConsumerTest {

    @Mock
    private NotificationService notificationService;

  private ObjectMapper mapper;
    private NotificationConsumer notificationConsumer;

    @Before
    public void setUp() {
        mapper = new ObjectMapper();
        notificationConsumer = new NotificationConsumer(notificationService, mapper);
    }

    @Test
    public void listenInvokesSmsNotificationTest() {
        Map<String, Object> kafkaPayload = new HashMap<>();
        kafkaPayload.put("RequestInfo", new HashMap<>());
        Map<String, Object> txn = new HashMap<>();
        txn.put("txnId", "PG_001");
        kafkaPayload.put("Transaction", txn);

        notificationConsumer.listen(kafkaPayload, "save-pg-txns");

        ArgumentCaptor<TransactionRequest> captor = ArgumentCaptor.forClass(TransactionRequest.class);
        verify(notificationService).smsNotification(captor.capture(), eq("save-pg-txns"));
        org.junit.Assert.assertNotNull(captor.getValue().getTransaction());
    }

    @Test
    public void listenSwallowsNotificationErrorsTest() {
        Map<String, Object> kafkaPayload = new HashMap<>();
        kafkaPayload.put("Transaction", Transaction.builder().txnId("PG_002").build());
        doThrow(new RuntimeException("sms failed")).when(notificationService)
                .smsNotification(any(TransactionRequest.class), any(String.class));

        notificationConsumer.listen(kafkaPayload, "update-pg-txns");
        org.junit.Assert.assertTrue(true);
    }
}