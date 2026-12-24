package org.egov.access.domain.model;

import org.junit.Test;

import static org.assertj.core.api.Assertions.assertThat;

public class AuthorizeRoleConstructorCoverageTest {

    @Test
    public void allArgsConstructorPopulatesAuthorizeRole() {
        org.egov.access.domain.model.authorize.Role role = new org.egov.access.domain.model.authorize.Role(1L, "Name",
                "CODE", "pb");
        assertThat(role).returns("CODE", org.egov.access.domain.model.authorize.Role::getCode)
                .returns("pb", org.egov.access.domain.model.authorize.Role::getTenantId);
    }

    @Test
    public void domainRoleNoArgsConstructor() {
        assertThat(new Role()).isNotNull();
    }
}