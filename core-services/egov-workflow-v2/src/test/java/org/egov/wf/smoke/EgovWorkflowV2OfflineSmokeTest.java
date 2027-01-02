package org.egov.wf.smoke;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.Properties;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.yaml.snakeyaml.Yaml;

/**
 * Offline smoke: validates workflow API path fixtures and service registry expectations without a live gateway.
 */
@Tag("offline")
class EgovWorkflowV2OfflineSmokeTest {

    @Test
    void serviceRegistryExpectationMatchesDeployedPaths() {
        Map<String, Object> entry = loadYamlMap("/workflow-smoke-services-expectation.yaml");
        assertThat(entry.get("name")).isEqualTo("egov-workflow-v2");
        assertThat(entry.get("basePath")).isEqualTo("/egov-workflow-v2");
        assertThat(entry.get("readPath")).isEqualTo("/egov-wf/process/_search");

        Properties props = new Properties();
        try (InputStream in = getClass().getResourceAsStream("/application.properties")) {
            assertThat(in).isNotNull();
            props.load(in);
        } catch (Exception e) {
            throw new AssertionError(e);
        }
        assertThat(props.getProperty("server.servlet.context-path")).isEqualTo(entry.get("basePath"));
    }

    @Test
    void workflowSpecDeclaresCoreTransitionAndSearchPaths() {
        Map<String, Object> spec = loadYamlMap("/workflow-2.0-smoke-paths.yaml");
        @SuppressWarnings("unchecked")
        List<String> paths = (List<String>) spec.get("paths");
        assertThat(paths).contains("/process/_transition", "/process/_search", "/process/dashboard/_count");
    }

    @Test
    void bundledContractMatchesSmokePathFixture() throws Exception {
        try (InputStream contract = getClass().getResourceAsStream("/egov-workflow-v2-contract.yml")) {
            assertThat(contract).isNotNull();
            String yaml = new String(contract.readAllBytes(), StandardCharsets.UTF_8);
            assertThat(yaml).contains("/process/_search").contains("/process/_count").contains("basePath: /egov-wf");
        }
    }

  private static Map<String, Object> loadYamlMap(String resource) {
        try (InputStream in = EgovWorkflowV2OfflineSmokeTest.class.getResourceAsStream(resource)) {
            assertThat(in).as("resource %s", resource).isNotNull();
            Object loaded = new Yaml().load(in);
            assertThat(loaded).isInstanceOf(Map.class);
            @SuppressWarnings("unchecked")
            Map<String, Object> map = (Map<String, Object>) loaded;
            return map;
        } catch (Exception e) {
            throw new AssertionError(e);
        }
    }
}
