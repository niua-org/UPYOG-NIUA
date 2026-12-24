package org.egov.access;

import org.egov.access.domain.criteria.ActionSearchCriteria;
import org.egov.access.domain.criteria.RoleSearchCriteria;
import org.egov.access.domain.criteria.ValidateActionCriteria;
import org.egov.access.domain.model.Action;
import org.egov.access.domain.model.ActionContainer;
import org.egov.access.domain.model.Role;
import org.egov.access.domain.model.authorize.AuthorizationRequest;
import org.egov.access.domain.model.authorize.AuthorizationRequestWrapper;
import org.egov.access.testsupport.EqualsBranchCoverageHelper;
import org.egov.access.web.contract.action.ActionRequest;
import org.egov.access.web.contract.action.ActionService;
import org.egov.access.web.contract.action.RoleActionsRequest;
import org.egov.access.web.contract.role.RoleContract;
import org.egov.access.web.contract.role.RoleRequest;
import org.egov.access.web.contract.validateaction.ActionValidationContract;
import org.egov.access.web.contract.validateaction.TenantRoleContract;
import org.egov.access.web.contract.validateaction.ValidateActionContract;
import org.egov.access.web.contract.validateaction.ValidateActionRequest;
import org.egov.access.web.contract.validateaction.ValidateActionResponse;
import org.egov.common.contract.request.RequestInfo;
import org.egov.common.contract.response.ResponseInfo;
import org.junit.Test;

import java.util.Date;
import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.egov.access.testsupport.EqualsBranchCoverageHelper.coverEqualsForFields;
import static org.egov.access.testsupport.EqualsBranchCoverageHelper.coverFieldDifference;

public class ExhaustiveEqualsBranchCoverageTest {

    private static final RequestInfo REQUEST_INFO = new RequestInfo();
    private static final Date FIXED_DATE = new Date(0);

    @Test
    public void actionRequestEqualsAllBranches() {
        coverEqualsForFields(ExhaustiveEqualsBranchCoverageTest::fullActionRequest, List.of(
                field(ActionRequest.class, "requestInfo", r -> r.setRequestInfo(null), r -> {
                    RequestInfo other = new RequestInfo();
                    other.setApiId("other");
                    r.setRequestInfo(other);
                }),
                field(ActionRequest.class, "roleCodes", r -> r.setRoleCodes(null), r -> r.setRoleCodes(List.of("X"))),
                field(ActionRequest.class, "featureIds", r -> r.setFeatureIds(null), r -> r.setFeatureIds(List.of(9L))),
                field(ActionRequest.class, "tenantId", r -> r.setTenantId(null), r -> r.setTenantId("xx")),
                field(ActionRequest.class, "enabled", r -> r.setEnabled(null), r -> r.setEnabled(false)),
                field(ActionRequest.class, "actions", r -> r.setActions(null), r -> r.setActions(List.of(Action.builder().name("x").build()))),
                field(ActionRequest.class, "actionMaster", r -> r.setActionMaster(null), r -> r.setActionMaster("other")),
                field(ActionRequest.class, "navigationURL", r -> r.setNavigationURL(null), r -> r.setNavigationURL("/x")),
                field(ActionRequest.class, "leftIcon", r -> r.setLeftIcon(null), r -> r.setLeftIcon("x")),
                field(ActionRequest.class, "rightIcon", r -> r.setRightIcon(null), r -> r.setRightIcon("x"))));
        assertThat(fullActionRequest()).isNotNull();
    }

    @Test
    public void roleEqualsAllBranches() {
        coverFieldDifference(ExhaustiveEqualsBranchCoverageTest::fullRole,
                r -> r.setCreatedDate(new java.util.Date(1)));

        coverEqualsForFields(ExhaustiveEqualsBranchCoverageTest::fullRole, List.of(
                field(Role.class, "id", r -> r.setId(null), r -> r.setId(99L)),
                field(Role.class, "name", r -> r.setName(null), r -> r.setName("x")),
                field(Role.class, "description", r -> r.setDescription(null), r -> r.setDescription("x")),
                field(Role.class, "code", r -> r.setCode(null), r -> r.setCode("x")),
                field(Role.class, "createdDate", r -> r.setCreatedDate(null), r -> r.setCreatedDate(new Date(0))),
                field(Role.class, "createdBy", r -> r.setCreatedBy(null), r -> r.setCreatedBy(9L)),
                field(Role.class, "lastModifiedDate", r -> r.setLastModifiedDate(null), r -> r.setLastModifiedDate(new Date(0))),
                field(Role.class, "lastModifiedBy", r -> r.setLastModifiedBy(null), r -> r.setLastModifiedBy(9L))));
        assertThat(fullRole()).isNotNull();
    }

