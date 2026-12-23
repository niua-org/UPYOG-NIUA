package org.upyog.cdwm.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

import java.util.Collections;
import java.util.List;

import org.egov.common.contract.request.RequestInfo;
import org.egov.tracer.model.CustomException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.upyog.cdwm.config.CNDConfiguration;
import org.upyog.cdwm.repository.ServiceRequestRepository;

import com.fasterxml.jackson.databind.ObjectMapper;

@ExtendWith(MockitoExtension.class)
class CndEncryptionServiceTest {

    @Mock
    private ServiceRequestRepository serviceRequestRepository;
    @Mock
    private CNDConfiguration config;

    private CndEncryptionService encryptionService;

    @BeforeEach
    void setUp() {
        encryptionService = new CndEncryptionService(serviceRequestRepository, config, new ObjectMapper());
    }

    @Test
    void encrypt_returnsCiphertext() {
        when(config.getEncHost()).thenReturn("http://egov-enc-service:8080/");
        when(config.getEncEncryptEndpoint()).thenReturn("egov-enc-service/crypto/v1/_encrypt");
        when(serviceRequestRepository.fetchResultList(any(), any()))
                .thenReturn(Collections.singletonList("enc-val"));

        String result = encryptionService.encrypt("9876543210", "pb.amritsar");
        assertEquals("enc-val", result);
    }

    @Test
    void encrypt_throwsOnUnexpectedResponse() {
        when(config.getEncHost()).thenReturn("http://egov-enc-service:8080/");
        when(config.getEncEncryptEndpoint()).thenReturn("egov-enc-service/crypto/v1/_encrypt");
        when(serviceRequestRepository.fetchResultList(any(), any())).thenReturn(null);

        assertThrows(CustomException.class,
                () -> encryptionService.encrypt("9876543210", "pb.amritsar"));
    }

    @Test
    void decryptBatch_returnsDecryptedValues() {
        when(config.getEncHost()).thenReturn("http://egov-enc-service:8080/");
        when(config.getEncDecryptEndpoint()).thenReturn("egov-enc-service/crypto/v1/_decrypt");
        when(serviceRequestRepository.fetchResultList(any(), any()))
                .thenReturn(Collections.singletonList("9876543210"));

        List<String> result = encryptionService.decryptBatch(
                Collections.singletonList("enc-val"), "pb.amritsar", new RequestInfo());
        assertEquals(Collections.singletonList("9876543210"), result);
    }
}
