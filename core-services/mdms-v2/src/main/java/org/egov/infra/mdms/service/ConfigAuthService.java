package org.egov.infra.mdms.service;

import lombok.RequiredArgsConstructor;
import org.egov.common.contract.request.User;
import org.egov.infra.mdms.config.ApplicationConfig;
import org.egov.infra.mdms.constants.ConfigConstants;
import org.egov.tracer.model.CustomException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;
import org.springframework.web.client.RestTemplate;
import org.springframework.web.util.UriComponentsBuilder;

import java.net.URI;

/** Resolves an access token through egov-user rather than trusting the request's userInfo. */
@Service
@RequiredArgsConstructor
public class ConfigAuthService {

    private final RestTemplate restTemplate;
    private final ApplicationConfig applicationConfig;

    /**
     * Verifies an access token and returns the authenticated principal.
     *
     * @param token access token supplied in RequestInfo
     * @return authenticated user, or null when the token is absent or rejected
     */
    public User authenticate(String token) {
        if (token == null || token.isBlank()) {
            return null;
        }
        String host = applicationConfig.getUserHost();
        if (host == null || host.isBlank()) {
            throw new CustomException(ConfigConstants.CONFIG_AUTH_UNAVAILABLE,
                    ConfigConstants.CONFIG_AUTH_UNAVAILABLE_MESSAGE);
        }
        String base = host.endsWith("/") ? host.substring(0, host.length() - 1) : host;
        URI uri = UriComponentsBuilder.fromHttpUrl(base + "/user/_details")
                .queryParam("access_token", token).build().encode().toUri();
        try {
            User user = restTemplate.postForObject(uri, null, User.class);
            return user != null && user.getUuid() != null && !user.getUuid().isBlank() ? user : null;
        } catch (RestClientResponseException exception) {
            if (exception.getStatusCode().isSameCodeAs(HttpStatus.BAD_REQUEST)
                    || exception.getStatusCode().isSameCodeAs(HttpStatus.UNAUTHORIZED)
                    || exception.getStatusCode().isSameCodeAs(HttpStatus.FORBIDDEN)) {
                return null;
            }
            throw new CustomException(ConfigConstants.CONFIG_AUTH_UNAVAILABLE,
                    ConfigConstants.CONFIG_AUTH_UNAVAILABLE_MESSAGE);
        } catch (RestClientException exception) {
            throw new CustomException(ConfigConstants.CONFIG_AUTH_UNAVAILABLE,
                    ConfigConstants.CONFIG_AUTH_UNAVAILABLE_MESSAGE);
        }
    }
}
