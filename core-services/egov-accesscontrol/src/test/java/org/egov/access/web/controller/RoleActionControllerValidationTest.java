package org.egov.access.web.controller;

import org.egov.access.domain.model.Role;
import org.egov.access.web.contract.action.RoleActionsRequest;
import org.junit.Test;

import static org.assertj.core.api.Assertions.assertThat;

public class RoleActionControllerValidationTest {

    @Test
    public void hasRoleCodeDetectsMissingValues() {
        RoleActionsRequest request = new RoleActionsRequest();
        assertThat(RoleActionController.hasRoleCode(request)).isFalse();

        request.setRole(Role.builder().build());
        assertThat(RoleActionController.hasRoleCode(request)).isFalse();

        request.setRole(Role.builder().code("").build());
        assertThat(RoleActionController.hasRoleCode(request)).isFalse();

        request.setRole(Role.builder().code("CITIZEN").build());
        assertThat(RoleActionController.hasRoleCode(request)).isTrue();
    }
}