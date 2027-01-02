package org.egov.core.smoke.support;

import com.github.tomakehurst.wiremock.junit5.WireMockRuntimeInfo;
import com.github.tomakehurst.wiremock.junit5.WireMockTest;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.post;
import static com.github.tomakehurst.wiremock.client.WireMock.postRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.stubFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo;
import static com.github.tomakehurst.wiremock.client.WireMock.verify;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@WireMockTest
class AuthClientTest {

    @Test
    void returnsConfiguredStaticToken() {
        System.setProperty("ENVIRONMENT", "dev");
        System.setProperty("BASE_URL", "https://example");
        System.setProperty("SMOKE_TENANT_ID", "pb");
        System.setProperty("SMOKE_TOKEN", "pre-set");
        try {
            assertThat(AuthClient.from(SmokeConfig.load()).accessToken()).isEqualTo("pre-set");
        } finally {
            clearProps();
        }
    }

    @Test
    void normalizesRelativeAuthPath(WireMockRuntimeInfo wm) {
        stubFor(post(urlEqualTo("/relative/oauth")).willReturn(
                aResponse().withStatus(200).withBody("{\"access_token\":\"relative\"}")));
        Map<String, String> env = Map.of(
                "ENVIRONMENT", "dev",
                "BASE_URL", wm.getHttpBaseUrl(),
                "SMOKE_TENANT_ID", "pb",
                "SMOKE_USER", "u",
                "SMOKE_PASSWORD", "p",
                "SMOKE_AUTH_PATH", "relative/oauth",
                "SMOKE_USER_TYPE", "EMPLOYEE");
        SmokeConfig config = SmokeConfig.load(new EnvReader(env::get, name -> null));
        assertThat(AuthClient.from(config, new EnvReader(env::get, name -> null)).accessToken()).isEqualTo("relative");
    }

    @Test
    void fetchesTokenViaPasswordGrant(WireMockRuntimeInfo wm) {
        stubFor(post(urlEqualTo("/user/oauth/token")).willReturn(
                aResponse().withStatus(200).withBody("{\"access_token\":\"from-server\"}")));

        System.setProperty("ENVIRONMENT", "dev");
        System.setProperty("BASE_URL", wm.getHttpBaseUrl());
        System.setProperty("SMOKE_TENANT_ID", "pb");
        System.setProperty("SMOKE_USER", "smoke");
        System.setProperty("SMOKE_PASSWORD", "secret");
        System.setProperty("SMOKE_AUTH_PATH", "/user/oauth/token");
        System.setProperty("SMOKE_USER_TYPE", "EMPLOYEE");

        try {
            assertThat(AuthClient.from(SmokeConfig.load()).accessToken()).isEqualTo("from-server");
            verify(postRequestedFor(urlEqualTo("/user/oauth/token")));
        } finally {
            clearProps();
        }
    }

    @Test
    void failsWhenPasswordGrantMisconfigured() {
        System.setProperty("ENVIRONMENT", "dev");
        System.setProperty("BASE_URL", "https://example");
        System.setProperty("SMOKE_TENANT_ID", "pb");
        System.setProperty("SMOKE_USER", "u");
        System.setProperty("SMOKE_PASSWORD", "p");
        try {
            assertThatThrownBy(AuthClientTest::accessTokenFromSystemConfig)
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("SMOKE_AUTH_PATH");
        } finally {
            clearProps();
        }
    }

    @Test
    void failsWhenTokenEndpointErrors(WireMockRuntimeInfo wm) {
        stubFor(post(urlEqualTo("/oauth")).willReturn(aResponse().withStatus(401)));
        System.setProperty("ENVIRONMENT", "dev");
        System.setProperty("BASE_URL", wm.getHttpBaseUrl());
        System.setProperty("SMOKE_TENANT_ID", "pb");
        System.setProperty("SMOKE_USER", "u");
        System.setProperty("SMOKE_PASSWORD", "p");
        System.setProperty("SMOKE_AUTH_PATH", "/oauth");
        System.setProperty("SMOKE_USER_TYPE", "CITIZEN");
        try {
            assertThatThrownBy(AuthClientTest::accessTokenFromSystemConfig)
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("401");
        } finally {
            clearProps();
        }
    }

