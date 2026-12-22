package org.upyog.tp.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.egov.tracer.model.CustomException;
import org.springframework.stereotype.Service;
import org.springframework.util.CollectionUtils;
import org.springframework.util.StringUtils;
import org.upyog.tp.config.TreePruningConfiguration;
import org.upyog.tp.repository.ServiceRequestRepository;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Service for encrypting and decrypting sensitive fields via {@code egov-enc-service}.
 */
@Service
@Slf4j
@RequiredArgsConstructor
public class TpEncryptionService {

    private final TreePruningConfiguration config;
    private final ServiceRequestRepository serviceRequestRepository;
    private final ObjectMapper objectMapper;

    /**
     * Encrypts a single plaintext value using the configured state-level tenant ID.
     *
     * @param plaintext the plaintext value to encrypt
     * @return the encrypted ciphertext, or {@code null} if {@code plaintext} is null or blank
     */
    public String encrypt(String plaintext) {
        if (!StringUtils.hasText(plaintext)) {
            return plaintext;
        }
        List<String> encrypted = encryptBatch(Collections.singletonList(plaintext));
        if (encrypted.size() != 1 || !StringUtils.hasText(encrypted.get(0))) {
            throw new CustomException("ENCRYPTION_ERROR", "Unexpected response from egov-enc-service during encryption");
        }
        return encrypted.get(0);
    }

    /**
     * Encrypts a batch of plaintext values using {@code egov-enc-service}.
     *
     * @param plaintexts the list of plaintext values
     * @return the list of encrypted ciphertexts in the same order
     */
    public List<String> encryptBatch(List<String> plaintexts) {
        if (CollectionUtils.isEmpty(plaintexts)) {
            return Collections.emptyList();
        }
        List<Map<String, Object>> encryptionRequests = new ArrayList<>();
        for (String value : plaintexts) {
            Map<String, Object> entry = new LinkedHashMap<>();
            entry.put("tenantId", config.getStateLevelTenantId());
            entry.put("type", "Normal");
            entry.put("value", value);
            encryptionRequests.add(entry);
        }
        Map<String, Object> requestBody = Collections.singletonMap("encryptionRequests", encryptionRequests);
        StringBuilder uri = new StringBuilder(config.getEncHost()).append(config.getEncEncryptEndpoint());

        Object response = serviceRequestRepository.fetchResult(uri, requestBody, List.class);
        if (!(response instanceof List<?> responseList) || responseList.size() != plaintexts.size()) {
            throw new CustomException("ENCRYPTION_ERROR", "Unexpected response from egov-enc-service during batch encryption");
        }
        List<String> result = new ArrayList<>(responseList.size());
        for (Object item : responseList) {
            if (item == null) {
                throw new CustomException("ENCRYPTION_ERROR", "Null entry returned from egov-enc-service");
            }
            result.add(String.valueOf(item));
        }
        return result;
    }

    /**
     * Decrypts a batch of ciphertext values using {@code egov-enc-service}.
     *
     * @param ciphertexts the list of ciphertext values
     * @return the list of decrypted plaintext values in the same order
     */
    public List<String> decryptBatch(List<String> ciphertexts) {
        if (CollectionUtils.isEmpty(ciphertexts)) {
            return Collections.emptyList();
        }
        StringBuilder uri = new StringBuilder(config.getEncHost()).append(config.getEncDecryptEndpoint());
        Object response = serviceRequestRepository.fetchResult(uri, ciphertexts);
        if (!(response instanceof List<?> responseList) || responseList.size() != ciphertexts.size()) {
            throw new CustomException("DECRYPTION_ERROR", "Unexpected response from egov-enc-service during batch decryption");
        }
        List<String> result = new ArrayList<>(responseList.size());
        for (Object item : responseList) {
            result.add(item != null ? String.valueOf(item) : null);
        }
        return result;
    }
}