    @Test
    public void actionEqualsAllBranches() {
        coverEqualsForFields(ExhaustiveEqualsBranchCoverageTest::fullAction, List.of(
                field(Action.class, "id", a -> a.setId(null), a -> a.setId(9L)),
                field(Action.class, "name", a -> a.setName(null), a -> a.setName("x")),
                field(Action.class, "url", a -> a.setUrl(null), a -> a.setUrl("/x")),
                field(Action.class, "displayName", a -> a.setDisplayName(null), a -> a.setDisplayName("x")),
                field(Action.class, "orderNumber", a -> a.setOrderNumber(null), a -> a.setOrderNumber(9)),
                field(Action.class, "queryParams", a -> a.setQueryParams(null), a -> a.setQueryParams("x")),
                field(Action.class, "parentModule", a -> a.setParentModule(null), a -> a.setParentModule("x")),
                field(Action.class, "serviceCode", a -> a.setServiceCode(null), a -> a.setServiceCode("x")),
                field(Action.class, "tenantId", a -> a.setTenantId(null), a -> a.setTenantId("x")),
                field(Action.class, "createdDate", a -> a.setCreatedDate(null), a -> a.setCreatedDate(new Date(1))),
                field(Action.class, "createdBy", a -> a.setCreatedBy(null), a -> a.setCreatedBy(9L)),
                field(Action.class, "lastModifiedDate", a -> a.setLastModifiedDate(null), a -> a.setLastModifiedDate(new Date(1))),
                field(Action.class, "lastModifiedBy", a -> a.setLastModifiedBy(null), a -> a.setLastModifiedBy(9L)),
                field(Action.class, "path", a -> a.setPath(null), a -> a.setPath("x")),
                field(Action.class, "navigationURL", a -> a.setNavigationURL(null), a -> a.setNavigationURL("x")),
                field(Action.class, "leftIcon", a -> a.setLeftIcon(null), a -> a.setLeftIcon("x")),
                field(Action.class, "rightIcon", a -> a.setRightIcon(null), a -> a.setRightIcon("x"))));
        coverFieldDifference(ExhaustiveEqualsBranchCoverageTest::fullAction, a -> a.setEnabled(false));
        assertThat(fullAction()).isNotNull();
    }

    @Test
    public void roleActionsRequestEqualsAllBranches() {
        coverEqualsForFields(ExhaustiveEqualsBranchCoverageTest::fullRoleActionsRequest, List.of(
                field(RoleActionsRequest.class, "requestInfo", r -> r.setRequestInfo(null), r -> {
                    RequestInfo other = new RequestInfo();
                    other.setApiId("other");
                    r.setRequestInfo(other);
                }),
                field(RoleActionsRequest.class, "role", r -> r.setRole(null), r -> r.setRole(Role.builder().code("X").build())),
                field(RoleActionsRequest.class, "tenantId", r -> r.setTenantId(null), r -> r.setTenantId("xx")),
                field(RoleActionsRequest.class, "actions", r -> r.setActions(null),
                        r -> r.setActions(List.of(Action.builder().name("x").build())))));
        assertThat(fullRoleActionsRequest()).isNotNull();
    }

