package org.upyog.family.persistence.repository;

import org.egov.common.contract.request.RequestInfo;
import org.upyog.family.config.FamilyConfiguration;
import org.egov.tracer.model.CustomException;
import org.upyog.family.util.AssetConstants;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.upyog.family.util.KafkaProducer;

import java.util.Collections;
import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import org.upyog.family.testsupport.CustomExceptionTestSupport;

/**
 * Unit tests validating OTP verification and mock fixed OTP behavior in {@link PropertyOtpClientImpl}.
 */
class PropertyOtpClientImplTest {

    private FamilyConfiguration userConfiguration;
    private ServiceRequestRepository serviceRequestRepository;
    private PropertyOtpClientImpl client;

    @BeforeEach
    void setUp() {
        userConfiguration = mock(FamilyConfiguration.class);
        serviceRequestRepository = mock(ServiceRequestRepository.class);
        client = new PropertyOtpClientImpl(userConfiguration, serviceRequestRepository, null);
    }

    /**
     * Verifies that when fixed OTP is enabled, validation passes for the configured mock value and fails otherwise.
     */
    @Test
    @DisplayName("Fixed OTP enabled should validate successfully against configured value")
    void testValidateOtp_FixedEnabled_Success() {
        when(userConfiguration.getPropertyOtpFixedEnabled()).thenReturn(true);
        when(userConfiguration.getPropertyOtpFixedValue()).thenReturn("123456");

        assertTrue(client.validateOtp("9876543210", "123456", "pb.amritsar", new RequestInfo()));
        assertFalse(client.validateOtp("9876543210", "654321", "pb.amritsar", new RequestInfo()));
    }

    @Test
    @DisplayName("sendOtp when fixed OTP enabled does not invoke ServiceRequestRepository")
    void testSendOtp_FixedEnabled_NoHttpCall() {
        when(userConfiguration.getPropertyOtpFixedEnabled()).thenReturn(true);

        client.sendOtp("9876543210", "pb.amritsar", new RequestInfo());
        verifyNoInteractions(serviceRequestRepository);
    }

    @Test
    @DisplayName("sendOtp fails closed throwing CustomException when egov-otp service throws exception")
    void testSendOtp_RemoteError_ThrowsException() {
        when(userConfiguration.getPropertyOtpFixedEnabled()).thenReturn(false);
        when(userConfiguration.getOtpHost()).thenReturn("http://egov-otp:8080");
        when(userConfiguration.getOtpCreatePath()).thenReturn("/otp/v1/_create");
        when(serviceRequestRepository.fetchResult(anyString(), any())).thenThrow(new RuntimeException("Connection refused"));

        RequestInfo requestInfo = new RequestInfo();
        CustomException ex = CustomExceptionTestSupport.assertThrows( () ->
                client.sendOtp("9876543210", "pb.amritsar", requestInfo));
        assertEquals(AssetConstants.ERROR_OTP_DISPATCH_FAILED, ex.getCode());
    }

    @Test
    @DisplayName("sendOtp fails closed throwing CustomException when egov-otp service returns empty response")
    void testSendOtp_EmptyResponse_ThrowsException() {
        when(userConfiguration.getPropertyOtpFixedEnabled()).thenReturn(false);
        when(userConfiguration.getOtpHost()).thenReturn("http://egov-otp:8080");
        when(userConfiguration.getOtpCreatePath()).thenReturn("/otp/v1/_create");
        when(serviceRequestRepository.fetchResult(anyString(), any())).thenReturn(Collections.emptyMap());

        RequestInfo requestInfo = new RequestInfo();
        CustomException ex = CustomExceptionTestSupport.assertThrows( () ->
                client.sendOtp("9876543210", "pb.amritsar", requestInfo));
        assertEquals(AssetConstants.ERROR_OTP_DISPATCH_FAILED, ex.getCode());
    }

