package org.egov.core.smoke;

import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class ServiceDefinitionTest {

    @Test
    void fromYamlRowTrimsAndHandlesNulls() {
        Map<String, Object> row = new HashMap<>();
        row.put("name", "  egov-user ");
        row.put("basePath", "/user");
        row.put("healthPath", " ");
        row.put("versionPath", null);
        ServiceDefinition def = ServiceDefinition.from(row);
        assertThat(def.name()).isEqualTo("egov-user");
        assertThat(def.basePath()).isEqualTo("/user");
        assertThat(def.has(def.healthPath())).isFalse();
        assertThat(def.toString()).isEqualTo("egov-user");
    }

    @Test
    void hasTreatsNonBlankAsPresent() {
        ServiceDefinition def = new ServiceDefinition("x", "", "/h", "", "", "", "", "");
        assertThat(def.has("/h")).isTrue();
        assertThat(def.has("")).isFalse();
        assertThat(def.has("  ")).isFalse();
        assertThat(def.has(null)).isFalse();
    }

    @Test
    void fromYamlRowCoercesNonStringValues() {
        Map<String, Object> row = new HashMap<>();
        row.put("name", 42);
        ServiceDefinition def = ServiceDefinition.from(row);
        assertThat(def.name()).isEqualTo("42");
    }
}