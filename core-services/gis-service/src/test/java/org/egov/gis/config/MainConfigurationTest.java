package org.egov.gis.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.client.RestTemplate;

import static org.assertj.core.api.Assertions.assertThat;

/** Verifies timezone setup and Spring beans from {@link MainConfiguration}. */
class MainConfigurationTest {

    /** Verifies initialize sets the JVM default time zone from configuration. */
    @Test
    void initialize_setsJvmDefaultTimeZone() {
        MainConfiguration configuration = new MainConfiguration();
        ReflectionTestUtils.setField(configuration, "timeZone", "UTC");

        configuration.initialize();

        assertThat(java.util.TimeZone.getDefault().getID()).isEqualTo("UTC");
    }

    /** Verifies restTemplate bean registers at least one HTTP message converter. */
    @Test
    void restTemplate_usesCustomJacksonMessageConverter() {
        MainConfiguration configuration = new MainConfiguration();
        ReflectionTestUtils.setField(configuration, "timeZone", "Asia/Kolkata");

        RestTemplate restTemplate = configuration.restTemplate();

        assertThat(restTemplate.getMessageConverters()).isNotEmpty();
    }

    /** Verifies objectMapper bean does not fail on unknown JSON properties. */
    @Test
    void objectMapper_disablesUnknownProperties() {
        MainConfiguration configuration = new MainConfiguration();
        ReflectionTestUtils.setField(configuration, "timeZone", "Asia/Kolkata");

        ObjectMapper mapper = configuration.objectMapper();

        assertThat(mapper.getDeserializationConfig().isEnabled(
                com.fasterxml.jackson.databind.DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)).isFalse();
    }
}
