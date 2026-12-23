package org.egov.user.domain.service.identity;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.egov.common.contract.request.RequestInfo;
import org.egov.tracer.model.CustomException;
import org.egov.user.config.UserConfiguration;
import org.egov.user.domain.service.utils.UserConstants;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.client.RestTemplate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class IdentityVerificationServiceImplTest {

    @Mock
    private RestTemplate restTemplate;

    private IdentityVerificationServiceImpl service;
    private UserConfiguration userConfiguration;

    @BeforeEach
    void setUp() {
        userConfiguration = UserConfiguration.builder()
                .fixedOtpEnabled(true)
                .fixedOtpPassword("123456")
                .aadhaarOtpMaxAttempts(3)
                .requesterServiceHost("http://localhost:9999")
                .requesterAadhaarVerifyEndpoint("/aadhaar/verify")
                .build();
        service = new IdentityVerificationServiceImpl(restTemplate, new ObjectMapper(), userConfiguration);
    }

    @Test
    void verifyAadhaarOtp_fixedOtpEnabled_returnsMockDemographics() {
        RequestInfo requestInfo = RequestInfo.builder().build();

        VerifiedAadhaarDemographics result = service.verifyAadhaarOtp(
                requestInfo, "pb", "ref-1", "123412341234", "123456", false);

        assertThat(result.getName()).isNotBlank();
        assertThat(result.getMaskedAadhaar()).contains("XXXX");
    }

    @Test
    void verifyAadhaarOtp_providerSuccess_parsesDemographics() throws Exception {
        UserConfiguration remoteOnly = UserConfiguration.builder()
                .fixedOtpEnabled(false)
                .aadhaarOtpMaxAttempts(3)
                .requesterServiceHost("http://localhost:9999")
                .requesterAadhaarVerifyEndpoint("/aadhaar/verify")
                .build();
        service = new IdentityVerificationServiceImpl(restTemplate, new ObjectMapper(), remoteOnly);
        String body = """
                {
                  "isVerified": true,
                  "maskedAadhaar": "XXXX1234",
                  "demographics": {
                    "name": "Test Citizen",
                    "gender": "F",
                    "dob": "01/01/1990",
                    "mobile": "9876543210"
                  }
                }
                """;
        when(restTemplate.postForEntity(anyString(), any(), eq(String.class)))
                .thenReturn(new ResponseEntity<>(body, HttpStatus.OK));

        VerifiedAadhaarDemographics result = service.verifyAadhaarOtp(
                RequestInfo.builder().build(), "pb", "ref-2", "123412341234", "654321", false);

        assertThat(result.getName()).isEqualTo("Test Citizen");
        assertThat(result.getMobileNumber()).isEqualTo("9876543210");
    }

    @Test
    void verifyAadhaarOtp_maxAttemptsExceeded_throwsCustomException() throws Exception {
        UserConfiguration remoteOnly = UserConfiguration.builder()
                .fixedOtpEnabled(false)
                .aadhaarOtpMaxAttempts(2)
                .requesterServiceHost("http://localhost:9999")
                .requesterAadhaarVerifyEndpoint("/aadhaar/verify")
                .build();
        IdentityVerificationServiceImpl lockedService = new IdentityVerificationServiceImpl(
                restTemplate, new ObjectMapper(), remoteOnly);
        when(restTemplate.postForEntity(anyString(), any(), eq(String.class)))
                .thenReturn(new ResponseEntity<>("{\"isVerified\":false}", HttpStatus.OK));
        RequestInfo requestInfo = RequestInfo.builder().build();

        assertThatThrownBy(() -> lockedService.verifyAadhaarOtp(
                requestInfo, "pb", "locked-ref", null, "000000", false))
                .isInstanceOf(CustomException.class);
        assertThatThrownBy(() -> lockedService.verifyAadhaarOtp(
                requestInfo, "pb", "locked-ref", null, "000000", false))
                .isInstanceOf(CustomException.class);
        assertThatThrownBy(() -> lockedService.verifyAadhaarOtp(
                requestInfo, "pb", "locked-ref", null, "000000", false))
                .isInstanceOfSatisfying(CustomException.class,
                        ex -> assertThat(ex.getCode()).isEqualTo(UserConstants.ERROR_MAX_OTP_ATTEMPTS_EXCEEDED));
    }
}