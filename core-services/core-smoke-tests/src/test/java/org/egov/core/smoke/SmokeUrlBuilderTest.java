package org.egov.core.smoke;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class SmokeUrlBuilderTest {

    @Test
    void joinsBasePathAndRelativePath() {
        assertThat(SmokeUrlBuilder.endpoint("/user", "health")).isEqualTo("/user/health");
        assertThat(SmokeUrlBuilder.endpoint("/user", "/health")).isEqualTo("/user/health");
    }

    @Test
    void normalizesBlankBasePath() {
        assertThat(SmokeUrlBuilder.endpoint("", "/actuator/health")).isEqualTo("/actuator/health");
        assertThat(SmokeUrlBuilder.endpoint(null, "ping")).isEqualTo("/ping");
    }

    @Test
    void avoidsDoublePrefixWhenSuffixAlreadyQualified() {
        assertThat(SmokeUrlBuilder.endpoint("/user", "/user/health")).isEqualTo("/user/health");
        assertThat(SmokeUrlBuilder.endpoint("/user/", "/user/v1/_search")).isEqualTo("/user/v1/_search");
    }

    @Test
    void addsLeadingSlashToBasePath() {
        assertThat(SmokeUrlBuilder.endpoint("pg-service", "/status")).isEqualTo("/pg-service/status");
    }

    @Test
    void returnsSuffixWhenItAlreadyMatchesBasePath() {
        assertThat(SmokeUrlBuilder.endpoint("/user", "/user")).isEqualTo("/user");
    }
}