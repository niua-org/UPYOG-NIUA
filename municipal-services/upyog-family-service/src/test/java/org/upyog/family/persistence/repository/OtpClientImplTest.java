package org.upyog.family.persistence.repository;

import org.egov.common.contract.request.RequestInfo;
import org.egov.tracer.model.CustomException;
import org.egov.tracer.model.ServiceCallException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpEntity;
import org.upyog.family.config.FamilyConfiguration;
import org.upyog.family.domain.service.FamilyOtpSessionRegistry;
import org.upyog.family.util.KafkaProducer;

import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class OtpClientImplTest {

    @Mock
    private ServiceRequestRepository serviceRequestRepository;

    @Mock
    private FamilyConfiguration configuration;

    @Mock
    private KafkaProducer kafkaProducer;

    private FamilyOtpSessionRegistry sessionRegistry;

    private OtpClientImpl otpClient;

    private RequestInfo requestInfo;

    @BeforeEach
    void setUp() {
        sessionRegistry = new FamilyOtpSessionRegistry();
        otpClient = new OtpClientImpl(serviceRequestRepository, configuration, kafkaProducer, sessionRegistry);
        requestInfo = RequestInfo.builder().apiId("rainmaker").build();
    }

    @Test
    @DisplayName("sendOtp in mock mode should return mock reference ID and register session")
    void sendOtp_MockMode_ReturnsMockRef() {
        when(configuration.getOtpHost()).thenReturn("http://localhost:8089");
        when(configuration.getOtpCreatePath()).thenReturn("/otp/v1/_create");
        when(configuration.getMockConsentEnabled()).thenReturn(true);
        when(configuration.getFamilyOtpReferenceTtlMs()).thenReturn(600_000L);
        when(configuration.getFamilyOtpVerifyMaxAttempts()).thenReturn(5);
        when(serviceRequestRepository.fetchResult(any(String.class), any(HttpEntity.class)))
                .thenThrow(new ServiceCallException("Connection refused"));

        String ref = otpClient.sendOtp("9876543210", "pg.citya", requestInfo);

        assertNotNull(ref);
        assertTrue(ref.startsWith("FAM-OTP-REF-"));
    }

    @Test
    @DisplayName("validateOtp in mock mode requires valid referenceId and fixed OTP")
    void validateOtp_MockMode_RequiresReferenceId() {
        when(configuration.getMockConsentEnabled()).thenReturn(true);
        when(configuration.getMockFixedOtp()).thenReturn("123456");
        when(configuration.getFamilyOtpVerifyMaxAttempts()).thenReturn(3);

        assertFalse(otpClient.validateOtp("9876543210", "123456", "pg.citya", "UNKNOWN-REF", requestInfo));

        when(configuration.getOtpHost()).thenReturn("http://localhost:8089");
        when(configuration.getOtpCreatePath()).thenReturn("/otp/v1/_create");
        when(configuration.getFamilyOtpReferenceTtlMs()).thenReturn(600_000L);
        when(serviceRequestRepository.fetchResult(any(String.class), any(HttpEntity.class)))
                .thenThrow(new ServiceCallException("Connection refused"));

        String ref = otpClient.sendOtp("9876543210", "pg.citya", requestInfo);
        assertTrue(otpClient.validateOtp("9876543210", "123456", "pg.citya", ref, requestInfo));
        assertFalse(otpClient.validateOtp("9876543210", "123456", "pg.citya", ref, requestInfo));
    }

    @Test
    @DisplayName("sendOtp calling egov-otp should return token UUID and push SMS notification")
    @SuppressWarnings("unchecked")
    void sendOtp_CallingEgovOtp_Success() {
        when(configuration.getOtpHost()).thenReturn("http://localhost:8089");
        when(configuration.getOtpCreatePath()).thenReturn("/otp/v1/_create");
        when(configuration.getSmsNotifTopic()).thenReturn("egov.core.notification.sms");
        when(configuration.getFamilyOtpReferenceTtlMs()).thenReturn(600_000L);
        when(configuration.getFamilyOtpVerifyMaxAttempts()).thenReturn(5);
        when(configuration.getSmsOtpMessageTemplate()).thenReturn("Your OTP is %s");

        Map<String, Object> innerOtp = new HashMap<>();
        innerOtp.put("UUID", "uuid-token-1234");
        innerOtp.put("otp", "654321");
        innerOtp.put("identity", "9876543210");

        Map<String, Object> otpResponse = new HashMap<>();
        otpResponse.put("otp", innerOtp);

        when(serviceRequestRepository.fetchResult(eq("http://localhost:8089/otp/v1/_create"), any(HttpEntity.class)))
                .thenReturn(otpResponse);

        String ref = otpClient.sendOtp("9876543210", "pg.citya", requestInfo);

        assertEquals("uuid-token-1234", ref);
        verify(kafkaProducer).push(eq("egov.core.notification.sms"), any());
    }

    @Test
    @DisplayName("sendOtp when gateway fails and mock is disabled should throw CustomException")
    void sendOtp_GatewayFails_ThrowsException() {
        when(configuration.getOtpHost()).thenReturn("http://localhost:8089");
        when(configuration.getOtpCreatePath()).thenReturn("/otp/v1/_create");
        when(configuration.getMockConsentEnabled()).thenReturn(false);
        when(serviceRequestRepository.fetchResult(any(String.class), any(HttpEntity.class)))
                .thenThrow(new ServiceCallException("Connection timed out"));

        assertThrows(CustomException.class, () -> otpClient.sendOtp("9876543210", "pg.citya", requestInfo));
    }

    @Test
    @DisplayName("validateOtp with blank OTP or referenceId returns false")
    void validateOtp_BlankOtp_ReturnsFalse() {
        assertFalse(otpClient.validateOtp("9876543210", "", "pg.citya", "REF", requestInfo));
        assertFalse(otpClient.validateOtp("9876543210", "123456", "pg.citya", "", requestInfo));
    }

    @Test
    @DisplayName("sendOtp throws when OTP host or create path is not configured")
    void sendOtp_MissingConfiguration_Throws() {
        when(configuration.getOtpHost()).thenReturn("");
        assertThrows(CustomException.class, () -> otpClient.sendOtp("9876543210", "pg.citya", requestInfo));
        when(configuration.getOtpHost()).thenReturn("http://localhost:8089");
        when(configuration.getOtpCreatePath()).thenReturn("");
        assertThrows(CustomException.class, () -> otpClient.sendOtp("9876543210", "pg.citya", requestInfo));
    }

    @Test
    @DisplayName("sendOtp throws when OTP service returns blank OTP value")
    void sendOtp_BlankOtpFromService_Throws() {
        when(configuration.getOtpHost()).thenReturn("http://localhost:8089");
        when(configuration.getOtpCreatePath()).thenReturn("/otp/v1/_create");
        when(serviceRequestRepository.fetchResult(any(String.class), any(HttpEntity.class)))
                .thenReturn(Map.of("otp", Map.of("UUID", "id-1", "otp", "")));
        assertThrows(CustomException.class, () -> otpClient.sendOtp("9876543210", "pg.citya", requestInfo));
    }

    @Test
    @DisplayName("sendOtp throws when SMS template is missing but notification topic is configured")
    void sendOtp_SmsTemplateMissing_Throws() {
        when(configuration.getOtpHost()).thenReturn("http://localhost:8089");
        when(configuration.getOtpCreatePath()).thenReturn("/otp/v1/_create");
        when(configuration.getSmsNotifTopic()).thenReturn("sms.topic");
        when(configuration.getSmsOtpMessageTemplate()).thenReturn("");
        when(serviceRequestRepository.fetchResult(any(String.class), any(HttpEntity.class)))
                .thenReturn(Map.of("otp", Map.of("UUID", "id-1", "otp", "123456")));
        assertThrows(CustomException.class, () -> otpClient.sendOtp("9876543210", "pg.citya", requestInfo));
    }

    @Test
    @DisplayName("sendOtp registers session using lowercase uuid field from egov-otp")
    void sendOtp_LowercaseUuidField_Success() {
        when(configuration.getOtpHost()).thenReturn("http://localhost:8089");
        when(configuration.getOtpCreatePath()).thenReturn("/otp/v1/_create");
        when(configuration.getFamilyOtpReferenceTtlMs()).thenReturn(600_000L);
        when(configuration.getFamilyOtpVerifyMaxAttempts()).thenReturn(3);
        when(serviceRequestRepository.fetchResult(any(String.class), any(HttpEntity.class)))
                .thenReturn(Map.of("otp", Map.of("uuid", "lowercase-uuid", "otp", "999999")));
        assertEquals("lowercase-uuid", otpClient.sendOtp("9876543210", "pg.citya", requestInfo));
    }

    @Test
    @DisplayName("validateOtp delegates to egov-otp when mock consent is disabled")
    void validateOtp_EgovOtpValidation_ParsesValidationFlag() {
        when(configuration.getMockConsentEnabled()).thenReturn(false);
        when(configuration.getOtpHost()).thenReturn("http://localhost:8089");
        when(configuration.getOtpCreatePath()).thenReturn("/otp/v1/_create");
        when(configuration.getOtpValidatePath()).thenReturn("/otp/v1/_validate");
        when(configuration.getFamilyOtpReferenceTtlMs()).thenReturn(600_000L);
        when(configuration.getFamilyOtpVerifyMaxAttempts()).thenReturn(3);
        when(serviceRequestRepository.fetchResult(eq("http://localhost:8089/otp/v1/_create"), any(HttpEntity.class)))
                .thenReturn(Map.of("otp", Map.of("UUID", "ref-egov", "otp", "111111")));
        when(serviceRequestRepository.fetchResult(eq("http://localhost:8089/otp/v1/_validate"), any(HttpEntity.class)))
                .thenReturn(Map.of("otp", Map.of("validationSuccessful", "true")));

        String ref = otpClient.sendOtp("9876543210", "pg.citya", requestInfo);
        assertTrue(otpClient.validateOtp("9876543210", "222222", "pg.citya", ref, requestInfo));
    }

    @Test
    @DisplayName("validateOtp records failed attempts and invalidates exhausted sessions")
    void validateOtp_FailedAttempts_InvalidateSession() {
        when(configuration.getMockConsentEnabled()).thenReturn(true);
        when(configuration.getMockFixedOtp()).thenReturn("123456");
        when(configuration.getFamilyOtpVerifyMaxAttempts()).thenReturn(1);
        when(configuration.getOtpHost()).thenReturn("http://localhost:8089");
        when(configuration.getOtpCreatePath()).thenReturn("/otp/v1/_create");
        when(configuration.getFamilyOtpReferenceTtlMs()).thenReturn(600_000L);
        when(serviceRequestRepository.fetchResult(any(String.class), any(HttpEntity.class)))
                .thenThrow(new ServiceCallException("down"));

        String ref = otpClient.sendOtp("9876543210", "pg.citya", requestInfo);
        assertFalse(otpClient.validateOtp("9876543210", "000000", "pg.citya", ref, requestInfo));
        assertFalse(otpClient.validateOtp("9876543210", "123456", "pg.citya", ref, requestInfo));
    }
}