    @Test
    @DisplayName("sendOtp throws when egov-otp host or path is not configured")
    void sendOtp_MissingOtpConfig_Throws() {
        when(userConfiguration.getPropertyOtpFixedEnabled()).thenReturn(false);
        when(userConfiguration.getOtpHost()).thenReturn("");
        RequestInfo requestInfo = new RequestInfo();
        CustomException ex = CustomExceptionTestSupport.assertThrows( () ->
                client.sendOtp("9876543210", "pb.amritsar", requestInfo));
        assertEquals(AssetConstants.ERROR_OTP_SERVICE_CONFIG_MISSING, ex.getCode());
    }

    @Test
    @DisplayName("sendOtp success publishes SMS via Kafka when topic and producer are configured")
    void sendOtp_RemoteSuccess_PushesSms() {
        KafkaProducer kafkaProducer = mock(KafkaProducer.class);
        client = new PropertyOtpClientImpl(userConfiguration, serviceRequestRepository, kafkaProducer);
        when(userConfiguration.getPropertyOtpFixedEnabled()).thenReturn(false);
        when(userConfiguration.getOtpHost()).thenReturn("http://egov-otp:8080/");
        when(userConfiguration.getOtpCreatePath()).thenReturn("/otp/v1/_create");
        when(userConfiguration.getSmsNotifTopic()).thenReturn("egov.core.notification.sms");
        Map<String, Object> inner = new HashMap<>();
        inner.put(AssetConstants.OTP_JSON_OTP, "654321");
        when(serviceRequestRepository.fetchResult(anyString(), any()))
                .thenReturn(Map.of(AssetConstants.OTP_JSON_OTP, inner));

        client.sendOtp("9876543210", "pb.amritsar", new RequestInfo());

        verify(kafkaProducer).push(eq("egov.core.notification.sms"), any());
    }

    @Test
    @DisplayName("sendOtp response missing otp node throws CustomException")
    void sendOtp_ResponseMissingOtpNode_Throws() {
        when(userConfiguration.getPropertyOtpFixedEnabled()).thenReturn(false);
        when(userConfiguration.getOtpHost()).thenReturn("http://egov-otp:8080");
        when(userConfiguration.getOtpCreatePath()).thenReturn("otp/v1/_create");
        when(serviceRequestRepository.fetchResult(anyString(), any())).thenReturn(Map.of("other", "x"));

        RequestInfo requestInfo = new RequestInfo();
        CustomExceptionTestSupport.assertThrows( () ->
                client.sendOtp("9876543210", "pb.amritsar", requestInfo));
    }

    @Test
    @DisplayName("validateOtp returns false when egov-otp validate endpoint is not configured")
    void validateOtp_MissingValidateConfig_ReturnsFalse() {
        when(userConfiguration.getPropertyOtpFixedEnabled()).thenReturn(false);
        when(userConfiguration.getOtpHost()).thenReturn("http://egov-otp:8080");
        when(userConfiguration.getOtpValidatePath()).thenReturn(null);
        assertFalse(client.validateOtp("9876543210", "123456", "pb.amritsar", new RequestInfo()));
    }

    @Test
    @DisplayName("validateOtp fixed mode requires non-blank configured value")
    void validateOtp_FixedEnabled_BlankFixedValue_ReturnsFalse() {
        when(userConfiguration.getPropertyOtpFixedEnabled()).thenReturn(true);
        when(userConfiguration.getPropertyOtpFixedValue()).thenReturn("   ");
        assertFalse(client.validateOtp("9876543210", "123456", "pb.amritsar", new RequestInfo()));
    }

