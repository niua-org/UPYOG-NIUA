package org.egov.tracer;

import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.kafka.listener.MessageListenerContainer;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;

import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class KafkaConsumerErrorHandlerTest {

    @Mock
    private ExceptionAdvise exceptionAdvise;

    @Mock
    private MessageListenerContainer container;

    private KafkaConsumerErrorHandler handler;

    @BeforeEach
    void setUp() {
        handler = new KafkaConsumerErrorHandler(exceptionAdvise);
    }

    @Test
    void handleRemainingWhenPublishDisabled() {
        ReflectionTestUtils.setField(handler, "sendErrorsToKafka", false);
        ConsumerRecord<String, String> consumerRecord = new ConsumerRecord<>("topic", 0, 0L, "k", "{\"a\":1}");
        handler.handleRemaining(new RuntimeException("e"), List.of(consumerRecord), null, container);
        verifyNoInteractions(exceptionAdvise);
    }

    @Test
    void handleRemainingWhenPublishEnabled() {
        ReflectionTestUtils.setField(handler, "sendErrorsToKafka", true);
        ConsumerRecord<String, String> consumerRecord = new ConsumerRecord<>("topic", 0, 0L, "k", "{\"a\":1}");
        handler.handleRemaining(new RuntimeException("e"), List.of(consumerRecord), null, container);
        verify(exceptionAdvise).sendErrorMessage(any(), any(), eq("topic"), eq(false));

        ConsumerRecord<String, Object> bad = new ConsumerRecord<>("t", 0, 0L, "k", new Object());
        handler.handleRemaining(new RuntimeException("e"), List.of(bad), null, container);
        verify(exceptionAdvise, times(2)).sendErrorMessage(any(), any(), anyString(), eq(false));
    }
}