package org.egov.infra.indexer.consumer.config;

import org.egov.IndexerApplicationRunnerImpl;
import org.egov.infra.indexer.consumer.PTCustomIndexMessageListener;
import org.egov.tracer.KafkaConsumerErrorHandler;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.boot.DefaultApplicationArguments;
import org.springframework.kafka.listener.KafkaMessageListenerContainer;

import java.lang.reflect.Field;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.verify;

@ExtendWith(MockitoExtension.class)
class PTCustomIndexConsumerConfigTest {

    @Mock
    private IndexerApplicationRunnerImpl runner;
    @Mock
    private PTCustomIndexMessageListener listener;
    @Mock
    private KafkaConsumerErrorHandler errorHandler;
    @Test
    void setTopics_assignsPtTopics() throws Exception {
        PTCustomIndexConsumerConfig config = newConfig();
        config.setTopics();
        assertThat(config.topics).containsExactly("pt-create", "pt-update", "pt-legacy");
    }

    @Test
    void lifecycleMethods() throws Exception {
        PTCustomIndexConsumerConfig config = spy(newConfig());
        assertThat(config.consumerFactory()).isNotNull();
        assertThat(config.kafkaListenerContainerFactory()).isNotNull();
        assertThat(config.container()).isNotNull();

        doThrow(new RuntimeException()).when(config).container();
        assertThat(config.startContainer()).isFalse();

        PTCustomIndexConsumerConfig ok = spy(newConfig());
        @SuppressWarnings("unchecked")
        KafkaMessageListenerContainer<String, String> container = mock(KafkaMessageListenerContainer.class);
        doReturn(container).when(ok).container();
        assertThat(ok.startContainer()).isTrue();

        assertThat(newConfig().pauseContainer()).isFalse();
        setField(ok, "kafkaContainer", container);
        assertThat(ok.pauseContainer()).isTrue();
        doThrow(new RuntimeException("stop")).when(container).stop();
        assertThat(ok.pauseContainer()).isFalse();

        config = spy(newConfig());
        doThrow(new RuntimeException("start")).when(config).startContainer();
        config.run(new DefaultApplicationArguments(new String[]{}));

        config = spy(newConfig());
        doReturn(false).when(config).startContainer();
        config.run(new DefaultApplicationArguments(new String[]{}));
        verify(config).startContainer();
    }

    private PTCustomIndexConsumerConfig newConfig() throws Exception {
        PTCustomIndexConsumerConfig config = new PTCustomIndexConsumerConfig(errorHandler, listener, runner);
        setField(config, "brokerAddress", "localhost:9092");
        setField(config, "consumerGroup", "indexer-test");
        setField(config, "ptCreateTopic", "pt-create");
        setField(config, "ptUpdateTopic", "pt-update");
        setField(config, "ptLegacyTopic", "pt-legacy");
        return config;
    }

    private static void setField(Object target, String name, Object value) throws Exception {
        Field field = target.getClass().getDeclaredField(name);
        field.setAccessible(true);
        field.set(target, value);
    }
}