    @Test
    @DisplayName("validateOtp remote success reads isValidationSuccessful flag")
    void validateOtp_RemoteSuccess_ReturnsTrue() {
        when(userConfiguration.getPropertyOtpFixedEnabled()).thenReturn(false);
        when(userConfiguration.getOtpHost()).thenReturn("http://egov-otp:8080/");
        when(userConfiguration.getOtpValidatePath()).thenReturn("/otp/v1/_validate");
        Map<String, Object> inner = new HashMap<>();
        inner.put(AssetConstants.OTP_JSON_IS_VALIDATION_SUCCESSFUL, true);
        when(serviceRequestRepository.fetchResult(anyString(), any()))
                .thenReturn(Map.of(AssetConstants.OTP_JSON_OTP, inner));

        assertTrue(client.validateOtp("9876543210", "123456", "pb.amritsar", new RequestInfo()));
    }

    @Test
    @DisplayName("validateOtp remote failure or exception returns false")
    void validateOtp_RemoteFailure_ReturnsFalse() {
        when(userConfiguration.getPropertyOtpFixedEnabled()).thenReturn(false);
        when(userConfiguration.getOtpHost()).thenReturn("http://egov-otp:8080");
        when(userConfiguration.getOtpValidatePath()).thenReturn("/otp/v1/_validate");
        when(serviceRequestRepository.fetchResult(anyString(), any())).thenThrow(new RuntimeException("timeout"));
        assertFalse(client.validateOtp("9876543210", "123456", "pb.amritsar", new RequestInfo()));
    }

    @Test
    @DisplayName("two-arg constructor delegates to optional Kafka producer constructor")
    void constructor_TwoArg_WorksWithoutKafka() {
        PropertyOtpClientImpl twoArg = new PropertyOtpClientImpl(userConfiguration, serviceRequestRepository);
        when(userConfiguration.getPropertyOtpFixedEnabled()).thenReturn(true);
        when(userConfiguration.getPropertyOtpFixedValue()).thenReturn("111111");
        assertTrue(twoArg.validateOtp("9", "111111", "t", new RequestInfo()));
    }

    @Test
    void sendOtp_successWithoutKafkaProducer_doesNotFail() {
        when(userConfiguration.getPropertyOtpFixedEnabled()).thenReturn(false);
        when(userConfiguration.getOtpHost()).thenReturn("http://egov-otp:8080");
        when(userConfiguration.getOtpCreatePath()).thenReturn("/otp/v1/_create");
        when(serviceRequestRepository.fetchResult(anyString(), any()))
                .thenReturn(Map.of(AssetConstants.OTP_JSON_OTP, Map.of(AssetConstants.OTP_JSON_OTP, "1")));
        client.sendOtp("9876543210", "pb", null);
        verify(serviceRequestRepository).fetchResult(anyString(), any());
    }

    @Test
    void validateOtp_readsLegacyValidationSuccessfulKey() {
        when(userConfiguration.getPropertyOtpFixedEnabled()).thenReturn(false);
        when(userConfiguration.getOtpHost()).thenReturn("http://egov-otp:8080");
        when(userConfiguration.getOtpValidatePath()).thenReturn("/otp/v1/_validate");
        Map<String, Object> inner = new HashMap<>();
        inner.put(AssetConstants.OTP_JSON_VALIDATION_SUCCESSFUL, Boolean.TRUE);
        when(serviceRequestRepository.fetchResult(anyString(), any()))
                .thenReturn(Map.of(AssetConstants.OTP_JSON_OTP, inner));
        assertTrue(client.validateOtp("9876543210", "123456", "pb", new RequestInfo()));
    }

    @Test
    void validateOtp_returnsFalseWhenOtpPayloadNotMap() {
        when(userConfiguration.getPropertyOtpFixedEnabled()).thenReturn(false);
        when(userConfiguration.getOtpHost()).thenReturn("http://egov-otp:8080");
        when(userConfiguration.getOtpValidatePath()).thenReturn("/otp/v1/_validate");
        when(serviceRequestRepository.fetchResult(anyString(), any()))
                .thenReturn(Map.of(AssetConstants.OTP_JSON_OTP, "not-a-map"));
        assertFalse(client.validateOtp("9876543210", "123456", "pb", new RequestInfo()));
    }
}
