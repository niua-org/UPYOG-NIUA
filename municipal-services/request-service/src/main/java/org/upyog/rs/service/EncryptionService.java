package org.upyog.rs.service;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.egov.tracer.model.CustomException;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.util.CollectionUtils;
import org.springframework.web.client.RestTemplate;
import org.upyog.rs.config.RequestServiceConfiguration;

import com.fasterxml.jackson.databind.ObjectMapper;

import lombok.extern.slf4j.Slf4j;

/**
 * Service for encrypting and decrypting sensitive fields via {@code egov-enc-service}.
 */
@Service
@Slf4j
public class EncryptionService {

    private final RequestServiceConfiguration config;
    private final RestTemplate restTemplate;
    private final ObjectMapper objectMapper;

    /**
     * Constructs an {@link EncryptionService}.
     *
     * @param config       the service configuration
     * @param restTemplate REST template for {@code egov-enc-service} calls
     * @param objectMapper JSON object mapper
     */
    @Autowired
    public EncryptionService(RequestServiceConfiguration config,
                             RestTemplate restTemplate,
                             ObjectMapper objectMapper) {
        this.config = config;
        this.restTemplate = restTemplate;
        this.objectMapper = objectMapper;
    }

    /**
     * Encrypts a single value using {@code egov-enc-service} under {@code stateLevelTenantId}.
     * Throws {@link CustomException} if the response is null or malformed (no plaintext fallback).
     *
     * @param value the plaintext value to encrypt (may be {@code null})
     * @return the encrypted ciphertext string, or {@code null} if {@code value} is {@code null}
     */
    @SuppressWarnings("unchecked")
    public Object encrypt(Object value) {
        if (value == null) {
            return null;
        }
        String url = config.getEncHost() + config.getEncEncryptEndpoint();
        Map<String, Object> encReq = new HashMap<>();
        encReq.put("tenantId", config.getStateLevelTenantId());
        encReq.put("type", "Normal");
        encReq.put("value", value);

        Map<String, Object> payload = new HashMap<>();
        payload.put("encryptionRequests", Collections.singletonList(encReq));

        List<?> responseList = restTemplate.postForObject(url, payload, List.class);
        if (CollectionUtils.isEmpty(responseList)) {
            throw new CustomException("ENCRYPTION_ERROR",
                    "Unexpected response from egov-enc-service during encryption");
        }
        Object first = responseList.get(0);
        if (first == null) {
            throw new CustomException("ENCRYPTION_ERROR",
                    "Invalid encrypted value returned by egov-enc-service");
        }
        return first;
    }

    /**
     * Decrypts a batch of ciphertext strings via {@code egov-enc-service}.
     * Throws {@link CustomException} if the response is null or size-mismatched.
     *
     * @param ciphertexts list of encrypted strings
     * @return list of decrypted strings in the same order
     */
    @SuppressWarnings("unchecked")
    public List<String> decryptBatch(List<String> ciphertexts) {
        if (CollectionUtils.isEmpty(ciphertexts)) {
            return Collections.emptyList();
        }
        String url = config.getEncHost() + config.getEncDecryptEndpoint();
        List<?> responseList = restTemplate.postForObject(url, ciphertexts, List.class);
        if (responseList == null || responseList.size() != ciphertexts.size()) {
            throw new CustomException("DECRYPTION_ERROR",
                    "Unexpected response from egov-enc-service during batch decryption");
        }
        List<String> results = new ArrayList<>(responseList.size());
        for (Object item : responseList) {
            results.add(item != null ? String.valueOf(item) : null);
        }
        return results;
    }
}
