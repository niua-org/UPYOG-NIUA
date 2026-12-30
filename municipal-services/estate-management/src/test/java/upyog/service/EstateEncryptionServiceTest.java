package upyog.service;

import org.egov.tracer.model.CustomException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import upyog.config.EstateConfiguration;
import upyog.config.ServiceConstants;
import upyog.repository.ServiceRequestRepository;

import java.util.Arrays;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

/**
 * Unit tests for {@link EstateEncryptionService} batch encryption and decryption behavior.
 */
@ExtendWith(MockitoExtension.class)
class EstateEncryptionServiceTest {

    @Mock
    private ServiceRequestRepository serviceRequestRepository;

    private EstateEncryptionService encryptionService;

    @BeforeEach
    void setUp() {
        EstateConfiguration config = new EstateConfiguration();
        config.setStateLevelTenantId("pg");
        config.setEncHost("http://localhost:8090");
        config.setEncEncryptEndpoint("/egov-enc-service/crypto/v1/_encrypt");
        config.setEncDecryptEndpoint("/egov-enc-service/crypto/v1/_decrypt");
        encryptionService = new EstateEncryptionService(config, serviceRequestRepository);
    }

    @Test
    void encrypt_returnsCiphertextFromListResponse() {
        when(serviceRequestRepository.fetchResult(any(StringBuilder.class), any(), eq(List.class)))
                .thenReturn(List.of("enc-email-1"));

        String encrypted = encryptionService.encrypt("user@example.com");

        assertThat(encrypted).isEqualTo("enc-email-1");
    }

    @Test
    void decryptBatch_returnsPlaintextsInOrder() {
        when(serviceRequestRepository.fetchResult(any(StringBuilder.class), eq(List.of("c1", "c2")), eq(List.class)))
                .thenReturn(Arrays.asList("p1", "p2"));

        List<String> decrypted = encryptionService.decryptBatch(List.of("c1", "c2"));

        assertThat(decrypted).containsExactly("p1", "p2");
    }

    @Test
    void decryptBatch_whenMismatchedResponseSize_throwsCustomException() {
        when(serviceRequestRepository.fetchResult(any(StringBuilder.class), any(), eq(List.class)))
                .thenReturn(List.of("only-one"));

        assertThatThrownBy(() -> encryptionService.decryptBatch(List.of("c1", "c2")))
                .isInstanceOf(CustomException.class)
                .hasFieldOrPropertyWithValue("code", ServiceConstants.DECRYPTION_ERROR);
    }
}
