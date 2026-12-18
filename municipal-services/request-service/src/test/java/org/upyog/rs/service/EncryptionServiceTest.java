package org.upyog.rs.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import org.egov.tracer.model.CustomException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.web.client.RestTemplate;
import org.upyog.rs.config.RequestServiceConfiguration;

import com.fasterxml.jackson.databind.ObjectMapper;

@ExtendWith(MockitoExtension.class)
class EncryptionServiceTest {

    @Mock
    private RequestServiceConfiguration config;

    @Mock
    private RestTemplate restTemplate;

    private EncryptionService encryptionService;

    @BeforeEach
    void setUp() {
        encryptionService = new EncryptionService(config, restTemplate, new ObjectMapper());
    }

    @Test
    void encrypt_validResponse_returnsCiphertext() {
        when(config.getEncHost()).thenReturn("http://egov-enc-service:8080/");
        when(config.getEncEncryptEndpoint()).thenReturn("egov-enc-service/crypto/v1/_encrypt");
        when(config.getStateLevelTenantId()).thenReturn("pg");
        when(restTemplate.postForObject(any(String.class), any(), eq(List.class)))
                .thenReturn(Collections.singletonList("ENC_VAL"));

        Object result = encryptionService.encrypt("9876543210");
        assertEquals("ENC_VAL", result);
    }

    @Test
    void encrypt_unexpectedResponse_throwsCustomException() {
        when(config.getEncHost()).thenReturn("http://egov-enc-service:8080/");
        when(config.getEncEncryptEndpoint()).thenReturn("egov-enc-service/crypto/v1/_encrypt");
        when(config.getStateLevelTenantId()).thenReturn("pg");
        when(restTemplate.postForObject(any(String.class), any(), eq(List.class))).thenReturn(null);

        assertThrows(CustomException.class, () -> encryptionService.encrypt("9876543210"));
    }

    @Test
    void decryptBatch_validResponse_returnsDecryptedList() {
        when(config.getEncHost()).thenReturn("http://egov-enc-service:8080/");
        when(config.getEncDecryptEndpoint()).thenReturn("egov-enc-service/crypto/v1/_decrypt");
        when(restTemplate.postForObject(any(String.class), any(), eq(List.class)))
                .thenReturn(Arrays.asList("A", "B"));

        List<String> result = encryptionService.decryptBatch(Arrays.asList("ENC_A", "ENC_B"));
        assertEquals(Arrays.asList("A", "B"), result);
    }
}
