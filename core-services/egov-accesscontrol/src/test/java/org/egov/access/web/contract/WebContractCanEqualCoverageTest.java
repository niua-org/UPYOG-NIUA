package org.egov.access.web.contract;

import org.egov.access.domain.model.Action;
import org.egov.access.domain.model.Role;
import org.egov.access.domain.model.authorize.AuthorizationRequest;
import org.egov.access.domain.model.authorize.AuthorizationRequestWrapper;
import org.egov.access.web.contract.action.ActionRequest;
import org.egov.access.web.contract.action.RoleActionsRequest;
import org.egov.access.web.contract.role.RoleContract;
import org.egov.access.web.contract.role.RoleRequest;
import org.egov.access.web.contract.validateaction.TenantRoleContract;
import org.egov.access.web.contract.validateaction.ValidateActionContract;
import org.egov.access.web.contract.validateaction.ValidateActionRequest;
import org.egov.common.contract.request.RequestInfo;
import org.junit.Test;

import java.util.Collections;
import java.util.Date;
import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

public class WebContractCanEqualCoverageTest {

    private static final Date FIXED = new Date(0);

    @Test
    public void dataClassesRejectSubclassEquality() {
        ActionRequest actionRequest = new ActionRequest(new RequestInfo(), List.of("R"), List.of(1L), "pb", true,
                List.of(action()), "master", "nav", "l", "r");
        assertThat(actionRequest).isEqualTo(actionRequest);
        assertThat(actionRequest).isNotEqualTo(new CannotEqualActionRequest());

        RoleActionsRequest roleActionsRequest = new RoleActionsRequest(new RequestInfo(),
                Role.builder().code("C").build(), "pb", List.of(action()));
        assertThat(roleActionsRequest).isNotEqualTo(new CannotEqualRoleActionsRequest());

        RoleRequest roleRequest = new RoleRequest(new RequestInfo(), List.of(Role.builder().code("C").name("n").build()));
        assertThat(roleRequest).isNotEqualTo(new CannotEqualRoleRequest());

        AuthorizationRequest auth = new AuthorizationRequest(Set.of(authRole()), "/u", Set.of("pb"));
        assertThat(auth).isEqualTo(auth);
        assertThat(auth).isNotEqualTo(new CannotEqualAuthorizationRequest());

        AuthorizationRequestWrapper wrapper = new AuthorizationRequestWrapper(new RequestInfo(), auth);
        assertThat(wrapper).isEqualTo(wrapper);
        assertThat(wrapper).isNotEqualTo(new CannotEqualAuthorizationRequestWrapper());

        assertThat(Role.builder().code("C").name("n").build()).isNotEqualTo(new CannotEqualDomainRole());
        RoleContract roleContract = RoleContract.builder().name("n").code("c").description("d").build();
        assertThat(roleContract).isNotEqualTo(new CannotEqualRoleContract());
        assertThat(action()).isNotEqualTo(new CannotEqualAction());

        TenantRoleContract tenantRole = TenantRoleContract.builder().tenantId("pb").roles(List.of(
                RoleContract.builder().name("n").code("c").build())).build();
        assertThat(ValidateActionContract.builder().actionUrl("/u").tenantRole(tenantRole).build())
                .isNotNull();
        assertThat(ValidateActionRequest.builder().requestInfo(new RequestInfo())
                .validateAction(ValidateActionContract.builder().actionUrl("/u").tenantRole(tenantRole).build()).build())
                .isNotNull();
    }

    private static Action action() {
        return Action.builder().id(1L).name("n").url("/u").displayName("d").orderNumber(1).enabled(true)
                .createdDate(FIXED).lastModifiedDate(FIXED).build();
    }

    private static org.egov.access.domain.model.authorize.Role authRole() {
        org.egov.access.domain.model.authorize.Role role = new org.egov.access.domain.model.authorize.Role();
        role.setCode("C");
        role.setTenantId("pb");
        return role;
    }

    static final class CannotEqualActionRequest extends ActionRequest {
        @Override
        protected boolean canEqual(Object other) {
            return false;
        }
    }

    static final class CannotEqualRoleActionsRequest extends RoleActionsRequest {
        @Override
        protected boolean canEqual(Object other) {
            return false;
        }
    }

    static final class CannotEqualRoleRequest extends RoleRequest {
        @Override
        protected boolean canEqual(Object other) {
            return false;
        }
    }

    static final class CannotEqualAuthorizationRequestWrapper extends AuthorizationRequestWrapper {
        @Override
        protected boolean canEqual(Object other) {
            return false;
        }
    }

    static final class CannotEqualDomainRole extends Role {
        @Override
        protected boolean canEqual(Object other) {
            return false;
        }
    }

    static final class CannotEqualAction extends Action {
        @Override
        protected boolean canEqual(Object other) {
            return false;
        }
    }

    static final class CannotEqualAuthorizationRequest extends AuthorizationRequest {
        @Override
        protected boolean canEqual(Object other) {
            return false;
        }
    }

    static final class CannotEqualRoleContract extends RoleContract {
        @Override
        protected boolean canEqual(Object other) {
            return false;
        }
    }
}