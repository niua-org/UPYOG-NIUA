package org.upyog.family.persistence.repository;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.egov.common.contract.request.RequestInfo;
import org.egov.tracer.model.CustomException;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Repository;
import org.upyog.family.config.FamilyConfiguration;
import org.upyog.family.domain.model.FamilyOtpChallenge;
import org.upyog.family.domain.service.FamilyOtpSessionRegistry;
import org.upyog.family.util.FamilyConstants;
import org.upyog.family.util.KafkaProducer;
import org.upyog.family.util.MaskUtils;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Implementation of {@link OtpClient} connecting to UPYOG egov-otp for OTP creation and validation,
 * with reference-bound sessions, attempt limits, and mock-mode support.
 *
 * @author UPYOG Team
 * @since 1.0.0
 */
@Repository
@Slf4j
@RequiredArgsConstructor
public class OtpClientImpl implements OtpClient {

    private final ServiceRequestRepository serviceRequestRepository;
    private final FamilyConfiguration configuration;
    private final KafkaProducer kafkaProducer;
    private final FamilyOtpSessionRegistry sessionRegistry;

    /**
     * {@inheritDoc}
     */
    @Override
    @SuppressWarnings("unchecked")
    public String sendOtp(String mobileNumber, String tenantId, RequestInfo requestInfo) {
        log.info("[UPYOG-OTP-CLIENT] Initiating OTP dispatch to mobile: {}, tenant: {}",
                MaskUtils.maskMobile(mobileNumber), tenantId);

        String url = resolveOtpCreateUrl();
        HttpEntity<Map<String, Object>> entity = buildOtpCreateRequestEntity(mobileNumber, tenantId, requestInfo);

        try {
            Map<String, Object> response = (Map<String, Object>) serviceRequestRepository.fetchResult(url, entity);
            String referenceId = extractOtpReferenceFromCreateResponse(response, mobileNumber, tenantId);
            if (referenceId != null) {
                return referenceId;
            }
        } catch (CustomException ce) {
            throw ce;
        } catch (Exception e) {
            log.warn("[UPYOG-OTP-CLIENT] Error calling egov-otp create endpoint at {}: {}", url, e.getMessage());
            if (!Boolean.TRUE.equals(configuration.getMockConsentEnabled())) {
                throw new CustomException(FamilyConstants.ERROR_INVALID_REQUEST,
                        "Failed to send OTP to mobile: " + e.getMessage());
            }
        }

        String mockReference = createMockOtpReferenceIfEnabled(mobileNumber, tenantId);
        if (mockReference != null) {
            return mockReference;
        }
        throw new CustomException(FamilyConstants.ERROR_INVALID_REQUEST, "Failed to generate OTP via gateway.");
    }

    private String resolveOtpCreateUrl() {
        String otpHost = configuration.getOtpHost();
        String otpCreatePath = configuration.getOtpCreatePath();
        if (StringUtils.isBlank(otpHost)) {
            throw new CustomException(FamilyConstants.ERROR_INVALID_REQUEST, "egov.otp.host is not configured");
        }
        if (StringUtils.isBlank(otpCreatePath)) {
            throw new CustomException(FamilyConstants.ERROR_INVALID_REQUEST, "egov.otp.create.path is not configured");
        }
        return otpHost + otpCreatePath;
    }

    private HttpEntity<Map<String, Object>> buildOtpCreateRequestEntity(String mobileNumber, String tenantId,
                                                                        RequestInfo requestInfo) {
        Map<String, Object> innerOtp = new HashMap<>();
        innerOtp.put("identity", mobileNumber);
        innerOtp.put("tenantId", tenantId);

        Map<String, Object> requestBody = new HashMap<>();
        requestBody.put("otp", innerOtp);
        if (requestInfo != null) {
            requestBody.put("RequestInfo", requestInfo);
        }

        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        return new HttpEntity<>(requestBody, headers);
    }

    @SuppressWarnings("unchecked")
    private String extractOtpReferenceFromCreateResponse(Map<String, Object> response,
                                                          String mobileNumber, String tenantId) {
        if (response == null || !response.containsKey("otp") || !(response.get("otp") instanceof Map<?, ?> otpObj)) {
            return null;
        }
        Map<String, Object> otpMap = (Map<String, Object>) otpObj;
        String uuid = (String) (otpMap.containsKey("UUID") ? otpMap.get("UUID") : otpMap.get("uuid"));
        String otpVal = otpMap.get("otp") != null ? String.valueOf(otpMap.get("otp")) : null;

        if (StringUtils.isBlank(otpVal)) {
            log.error("[UPYOG-OTP-CLIENT] Blank OTP value returned from egov-otp for reference UUID: {}",
                    MaskUtils.maskIdentifier(uuid));
            throw new CustomException(FamilyConstants.ERROR_INVALID_REQUEST,
                    "Failed to generate valid OTP code from OTP service.");
        }
        dispatchOtpSmsIfConfigured(mobileNumber, otpVal);
        if (StringUtils.isBlank(uuid)) {
            return null;
        }
        registerSession(uuid, mobileNumber, tenantId);
        log.info("[UPYOG-OTP-CLIENT] Successfully generated OTP with reference UUID: {}",
                MaskUtils.maskIdentifier(uuid));
        return uuid;
    }

