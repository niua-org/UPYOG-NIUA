package org.upyog.family.domain.service.asset;

import org.egov.common.contract.request.RequestInfo;
import org.egov.common.contract.request.Role;
import org.egov.common.contract.request.User;
import org.egov.tracer.model.CustomException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.upyog.family.config.FamilyConfiguration;
import org.upyog.family.persistence.repository.FamilyRepository;
import org.upyog.family.persistence.repository.UserClient;
import org.upyog.family.util.AssetConstants;

import java.util.Collections;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Unit tests verifying role-based and tenant-scoped access enforcement in {@link AssetAuthorizationService}.
 */
@ExtendWith(MockitoExtension.class)
class AssetAuthorizationServiceTest {

    @Mock
    private UserClient userClient;

    @Mock
    private FamilyRepository familyRepository;

    private AssetAuthorizationService authService;

    @BeforeEach
    void setUp() {
        FamilyConfiguration config = FamilyConfiguration.builder()
                .stateLevelTenantId("pg")
                .assetPrivilegedRoles("FAMILY_APPROVER,SUPERUSER,ADMIN")
                .build();
        authService = new AssetAuthorizationService(userClient, familyRepository, config);
    }

    @Test
    @DisplayName("EMPLOYEE user without configured asset privileged role is denied cross-user access")
    void validateAssetAccess_EmployeeWithoutPrivilegedRole_Denied() {
        RequestInfo empWithoutRole = RequestInfo.builder()
                .userInfo(User.builder()
                        .uuid("emp-1")
                        .type("EMPLOYEE")
                        .tenantId("pg.citya")
                        .roles(Collections.singletonList(Role.builder().code("GRO").build()))
                        .build())
                .build();

        assertFalse(authService.isPrivilegedCaller(empWithoutRole));
        CustomException ex = assertThrows(CustomException.class, () ->
                authService.validateAssetAccess("emp-1", "citizen-1", "pg.citya", empWithoutRole));
        assertEquals(AssetConstants.ERROR_UNAUTHORIZED_ACCESS, ex.getCode());
    }

    @Test
    @DisplayName("Privileged employee from different ULB tenant is denied cross-tenant access")
    void validateAssetAccess_PrivilegedEmployeeCrossTenant_Denied() {
        RequestInfo crossTenantEmp = RequestInfo.builder()
                .userInfo(User.builder()
                        .uuid("emp-admin")
                        .type("EMPLOYEE")
                        .tenantId("pg.cityb")
                        .roles(Collections.singletonList(Role.builder().code("ADMIN").build()))
                        .build())
                .build();

        assertTrue(authService.isPrivilegedCaller(crossTenantEmp));
        CustomException ex = assertThrows(CustomException.class, () ->
                authService.validateAssetAccess("emp-admin", "citizen-1", "pg.citya", crossTenantEmp));
        assertEquals(AssetConstants.ERROR_UNAUTHORIZED_ACCESS, ex.getCode());
    }

    @Test
    @DisplayName("Privileged employee in matching tenant or state tenant is allowed")
    void validateAssetAccess_PrivilegedEmployeeSameOrStateTenant_Allowed() {
        RequestInfo sameTenantEmp = RequestInfo.builder()
                .userInfo(User.builder()
                        .uuid("emp-admin")
                        .type("EMPLOYEE")
                        .tenantId("pg.citya")
                        .roles(Collections.singletonList(Role.builder().code("ADMIN").build()))
                        .build())
                .build();
        RequestInfo stateTenantEmp = RequestInfo.builder()
                .userInfo(User.builder()
                        .uuid("state-admin")
                        .type("EMPLOYEE")
                        .tenantId("pg")
                        .roles(Collections.singletonList(Role.builder().code("SUPERUSER").build()))
                        .build())
                .build();

        assertDoesNotThrow(() -> authService.validateAssetAccess("emp-admin", "citizen-1", "pg.citya", sameTenantEmp));
        assertDoesNotThrow(() -> authService.validateAssetAccess("state-admin", "citizen-1", "pg.citya", stateTenantEmp));
    }
}
