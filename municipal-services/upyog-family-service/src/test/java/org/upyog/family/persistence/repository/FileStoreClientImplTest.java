package org.upyog.family.persistence.repository;

import org.egov.tracer.model.CustomException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.upyog.family.config.FamilyConfiguration;
import org.upyog.family.util.FamilyConstants;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class FileStoreClientImplTest {

    @Mock
    private ServiceRequestRepository serviceRequestRepository;

    private FamilyConfiguration configuration;
    private FileStoreClientImpl client;

    @BeforeEach
    void setUp() {
        configuration = FamilyConfiguration.builder()
                .fileStoreHost("http://filestore")
                .fileStoreUrlPath("/filestore/v1/files/url")
                .build();
        client = new FileStoreClientImpl(serviceRequestRepository, configuration);
    }

    @Test
    @DisplayName("validateFileExists returns false for blank id")
    void validateFileExists_Blank() {
        assertFalse(client.validateFileExists("pg.citya", "  "));
    }

    @Test
    @DisplayName("validateFileExists throws when filestore host missing")
    void validateFileExists_MissingHost() {
        FileStoreClientImpl noHost = new FileStoreClientImpl(serviceRequestRepository, new FamilyConfiguration());
        assertThrows(CustomException.class, () -> noHost.validateFileExists("pg.citya", "fs-1"));
    }

    @Test
    @DisplayName("validateFileExists returns true when URL resolved")
    void validateFileExists_Found() {
        when(serviceRequestRepository.getResult(anyString(), eq(Map.class)))
                .thenReturn(Map.of("fs-99", "http://cdn/doc.pdf"));
        assertTrue(client.validateFileExists("pg.citya", "fs-99"));
    }

    @Test
    @DisplayName("validateFileExists wraps unexpected failures")
    void validateFileExists_WrappedFailure() {
        when(serviceRequestRepository.getResult(anyString(), eq(Map.class)))
                .thenThrow(new RuntimeException("network"));
        CustomException ex = assertThrows(CustomException.class,
                () -> client.validateFileExists("pg.citya", "fs-err"));
        assertEquals(FamilyConstants.ERROR_FILESTORE_NOT_FOUND, ex.getCode());
    }
}