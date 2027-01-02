package org.egov.user.domain.service.address;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.egov.common.contract.request.RequestInfo;
import org.egov.tracer.model.CustomException;
import org.egov.user.config.UserConfiguration;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.web.client.RestTemplate;

import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class AddressMasterDataServiceTest {

    private RestTemplate restTemplate;
    private ObjectMapper objectMapper;
    private UserConfiguration userConfiguration;
    private AddressMasterDataServiceImpl addressMasterDataService;

    @BeforeEach
    void setup() {
        restTemplate = mock(RestTemplate.class);
        objectMapper = new ObjectMapper();
        userConfiguration = UserConfiguration.builder()
                .mdmsAddressTypeEnabled(false)
                .allowedAddressTypes("PERMANENT,CORRESPONDENCE,OTHER,OFFICE")
                .addressTypeCacheTtlMillis(86400000L) // 24 hours
                .addressTypeCacheCron("0 0 0 * * *")
                .stateLevelTenantId("pg")
                .build();

        addressMasterDataService = new AddressMasterDataServiceImpl(restTemplate, objectMapper, userConfiguration);
    }

    @Test
    @DisplayName("Should load allowed address types from UserConfiguration when MDMS is disabled")
    void testGetAllowedAddressTypes_Fallback() {
        Set<String> types = addressMasterDataService.getAllowedAddressTypes(new RequestInfo(), "pg.citya");
        assertNotNull(types);
        assertTrue(types.contains("PERMANENT"));
        assertTrue(types.contains("CORRESPONDENCE"));
        assertTrue(types.contains("OTHER"));
        assertTrue(types.contains("OFFICE"));
    }

    @Test
    @DisplayName("Should cache allowed address types and return cached instance on subsequent calls")
    void testAddressTypeCaching() {
        // Initial fetch populates cache
        Set<String> initialTypes = addressMasterDataService.getAllowedAddressTypes(new RequestInfo(), "pg.citya");
        assertNotNull(initialTypes);

        // Verify cache snapshot contains tenant 'pg'
        Map<String, Set<String>> cached = addressMasterDataService.getCachedAddressTypes();
        assertTrue(cached.containsKey("pg"));
        assertEquals(initialTypes, cached.get("pg"));

        // Subsequent call returns cached types
        Set<String> cachedTypes = addressMasterDataService.getAllowedAddressTypes(new RequestInfo(), "pg.citya");
        assertSame(initialTypes, cachedTypes);
    }

    @Test
    @DisplayName("Should manually clear and refresh cache on demand")
    void testClearAndRefreshCache() {
        // Populate cache
        addressMasterDataService.getAllowedAddressTypes(new RequestInfo(), "pg.citya");
        assertFalse(addressMasterDataService.getCachedAddressTypes().isEmpty());

        // Clear cache
        addressMasterDataService.clearCache();
        assertTrue(addressMasterDataService.getCachedAddressTypes().isEmpty());

        // Manually refresh cache for tenant
        Set<String> refreshed = addressMasterDataService.refreshCache(new RequestInfo(), "pg.citya");
        assertNotNull(refreshed);
        assertTrue(addressMasterDataService.getCachedAddressTypes().containsKey("pg"));

        // Scheduled eviction clears entries
        addressMasterDataService.scheduledDailyCacheEviction();
        assertTrue(addressMasterDataService.getCachedAddressTypes().isEmpty());
    }

    @Test
    @DisplayName("Should successfully validate valid configured address types")
    void testValidateAddressType_Valid() {
        assertDoesNotThrow(() ->
                addressMasterDataService.validateAddressType(new RequestInfo(), "pg.citya", "PERMANENT")
        );
        assertDoesNotThrow(() ->
                addressMasterDataService.validateAddressType(new RequestInfo(), "pg.citya", "correspondence")
        );
        assertDoesNotThrow(() ->
                addressMasterDataService.validateAddressType(new RequestInfo(), "pg.citya", "CORRESPONDANCE") // Alias
        );
        assertDoesNotThrow(() ->
                addressMasterDataService.validateAddressType(new RequestInfo(), "pg.citya", "OFFICE")
        );
    }

    @Test
    @DisplayName("Should throw CustomException when address type is invalid")
    void testValidateAddressType_Invalid() {
        RequestInfo requestInfo = new RequestInfo();
        CustomException ex = assertThrows(CustomException.class, () ->
                addressMasterDataService.validateAddressType(requestInfo, "pg.citya", "INVALID_TYPE")
        );
        assertEquals("INVALID_ADDRESS_TYPE", ex.getCode());
    }

    @Test
    @DisplayName("Should throw CustomException when address type is null or blank")
    void testValidateAddressType_NullOrBlank() {
        RequestInfo requestInfo = new RequestInfo();
        CustomException ex = assertThrows(CustomException.class, () ->
                addressMasterDataService.validateAddressType(requestInfo, "pg.citya", "")
        );
        assertEquals("MANDATORY_FIELD_MISSING", ex.getCode());
    }

    @Test
    @DisplayName("Should throw CustomException when tenantId is blank and stateLevelTenantId is null")
    void testGetAllowedAddressTypes_NullTenantAndNullConfig_ThrowsException() {
        UserConfiguration emptyConfig = UserConfiguration.builder()
                .mdmsAddressTypeEnabled(false)
                .allowedAddressTypes("PERMANENT,CORRESPONDENCE")
                .stateLevelTenantId(null)
                .build();
        AddressMasterDataServiceImpl serviceWithNullConfig = new AddressMasterDataServiceImpl(restTemplate, objectMapper, emptyConfig);

        RequestInfo requestInfo = new RequestInfo();
        CustomException ex = assertThrows(CustomException.class, () ->
                serviceWithNullConfig.getAllowedAddressTypes(requestInfo, null)
        );
        assertEquals("TENANT_ID_REQUIRED", ex.getCode());
        assertTrue(ex.getMessage().contains("state-level tenant ID is not configured"));
    }
}
