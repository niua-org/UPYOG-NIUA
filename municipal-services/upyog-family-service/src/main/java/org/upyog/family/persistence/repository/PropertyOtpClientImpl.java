package org.upyog.family.persistence.repository;

import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.egov.common.contract.request.RequestInfo;
import org.egov.tracer.model.CustomException;
import org.upyog.family.config.FamilyConfiguration;
import org.upyog.family.util.AssetConstants;
import org.upyog.family.util.KafkaProducer;
import org.upyog.family.util.MaskUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Repository;

import java.util.HashMap;
import java.util.Map;

/**
 * Default implementation of {@link PropertyOtpClient} managing OTP dispatch, SMS publishing,
 * and OTP validation via {@code egov-otp} or mock test configurations.
 *
 * <p>Strictly adheres to the <b>Single Responsibility Principle (SRP)</b> by isolating external
 * notification transport logic from property domain orchestration.</p>
 *
 * @author UPYOG Team
 * @since 1.0.0
 */
@Repository
@Slf4j
public class PropertyOtpClientImpl implements PropertyOtpClient {

    private final FamilyConfiguration familyConfiguration;
    private final ServiceRequestRepository serviceRequestRepository;
    private final KafkaProducer kafkaProducer;

    /**
     * Constructs {@link PropertyOtpClientImpl} with required configuration and optional communication templates.
     *
     * @param familyConfiguration      application configuration
     * @param serviceRequestRepository HTTP request repository
     * @param kafkaProducer            Kafka message publisher
     */
    @Autowired
    public PropertyOtpClientImpl(FamilyConfiguration familyConfiguration,
                                 ServiceRequestRepository serviceRequestRepository,
                                 @Autowired(required = false) KafkaProducer kafkaProducer) {
        this.familyConfiguration = familyConfiguration;
        this.serviceRequestRepository = serviceRequestRepository;
        this.kafkaProducer = kafkaProducer;
    }

    /**
     * Convenience constructor without Kafka producer.
     *
     * @param familyConfiguration      application configuration
     * @param serviceRequestRepository HTTP request repository
     */
    public PropertyOtpClientImpl(FamilyConfiguration familyConfiguration, ServiceRequestRepository serviceRequestRepository) {
        this(familyConfiguration, serviceRequestRepository, null);
    }

    /**
     * {@inheritDoc}
     */
    @Override
    @SuppressWarnings("unchecked")
    public void sendOtp(String mobileNumber, String tenantId, RequestInfo requestInfo) {
        boolean isFixedOtp = Boolean.TRUE.equals(familyConfiguration.getPropertyOtpFixedEnabled());

        if (isFixedOtp) {
            log.info("[PROPERTY-OTP-CLIENT] Fixed/mock OTP mode active for mobile: {}", MaskUtils.maskMobile(mobileNumber));
            return;
        }

        String otpHost = familyConfiguration.getOtpHost();
        String otpCreateEndpoint = familyConfiguration.getOtpCreatePath();

        if (StringUtils.isBlank(otpHost) || StringUtils.isBlank(otpCreateEndpoint)) {
            log.error("[PROPERTY-OTP-CLIENT] egov-otp service host or create endpoint is not configured.");
            throw new CustomException(AssetConstants.ERROR_OTP_SERVICE_CONFIG_MISSING, AssetConstants.MSG_OTP_SERVICE_CONFIG_MISSING);
        }

        String url = otpHost.endsWith("/")
                ? otpHost + (otpCreateEndpoint.startsWith("/") ? otpCreateEndpoint.substring(1) : otpCreateEndpoint)
                : otpHost + (otpCreateEndpoint.startsWith("/") ? otpCreateEndpoint : "/" + otpCreateEndpoint);

        Map<String, Object> innerOtp = new HashMap<>();
        innerOtp.put(AssetConstants.OTP_JSON_IDENTITY, mobileNumber);
        innerOtp.put(AssetConstants.OTP_JSON_TENANT_ID, tenantId);

        Map<String, Object> requestBody = new HashMap<>();
        requestBody.put(AssetConstants.OTP_JSON_OTP, innerOtp);
        if (requestInfo != null) {
            requestBody.put(AssetConstants.OTP_JSON_REQUEST_INFO, requestInfo);
        }

        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        HttpEntity<Map<String, Object>> entity = new HttpEntity<>(requestBody, headers);

        try {
            Map<String, Object> response = (Map<String, Object>) serviceRequestRepository.fetchResult(url, entity);
            if (response == null || !response.containsKey(AssetConstants.OTP_JSON_OTP)) {
                log.error("[PROPERTY-OTP-CLIENT] OTP service returned null or missing OTP response object at {}", url);
                throw new CustomException(AssetConstants.ERROR_OTP_DISPATCH_FAILED, AssetConstants.MSG_OTP_DISPATCH_FAILED);
            }
            Object otpObj = response.get(AssetConstants.OTP_JSON_OTP);
            if (otpObj instanceof Map) {
                Map<String, Object> otpMap = (Map<String, Object>) otpObj;
                String otpVal = otpMap.get(AssetConstants.OTP_JSON_OTP) != null ? String.valueOf(otpMap.get(AssetConstants.OTP_JSON_OTP)) : null;

                if (StringUtils.isNotBlank(familyConfiguration.getSmsNotifTopic()) && kafkaProducer != null && otpVal != null) {
                    Map<String, Object> smsPayload = new HashMap<>();
                    smsPayload.put(AssetConstants.PT_JSON_MOBILE_NUMBER, mobileNumber);
                    smsPayload.put("message", AssetConstants.OTP_SMS_TEMPLATE_PREFIX + otpVal + AssetConstants.OTP_SMS_TEMPLATE_SUFFIX);
                    smsPayload.put("category", "OTP");
                    kafkaProducer.push(familyConfiguration.getSmsNotifTopic(), smsPayload);
                }
            }
        } catch (CustomException ce) {
            throw ce;
        } catch (Exception e) {
            log.error("[PROPERTY-OTP-CLIENT] Failed to dispatch OTP via egov-otp at {}: {}", url, e.getMessage());
            throw new CustomException(AssetConstants.ERROR_OTP_DISPATCH_FAILED, AssetConstants.MSG_OTP_DISPATCH_FAILED);
        }
    }

