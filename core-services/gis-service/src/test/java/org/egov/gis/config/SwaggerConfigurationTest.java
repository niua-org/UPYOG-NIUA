package org.egov.gis.config;

import io.swagger.v3.oas.models.OpenAPI;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/** Verifies OpenAPI metadata from {@link SwaggerConfiguration}. */
class SwaggerConfigurationTest {

    /** Verifies gisServiceOpenAPI sets title, version, and description. */
    @Test
    void gisServiceOpenAPI_setsTitleAndVersion() {
        SwaggerConfiguration configuration = new SwaggerConfiguration();

        OpenAPI openApi = configuration.gisServiceOpenAPI();

        assertThat(openApi.getInfo().getTitle()).isEqualTo("GIS Service API");
        assertThat(openApi.getInfo().getVersion()).isEqualTo("1.0");
        assertThat(openApi.getInfo().getDescription()).contains("GIS service");
    }
}
