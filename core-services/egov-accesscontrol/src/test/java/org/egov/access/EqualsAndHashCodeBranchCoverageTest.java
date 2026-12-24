package org.egov.access;

import org.egov.access.domain.criteria.ActionSearchCriteria;
import org.egov.access.domain.criteria.RoleSearchCriteria;
import org.egov.access.domain.criteria.ValidateActionCriteria;
import org.egov.access.domain.model.Action;
import org.egov.access.domain.model.ActionContainer;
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

import java.util.Date;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Exercises Lombok-generated equals/hashCode branches for DTOs and domain types.
 */
public class EqualsAndHashCodeBranchCoverageTest {

    @Test
    public void actionEqualsAndHashCodeBranches() {
        Action full = fullAction();
        assertThat(full).isEqualTo(fullAction());
        assertThat(full.getName()).isNotNull();
        assertThat(full).isNotEqualTo(null);
        assertThat(full).isNotEqualTo("x");
        assertThat(full.hashCode()).isNotZero();

        Action sparse = Action.builder().name("n").build();
        assertThat(sparse).isNotEqualTo(full);
        assertThat(Action.builder().build()).isNotEqualTo(full);

        java.util.List<java.util.function.Consumer<Action>> mutators = java.util.Arrays.asList(
                a -> a.setId(null), a -> a.setName(null), a -> a.setUrl(null), a -> a.setDisplayName(null),
                a -> a.setOrderNumber(null), a -> a.setQueryParams(null), a -> a.setParentModule(null),
                a -> a.setServiceCode(null), a -> a.setTenantId(null), a -> a.setCreatedDate(null),
                a -> a.setCreatedBy(null), a -> a.setLastModifiedDate(null), a -> a.setLastModifiedBy(null),
                a -> a.setPath(null), a -> a.setNavigationURL(null), a -> a.setLeftIcon(null),
                a -> a.setRightIcon(null));
        for (java.util.function.Consumer<Action> mutator : mutators) {
            Action copy = fullAction();
            mutator.accept(copy);
            assertThat(full).isNotEqualTo(copy);
            assertThat(copy).isNotEqualTo(full);
        }
        Action disabled = fullAction();
        disabled.setEnabled(false);
        assertThat(full).isNotEqualTo(disabled);

        Action emptyBuilt = Action.builder().build();
        assertThat(emptyBuilt).isEqualTo(Action.builder().build());
        assertThat(full.getClass().isInstance(full)).isTrue();
        assertThat(full).isEqualTo(full);
    }

    @Test
    public void roleAndCriteriaEqualsBranches() {
        Role role = Role.builder().id(1L).name("n").code("c").description("d").build();
        assertThat(role).isEqualTo(Role.builder().id(1L).name("n").code("c").description("d").build());
        assertThat(role).isNotEqualTo(null);
        Role alt = Role.builder().id(2L).name("n").code("c").description("d").build();
        assertThat(role).isNotEqualTo(alt);

        ValidateActionCriteria criteria = ValidateActionCriteria.builder().tenantId("t").actionUrl("/u")
                .roleNames(List.of("R")).build();
        assertThat(criteria).isEqualTo(criteria);
        assertThat(criteria).isEqualTo(ValidateActionCriteria.builder().tenantId("t").actionUrl("/u")
                .roleNames(List.of("R")).build());
        assertThat(criteria).isNotEqualTo(
                ValidateActionCriteria.builder().tenantId("x").actionUrl("/u").roleNames(List.of("R")).build());

        ActionSearchCriteria asc = ActionSearchCriteria.builder().tenantId("t").roleCodes(List.of("A")).build();
        assertThat(asc).isEqualTo(asc);
        assertThat(asc).isNotEqualTo(ActionSearchCriteria.builder().tenantId("x").roleCodes(List.of("A")).build());

        RoleSearchCriteria rsc = RoleSearchCriteria.builder().tenantId("t").codes(List.of("C")).build();
        assertThat(rsc).isEqualTo(rsc);
        assertThat(rsc).isNotEqualTo(RoleSearchCriteria.builder().tenantId("x").codes(List.of("C")).build());
    }

