package org.egov.infra.indexer.consumer.config;

import org.apache.kafka.clients.consumer.ConsumerConfig;
import org.egov.IndexerApplicationRunnerImpl;
import org.egov.infra.indexer.consumer.ReindexMessageListener;
import org.egov.infra.indexer.web.contract.Mapping.ConfigKeyEnum;
import org.egov.tracer.KafkaConsumerErrorHandler;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.boot.DefaultApplicationArguments;
import org.springframework.kafka.core.ConsumerFactory;
import org.springframework.kafka.listener.KafkaMessageListenerContainer;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.verify;

@ExtendWith(MockitoExtension.class)
class ReindexConsumerConfigTest {

    @Mock
    private IndexerApplicationRunnerImpl runner;
    @Mock
    private ReindexMessageListener listener;
    @Mock
    private KafkaConsumerErrorHandler errorHandler;

    @Test
    void setTopics_includesReindexTopic() throws Exception {
        ReindexConsumerConfig config = newConfig();
        Map<String, List<String>> topicsMap = new HashMap<>();
        topicsMap.put(ConfigKeyEnum.REINDEX.toString(), new ArrayList<>(List.of("configured-reindex")));
        org.mockito.Mockito.when(runner.getTopicMaps()).thenReturn(new java.util.concurrent.ConcurrentHashMap<>(topicsMap));

        assertThat(config.setTopics()).contains("configured-reindex").contains("extra-reindex");
        assertThat(config.topics).isNotEmpty();
    }

    @Test
    void consumerFactory_containsBootstrapServers() throws Exception {
        ReindexConsumerConfig config = newConfig();
        ConsumerFactory<String, String> factory = config.consumerFactory();
        assertThat(factory.getConfigurationProperties())
                .containsEntry(ConsumerConfig.BOOTSTRAP_SERVERS_CONFIG, "localhost:9092");
    }

    @Test
    void kafkaListenerContainerFactory_buildsFactory() throws Exception {
        ReindexConsumerConfig config = newConfig();
        assertThat(config.kafkaListenerContainerFactory()).isNotNull();
    }

    @Test
    void container_buildsListenerContainer() throws Exception {
        ReindexConsumerConfig config = newConfig();
        stubRunnerTopics();
        assertThat(config.container()).isNotNull();
    }

    @Test
    void startContainer_whenContainerBuildFails_returnsFalse() throws Exception {
        ReindexConsumerConfig config = spy(newConfig());
        doThrow(new RuntimeException("bad topics")).when(config).container();
        assertThat(config.startContainer()).isFalse();
    }

    @Test
    void startContainer_startsKafkaContainer() throws Exception {
        ReindexConsumerConfig config = spy(newConfig());
        @SuppressWarnings("unchecked")
        KafkaMessageListenerContainer<String, String> container = mock(KafkaMessageListenerContainer.class);
        doReturn(container).when(config).container();
        assertThat(config.startContainer()).isTrue();
        verify(container).start();
    }

    @Test
    void pauseContainer_withoutContainer_returnsFalse() throws Exception {
        ReindexConsumerConfig config = newConfig();
        assertThat(config.pauseContainer()).isFalse();
    }

    @Test
    void pauseContainer_stopsRunningContainer() throws Exception {
        ReindexConsumerConfig config = newConfig();
        @SuppressWarnings("unchecked")
        KafkaMessageListenerContainer<String, String> container = mock(KafkaMessageListenerContainer.class);
        setField(config, "kafkaContainer", container);
        assertThat(config.pauseContainer()).isTrue();
        verify(container).stop();
    }

    @Test
    void pauseContainer_whenStopFails_returnsFalse() throws Exception {
        ReindexConsumerConfig config = newConfig();
        @SuppressWarnings("unchecked")
        KafkaMessageListenerContainer<String, String> container = mock(KafkaMessageListenerContainer.class);
        doThrow(new RuntimeException("stop")).when(container).stop();
        setField(config, "kafkaContainer", container);
        assertThat(config.pauseContainer()).isFalse();
    }

    @Test
    void run_invokesStartContainer() throws Exception {
        ReindexConsumerConfig config = spy(newConfig());
        doReturn(false).when(config).startContainer();
        config.run(new DefaultApplicationArguments(new String[]{}));
        verify(config).startContainer();
    }

    @Test
    void run_whenStartThrows_isCaught() throws Exception {
        ReindexConsumerConfig config = spy(newConfig());
        doThrow(new RuntimeException("start")).when(config).startContainer();
        config.run(new DefaultApplicationArguments(new String[]{}));
        verify(config).startContainer();
    }

    private ReindexConsumerConfig newConfig() throws Exception {
        ReindexConsumerConfig config = new ReindexConsumerConfig(errorHandler, listener, runner);
        setField(config, "brokerAddress", "localhost:9092");
        setField(config, "consumerGroup", "indexer-test");
        setField(config, "reindexTopic", "extra-reindex");
        return config;
    }

    private void stubRunnerTopics() {
        Map<String, List<String>> topicsMap = new HashMap<>();
        topicsMap.put(ConfigKeyEnum.REINDEX.toString(), new ArrayList<>(List.of("configured-reindex")));
        org.mockito.Mockito.when(runner.getTopicMaps()).thenReturn(new java.util.concurrent.ConcurrentHashMap<>(topicsMap));
    }

    private static void setField(Object target, String name, Object value) throws Exception {
        Field field = target.getClass().getDeclaredField(name);
        field.setAccessible(true);
        field.set(target, value);
    }
}