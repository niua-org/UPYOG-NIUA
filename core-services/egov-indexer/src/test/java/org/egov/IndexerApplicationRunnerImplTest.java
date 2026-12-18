package org.egov;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.boot.ApplicationArguments;
import org.springframework.context.ApplicationContext;
import org.springframework.core.io.DefaultResourceLoader;
import org.springframework.core.io.ResourceLoader;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.spy;

class IndexerApplicationRunnerImplTest {

    private ResourceLoader resourceLoader;
    private ApplicationContext applicationContext;

    @BeforeEach
    void setUp() {
        resourceLoader = new DefaultResourceLoader();
        applicationContext = mock(ApplicationContext.class);
    }

    @Test
    void run_loadsClasspathYaml() throws Exception {
        IndexerApplicationRunnerImpl runner = newRunner("classpath:indexer-test-config.yml");
        runner.run(mock(ApplicationArguments.class));
        assertThat(runner.getMappingMaps()).containsKey("test-index-topic");
        assertThat(runner.getVersionMap()).containsKey("2.0.0");
        assertThat(runner.getTopicMaps().get("INDEX")).contains("test-index-topic");
    }

    @Test
    void resolveAllConfigFolders_picksYamlFilesFromDirectory(@TempDir Path folder) throws IOException {
        Path yaml = folder.resolve("sample.yml");
        Files.writeString(yaml, "ServiceMaps:\n serviceName: x\n version: 1.0.0\n mappings: []\n");
        IndexerApplicationRunnerImpl runner = new IndexerApplicationRunnerImpl(resourceLoader, applicationContext);

        List<String> resolved = runner.resolveAllConfigFolders(List.of(folder.toString()), "yaml,yml");

        assertThat(resolved).anyMatch(path -> path.endsWith("sample.yml"));
    }

    @Test
    void resolveAllConfigFolders_directYamlPath_isReturned() {
        IndexerApplicationRunnerImpl runner = new IndexerApplicationRunnerImpl(resourceLoader, applicationContext);
        List<String> resolved = runner.resolveAllConfigFolders(
                List.of("classpath:indexer-test-config.yml"), "yaml,yml");
        assertThat(resolved).containsExactly("classpath:indexer-test-config.yml");
    }

    @Test
    void getFilesInFolder_missingFolder_throws() {
        IndexerApplicationRunnerImpl runner = new IndexerApplicationRunnerImpl(resourceLoader, applicationContext);
        assertThatThrownBy(() -> runner.getFilesInFolder("/path/does-not-exist", List.of("yml")))
                .isInstanceOf(RuntimeException.class)
                .hasMessageContaining("doesn't exists");
    }

    @Test
    void readFiles_invalidYaml_invokesShutdown(@TempDir Path tempDir) throws Exception {
        Path bad = tempDir.resolve("broken.yml");
        Files.writeString(bad, "::::not yaml::::");
        IndexerApplicationRunnerImpl runner = spy(newRunner(bad.toUri().toString()));
        doThrow(new RuntimeException("stop")).when(runner).exitOnConfigFailure();
        assertThatThrownBy(runner::readFiles).isInstanceOf(RuntimeException.class).hasMessage("stop");
    }

    @Test
    void readFiles_noConfigFiles_invokesShutdown() throws Exception {
        IndexerApplicationRunnerImpl runner = spy(newRunner("/definitely/missing-folder"));
        doThrow(new RuntimeException("stop")).when(runner).exitOnConfigFailure();
        assertThatThrownBy(runner::readFiles).isInstanceOf(RuntimeException.class).hasMessage("stop");
    }

    @Test
    void run_whenReadFilesThrows_logsAndContinues() throws Exception {
        IndexerApplicationRunnerImpl runner = spy(newRunner("classpath:indexer-test-config.yml"));
        doThrow(new RuntimeException("load failed")).when(runner).readFiles();
        runner.run(mock(ApplicationArguments.class));
        assertThat(runner.getMappingMaps()).isEmpty();
    }

    private IndexerApplicationRunnerImpl newRunner(String yamlList) throws Exception {
        IndexerApplicationRunnerImpl runner = new IndexerApplicationRunnerImpl(resourceLoader, applicationContext);
        setYamlList(runner, yamlList);
        return runner;
    }

    private static void setYamlList(IndexerApplicationRunnerImpl runner, String yamlList) throws Exception {
        var field = IndexerApplicationRunnerImpl.class.getDeclaredField("yamllist");
        field.setAccessible(true);
        field.set(runner, yamlList);
    }

}