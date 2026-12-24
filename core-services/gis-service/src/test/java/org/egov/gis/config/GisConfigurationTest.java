package org.egov.gis.config;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/** Verifies {@link GisConfiguration} property and asset endpoint accessors. */
class GisConfigurationTest {

    /** Verifies builder, getters, setters, and no-args constructor for host and search endpoints. */
    @Test
    void builderAndAccessors_roundTripPropertyAndAssetEndpoints() {
        assertThat(GisConfiguration.builder().propertyHost("h").toString()).contains("propertyHost");

        GisConfiguration configuration = GisConfiguration.builder()
                .propertyHost("http://property/")
                .propertySearchEndpoint("property/_search")
                .assetHost("http://asset/")
                .assetSearchEndpoint("asset/_search")
                .build();

        assertThat(configuration.getPropertyHost()).isEqualTo("http://property/");
        assertThat(configuration.getPropertySearchEndpoint()).isEqualTo("property/_search");
        assertThat(configuration.getAssetHost()).isEqualTo("http://asset/");
        assertThat(configuration.getAssetSearchEndpoint()).isEqualTo("asset/_search");

        configuration.setPropertyHost("http://p2/");
        configuration.setPropertySearchEndpoint("p/_search");
        configuration.setAssetHost("http://a2/");
        configuration.setAssetSearchEndpoint("a/_search");
        assertThat(configuration.getPropertyHost()).isEqualTo("http://p2/");

        GisConfiguration empty = new GisConfiguration();
        empty.setAssetHost("http://empty/");
        assertThat(empty.getAssetHost()).isEqualTo("http://empty/");
    }
}
