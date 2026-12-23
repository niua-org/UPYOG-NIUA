package org.egov.user.web.controller;

import jakarta.servlet.http.HttpServletRequest;
import org.egov.user.domain.service.multiauth.LoginV2Service;
import org.egov.user.web.contract.multiauth.AuthType;
import org.egov.user.web.contract.multiauth.LoginV2Request;
import org.egov.user.web.contract.multiauth.LoginV2Response;
import org.egov.user.web.controller.resolver.LoginV2RequestResolver;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class LoginV2ControllerTest {

    @Mock
    private LoginV2Service loginV2Service;
    @Mock
    private LoginV2RequestResolver requestResolver;

    private LoginV2Controller controller;

    @BeforeEach
    void setUp() {
        controller = new LoginV2Controller(loginV2Service, requestResolver);
    }

    @Test
    void login_resolvesRequestAndDelegatesToService() {
        LoginV2Request body = LoginV2Request.builder().tenantId("pb").otp("123456").build();
        LoginV2Request effective = LoginV2Request.builder()
                .tenantId("pb")
                .otp("123456")
                .authType(AuthType.MOBILE_NUMBER)
                .mobileNumber("9876543210")
                .build();
        LoginV2Response serviceResponse = LoginV2Response.builder()
                .accessToken("access")
                .authenticatedVia(AuthType.MOBILE_NUMBER)
                .build();
        HttpServletRequest servletRequest = mock(HttpServletRequest.class);

        when(requestResolver.resolveClientIp(servletRequest)).thenReturn("10.0.0.1");
        when(requestResolver.resolve(body, servletRequest)).thenReturn(effective);
        when(loginV2Service.login(effective)).thenReturn(serviceResponse);

        ResponseEntity<LoginV2Response> response = controller.login(body, servletRequest);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(response.getBody()).isSameAs(serviceResponse);
        verify(loginV2Service).login(effective);
    }
}