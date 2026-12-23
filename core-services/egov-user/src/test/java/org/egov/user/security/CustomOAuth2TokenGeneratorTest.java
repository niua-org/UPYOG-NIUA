package org.egov.user.security;

import org.egov.user.security.oauth2.custom.CustomTokenEnhancer;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.oauth2.server.authorization.token.OAuth2TokenContext;

import static org.assertj.core.api.Assertions.assertThat;

@ExtendWith(MockitoExtension.class)
class CustomOAuth2TokenGeneratorTest {

    @Mock
    private CustomTokenEnhancer customTokenEnhancer;
    @Mock
    private OAuth2TokenContext context;

    @Test
    void generate_returnsNullPlaceholder() {
        CustomOAuth2TokenGenerator generator = new CustomOAuth2TokenGenerator(customTokenEnhancer);

        assertThat(generator.generate(context)).isNull();
    }
}