    @Test
    public void webContractEqualsBranches() {
        RequestInfo requestInfo = new RequestInfo();
        ActionRequest actionRequest = new ActionRequest(requestInfo, List.of("R"), List.of(1L), "pb", true,
                List.of(fullAction()), "master", "nav", "l", "r");
        assertThat(actionRequest).isEqualTo(actionRequest);
        assertThat(actionRequest).isEqualTo(new ActionRequest(requestInfo, List.of("R"), List.of(1L), "pb", true,
                List.of(fullAction()), "master", "nav", "l", "r"));
        assertThat(actionRequest).isNotEqualTo(new ActionRequest(requestInfo, List.of("X"), List.of(1L), "pb", true,
                List.of(fullAction()), "master", "nav", "l", "r"));
        assertThat(actionRequest.hashCode()).isNotZero();

        RoleRequest roleRequest = new RoleRequest(requestInfo, List.of(Role.builder().code("c").name("n").build()));
        assertThat(roleRequest).isEqualTo(roleRequest);
        assertThat(roleRequest).isEqualTo(new RoleRequest(requestInfo, List.of(Role.builder().code("c").name("n").build())));
        assertThat(roleRequest).isNotEqualTo(new RoleRequest(requestInfo, List.of(Role.builder().code("x").name("n").build())));

        RoleActionsRequest roleActionsRequest = new RoleActionsRequest(requestInfo,
                Role.builder().code("CITIZEN").build(), "pb", List.of(fullAction()));
        assertThat(roleActionsRequest).isEqualTo(roleActionsRequest);
        assertThat(roleActionsRequest).isNotEqualTo(
                new RoleActionsRequest(requestInfo, Role.builder().code("EMP").build(), "pb", List.of(fullAction())));

        RoleContract roleContract = RoleContract.builder().name("n").code("c").description("d").build();
        assertThat(roleContract).isEqualTo(RoleContract.builder().name("n").code("c").description("d").build());
        assertThat(roleContract).isNotEqualTo(RoleContract.builder().name("x").code("c").description("d").build());

        ValidateActionContract vac = ValidateActionContract.builder().actionUrl("/u")
                .tenantRole(TenantRoleContract.builder().tenantId("pb").roles(List.of(
                        RoleContract.builder().name("N").code("c").build())).build()).build();
        ValidateActionRequest validateActionRequest = ValidateActionRequest.builder().requestInfo(requestInfo)
                .validateAction(vac).build();
        assertThat(validateActionRequest.toDomain().getTenantId()).isEqualTo("pb");
        assertThat(ValidateActionRequest.builder().requestInfo(requestInfo).validateAction(vac).build().toDomain()
                .getActionUrl()).isEqualTo("/u");
    }

    @Test
    public void authorizeAndActionContainerEqualsBranches() {
        org.egov.access.domain.model.authorize.Role authRole = new org.egov.access.domain.model.authorize.Role();
        authRole.setCode("C");
        authRole.setTenantId("pb");
        Set<org.egov.access.domain.model.authorize.Role> roles = new HashSet<>();
        roles.add(authRole);

        AuthorizationRequest authorizationRequest = new AuthorizationRequest(roles, "/uri", Set.of("pb"));
        assertThat(authorizationRequest).isEqualTo(new AuthorizationRequest(roles, "/uri", Set.of("pb")));
        assertThat(authorizationRequest).isNotEqualTo(new AuthorizationRequest(roles, "/other", Set.of("pb")));

        RequestInfo requestInfo = new RequestInfo();
        AuthorizationRequestWrapper wrapper = new AuthorizationRequestWrapper(requestInfo, authorizationRequest);
        assertThat(wrapper).isEqualTo(wrapper);
        assertThat(wrapper).isEqualTo(new AuthorizationRequestWrapper(requestInfo, authorizationRequest));
        assertThat(wrapper).isNotEqualTo(new AuthorizationRequestWrapper(requestInfo, null));

        org.egov.access.domain.model.authorize.Role byCode = new org.egov.access.domain.model.authorize.Role();
        byCode.setCode("A");
        byCode.setTenantId("pb");
        org.egov.access.domain.model.authorize.Role byCode2 = new org.egov.access.domain.model.authorize.Role();
        byCode2.setCode("B");
        byCode2.setTenantId("pb");
        assertThat(byCode).isEqualTo(byCode);
        assertThat(byCode).isNotEqualTo(byCode2);

        ActionContainer first = new ActionContainer();
        first.getUris().add("/a");
        ActionContainer second = new ActionContainer();
        second.getRegexUris().add("/a");
        assertThat(first).isEqualTo(first);
        assertThat(first).isNotEqualTo(second);
        second.getUris().add("/a");
        assertThat(first).isNotEqualTo(second);
        ActionContainer same = new ActionContainer();
        same.getUris().add("/a");
        assertThat(first).isEqualTo(same);
    }

    private static Action fullAction() {
        return Action.builder().id(1L).name("n").url("/u").displayName("d").orderNumber(1).queryParams("q")
                .parentModule("p").enabled(true).serviceCode("s").tenantId("t").createdDate(new Date())
                .createdBy(1L).lastModifiedDate(new Date()).lastModifiedBy(2L).path("path").navigationURL("nav")
                .leftIcon("l").rightIcon("r").build();
    }
}