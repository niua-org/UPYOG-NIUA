package org.egov;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.MockedStatic;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.SpringApplication;
import org.springframework.context.ApplicationContext;
import org.springframework.core.io.DefaultResourceLoader;
import org.springframework.core.io.ResourceLoader;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.verify;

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
        assertThat(runner.getTopicMaps().get("INDEX")).contains("test-index-topic", "test-index-topic-2");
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
    void getFilesInFolder_nonYamlFilesAreIgnored(@TempDir Path folder) throws IOException {
        Files.writeString(folder.resolve("ignore.txt"), "x");
        IndexerApplicationRunnerImpl runner = new IndexerApplicationRunnerImpl(resourceLoader, applicationContext);
        assertThat(runner.getFilesInFolder(folder.toString(), List.of("yml"))).isEmpty();
    }

    @Test
    void readFiles_emptyYamlList_triggersShutdown() throws Exception {
        IndexerApplicationRunnerImpl runner = spy(newRunner(""));
        doThrow(new RuntimeException("stop")).when(runner).exitOnConfigFailure();
        assertThatThrownBy(runner::readFiles).isInstanceOf(RuntimeException.class).hasMessage("stop");
    }

    @Test
    void exitOnConfigFailure_invokesSpringExitBeforeExit() throws Exception {
        IndexerApplicationRunnerImpl runner = newRunner("classpath:indexer-test-config.yml");
        try (MockedStatic<SpringApplication> spring = mockStatic(SpringApplication.class)) {
            spring.when(() -> SpringApplication.exit(applicationContext)).thenThrow(new RuntimeException("halt"));
            assertThatThrownBy(runner::exitOnConfigFailure).isInstanceOf(RuntimeException.class).hasMessage("halt");
            spring.verify(() -> SpringApplication.exit(applicationContext));
        }
    }

    @Test
    void getFilesInFolder_listsYamlFiles(@TempDir Path folder) throws IOException {
        Files.writeString(folder.resolve("ignore.txt"), "x");
        Files.writeString(folder.resolve("cfg.yml"), "ServiceMaps:\n serviceName: x\n version: 1.0.0\n mappings: []\n");
        IndexerApplicationRunnerImpl runner = new IndexerApplicationRunnerImpl(resourceLoader, applicationContext);

        List<String> files = runner.getFilesInFolder(folder.toString(), List.of("yml", "yaml"));

        assertThat(files).anyMatch(uri -> uri.contains("cfg.yml"));
    }

    @Test
    void readFiles_invalidYaml_invokesShutdown(@TempDir Path tempDir) throws Exception {
        Path bad = tempDir.resolve("broken.yml");
        Files.writeString(bad, "::::not yaml::::");
        IndexerApplicationRunnerImpl runner = newRunner(bad.toUri().toString());
        SecurityManager previous = System.getSecurityManager();
        System.setSecurityManager(new SecurityManager() {
            @Override
            public void checkPermission(java.security.Permission perm) {
            }

            @Override
            public void checkExit(int status) {
                throw new IllegalStateException("exit:" + status);
            }
        });
        try (MockedStatic<SpringApplication> spring = mockStatic(SpringApplication.class)) {
            spring.when(() -> SpringApplication.exit(applicationContext)).thenReturn(0);
            assertThatThrownBy(runner::readFiles).isInstanceOf(IllegalStateException.class).hasMessage("exit:1");
        } finally {
            System.setSecurityManager(previous);
        }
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

    @Test
    void getFilesInFolder_filePath_listFilesNull_returnsEmpty(@TempDir Path tempDir) throws IOException {
        Path file = tempDir.resolve("not-a-dir.txt");
        Files.writeString(file, "x");
        IndexerApplicationRunnerImpl runner = new IndexerApplicationRunnerImpl(resourceLoader, applicationContext);
        assertThat(runner.getFilesInFolder(file.toString(), List.of("yml"))).isEmpty();
    }

    @Test
    void readFiles_invalidYaml_marksFailedAndCallsExit(@TempDir Path tempDir) throws Exception {
        Path bad = tempDir.resolve("broken.yml");
        Files.writeString(bad, "::::not yaml::::");
        IndexerApplicationRunnerImpl runner = spy(newRunner(bad.toUri().toString()));
        doNothing().when(runner).exitOnConfigFailure();
        runner.readFiles();
        verify(runner).exitOnConfigFailure();
    }

    @Test
    void readFiles_folderWithNoYaml_triggersShutdown(@TempDir Path folder) throws Exception {
        Files.writeString(folder.resolve("readme.txt"), "no yaml here");
        IndexerApplicationRunnerImpl runner = spy(newRunner(folder.toString()));
        doThrow(new RuntimeException("stop")).when(runner).exitOnConfigFailure();
        assertThatThrownBy(runner::readFiles).isInstanceOf(RuntimeException.class).hasMessage("stop");
    }

    @Test
    void readFiles_commaOnlyYamlList_triggersShutdown() throws Exception {
        IndexerApplicationRunnerImpl runner = spy(newRunner(","));
        doThrow(new RuntimeException("stop")).when(runner).exitOnConfigFailure();
        assertThatThrownBy(runner::readFiles).isInstanceOf(RuntimeException.class).hasMessage("stop");
    }

    @Test
    void exitOnConfigFailure_invokesSpringExitAndTerminateJvm() throws Exception {
        IndexerApplicationRunnerImpl runner = spy(newRunner("classpath:indexer-test-config.yml"));
        try (MockedStatic<SpringApplication> spring = mockStatic(SpringApplication.class)) {
            spring.when(() -> SpringApplication.exit(applicationContext)).thenReturn(0);
            doNothing().when(runner).terminateJvm(1);
            runner.exitOnConfigFailure();
            spring.verify(() -> SpringApplication.exit(applicationContext));
            verify(runner).terminateJvm(1);
        }
    }

    @Test
    void terminateJvm_whenSkipExitProperty_set_throwsWithoutSystemExit() throws Exception {
        IndexerApplicationRunnerImpl runner = newRunner("classpath:indexer-test-config.yml");
        String previous = System.getProperty("egov.indexer.skipProcessExit");
        System.setProperty("egov.indexer.skipProcessExit", "true");
        try {
            assertThatThrownBy(() -> runner.terminateJvm(1))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessage("exit:1");
        } finally {
            if (previous == null) {
                System.clearProperty("egov.indexer.skipProcessExit");
            } else {
                System.setProperty("egov.indexer.skipProcessExit", previous);
            }
        }
    }

    @Test
    void terminateJvm_withoutSkipProperty_invokesSystemExit() throws Exception {
        IndexerApplicationRunnerImpl runner = newRunner("classpath:indexer-test-config.yml");
        System.clearProperty("egov.indexer.skipProcessExit");
        SecurityManager previous = System.getSecurityManager();
        System.setSecurityManager(new SecurityManager() {
            @Override
            public void checkPermission(java.security.Permission perm) {
            }

            @Override
            public void checkExit(int status) {
                throw new IllegalStateException("exit-blocked:" + status);
            }
        });
        try {
            assertThatThrownBy(() -> runner.terminateJvm(1))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessage("exit-blocked:1");
        } finally {
            System.setSecurityManager(previous);
        }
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