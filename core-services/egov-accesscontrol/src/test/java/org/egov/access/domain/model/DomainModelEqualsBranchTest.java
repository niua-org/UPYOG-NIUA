package org.egov.access.domain.model;

import org.egov.access.domain.criteria.ActionSearchCriteria;
import org.egov.access.domain.criteria.RoleSearchCriteria;
import org.egov.access.domain.criteria.ValidateActionCriteria;
import org.junit.Test;

import java.util.Date;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

public class DomainModelEqualsBranchTest {

    @Test
    public void actionEqualsCoversFieldBranches() {
        Action base = fullAction();
        assertThat(base).isEqualTo(base);
        assertThat(base.equals(null)).isFalse();
        assertThat(base.equals("other")).isFalse();
        assertFieldDiff(base, a -> a.setId(99L));
        assertFieldDiff(base, a -> a.setName("x"));
        assertFieldDiff(base, a -> a.setUrl("/x"));
        assertFieldDiff(base, a -> a.setDisplayName("x"));
        assertFieldDiff(base, a -> a.setOrderNumber(9));
        assertFieldDiff(base, a -> a.setQueryParams("x"));
        assertFieldDiff(base, a -> a.setParentModule("x"));
        assertFieldDiff(base, a -> { a.setEnabled(false); });
        assertFieldDiff(base, a -> a.setServiceCode("x"));
        assertFieldDiff(base, a -> a.setTenantId("x"));
        assertFieldDiff(base, a -> a.setCreatedDate(new Date(0)));
        assertFieldDiff(base, a -> a.setCreatedBy(9L));
        assertFieldDiff(base, a -> a.setLastModifiedDate(new Date(0)));
        assertFieldDiff(base, a -> a.setLastModifiedBy(9L));
        assertFieldDiff(base, a -> a.setPath("x"));
        assertFieldDiff(base, a -> a.setNavigationURL("x"));
        assertFieldDiff(base, a -> a.setLeftIcon("x"));
        assertFieldDiff(base, a -> a.setRightIcon("x"));
    }

    @Test
    public void roleEqualsCoversFieldBranches() {
        Role base = fullRole();
        assertThat(base).isEqualTo(fullRole());
        assertThat(base.equals(null)).isFalse();
        assertThat(base.equals(Integer.valueOf(1))).isFalse();
        assertRoleFieldDiff(base, r -> r.setId(9L));
        assertRoleFieldDiff(base, r -> r.setName("x"));
        assertRoleFieldDiff(base, r -> r.setCode("x"));
        assertRoleFieldDiff(base, r -> r.setDescription("x"));
    }

    @Test
    public void actionContainerAndValidationBuilders() {
        ActionContainer container = new ActionContainer();
        container.getUris().add("/pgr");
        container.getRegexUris().add("/pgr/{id}");
        assertThat(container.getUris()).contains("/pgr");

        ActionValidation validation = ActionValidation.builder().allowed(true).build();
        assertThat(validation.isAllowed()).isTrue();
    }

    @Test
    public void criteriaBuildersPopulateFields() {
        assertThat(ActionSearchCriteria.builder().tenantId("t").roleCodes(List.of("R")).build().getTenantId())
                .isEqualTo("t");
        assertThat(RoleSearchCriteria.builder().tenantId("t").codes(List.of("C")).build().getCodes()).contains("C");
        assertThat(ValidateActionCriteria.builder().tenantId("t").actionUrl("/u").roleNames(List.of("R")).build()
                .getActionUrl()).isEqualTo("/u");
    }

    @Test
    public void authorizeModelsExposeGettersAndSetters() {
        org.egov.access.domain.model.authorize.Role role = new org.egov.access.domain.model.authorize.Role();
        role.setCode("CITIZEN");
        role.setTenantId("pb");
        org.egov.access.domain.model.authorize.AuthorizationRequest auth =
                new org.egov.access.domain.model.authorize.AuthorizationRequest();
        auth.setRoles(java.util.Set.of(role));
        auth.setTenantIds(java.util.Set.of("pb"));
        auth.setUri("/x");
        org.egov.access.domain.model.authorize.AuthorizationRequestWrapper wrapper =
                new org.egov.access.domain.model.authorize.AuthorizationRequestWrapper();
        wrapper.setAuthorizationRequest(auth);
        assertThat(wrapper.getAuthorizationRequest().getUri()).isEqualTo("/x");
    }

    @Test
    public void roleActionModelMutators() {
        RoleAction roleAction = new RoleAction();
        roleAction.setRoleCode("CITIZEN");
        roleAction.setActionId(1L);
        roleAction.setTenantId("pb");
        roleAction.setAction(fullAction());
        assertThat(roleAction.getAction().getName()).isEqualTo("n");
    }

    private static Action fullAction() {
        return Action.builder().id(1L).name("n").url("/u").displayName("d").orderNumber(1).queryParams("q")
                .parentModule("p").enabled(true).serviceCode("s").tenantId("t").createdDate(new Date())
                .createdBy(1L).lastModifiedDate(new Date()).lastModifiedBy(2L).path("path").navigationURL("nav")
                .leftIcon("l").rightIcon("r").build();
    }

    private static Role fullRole() {
        return Role.builder().id(1L).name("n").code("c").description("d").build();
    }

    private static void assertFieldDiff(Action base, java.util.function.Consumer<Action> mutator) {
        Action copy = fullAction();
        mutator.accept(copy);
        assertThat(base.equals(copy)).isFalse();
    }

    private static void assertRoleFieldDiff(Role base, java.util.function.Consumer<Role> mutator) {
        Role copy = fullRole();
        mutator.accept(copy);
        assertThat(base.equals(copy)).isFalse();
    }
}