package org.egov.infra.mdms.service;

import org.egov.common.contract.request.User;
import org.egov.infra.mdms.config.ApplicationConfig;
import org.egov.tracer.model.CustomException;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestTemplate;

import java.net.URI;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/** Verifies token validation uses egov-user and does not expose credentials in failures. */
class ConfigAuthServiceTest {

    private final RestTemplate restTemplate = mock(RestTemplate.class);
    private final ApplicationConfig config = mock(ApplicationConfig.class);
    private final ConfigAuthService service = new ConfigAuthService(restTemplate, config);

    @Test
    void authenticate_returnsVerifiedUserAndEncodesToken() {
        when(config.getUserHost()).thenReturn("http://egov-user:8080/");
        User user = User.builder().uuid("verified-user").build();
        URI uri = URI.create("http://egov-user:8080/user/_details?access_token=token%26value");
        when(restTemplate.postForObject(eq(uri), isNull(), eq(User.class))).thenReturn(user);

        assertThat(service.authenticate("token&value")).isSameAs(user);
    }

    @Test
    void authenticate_rejectsMissingOrInvalidToken() {
        assertThat(service.authenticate(null)).isNull();
        verifyNoInteractions(restTemplate);
        when(config.getUserHost()).thenReturn("http://egov-user:8080");
        when(restTemplate.postForObject(any(URI.class), isNull(), eq(User.class)))
                .thenThrow(new HttpClientErrorException(HttpStatus.BAD_REQUEST));

        assertThat(service.authenticate("invalid")).isNull();
    }

    @Test
    void authenticate_reportsAuthenticationServiceFailure() {
        when(config.getUserHost()).thenReturn("http://egov-user:8080");
        when(restTemplate.postForObject(any(URI.class), isNull(), eq(User.class)))
                .thenThrow(new ResourceAccessException("private network details"));

        assertThatThrownBy(() -> service.authenticate("token"))
                .isInstanceOf(CustomException.class).hasMessageContaining("Could not verify login");
    }
}