    private void dispatchOtpSmsIfConfigured(String mobileNumber, String otpVal) {
        if (StringUtils.isBlank(configuration.getSmsNotifTopic())) {
            return;
        }
        String template = configuration.getSmsOtpMessageTemplate();
        if (StringUtils.isBlank(template)) {
            throw new CustomException(FamilyConstants.ERROR_INVALID_REQUEST,
                    "family.sms.otp.message.template is not configured");
        }
        Map<String, Object> smsPayload = new HashMap<>();
        smsPayload.put("mobileNumber", mobileNumber);
        smsPayload.put("message", String.format(template, otpVal));
        smsPayload.put("category", "OTP");
        kafkaProducer.push(configuration.getSmsNotifTopic(), smsPayload);
    }

    private String createMockOtpReferenceIfEnabled(String mobileNumber, String tenantId) {
        if (!Boolean.TRUE.equals(configuration.getMockConsentEnabled())) {
            return null;
        }
        String mockReference = "FAM-OTP-REF-" + UUID.randomUUID().toString().substring(0, 8);
        registerSession(mockReference, mobileNumber, tenantId);
        log.info("[UPYOG-OTP-CLIENT] Mock consent enabled. Generated mock OTP reference: {} for mobile: {}",
                MaskUtils.maskIdentifier(mockReference), MaskUtils.maskMobile(mobileNumber));
        return mockReference;
    }

    /**
     * {@inheritDoc}
     */
    @Override
    @SuppressWarnings("unchecked")
    public boolean validateOtp(String mobileNumber, String otp, String tenantId, String referenceId, RequestInfo requestInfo) {
        log.info("[UPYOG-OTP-CLIENT] Validating OTP for mobile: {}, tenant: {}, referenceId: {}",
                MaskUtils.maskMobile(mobileNumber), tenantId, MaskUtils.maskIdentifier(referenceId));

        if (StringUtils.isBlank(otp) || StringUtils.isBlank(referenceId)) {
            return false;
        }

        FamilyOtpChallenge challenge =
                sessionRegistry.resolveActiveChallenge(referenceId, mobileNumber, tenantId);
        if (challenge == null) {
            log.warn("[UPYOG-OTP-CLIENT] No active OTP session for referenceId: {}", MaskUtils.maskIdentifier(referenceId));
            return false;
        }

        boolean otpAccepted = false;

        if (Boolean.TRUE.equals(configuration.getMockConsentEnabled())) {
            String configuredFixedOtp = configuration.getMockFixedOtp();
            if (StringUtils.isNotBlank(configuredFixedOtp) && configuredFixedOtp.trim().equals(otp.trim())) {
                log.info("[UPYOG-OTP-CLIENT] Mock consent enabled. Accepted configured fixed OTP for referenceId: {}",
                        MaskUtils.maskIdentifier(referenceId));
                otpAccepted = true;
            }
        } else {
            otpAccepted = validateWithEgovOtp(mobileNumber, otp, tenantId, requestInfo);
        }

        if (!otpAccepted) {
            challenge.recordFailedAttempt();
            if (challenge.isExhausted()) {
                log.warn("[UPYOG-OTP-CLIENT] OTP reference {} exhausted max attempts ({}). Invalidating session.",
                        MaskUtils.maskIdentifier(referenceId), configuration.getFamilyOtpVerifyMaxAttempts());
                sessionRegistry.invalidate(referenceId);
            }
            return false;
        }

        sessionRegistry.consume(challenge);
        return true;
    }

    private void registerSession(String referenceId, String mobileNumber, String tenantId) {
        sessionRegistry.register(
                referenceId,
                mobileNumber,
                tenantId,
                configuration.getFamilyOtpReferenceTtlMs(),
                configuration.getFamilyOtpVerifyMaxAttempts());
    }

    @SuppressWarnings("unchecked")
    private boolean validateWithEgovOtp(String mobileNumber, String otp, String tenantId, RequestInfo requestInfo) {
        String otpHost = configuration.getOtpHost();
        String otpValidatePath = configuration.getOtpValidatePath();
        if (StringUtils.isBlank(otpHost)) {
            throw new CustomException(FamilyConstants.ERROR_INVALID_REQUEST, "egov.otp.host is not configured");
        }
        if (StringUtils.isBlank(otpValidatePath)) {
            throw new CustomException(FamilyConstants.ERROR_INVALID_REQUEST, "egov.otp.validate.path is not configured");
        }
        String url = otpHost + otpValidatePath;

        Map<String, Object> innerOtp = new HashMap<>();
        innerOtp.put("identity", mobileNumber);
        innerOtp.put("tenantId", tenantId);
        innerOtp.put("otp", otp.trim());

        Map<String, Object> requestBody = new HashMap<>();
        requestBody.put("RequestInfo", requestInfo);
        requestBody.put("otp", innerOtp);

        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        HttpEntity<Map<String, Object>> entity = new HttpEntity<>(requestBody, headers);

        try {
            Map<String, Object> response = (Map<String, Object>) serviceRequestRepository.fetchResult(url, entity);
            if (response != null && response.containsKey("otp")) {
                Object otpObj = response.get("otp");
                if (otpObj instanceof Map) {
                    Map<String, Object> otpMap = (Map<String, Object>) otpObj;
                    Object validationSuccessful = otpMap.containsKey("isValidationSuccessful")
                            ? otpMap.get("isValidationSuccessful")
                            : otpMap.get("validationSuccessful");
                    if (validationSuccessful != null) {
                        return Boolean.parseBoolean(String.valueOf(validationSuccessful));
                    }
                }
            }
            return false;
        } catch (Exception e) {
            log.error("[UPYOG-OTP-CLIENT] Exception during OTP validation at {}: {}", url, e.getMessage());
            return false;
        }
    }
}
