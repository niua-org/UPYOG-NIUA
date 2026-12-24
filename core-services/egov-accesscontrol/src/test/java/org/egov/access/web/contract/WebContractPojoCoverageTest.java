package org.egov.access.web.contract;

import org.egov.access.domain.model.Action;
import org.egov.access.domain.model.Role;
import org.egov.access.domain.model.RoleAction;
import org.egov.access.web.contract.action.*;
import org.egov.access.web.contract.role.RoleContract;
import org.egov.access.web.contract.role.RoleRequest;
import org.egov.access.web.contract.role.RoleResponse;
import org.egov.access.web.contract.validateaction.*;
import org.egov.access.web.errorhandlers.ErrorResponse;
import org.egov.common.contract.request.RequestInfo;
import org.egov.common.contract.response.ResponseInfo;
import org.junit.Test;

import java.util.Date;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

public class WebContractPojoCoverageTest {

    @Test
    public void actionRequestToDomainAndEquals() {
        ActionRequest request = new ActionRequest();
        request.setRequestInfo(new RequestInfo());
        request.setTenantId("pb");
        request.setRoleCodes(List.of("CITIZEN"));
        request.setFeatureIds(List.of(1L));
        request.setEnabled(true);
        request.setActions(List.of(Action.builder().name("a").build()));
        request.setActionMaster("actions-test");
        request.setNavigationURL("nav");
        request.setLeftIcon("l");
        request.setRightIcon("r");

        assertThat(request.toDomain().getTenantId()).isEqualTo("pb");
        ActionRequest other = new ActionRequest(request.getRequestInfo(), request.getRoleCodes(), request.getFeatureIds(),
                request.getTenantId(), request.getEnabled(), request.getActions(), request.getActionMaster(),
                request.getNavigationURL(), request.getLeftIcon(), request.getRightIcon());
        assertThat(request).isEqualTo(other);
        assertThat(request.hashCode()).isEqualTo(other.hashCode());
        other.setTenantId("other");
        assertThat(request).isNotEqualTo(other);
    }

    @Test
    public void actionContractMapsDomainActions() {
        Action action = Action.builder().id(1L).name("n").url("/u").queryParams("q").parentModule("p")
                .displayName("d").enabled(true).orderNumber(1).serviceCode("s").createdBy(1L).createdDate(new Date())
                .lastModifiedBy(2L).lastModifiedDate(new Date()).build();
        List<ActionContract> contracts = new ActionContract().getActions(List.of(action));
        assertThat(contracts.get(0).getName()).isEqualTo("n");
    }

    @Test
    public void roleAndActionResponseContracts() {
        RoleContract roleContract = RoleContract.builder().name("n").code("c").description("d").build();
        RoleResponse roleResponse = new RoleResponse(ResponseInfo.builder().status("200").build(),
                List.of(roleContract));
        assertThat(roleResponse.getRoles()).hasSize(1);
        assertThat(new RoleContract().getRoles(List.of(Role.builder().name("n").code("c").description("d").build())))
                .hasSize(1);

        ActionResponse actionResponse = new ActionResponse(ResponseInfo.builder().status("200").build(),
                List.of(ActionContract.builder().name("a").build()));
        assertThat(actionResponse.getActions()).hasSize(1);

        ActionSearchResponse searchResponse = new ActionSearchResponse();
        searchResponse.setModules(List.of(new org.egov.access.web.contract.action.Module()));
        searchResponse.setActions(List.of(action()));
        assertThat(searchResponse.getModules()).hasSize(1);
        assertThat(searchResponse.getActions()).hasSize(1);
    }

    @Test
    public void roleRequestAndRoleActionsRequest() {
        RoleRequest roleRequest = new RoleRequest();
        roleRequest.setRequestInfo(new RequestInfo());
        roleRequest.setRoles(List.of(Role.builder().name("n").code("c").build()));
        assertThat(roleRequest.getRequestInfo()).isNotNull();
        assertThat(roleRequest.getRoles()).hasSize(1);

        RoleActionsRequest roleActionsRequest = new RoleActionsRequest();
        roleActionsRequest.setRequestInfo(new RequestInfo());
        roleActionsRequest.setTenantId("pb");
        roleActionsRequest.setRole(Role.builder().code("CITIZEN").build());
        roleActionsRequest.setActions(List.of(action()));
        RoleActionsRequest clone = new RoleActionsRequest(roleActionsRequest.getRequestInfo(),
                roleActionsRequest.getRole(), roleActionsRequest.getTenantId(), roleActionsRequest.getActions());
        assertThat(roleActionsRequest.getTenantId()).isNotNull();
        assertThat(roleActionsRequest).isEqualTo(clone);
        clone.setTenantId("x");
        assertThat(roleActionsRequest).isNotEqualTo(clone);
    }

    @Test
    public void validateActionContracts() {
        RoleContract role = RoleContract.builder().name("CITIZEN").code("CITIZEN").build();
        ValidateActionContract validateAction = ValidateActionContract.builder().actionUrl("/u")
                .tenantRole(TenantRoleContract.builder().tenantId("pb").roles(List.of(role)).build()).build();
        ValidateActionRequest request = new ValidateActionRequest(new RequestInfo(), validateAction);
        assertThat(request.getValidateAction().getActionUrl()).isEqualTo("/u");
        assertThat(request.toDomain().getActionUrl()).isEqualTo("/u");

        ValidateActionResponse response = new ValidateActionResponse(ResponseInfo.builder().status("200").build(),
                ActionValidationContract.builder().allowed("TRUE").build());
        assertThat(response.getActionValidation().getAllowed()).isEqualTo("TRUE");
    }

    @Test
    public void moduleActionServiceAndErrorResponse() {
        org.egov.access.web.contract.action.Module module = new org.egov.access.web.contract.action.Module();
        module.setId(1L);
        module.setCode("c");
        module.setName("n");
        module.setSubModules(List.of());
        module.setActionList(List.of(action()));

        ActionService service = new ActionService();
        service.setModules(List.of(module));
        assertThat(service.getModules()).hasSize(1);

        ErrorResponse errorResponse = new ErrorResponse();
        assertThat(errorResponse).isNotNull();
    }

    private static Action action() {
        return Action.builder().name("a").build();
    }
}