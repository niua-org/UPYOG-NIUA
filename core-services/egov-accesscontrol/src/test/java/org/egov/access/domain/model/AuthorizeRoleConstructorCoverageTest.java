package org.egov.access.domain.model;

import org.junit.Test;

import static org.assertj.core.api.Assertions.assertThat;

public class AuthorizeRoleConstructorCoverageTest {

    @Test
    public void allArgsConstructorPopulatesAuthorizeRole() {
        org.egov.access.domain.model.authorize.Role role = new org.egov.access.domain.model.authorize.Role(1L, "Name",
                "CODE", "pb");
        assertThat(role.getCode()).isEqualTo("CODE");
        assertThat(role.getTenantId()).isEqualTo("pb");
    }

    @Test
    public void domainRoleNoArgsConstructor() {
        assertThat(new Role()).isNotNull();
    }
}