package org.egov.infra.indexer.producer;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.kafka.core.KafkaTemplate;

import java.util.Map;

import static org.mockito.Mockito.verify;

@ExtendWith(MockitoExtension.class)
class IndexerProducerTest {

    @Mock
    private KafkaTemplate<String, Object> kafkaTemplate;

    private IndexerProducer producer;

    @BeforeEach
    void setUp() {
        producer = new IndexerProducer(kafkaTemplate);
    }

    @Test
    void producer_withoutKey_sendsToTopic() {
        Object payload = Map.of("x", 1);
        producer.producer("topic-a", payload);
        verify(kafkaTemplate).send("topic-a", payload);
    }

    @Test
    void producer_withKey_sendsKeyedMessage() {
        producer.producer("topic-b", "key-1", "value");
        verify(kafkaTemplate).send("topic-b", "key-1", "value");
    }

}