    @Test
    public void roleRequestAndContractEqualsBranches() {
        coverEqualsForFields(ExhaustiveEqualsBranchCoverageTest::fullRoleRequest, List.of(
                field(RoleRequest.class, "requestInfo", r -> r.setRequestInfo(null), r -> {
                    RequestInfo other = new RequestInfo();
                    other.setApiId("other");
                    r.setRequestInfo(other);
                }),
                field(RoleRequest.class, "roles", r -> r.setRoles(null), r -> r.setRoles(List.of(Role.builder().code("X").build())))));

        coverEqualsForFields(ExhaustiveEqualsBranchCoverageTest::fullRoleContract, List.of(
                field(RoleContract.class, "name", r -> r.setName(null), r -> r.setName("x")),
                field(RoleContract.class, "code", r -> r.setCode(null), r -> r.setCode("x")),
                field(RoleContract.class, "description", r -> r.setDescription(null), r -> r.setDescription("x"))));
        assertThat(fullRoleRequest()).isNotNull();
    }

    @Test
    public void criteriaAndAuthorizeEqualsBranches() {
        assertCriteriaEqualsBranches();

        coverEqualsForFields(ExhaustiveEqualsBranchCoverageTest::fullAuthorizationRequest, List.of(
                field(AuthorizationRequest.class, "roles", r -> r.setRoles(null), r -> r.setRoles(Set.of(authRole("Y")))),
                field(AuthorizationRequest.class, "uri", r -> r.setUri(null), r -> r.setUri("/y")),
                field(AuthorizationRequest.class, "tenantIds", r -> r.setTenantIds(null), r -> r.setTenantIds(Set.of("xx")))));

        coverFieldDifference(() -> authRole("A"), r -> r.setCode("B"));
        coverFieldDifference(() -> authRole("A"), r -> r.setTenantId("xx"));
        org.egov.access.domain.model.authorize.Role same = authRole("A");
        assertThat(same.getCode()).isNotNull();
        assertThat(authRole("A")).isNotEqualTo(new CannotEqualAuthorizeRole());

        coverEqualsForFields(() -> authRole("A"), List.of(
                field(org.egov.access.domain.model.authorize.Role.class, "code", r -> r.setCode(null),
                        r -> r.setCode("Z")),
                field(org.egov.access.domain.model.authorize.Role.class, "tenantId", r -> r.setTenantId(null),
                        r -> r.setTenantId("xx"))));
        org.egov.access.domain.model.authorize.Role bothNullTenant = authRole("A");
        bothNullTenant.setTenantId(null);
        org.egov.access.domain.model.authorize.Role otherNullTenant = authRole("A");
        otherNullTenant.setTenantId(null);
        assertThat(bothNullTenant).isEqualTo(otherNullTenant);
        assertThat(bothNullTenant).isNotEqualTo(authRole("A"));
        org.egov.access.domain.model.authorize.Role bothNullCode = new org.egov.access.domain.model.authorize.Role();
        bothNullCode.setTenantId("pb");
        org.egov.access.domain.model.authorize.Role otherNullCode = new org.egov.access.domain.model.authorize.Role();
        otherNullCode.setTenantId("pb");
        assertThat(bothNullCode).isEqualTo(otherNullCode);
        assertThat(bothNullCode.hashCode()).isEqualTo(otherNullCode.hashCode());

        coverEqualsForFields(ExhaustiveEqualsBranchCoverageTest::fullAuthorizationWrapper, List.of(
                field(AuthorizationRequestWrapper.class, "requestInfo", w -> w.setRequestInfo(null), w -> {
                    RequestInfo other = new RequestInfo();
                    other.setApiId("x");
                    w.setRequestInfo(other);
                }),
                field(AuthorizationRequestWrapper.class, "authorizationRequest", w -> w.setAuthorizationRequest(null),
                        w -> {
                            AuthorizationRequest other = fullAuthorizationRequest();
                            other.setUri("/other");
                            w.setAuthorizationRequest(other);
                        })));
        assertThat(fullAuthorizationWrapper()).isNotNull();
    }

