package org.egov.infra.mdms.model;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.exc.UnrecognizedPropertyException;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Covers JSON binding for the configuration workflow request contract. */
class ConfigWorkflowRequestTest {

    private final ObjectMapper objectMapper = new ObjectMapper();

    /** Verifies the canonical {@code config} property binds to the request model. */
    @Test
    void configPropertyIsDeserialized() throws Exception {
        ConfigWorkflowRequest request = objectMapper.readValue(
                "{\"config\":{\"tenantId\":\"pg.citya\"}}",
                ConfigWorkflowRequest.class);

        assertThat(request.getConfig()).isNotNull();
        assertThat(request.getConfig().getTenantId()).isEqualTo("pg.citya");
    }

    /** Verifies the removed {@code configStaging} alias is rejected as an unknown property. */
    @Test
    void configStagingPropertyIsNotAnAlias() {
        assertThatThrownBy(() -> objectMapper.readValue(
                "{\"configStaging\":{\"tenantId\":\"pg.citya\"}}",
                ConfigWorkflowRequest.class))
                .isInstanceOf(UnrecognizedPropertyException.class);
    }

    @Test
    void themeIdIsAcceptedAsAnAliasForId() throws Exception {
        ConfigWorkflowRequest request = objectMapper.readValue(
                "{\"config\":{\"themeId\":\"theme-1\",\"status\":\"PENDING\"}}", ConfigWorkflowRequest.class);

        assertThat(request.getConfig().getId()).isEqualTo("theme-1");
        assertThat(request.getConfig().getStatus()).isEqualTo("PENDING");
    }
}
