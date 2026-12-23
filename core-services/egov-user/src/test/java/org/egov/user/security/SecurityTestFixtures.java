package org.egov.user.security;

import org.egov.user.domain.model.User;
import org.egov.user.domain.model.enums.UserType;
import org.egov.user.web.contract.auth.Role;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

public final class SecurityTestFixtures {

    private SecurityTestFixtures() {
    }

    public static User activeEmployee(String username, String tenantId) {
        return User.builder()
                .id(1L)
                .uuid("uuid-" + username)
                .username(username)
                .password("$2a$10$encoded")
                .active(true)
                .accountLocked(false)
                .type(UserType.EMPLOYEE)
                .tenantId(tenantId)
                .roles(Set.of(org.egov.user.domain.model.Role.builder()
                        .code("EMPLOYEE")
                        .name("Employee")
                        .tenantId(tenantId)
                        .build()))
                .build();
    }

    public static User activeCitizen(String mobile, String tenantId) {
        return User.builder()
                .id(2L)
                .uuid("uuid-citizen")
                .username(mobile)
                .mobileNumber(mobile)
                .active(true)
                .accountLocked(false)
                .type(UserType.CITIZEN)
                .tenantId(tenantId)
                .roles(Set.of(org.egov.user.domain.model.Role.builder()
                        .code("CITIZEN")
                        .name("Citizen")
                        .tenantId(tenantId)
                        .build()))
                .build();
    }

    public static Map<String, String> authDetails(String tenantId, String userType) {
        Map<String, String> details = new HashMap<>();
        details.put("tenantId", tenantId);
        details.put("userType", userType);
        return details;
    }

    public static org.egov.user.web.contract.auth.User contractUser(String username, String tenantId, String type) {
        return org.egov.user.web.contract.auth.User.builder()
                .id(1L)
                .uuid("uuid-1")
                .userName(username)
                .name("Test User")
                .mobileNumber("9876543210")
                .emailId("test@example.com")
                .locale("en_IN")
                .active(true)
                .type(type)
                .tenantId(tenantId)
                .roles(Set.of(authRole("CITIZEN", "Citizen", tenantId)))
                .build();
    }

    private static Role authRole(String code, String name, String tenantId) {
        Role role = new Role();
        role.setCode(code);
        role.setName(name);
        role.setTenantId(tenantId);
        return role;
    }

    public static LinkedHashMap<String, String> linkedDetails(String tenantId, String userType) {
        LinkedHashMap<String, String> details = new LinkedHashMap<>();
        details.put("tenantId", tenantId);
        details.put("userType", userType);
        return details;
    }
}