    private static void assertCriteriaEqualsBranches() {
        ValidateActionCriteria full = ValidateActionCriteria.builder().tenantId("pb").actionUrl("/u")
                .roleNames(List.of("R")).build();
        assertThat(full).isEqualTo(ValidateActionCriteria.builder().tenantId("pb").actionUrl("/u")
                .roleNames(List.of("R")).build());
        assertThat(full).isNotEqualTo(
                ValidateActionCriteria.builder().tenantId("x").actionUrl("/u").roleNames(List.of("R")).build());
        assertThat(ValidateActionCriteria.builder().tenantId(null).actionUrl("/u").roleNames(List.of("R")).build())
                .isEqualTo(ValidateActionCriteria.builder().tenantId(null).actionUrl("/u").roleNames(List.of("R"))
                        .build());
        assertThat(full).isNotEqualTo(
                ValidateActionCriteria.builder().tenantId(null).actionUrl("/u").roleNames(List.of("R")).build());

        ActionSearchCriteria asc = ActionSearchCriteria.builder().tenantId("pb").roleCodes(List.of("R"))
                .featureIds(List.of(1L)).build();
        assertThat(asc).isEqualTo(ActionSearchCriteria.builder().tenantId("pb").roleCodes(List.of("R"))
                .featureIds(List.of(1L)).build());
        assertThat(asc).isNotEqualTo(
                ActionSearchCriteria.builder().tenantId("x").roleCodes(List.of("R")).featureIds(List.of(1L)).build());
        assertThat(ActionSearchCriteria.builder().roleCodes(null).tenantId("pb").featureIds(List.of(1L)).build())
                .isEqualTo(ActionSearchCriteria.builder().roleCodes(null).tenantId("pb").featureIds(List.of(1L))
                        .build());
        assertThat(asc).isNotEqualTo(
                ActionSearchCriteria.builder().roleCodes(null).tenantId("pb").featureIds(List.of(1L)).build());

        RoleSearchCriteria rsc = RoleSearchCriteria.builder().tenantId("pb").codes(List.of("C")).build();
        assertThat(rsc).isEqualTo(RoleSearchCriteria.builder().tenantId("pb").codes(List.of("C")).build());
        assertThat(rsc).isNotEqualTo(RoleSearchCriteria.builder().tenantId("x").codes(List.of("C")).build());
        assertThat(RoleSearchCriteria.builder().tenantId(null).codes(List.of("C")).build())
                .isEqualTo(RoleSearchCriteria.builder().tenantId(null).codes(List.of("C")).build());
        assertThat(rsc).isNotEqualTo(RoleSearchCriteria.builder().tenantId(null).codes(List.of("C")).build());

        assertThat(ActionSearchCriteria.builder().featureIds(null).tenantId("pb").roleCodes(List.of("R")).build())
                .isEqualTo(ActionSearchCriteria.builder().featureIds(null).tenantId("pb").roleCodes(List.of("R"))
                        .build());
        assertThat(asc).isNotEqualTo(
                ActionSearchCriteria.builder().featureIds(null).tenantId("pb").roleCodes(List.of("R")).build());

        assertThat(ValidateActionCriteria.builder().roleNames(null).tenantId("pb").actionUrl("/u").build())
                .isEqualTo(ValidateActionCriteria.builder().roleNames(null).tenantId("pb").actionUrl("/u").build());
        assertThat(full).isNotEqualTo(
                ValidateActionCriteria.builder().roleNames(null).tenantId("pb").actionUrl("/u").build());
    }

    @Test
    public void actionContainerEqualsBranches() {
        ActionContainer left = container("/a", "/r");
        ActionContainer right = container("/a", "/r");
        assertThat(left).isEqualTo(right);
        coverFieldDifference(() -> container("/a", "/r"), c -> c.getUris().clear());
        coverFieldDifference(() -> container("/a", "/r"), c -> c.getRegexUris().clear());
        ActionContainer nullUris = new ActionContainer();
        nullUris.setUris(null);
        ActionContainer nullUris2 = new ActionContainer();
        nullUris2.setUris(null);
        assertThat(nullUris).isEqualTo(nullUris2);
        assertThat(left).isNotEqualTo(nullUris);

        ActionContainer nullRegex = new ActionContainer();
        nullRegex.setRegexUris(null);
        ActionContainer nullRegex2 = new ActionContainer();
        nullRegex2.setRegexUris(null);
        assertThat(nullRegex).isEqualTo(nullRegex2);
        assertThat(left).isNotEqualTo(nullRegex);

        ActionContainer diffRegex = container("/a", "/other");
        assertThat(left).isNotEqualTo(diffRegex);
    }

