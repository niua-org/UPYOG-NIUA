package org.egov.pg.producer;

import org.egov.tracer.kafka.CustomKafkaTemplate;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.MockitoJUnitRunner;

import static org.mockito.Mockito.verify;

@RunWith(MockitoJUnitRunner.class)
public class ProducerTest {

    @Mock
    private CustomKafkaTemplate<String, Object> kafkaTemplate;

    private Producer producer;

    @Before
    public void setUp() {
        producer = new Producer(kafkaTemplate);
    }

    @Test
    public void pushSendsToKafkaTopicTest() {
        producer.push("save-pg-txns", "payload");

        ArgumentCaptor<String> topicCaptor = ArgumentCaptor.forClass(String.class);
        ArgumentCaptor<Object> valueCaptor = ArgumentCaptor.forClass(Object.class);
        verify(kafkaTemplate).send(topicCaptor.capture(), valueCaptor.capture());
        org.junit.Assert.assertEquals("save-pg-txns", topicCaptor.getValue());
        org.junit.Assert.assertEquals("payload", valueCaptor.getValue());
    }
}