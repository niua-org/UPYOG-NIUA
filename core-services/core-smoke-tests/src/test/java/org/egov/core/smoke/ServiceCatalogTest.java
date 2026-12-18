package org.egov.core.smoke;

import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ServiceCatalogTest {

    @Test
    void loadsDefinitionsFromYaml() {
        String yaml = """
                services:
                  - name: egov-user
                    basePath: /user
                    healthPath: /health
                """;
        List<ServiceDefinition> defs = ServiceCatalog.load(new ByteArrayInputStream(yaml.getBytes(StandardCharsets.UTF_8)));
        assertThat(defs).hasSize(1);
        assertThat(defs.get(0).name()).isEqualTo("egov-user");
    }

    @Test
    void loadsPackagedCatalog() {
        assertThat(ServiceCatalog.loadFromClasspath()).isNotEmpty();
    }

    @Test
    void failsWhenStreamMissing() {
        assertThatThrownBy(() -> ServiceCatalog.load(null))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("classpath");
    }

    @Test
    void failsWhenRootIsNotMap() {
        assertThatThrownBy(() -> ServiceCatalog.load(new ByteArrayInputStream("[]".getBytes(StandardCharsets.UTF_8))))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("map");
    }

    @Test
    void failsWhenServicesListMissing() {
        String yaml = "other: []\n";
        assertThatThrownBy(() -> ServiceCatalog.load(new ByteArrayInputStream(yaml.getBytes(StandardCharsets.UTF_8))))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("services list");
    }

    @Test
    void skipsNonMapServiceEntries() {
        String yaml = """
                services:
                  - name: ok
                    basePath: /
                  - plain-string
                """;
        List<ServiceDefinition> defs = ServiceCatalog.load(new ByteArrayInputStream(yaml.getBytes(StandardCharsets.UTF_8)));
        assertThat(defs).hasSize(1);
        assertThat(defs.get(0).name()).isEqualTo("ok");
    }
}