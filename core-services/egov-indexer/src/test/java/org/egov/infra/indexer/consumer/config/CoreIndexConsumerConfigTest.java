package org.egov.infra.indexer.consumer.config;

import org.apache.kafka.clients.consumer.ConsumerConfig;
import org.egov.IndexerApplicationRunnerImpl;
import org.egov.infra.indexer.consumer.CoreIndexMessageListener;
import org.egov.infra.indexer.web.contract.Mapping.ConfigKeyEnum;
import org.egov.tracer.KafkaConsumerErrorHandler;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.boot.DefaultApplicationArguments;
import org.springframework.kafka.listener.KafkaMessageListenerContainer;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CoreIndexConsumerConfigTest {

    @Mock
    private IndexerApplicationRunnerImpl runner;
    @Mock
    private CoreIndexMessageListener listener;
    @Mock
    private KafkaConsumerErrorHandler errorHandler;

    @Test
    void setTopics_excludesDedicatedConsumerTopics() throws Exception {
        CoreIndexConsumerConfig config = newConfig();
        ConcurrentHashMap<String, List<String>> topicMaps = new ConcurrentHashMap<>();
        topicMaps.put(ConfigKeyEnum.INDEX.toString(), new ArrayList<>(List.of(
                "core-topic-1",
                "pgr-create-excluded",
                "pt-create-excluded",
                "bpa-create-excluded")));
        when(runner.getTopicMaps()).thenReturn(topicMaps);
        setField(config, "pgrCreateTopic", "pgr-create-excluded");
        setField(config, "pgrUpdateTopic", "pgr-update-excluded");
        setField(config, "ptCreateTopic", "pt-create-excluded");
        setField(config, "ptUpdateTopic", "pt-update-excluded");
        setField(config, "pgrServicesCreateTopic", "pgr-svc-excluded");
        setField(config, "pgrServicesBatchCreateTopic", "pgr-batch-excluded");
        setField(config, "bpaCreateTopic", "bpa-create-excluded");
        setField(config, "bpaUpdateTopic", "bpa-update-excluded");
        setField(config, "bpaUpdateWorkflowTopic", "bpa-wf-excluded");

        assertThat(config.setTopics()).contains("core-topic-1");
        assertThat(List.of(config.topics)).doesNotContain("pgr-create-excluded");
    }

    @Test
    void consumerFactory_hasBrokerConfig() throws Exception {
        CoreIndexConsumerConfig config = newConfig();
        assertThat(config.consumerFactory().getConfigurationProperties())
                .containsEntry(ConsumerConfig.BOOTSTRAP_SERVERS_CONFIG, "localhost:9092");
    }

    @Test
    void kafkaListenerContainerFactory_isConfigured() throws Exception {
        assertThat(newConfig().kafkaListenerContainerFactory()).isNotNull();
    }

    @Test
    void container_builds() throws Exception {
        CoreIndexConsumerConfig config = newConfig();
        stubIndexTopics(config);
        assertThat(config.container()).isNotNull();
    }

    @Test
    void startContainer_successAndFailurePaths() throws Exception {
        CoreIndexConsumerConfig failing = spy(newConfig());
        doThrow(new RuntimeException("x")).when(failing).container();
        assertThat(failing.startContainer()).isFalse();

        CoreIndexConsumerConfig config = spy(newConfig());
        @SuppressWarnings("unchecked")
        KafkaMessageListenerContainer<String, String> container = mock(KafkaMessageListenerContainer.class);
        doReturn(container).when(config).container();
        assertThat(config.startContainer()).isTrue();
    }

    @Test
    void pauseContainer_behaviour() throws Exception {
        CoreIndexConsumerConfig config = newConfig();
        assertThat(config.pauseContainer()).isFalse();
        @SuppressWarnings("unchecked")
        KafkaMessageListenerContainer<String, String> container = mock(KafkaMessageListenerContainer.class);
        setField(config, "kafkaContainer", container);
        assertThat(config.pauseContainer()).isTrue();
    }

    @Test
    void pauseContainer_stopFailure_returnsFalse() throws Exception {
        CoreIndexConsumerConfig config = newConfig();
        @SuppressWarnings("unchecked")
        KafkaMessageListenerContainer<String, String> container = mock(KafkaMessageListenerContainer.class);
        doThrow(new RuntimeException("stop")).when(container).stop();
        setField(config, "kafkaContainer", container);
        assertThat(config.pauseContainer()).isFalse();
    }

    @Test
    void run_startFailure_isCaught() throws Exception {
        CoreIndexConsumerConfig config = spy(newConfig());
        doThrow(new RuntimeException("start")).when(config).startContainer();
        config.run(new DefaultApplicationArguments(new String[]{}));
        verify(config).startContainer();
    }

    @Test
    void run_callsStartContainer() throws Exception {
        CoreIndexConsumerConfig config = spy(newConfig());
        doReturn(false).when(config).startContainer();
        config.run(new DefaultApplicationArguments(new String[]{}));
        verify(config).startContainer();
    }

    private void stubIndexTopics(CoreIndexConsumerConfig config) throws Exception {
        ConcurrentHashMap<String, List<String>> topicMaps = new ConcurrentHashMap<>();
        topicMaps.put(ConfigKeyEnum.INDEX.toString(), new ArrayList<>(List.of("core-topic-1")));
        when(runner.getTopicMaps()).thenReturn(topicMaps);
        setField(config, "pgrCreateTopic", "pgr-create-excluded");
        setField(config, "pgrUpdateTopic", "pgr-update-excluded");
        setField(config, "ptCreateTopic", "pt-create-excluded");
        setField(config, "ptUpdateTopic", "pt-update-excluded");
        setField(config, "pgrServicesCreateTopic", "pgr-svc-excluded");
        setField(config, "pgrServicesBatchCreateTopic", "pgr-batch-excluded");
        setField(config, "bpaCreateTopic", "bpa-create-excluded");
        setField(config, "bpaUpdateTopic", "bpa-update-excluded");
        setField(config, "bpaUpdateWorkflowTopic", "bpa-wf-excluded");
    }

    private CoreIndexConsumerConfig newConfig() throws Exception {
        CoreIndexConsumerConfig config = new CoreIndexConsumerConfig(errorHandler, listener, runner);
        setField(config, "brokerAddress", "localhost:9092");
        setField(config, "consumerGroup", "indexer-test");
        return config;
    }

    private static void setField(Object target, String name, Object value) throws Exception {
        Field field = target.getClass().getDeclaredField(name);
        field.setAccessible(true);
        field.set(target, value);
    }
}