    @Test
    void failsWhenAccessTokenBlank(WireMockRuntimeInfo wm) {
        stubFor(post(urlEqualTo("/oauth")).willReturn(
                aResponse().withStatus(200).withBody("{\"access_token\":\"   \"}")));
        System.setProperty("ENVIRONMENT", "dev");
        System.setProperty("BASE_URL", wm.getHttpBaseUrl());
        System.setProperty("SMOKE_TENANT_ID", "pb");
        System.setProperty("SMOKE_USER", "u");
        System.setProperty("SMOKE_PASSWORD", "p");
        System.setProperty("SMOKE_AUTH_PATH", "/oauth");
        System.setProperty("SMOKE_USER_TYPE", "CITIZEN");
        try {
            assertThatThrownBy(AuthClientTest::accessTokenFromSystemConfig)
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("access_token");
        } finally {
            clearProps();
        }
    }

    @Test
    void failsWhenResponseMissingAccessToken(WireMockRuntimeInfo wm) {
        stubFor(post(urlEqualTo("/oauth")).willReturn(aResponse().withStatus(200).withBody("{}")));
        System.setProperty("ENVIRONMENT", "dev");
        System.setProperty("BASE_URL", wm.getHttpBaseUrl());
        System.setProperty("SMOKE_TENANT_ID", "pb");
        System.setProperty("SMOKE_USER", "u");
        System.setProperty("SMOKE_PASSWORD", "p");
        System.setProperty("SMOKE_AUTH_PATH", "oauth");
        System.setProperty("SMOKE_USER_TYPE", "CITIZEN");
        try {
            assertThatThrownBy(AuthClientTest::accessTokenFromSystemConfig)
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("access_token");
        } finally {
            clearProps();
        }
    }

    @Test
    void readsPathsFromEnvReader(WireMockRuntimeInfo wm) {
        stubFor(post(urlEqualTo("/oauth")).willReturn(
                aResponse().withStatus(200).withBody("{\"access_token\":\"env-type\"}")));
        Map<String, String> env = Map.of(
                "ENVIRONMENT", "dev",
                "BASE_URL", wm.getHttpBaseUrl(),
                "SMOKE_TENANT_ID", "pb",
                "SMOKE_USER", "u",
                "SMOKE_PASSWORD", "p",
                "SMOKE_AUTH_PATH", "/oauth",
                "SMOKE_USER_TYPE", "EMPLOYEE");
        SmokeConfig config = SmokeConfig.load(new EnvReader(env::get, name -> null));
        assertThat(AuthClient.from(config, new EnvReader(env::get, name -> null)).accessToken())
                .isEqualTo("env-type");
    }

    @Test
    void requiresUserTypeForPasswordGrant() {
        System.setProperty("ENVIRONMENT", "dev");
        System.setProperty("BASE_URL", "https://example");
        System.setProperty("SMOKE_TENANT_ID", "pb");
        System.setProperty("SMOKE_USER", "u");
        System.setProperty("SMOKE_PASSWORD", "p");
        System.setProperty("SMOKE_AUTH_PATH", "/oauth");
        try {
            assertThatThrownBy(AuthClientTest::accessTokenFromSystemConfig)
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("SMOKE_USER_TYPE");
        } finally {
            clearProps();
        }
    }

    private static String accessTokenFromSystemConfig() {
        return AuthClient.from(SmokeConfig.load()).accessToken();
    }

    private static void clearProps() {
        System.clearProperty("ENVIRONMENT");
        System.clearProperty("BASE_URL");
        System.clearProperty("SMOKE_TENANT_ID");
        System.clearProperty("SMOKE_TOKEN");
        System.clearProperty("SMOKE_USER");
        System.clearProperty("SMOKE_PASSWORD");
        System.clearProperty("SMOKE_AUTH_PATH");
        System.clearProperty("SMOKE_USER_TYPE");
    }
}