    @Test
    public void lombokBuilderAndSimpleContractBranches() {
        TenantRoleContract tenantRole = TenantRoleContract.builder().tenantId("pb")
                .roles(List.of(RoleContract.builder().name("n").code("c").build())).build();

        ValidateActionContract built = ValidateActionContract.builder().actionUrl("/u").tenantRole(tenantRole).build();

        ValidateActionRequest request = ValidateActionRequest.builder().requestInfo(REQUEST_INFO).validateAction(built)
                .build();
        assertThat(request.getValidateAction()).isEqualTo(built);

        assertThat(ActionValidationContract.builder().allowed("true").build().getAllowed()).isEqualTo("true");

        ValidateActionResponse response = new ValidateActionResponse(ResponseInfo.builder().status("200").build(),
                ActionValidationContract.builder().allowed("true").build());
        assertThat(response.getActionValidation()).isNotNull();

        ActionService service = new ActionService();
        service.setModules(List.of());
        service.setActions(List.of(fullAction()));
        assertThat(service.getActions()).hasSize(1);
    }

    private static ActionRequest fullActionRequest() {
        return new ActionRequest(REQUEST_INFO, List.of("CITIZEN"), List.of(1L), "pb", true,
                List.of(fullAction()), "actions", "nav", "left", "right");
    }

    private static Role fullRole() {
        return Role.builder().id(1L).name("n").code("c").description("d").createdBy(1L).createdDate(new Date())
                .lastModifiedBy(2L).lastModifiedDate(new Date()).build();
    }

    private static Action fullAction() {
        return Action.builder().id(1L).name("n").url("/u").displayName("d").orderNumber(1).queryParams("q")
                .parentModule("p").enabled(true).serviceCode("s").tenantId("t").createdDate(FIXED_DATE)
                .createdBy(1L).lastModifiedDate(FIXED_DATE).lastModifiedBy(2L).path("path").navigationURL("nav")
                .leftIcon("l").rightIcon("r").build();
    }

    private static RoleActionsRequest fullRoleActionsRequest() {
        return new RoleActionsRequest(REQUEST_INFO, Role.builder().code("CITIZEN").build(), "pb", List.of(fullAction()));
    }

    private static RoleRequest fullRoleRequest() {
        return new RoleRequest(REQUEST_INFO, List.of(fullRole()));
    }

    private static RoleContract fullRoleContract() {
        return RoleContract.builder().name("n").code("c").description("d").build();
    }

    private static AuthorizationRequest fullAuthorizationRequest() {
        AuthorizationRequest request = new AuthorizationRequest();
        request.setRoles(Set.of(authRole("CITIZEN")));
        request.setUri("/uri");
        request.setTenantIds(Set.of("pb"));
        return request;
    }

    private static AuthorizationRequestWrapper fullAuthorizationWrapper() {
        AuthorizationRequestWrapper wrapper = new AuthorizationRequestWrapper();
        wrapper.setRequestInfo(REQUEST_INFO);
        wrapper.setAuthorizationRequest(fullAuthorizationRequest());
        return wrapper;
    }

    private static org.egov.access.domain.model.authorize.Role authRole(String code) {
        org.egov.access.domain.model.authorize.Role role = new org.egov.access.domain.model.authorize.Role();
        role.setCode(code);
        role.setTenantId("pb");
        return role;
    }

    private static ActionContainer container(String uri, String regex) {
        ActionContainer container = new ActionContainer();
        container.getUris().add(uri);
        container.getRegexUris().add(regex);
        return container;
    }

    static final class CannotEqualAuthorizeRole extends org.egov.access.domain.model.authorize.Role {
        @Override
        protected boolean canEqual(Object other) {
            return false;
        }
    }

    private static <T> EqualsBranchCoverageHelper.FieldCoverage<T> field(Class<T> type, String name,
            java.util.function.Consumer<T> nullOut, java.util.function.Consumer<T> mutate) {
        return EqualsBranchCoverageHelper.FieldCoverage.of(type, name, nullOut, mutate);
    }
}