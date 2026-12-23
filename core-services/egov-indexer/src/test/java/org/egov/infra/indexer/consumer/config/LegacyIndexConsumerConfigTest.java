package org.egov.infra.indexer.consumer.config;

import org.egov.IndexerApplicationRunnerImpl;
import org.egov.infra.indexer.consumer.LegacyIndexMessageListener;
import org.egov.infra.indexer.web.contract.Mapping.ConfigKeyEnum;
import org.egov.tracer.KafkaConsumerErrorHandler;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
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
@MockitoSettings(strictness = Strictness.LENIENT)
class LegacyIndexConsumerConfigTest {

    @Mock
    private IndexerApplicationRunnerImpl runner;
    @Mock
    private LegacyIndexMessageListener listener;
    @Mock
    private KafkaConsumerErrorHandler errorHandler;

    @Test
    void setTopics_excludesPtAndPgrLegacyTopics() throws Exception {
        LegacyIndexConsumerConfig config = newConfig();
        ConcurrentHashMap<String, List<String>> maps = new ConcurrentHashMap<>();
        maps.put(ConfigKeyEnum.LEGACYINDEX.toString(), new ArrayList<>(List.of(
                "legacy-core", "pt-legacy-excluded", "pgr-legacy-excluded")));
        when(runner.getTopicMaps()).thenReturn(maps);
        setField(config, "legacyIndexTopic", "legacy-job-topic");
        setField(config, "ptLegacyTopic", "pt-legacy-excluded");
        setField(config, "pgrLegacyTopic", "pgr-legacy-excluded");

        assertThat(config.setTopics()).contains("legacy-core");
        assertThat(List.of(config.topics)).doesNotContain("pt-legacy-excluded");
    }

    @Test
    void lifecycleMethods() throws Exception {
        LegacyIndexConsumerConfig config = spy(newConfig());
        stubTopics(config);
        assertThat(config.consumerFactory()).isNotNull();
        assertThat(config.kafkaListenerContainerFactory()).isNotNull();
        assertThat(config.container()).isNotNull();

        doThrow(new RuntimeException()).when(config).container();
        assertThat(config.startContainer()).isFalse();

        LegacyIndexConsumerConfig ok = spy(newConfig());
        stubTopics(ok);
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

    private void stubTopics(LegacyIndexConsumerConfig config) throws Exception {
        ConcurrentHashMap<String, List<String>> maps = new ConcurrentHashMap<>();
        maps.put(ConfigKeyEnum.LEGACYINDEX.toString(), new ArrayList<>(List.of("legacy-core")));
        when(runner.getTopicMaps()).thenReturn(maps);
        setField(config, "legacyIndexTopic", "legacy-job-topic");
        setField(config, "ptLegacyTopic", "pt-legacy-excluded");
        setField(config, "pgrLegacyTopic", "pgr-legacy-excluded");
    }

    private LegacyIndexConsumerConfig newConfig() throws Exception {
        LegacyIndexConsumerConfig config = new LegacyIndexConsumerConfig(errorHandler, listener, runner);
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