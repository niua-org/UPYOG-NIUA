package org.egov.core.smoke.support;

import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class EnvReaderTest {

    @Test
    void readPrefersEnvironmentOverProperty() {
        EnvReader reader = new EnvReader(
                name -> "ENVIRONMENT".equals(name) ? "from-env" : null,
                name -> "from-prop");
        assertThat(reader.read("ENVIRONMENT")).isEqualTo("from-env");
        assertThat(reader.read("BASE_URL")).isEqualTo("from-prop");
    }

    @Test
    void optionalTrimsValues() {
        EnvReader reader = new EnvReader(Map.of("SMOKE_TOKEN", "  tok  ")::get, name -> null);
        assertThat(reader.optional("SMOKE_TOKEN")).contains("tok");
        assertThat(reader.optional("MISSING")).isEmpty();
    }

    @Test
    void optionalPropertyIgnoresBlank() {
        EnvReader reader = new EnvReader(name -> null, name -> "   ");
        assertThat(reader.optionalProperty("service")).isEmpty();
    }
}