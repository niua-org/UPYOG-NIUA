package org.egov.ewst.service;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.egov.ewst.config.EwasteConfiguration;
import org.egov.tracer.model.CustomException;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestTemplate;

/**
 * Service for encrypting and decrypting sensitive fields (such as {@code alternateMobileNo})
 * via {@code egov-enc-service}.
 */
@Service
@Slf4j
public class EwasteEncryptionService {

    private final RestTemplate restTemplate;
    private final EwasteConfiguration config;

    /**
     * Constructs {@link EwasteEncryptionService} with {@link RestTemplate} and configuration.
     *
     * @param restTemplate HTTP client
     * @param config       service configuration
     */
    public EwasteEncryptionService(RestTemplate restTemplate, EwasteConfiguration config) {
        this.restTemplate = restTemplate;
        this.config = config;
    }

    /**
     * Encrypts a single string value using {@code egov-enc-service}.
     *
     * @param value    plaintext value
     * @param tenantId tenant identifier
     * @return encrypted ciphertext, or {@code null} if input is blank
     */
    @SuppressWarnings("unchecked")
    public String encrypt(String value, String tenantId) {
        if (StringUtils.isBlank(value)) {
            return null;
        }
        String effectiveTenant = StringUtils.isNotBlank(config.getStateLevelTenantId())
                ? config.getStateLevelTenantId()
                : tenantId;
        Map<String, Object> encReq = new LinkedHashMap<>();
        encReq.put("tenantId", effectiveTenant);
        encReq.put("type", "Normal");
        encReq.put("value", value);

        Map<String, Object> body = new LinkedHashMap<>();
        body.put("encryptionRequests", Collections.singletonList(encReq));

        StringBuilder uri = new StringBuilder(config.getEncHost()).append(config.getEncEncryptEndpoint());
        List<?> list = restTemplate.postForObject(uri.toString(), body, List.class);
        if (list != null && !list.isEmpty() && list.get(0) instanceof String cipher) {
            return cipher;
        }
        throw new CustomException("EW_ENCRYPTION_FAILED", "Unexpected response from egov-enc-service");
    }

    /**
     * Decrypts a single ciphertext value using {@code egov-enc-service}, returning {@code null} on failure
     * so raw ciphertext is never exposed.
     *
     * @param cipherText encrypted value
     * @return decrypted plaintext, or {@code null} if blank or decryption fails
     */
    @SuppressWarnings("unchecked")
    public String decrypt(String cipherText) {
        if (StringUtils.isBlank(cipherText)) {
            return null;
        }
        try {
            StringBuilder uri = new StringBuilder(config.getEncHost()).append(config.getEncDecryptEndpoint());
            List<?> list = restTemplate.postForObject(uri.toString(), Collections.singletonList(cipherText), List.class);
            if (list != null && !list.isEmpty() && list.get(0) instanceof String plain) {
                return plain;
            }
        } catch (Exception ex) {
            log.warn("Failed to decrypt sensitive field: {}", ex.getMessage());
        }
        return null;
    }

    /**
     * Batch-decrypts a list of ciphertext values in a single call to {@code egov-enc-service}.
     *
     * @param cipherTexts list of encrypted values
     * @return list of decrypted plaintexts in the same order (or {@code null} entries on failure)
     */
    @SuppressWarnings("unchecked")
    public List<String> decryptBatch(List<String> cipherTexts) {
        if (cipherTexts == null || cipherTexts.isEmpty()) {
            return Collections.emptyList();
        }
        try {
            StringBuilder uri = new StringBuilder(config.getEncHost()).append(config.getEncDecryptEndpoint());
            List<?> list = restTemplate.postForObject(uri.toString(), cipherTexts, List.class);
            if (list != null && list.size() == cipherTexts.size()) {
                List<String> result = new ArrayList<>(list.size());
                for (Object item : list) {
                    result.add(item instanceof String plain ? plain : null);
                }
                return result;
            }
        } catch (Exception ex) {
            log.warn("Failed to batch-decrypt sensitive fields: {}", ex.getMessage());
        }
        return Collections.nCopies(cipherTexts.size(), null);
    }
}