    /**
     * {@inheritDoc}
     */
    @Override
    @SuppressWarnings("unchecked")
    public boolean validateOtp(String mobileNumber, String otp, String tenantId, RequestInfo requestInfo) {
        boolean isFixedOtp = Boolean.TRUE.equals(familyConfiguration.getPropertyOtpFixedEnabled());

        if (isFixedOtp) {
            String fixedVal = familyConfiguration.getPropertyOtpFixedValue();
            return StringUtils.isNotBlank(fixedVal) && fixedVal.trim().equals(otp.trim());
        }

        String otpHost = familyConfiguration.getOtpHost();
        String otpValidateEndpoint = familyConfiguration.getOtpValidatePath();

        if (StringUtils.isBlank(otpHost) || StringUtils.isBlank(otpValidateEndpoint)) {
            log.error("[PROPERTY-OTP-CLIENT] egov-otp service host or validate endpoint is not configured.");
            return false;
        }

        String url = otpHost.endsWith("/")
                ? otpHost + (otpValidateEndpoint.startsWith("/") ? otpValidateEndpoint.substring(1) : otpValidateEndpoint)
                : otpHost + (otpValidateEndpoint.startsWith("/") ? otpValidateEndpoint : "/" + otpValidateEndpoint);

        Map<String, Object> innerOtp = new HashMap<>();
        innerOtp.put(AssetConstants.OTP_JSON_IDENTITY, mobileNumber);
        innerOtp.put(AssetConstants.OTP_JSON_TENANT_ID, tenantId);
        innerOtp.put(AssetConstants.OTP_JSON_OTP, otp.trim());

        Map<String, Object> requestBody = new HashMap<>();
        requestBody.put(AssetConstants.OTP_JSON_REQUEST_INFO, requestInfo);
        requestBody.put(AssetConstants.OTP_JSON_OTP, innerOtp);

        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        HttpEntity<Map<String, Object>> entity = new HttpEntity<>(requestBody, headers);

        try {
            Map<String, Object> response = (Map<String, Object>) serviceRequestRepository.fetchResult(url, entity);
            if (response != null && response.containsKey(AssetConstants.OTP_JSON_OTP)) {
                Object otpObj = response.get(AssetConstants.OTP_JSON_OTP);
                if (otpObj instanceof Map) {
                    Map<String, Object> otpMap = (Map<String, Object>) otpObj;
                    Object validationSuccessful = otpMap.containsKey(AssetConstants.OTP_JSON_IS_VALIDATION_SUCCESSFUL)
                            ? otpMap.get(AssetConstants.OTP_JSON_IS_VALIDATION_SUCCESSFUL)
                            : otpMap.get(AssetConstants.OTP_JSON_VALIDATION_SUCCESSFUL);
                    if (validationSuccessful != null) {
                        return Boolean.parseBoolean(String.valueOf(validationSuccessful));
                    }
                }
            }
            return false;
        } catch (Exception e) {
            log.error("[PROPERTY-OTP-CLIENT] Exception during OTP validation via egov-otp at {}: {}", url, e.getMessage());
            return false;
        }
    }
}
