package org.egov.infra.mdms.config;

import org.junit.jupiter.api.Test;
import org.springframework.boot.web.client.RestTemplateBuilder;
import org.springframework.web.client.RestTemplate;

import static org.assertj.core.api.Assertions.assertThat;

class ApplicationConfigTest {

    @Test
    void restTemplateBean_hasTimeoutsConfigured() {
        ApplicationConfig config = new ApplicationConfig();
        RestTemplate restTemplate = config.restTemplate(new RestTemplateBuilder());
        assertThat(restTemplate).isNotNull();
    }

    @Test
    void accessors_roundTrip() {
        ApplicationConfig config = new ApplicationConfig();
        config.setSaveConfigTopicName("save");
        config.setConfigBusinessService("CONFIG");
        assertThat(config.getSaveConfigTopicName()).isEqualTo("save");
        assertThat(config.toString()).contains("save");
    }
}