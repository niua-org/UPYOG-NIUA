package org.egov.user.security.oauth2.custom;

import org.egov.user.domain.model.SecureUser;
import org.egov.user.security.SecurityTestFixtures;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.oauth2.core.AuthorizationGrantType;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jose.jws.SignatureAlgorithm;
import org.springframework.security.oauth2.server.authorization.OAuth2TokenType;
import org.springframework.security.oauth2.server.authorization.token.JwtEncodingContext;
import org.springframework.test.util.ReflectionTestUtils;

import static org.assertj.core.api.Assertions.assertThat;

class CustomTokenEnhancerTest {

    private CustomTokenEnhancer enhancer;

    @BeforeEach
    void setUp() {
        enhancer = new CustomTokenEnhancer();
    }

    @Test
    void customize_skipsNonAccessTokens() {
        JwtEncodingContext context = encodingContext(
                OAuth2TokenType.REFRESH_TOKEN,
                AuthorizationGrantType.CLIENT_CREDENTIALS,
                new UsernamePasswordAuthenticationToken("user", "pwd"));

        enhancer.customize(context);

        assertThat(context.getTokenType()).isEqualTo(OAuth2TokenType.REFRESH_TOKEN);
    }

    @Test
    void customize_clientCredentials_addsBasicClaims() {
        JwtEncodingContext context = encodingContext(
                OAuth2TokenType.ACCESS_TOKEN,
                AuthorizationGrantType.CLIENT_CREDENTIALS,
                new UsernamePasswordAuthenticationToken("client", "pwd"));

        enhancer.customize(context);

        JwtClaimsSet claims = context.getClaims().build();
        assertThat(claims.getClaims()).containsKey("ResponseInfo");
        assertThat((Object) claims.getClaim("grant_type")).isEqualTo("client_credentials");
    }

    @Test
    void customize_secureUserOptimized_addsMinimalUserRequest() {
        ReflectionTestUtils.setField(enhancer, "optimizeTokenSize", true);
        SecureUser secureUser = new SecureUser(
                SecurityTestFixtures.contractUser("alice", "pb.amritsar", "CITIZEN"));
        JwtEncodingContext context = encodingContext(
                OAuth2TokenType.ACCESS_TOKEN,
                AuthorizationGrantType.AUTHORIZATION_CODE,
                new UsernamePasswordAuthenticationToken(secureUser, null));

        enhancer.customize(context);

        JwtClaimsSet claims = context.getClaims().build();
        assertThat(claims.getClaims()).containsKeys("ResponseInfo", "UserRequest", "userId", "tenantId");
        assertThat((Object) claims.getClaim("userName")).isEqualTo("alice");
    }

    @Test
    void customize_secureUserFullPayload_embedsContractUser() {
        ReflectionTestUtils.setField(enhancer, "optimizeTokenSize", false);
        SecureUser secureUser = new SecureUser(
                SecurityTestFixtures.contractUser("bob", "pb.amritsar", "EMPLOYEE"));
        JwtEncodingContext context = encodingContext(
                OAuth2TokenType.ACCESS_TOKEN,
                AuthorizationGrantType.REFRESH_TOKEN,
                new UsernamePasswordAuthenticationToken(secureUser, null));

        enhancer.customize(context);

        Object userRequest = context.getClaims().build().getClaim("UserRequest");
        assertThat(userRequest).isInstanceOf(org.egov.user.web.contract.auth.User.class);
    }

    @Test
    void customize_nonSecurePrincipal_usesBasicClaimsFallback() {
        JwtEncodingContext context = encodingContext(
                OAuth2TokenType.ACCESS_TOKEN,
                AuthorizationGrantType.DEVICE_CODE,
                new UsernamePasswordAuthenticationToken("anon", "pwd"));

        enhancer.customize(context);

        assertThat((Object) context.getClaims().build().getClaim("grant_type")).isEqualTo("client_credentials");
    }

    private static JwtEncodingContext encodingContext(
            OAuth2TokenType tokenType,
            AuthorizationGrantType grantType,
            org.springframework.security.core.Authentication principal) {
        return JwtEncodingContext.with(
                        JwsHeader.with(SignatureAlgorithm.RS256),
                        JwtClaimsSet.builder())
                .tokenType(tokenType)
                .authorizationGrantType(grantType)
                .principal(principal)
                .build();
    }
}