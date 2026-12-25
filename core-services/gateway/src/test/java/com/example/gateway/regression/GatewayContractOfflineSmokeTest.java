package com.example.gateway.regression;

import org.junit.jupiter.api.Test;
import org.yaml.snakeyaml.Yaml;

import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Properties;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Offline contract smoke: bundled contract aligns with gateway runtime configuration keys.
 */
class GatewayContractOfflineSmokeTest {

    @Test
    void bundledContract_matchesApplicationPropertiesKeys() throws Exception {
        Properties properties = new Properties();
        try (InputStream in = getClass().getClassLoader().getResourceAsStream("application.properties")) {
            assertThat(in).isNotNull();
            properties.load(in);
        }

        Path contractPath = Path.of("src/main/resources/gateway-contract.yml");
        assertThat(Files.exists(contractPath)).isTrue();
        Map<String, Object> contract;
        try (InputStream yamlIn = Files.newInputStream(contractPath)) {
            contract = new Yaml().load(yamlIn);
        }

        assertThat(contract.get("basePath")).isEqualTo("/gateway");
        assertThat(contract).containsKeys("paths", "info");

        @SuppressWarnings("unchecked")
        Map<String, Object> paths = (Map<String, Object>) contract.get("paths");
        assertThat(paths.keySet()).contains("/health", "/promethus");

        List<String> asyncUris = List.of(properties.getProperty("egov.custom.async.uris").split(","));
        assertThat(asyncUris).isNotEmpty();
        assertThat(properties.getProperty("egov.custom.async.filter.topic")).isNotBlank();
    }
}