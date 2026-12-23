package org.egov.user.config;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.swagger.v3.oas.models.OpenAPI;
import org.junit.jupiter.api.Test;

import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ConfigBeansTest {

    @Test
    void jacksonConfig_primaryMapperNonNull() {
        ObjectMapper objectMapper = new JacksonConfig().objectMapper();

        assertEquals(JsonInclude.Include.NON_NULL,
                objectMapper.getSerializationConfig().getDefaultPropertyInclusion().getValueInclusion());
    }

    @Test
    void swaggerConfiguration_exposesMetadata() {
        OpenAPI openAPI = new SwaggerConfiguration().customOpenAPI();

        assertEquals("eGov User Service API", openAPI.getInfo().getTitle());
        assertEquals("/user", openAPI.getServers().get(0).getUrl());
    }

    @Test
    void userConfiguration_parsesAssetPrivilegedRoles() {
        UserConfiguration userConfiguration = new UserConfiguration();
        userConfiguration.setAssetPrivilegedRoles(" admin, CITIZEN , ");
        Set<String> roles = userConfiguration.getAssetPrivilegedRoles();
        assertEquals(Set.of("ADMIN", "CITIZEN"), roles);

        userConfiguration.setAssetPrivilegedRoles("   ");
        assertTrue(userConfiguration.getAssetPrivilegedRoles().isEmpty());
    }

    @Test
    void userConfiguration_aadhaarMockAlias() {
        UserConfiguration userConfiguration = new UserConfiguration();
        userConfiguration.setAadhaarMockEnabled(true);
        assertTrue(userConfiguration.getAadhaarGatewayMockEnabled());
    }

    @Test
    void userServiceConstants_loaded() {
        assertNotNull(UserServiceConstants.PATTERN_MOBILE);
        assertEquals("egov-user-client", UserServiceConstants.USER_CLIENT_ID);
    }
}