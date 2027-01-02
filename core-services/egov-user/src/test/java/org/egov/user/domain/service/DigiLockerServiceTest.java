package org.egov.user.domain.service;

import com.sun.net.httpserver.HttpServer;
import org.egov.common.contract.request.RequestInfo;
import org.egov.tracer.model.CustomException;
import org.egov.user.config.UserConfiguration;
import org.egov.user.domain.model.User;
import org.egov.user.domain.model.enums.UserType;
import org.egov.user.web.contract.CreateUserRequest;
import org.egov.user.web.contract.UserRequest;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.Collections;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class DigiLockerServiceTest {

    @Mock
    private UserService userService;

    private HttpServer httpServer;
    private String baseUrl;
    private DigiLockerService digiLockerService;

    @BeforeEach
    void startHttpServer() throws IOException {
        httpServer = HttpServer.create(new InetSocketAddress(0), 0);
        httpServer.createContext("/digilocker/validate", exchange -> {
            byte[] response = "{\"UserRes\":{\"mobile\":\"9876543210\"}}".getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(200, response.length);
            try (OutputStream os = exchange.getResponseBody()) {
                os.write(response);
            }
        });
        httpServer.start();
        baseUrl = "http://localhost:" + httpServer.getAddress().getPort();
        UserConfiguration configuration = UserConfiguration.builder()
                .requesterServiceHost(baseUrl)
                .requesterServiceEndpoint("/digilocker/validate")
                .defaultSearchSize(50)
                .digilockerRegister(true)
                .digilockerSearch(false)
                .build();
        digiLockerService = new DigiLockerService(userService, configuration);
    }

    @AfterEach
    void stopHttpServer() {
        if (httpServer != null) {
            httpServer.stop(0);
        }
    }

    @Test
    void authDigiLocker_mobileMismatch_returnsBadRequest() {
        CreateUserRequest request = createRequest("9999999999");

        Object response = digiLockerService.authDigiLocker(request, new HttpHeaders());

        assertThat(response).isInstanceOf(ResponseEntity.class);
        ResponseEntity<?> entity = (ResponseEntity<?>) response;
        assertThat(entity.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
    }

    @Test
    void authDigiLocker_existingActiveUser_updatesDigilockerId() {
        CreateUserRequest request = createRequest("9876543210");
        User existing = User.builder()
                .id(1L)
                .uuid("uuid-1")
                .username("9876543210")
                .mobileNumber("9876543210")
                .tenantId("pb")
                .active(true)
                .type(UserType.CITIZEN)
                .build();
        when(userService.searchUsers(any(), anyBoolean(), any())).thenReturn(Collections.singletonList(existing));
        when(userService.updateDigilockerID(any(), any(), any())).thenReturn(Collections.singletonMap("ok", true));

        Object response = digiLockerService.authDigiLocker(request, new HttpHeaders());

        assertThat(response).isInstanceOf(ResponseEntity.class);
        assertThat(((ResponseEntity<?>) response).getStatusCode()).isEqualTo(HttpStatus.OK);
    }

    @Test
    void authDigiLocker_inactiveUser_throwsCustomException() {
        CreateUserRequest request = createRequest("9876543210");
        User inactive = User.builder()
                .id(1L)
                .uuid("uuid-1")
                .username("9876543210")
                .mobileNumber("9876543210")
                .tenantId("pb")
                .active(false)
                .type(UserType.CITIZEN)
                .build();
        when(userService.searchUsers(any(), anyBoolean(), any())).thenReturn(Collections.singletonList(inactive));

        HttpHeaders headers = new HttpHeaders();
        assertThatThrownBy(() -> digiLockerService.authDigiLocker(request, headers))
                .isInstanceOf(CustomException.class);
    }

    private CreateUserRequest createRequest(String mobile) {
        UserRequest userRequest = new UserRequest();
        userRequest.setAccess_token("digilocker-token");
        userRequest.setMobileNumber(mobile);
        userRequest.setTenantId("pb");
        userRequest.setDigilockerid("dl-123");
        userRequest.setUserName(mobile);
        return new CreateUserRequest(RequestInfo.builder().build(), userRequest, "read");
    }
}