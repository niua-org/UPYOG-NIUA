package org.upyog.cdwm.service;

import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.egov.common.contract.request.RequestInfo;
import org.egov.tracer.model.CustomException;
import org.springframework.stereotype.Service;
import org.springframework.util.CollectionUtils;
import org.springframework.util.StringUtils;
import org.upyog.cdwm.constants.CNDConstants;
import org.upyog.cdwm.config.CNDConfiguration;
import org.upyog.cdwm.repository.ServiceRequestRepository;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;

import lombok.extern.slf4j.Slf4j;

/**
 * Service for encrypting and decrypting sensitive fields via {@code egov-enc-service}.
 */
@Slf4j
@Service
public class CndEncryptionService {

    private final ServiceRequestRepository serviceRequestRepository;
    private final CNDConfiguration config;
    private final ObjectMapper objectMapper;

    /**
     * Constructs a {@link CndEncryptionService}.
     *
     * @param serviceRequestRepository Repository for HTTP service calls.
     * @param config                   CND service configuration.
     * @param objectMapper             JSON object mapper.
     */
    public CndEncryptionService(ServiceRequestRepository serviceRequestRepository,
                                CNDConfiguration config,
                                ObjectMapper objectMapper) {
        this.serviceRequestRepository = serviceRequestRepository;
        this.config = config;
        this.objectMapper = objectMapper;
    }

    /**
     * Encrypts a single string value using the state-level tenant ID.
     *
     * @param value    The plaintext value to encrypt.
     * @param tenantId The tenant ID (state-level tenant will be extracted).
     * @return The encrypted ciphertext, or {@code null} if {@code value} is blank.
     */
    public String encrypt(String value, String tenantId) {
        if (!StringUtils.hasText(value)) {
            return value;
        }
        String stateLevelTenant = extractStateLevelTenant(tenantId);
        Map<String, Object> encryptionRequest = new HashMap<>();
        encryptionRequest.put("tenantId", stateLevelTenant);
        encryptionRequest.put("type", CNDConstants.ENC_TYPE_NORMAL);
        encryptionRequest.put("value", value);

        Map<String, Object> body = new HashMap<>();
        body.put("encryptionRequests", Collections.singletonList(encryptionRequest));

        String uri = config.getEncHost() + config.getEncEncryptEndpoint();
        Object response = serviceRequestRepository.fetchResultList(new StringBuilder(uri), body);
        List<String> encrypted = parseStringListResponse(response, "ENCRYPTION_ERROR",
                "Unexpected response from egov-enc-service during encryption");
        if (encrypted.isEmpty() || !StringUtils.hasText(encrypted.get(0))) {
            throw new CustomException("ENCRYPTION_ERROR", "Empty ciphertext returned by egov-enc-service");
        }
        return encrypted.get(0);
    }

    /**
     * Decrypts a batch of encrypted values using the state-level tenant ID.
     *
     * @param values      The list of ciphertext values to decrypt.
     * @param tenantId    The tenant ID (state-level tenant will be extracted).
     * @param requestInfo The request info for auditing.
     * @return The list of decrypted plaintext values in the same order.
     */
    public List<String> decryptBatch(List<String> values, String tenantId, RequestInfo requestInfo) {
        if (CollectionUtils.isEmpty(values)) {
            return Collections.emptyList();
        }
        String uri = config.getEncHost() + config.getEncDecryptEndpoint();
        Object response = serviceRequestRepository.fetchResultList(new StringBuilder(uri), values);
        List<String> decrypted = parseStringListResponse(response, "DECRYPTION_ERROR",
                "Unexpected response from egov-enc-service during batch decryption");
        if (decrypted.size() != values.size()) {
            throw new CustomException("DECRYPTION_ERROR",
                    "Mismatched decryption response size from egov-enc-service");
        }
        return decrypted;
    }

    private String extractStateLevelTenant(String tenantId) {
        if (!StringUtils.hasText(tenantId)) {
            return tenantId;
        }
        int dotIndex = tenantId.indexOf('.');
        return dotIndex > 0 ? tenantId.substring(0, dotIndex) : tenantId;
    }

    private List<String> parseStringListResponse(Object response, String errorCode, String errorMessage) {
        if (response == null) {
            throw new CustomException(errorCode, errorMessage + ": null response");
        }
        try {
            if (response instanceof List) {
                return objectMapper.convertValue(response, new TypeReference<List<String>>() {});
            }
            throw new CustomException(errorCode, errorMessage + ": expected list response");
        } catch (IllegalArgumentException ex) {
            throw new CustomException(errorCode, errorMessage + ": " + ex.getMessage());
        }
    }
}
