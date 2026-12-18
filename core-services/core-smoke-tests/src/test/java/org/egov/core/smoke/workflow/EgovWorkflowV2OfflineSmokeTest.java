package org.egov.core.smoke.workflow;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.InputStream;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.yaml.snakeyaml.Yaml;

/**
 * Offline smoke: validates {@code services.yaml} and workflow API spec paths without {@code BASE_URL}.
 * Live checks stay in {@link org.egov.core.smoke.CoreServicesSmokeTest} when {@code -Psmoke} is set.
 */
@Tag("offline")
class EgovWorkflowV2OfflineSmokeTest {

    @Test
    void servicesYamlDeclaresWorkflowBasePath() {
        Map<String, Object> entry = workflowEntry();
        assertThat(entry.get("name")).isEqualTo("egov-workflow-v2");
        assertThat(entry.get("basePath")).isEqualTo("/egov-workflow-v2");
        assertThat(entry.get("readPath")).isEqualTo("/egov-wf/process/_search");
    }

    @Test
    void workflowSpecDeclaresCoreTransitionAndSearchPaths() throws Exception {
        try (InputStream in = getClass().getResourceAsStream("/workflow-2.0-smoke-paths.yaml")) {
            assertThat(in).isNotNull();
            Object loaded = new Yaml().load(in);
            assertThat(loaded).isInstanceOf(Map.class);
            @SuppressWarnings("unchecked")
            List<String> paths = (List<String>) ((Map<String, Object>) loaded).get("paths");
            assertThat(paths).contains("/process/_transition", "/process/_search", "/process/dashboard/_count");
        }
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> workflowEntry() {
        InputStream in = EgovWorkflowV2OfflineSmokeTest.class.getResourceAsStream("/services.yaml");
        assertThat(in).isNotNull();
        Object root = new Yaml().load(in);
        List<Map<String, Object>> services = (List<Map<String, Object>>) ((Map<String, Object>) root).get("services");
        return services.stream()
                .filter(s -> "egov-workflow-v2".equals(s.get("name")))
                .findFirst()
                .orElseThrow();
    }
}