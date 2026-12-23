package org.upyog.tp.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.egov.tracer.model.CustomException;
import org.junit.jupiter.api.Test;
import org.upyog.tp.config.TreePruningConfiguration;
import org.upyog.tp.repository.ServiceRequestRepository;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

class TpEncryptionServiceTest {

    @Test
    void encryptAndEncryptBatch_usesListResponseAndValidatesSize() {
        TreePruningConfiguration config = new TreePruningConfiguration();
        config.setEncHost("http://egov-enc");
        config.setEncEncryptEndpoint("/crypto/v1/_encrypt");
        config.setStateLevelTenantId("pg");

        AtomicReference<Class<?>> capturedResponseType = new AtomicReference<>();
        ServiceRequestRepository repo = new ServiceRequestRepository(new ObjectMapper(), null) {
            @Override
            @SuppressWarnings("unchecked")
            public <T> T fetchResult(StringBuilder uri, Object request, Class<T> responseType) {
                capturedResponseType.set(responseType);
                return (T) Collections.singletonList("cipher-1");
            }
        };
        TpEncryptionService service = new TpEncryptionService(config, repo);

        assertNull(service.encrypt(null));
        assertEquals("  ", service.encrypt("  "));
        assertEquals("cipher-1", service.encrypt("alice@example.com"));
        assertEquals(List.class, capturedResponseType.get());
    }

    @Test
    void decryptBatch_requestsListClassAndReturnsDecryptedValues() {
        TreePruningConfiguration config = new TreePruningConfiguration();
        config.setEncHost("http://egov-enc");
        config.setEncDecryptEndpoint("/crypto/v1/_decrypt");

        AtomicReference<Class<?>> capturedResponseType = new AtomicReference<>();
        ServiceRequestRepository repo = new ServiceRequestRepository(new ObjectMapper(), null) {
            @Override
            @SuppressWarnings("unchecked")
            public <T> T fetchResult(StringBuilder uri, Object request, Class<T> responseType) {
                capturedResponseType.set(responseType);
                return (T) Arrays.asList("alice@example.com", "9988776655");
            }
        };
        TpEncryptionService service = new TpEncryptionService(config, repo);

        List<String> decrypted = service.decryptBatch(Arrays.asList("enc-email", "enc-alt"));
        assertEquals(List.class, capturedResponseType.get());
        assertEquals(Arrays.asList("alice@example.com", "9988776655"), decrypted);
    }

    @Test
    void decryptBatch_mismatchedSize_throwsDecryptionError() {
        TreePruningConfiguration config = new TreePruningConfiguration();
        config.setEncHost("http://egov-enc");
        config.setEncDecryptEndpoint("/crypto/v1/_decrypt");

        ServiceRequestRepository repo = new ServiceRequestRepository(new ObjectMapper(), null) {
            @Override
            @SuppressWarnings("unchecked")
            public <T> T fetchResult(StringBuilder uri, Object request, Class<T> responseType) {
                return (T) Collections.singletonList("only-one");
            }
        };
        TpEncryptionService service = new TpEncryptionService(config, repo);

        CustomException ex = assertThrows(CustomException.class,
                () -> service.decryptBatch(Arrays.asList("c1", "c2")));
        assertEquals("DECRYPTION_ERROR", ex.getCode());
    }
}
