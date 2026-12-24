package org.egov.access.web.controller;

import org.egov.access.domain.model.Action;
import org.egov.access.domain.model.Role;
import org.egov.access.domain.service.ActionService;
import org.egov.access.domain.service.RoleActionService;
import org.egov.access.domain.service.RoleService;
import org.egov.access.web.contract.action.ActionRequest;
import org.egov.access.web.contract.action.RoleActionsRequest;
import org.egov.access.web.contract.factory.ResponseInfoFactory;
import org.egov.access.domain.criteria.RoleSearchCriteria;
import org.egov.access.web.contract.role.RoleRequest;
import org.egov.common.contract.request.RequestInfo;
import org.egov.common.contract.response.ResponseInfo;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.mockito.Mock;
import org.mockito.junit.MockitoJUnitRunner;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.BeanPropertyBindingResult;
import org.springframework.validation.FieldError;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.when;

@RunWith(MockitoJUnitRunner.class)
public class WebControllersDirectInvocationTest {

    @Mock
    private RoleService roleService;
    @Mock
    private ActionService actionService;
    @Mock
    private RoleActionService roleActionService;
    @Mock
    private ResponseInfoFactory responseInfoFactory;

    private RoleController roleController;
    private ActionController actionController;
    private RoleActionController roleActionController;

    @Before
    public void setUp() {
        roleController = new RoleController(roleService, responseInfoFactory);
        actionController = new ActionController(actionService, responseInfoFactory);
        roleActionController = new RoleActionController(roleActionService, responseInfoFactory);
        lenient().when(responseInfoFactory.createResponseInfoFromRequestInfo(any(RequestInfo.class), any(Boolean.class)))
                .thenReturn(ResponseInfo.builder().build());
    }

    @Test
    public void roleSearchSkipsBlankCodeParameter() throws Exception {
        when(roleService.getRolesfromMDMS(any(RoleSearchCriteria.class))).thenReturn(List.of());
        RoleRequest request = validRoleRequest();
        assertThat(roleController.getMDMSRoles(null, "pb", request)).isNotNull();
        assertThat(roleController.getMDMSRoles("", "pb", request)).isNotNull();
    }

    @Test
    public void roleCreateReturnsBindingErrorsWithAndWithoutFieldDetails() {
        RoleRequest request = validRoleRequest();
        BeanPropertyBindingResult binding = new BeanPropertyBindingResult(request, "roleRequest");
        binding.addError(new FieldError("roleRequest", "roles", null, false, null, null, "invalid"));

        ResponseEntity<Object> response = roleController.createRole(request, binding);
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);

        BeanPropertyBindingResult emptyBinding = new BeanPropertyBindingResult(request, "roleRequest");
        emptyBinding.reject("error");
        ResponseEntity<Object> responseNoFields = roleController.createRole(request, emptyBinding);
        assertThat(responseNoFields.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
    }

    @Test
    public void roleUpdateReturnsBindingErrors() {
        RoleRequest request = validRoleRequest();
        BeanPropertyBindingResult binding = new BeanPropertyBindingResult(request, "roleRequest");
        binding.reject("error");
        ResponseEntity<Object> response = roleController.updateRole(request, binding);
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
    }

    @Test
    public void roleCreateValidationCoversNullRolesAndEmptyName() {
        RoleRequest request = new RoleRequest();
        request.setRequestInfo(new RequestInfo());
        request.setRoles(null);
        ResponseEntity<Object> nullRoles = roleController.createRole(request, noErrors(request));
        assertThat(nullRoles.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);

        Role role = Role.builder().name("").code("c").build();
        request.setRoles(new ArrayList<>(List.of(role)));
        when(roleService.checkRoleNameDuplicationValidationErrors(any())).thenReturn(false);
        ResponseEntity<Object> emptyName = roleController.createRole(request, noErrors(request));
        assertThat(emptyName.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
    }

    @Test
    public void actionCreateAndUpdateBindingErrorsAndValidationBranches() {
        ActionRequest request = new ActionRequest();
        request.setRequestInfo(new RequestInfo());
        request.setActions(null);

        BeanPropertyBindingResult binding = new BeanPropertyBindingResult(request, "actionRequest");
        binding.addError(new FieldError("actionRequest", "actions", null, false, null, null, "invalid"));
        assertThat(actionController.createAction(request, binding).getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);

        BeanPropertyBindingResult bindingNoFields = new BeanPropertyBindingResult(request, "actionRequest");
        bindingNoFields.reject("error");
        assertThat(actionController.updateAction(request, bindingNoFields).getStatusCode())
                .isEqualTo(HttpStatus.BAD_REQUEST);

        request.setActions(List.of(Action.builder().name("").url("/u").build()));
        when(actionService.checkActionNameExit(any())).thenReturn(false);
        assertThat(actionController.createAction(request, noActionErrors(request)).getStatusCode())
                .isEqualTo(HttpStatus.BAD_REQUEST);

        ActionRequest listRequest = new ActionRequest();
        listRequest.setRequestInfo(new RequestInfo());
        listRequest.setTenantId("");
        listRequest.setRoleCodes(Collections.emptyList());
        assertThat(actionController.getAllActionsBasedOnRoles(listRequest).getStatusCode())
                .isEqualTo(HttpStatus.BAD_REQUEST);
    }

    @Test
    public void roleActionValidationCoversMissingRoleAndRoleCode() {
        RoleActionsRequest request = new RoleActionsRequest();
        request.setRequestInfo(new RequestInfo());
        request.setTenantId(null);
        request.setRole(null);

        BeanPropertyBindingResult binding = new BeanPropertyBindingResult(request, "roleActionsRequest");
        binding.reject("error");
        assertThat(roleActionController.createRoleActions(request, binding).getStatusCode())
                .isEqualTo(HttpStatus.BAD_REQUEST);

        request.setTenantId("default");
        request.setActions(List.of(Action.builder().name("a").build()));
        assertThat(roleActionController.createRoleActions(request, noRoleActionErrors(request)).getStatusCode())
                .isEqualTo(HttpStatus.BAD_REQUEST);

        request.setRole(Role.builder().code(null).build());
        assertThat(roleActionController.createRoleActions(request, noRoleActionErrors(request)).getStatusCode())
                .isEqualTo(HttpStatus.BAD_REQUEST);

        request.setRole(Role.builder().code("R").build());
        request.setActions(null);
        assertThat(roleActionController.createRoleActions(request, noRoleActionErrors(request)).getStatusCode())
                .isEqualTo(HttpStatus.BAD_REQUEST);

        request.setTenantId("");
        request.setRole(Role.builder().code("R").build());
        request.setActions(new ArrayList<>());
        assertThat(roleActionController.createRoleActions(request, noRoleActionErrors(request)).getStatusCode())
                .isEqualTo(HttpStatus.BAD_REQUEST);
    }

    @Test
    public void roleActionCreateAcceptsValidPayload() {
        RoleActionsRequest request = new RoleActionsRequest();
        request.setRequestInfo(new RequestInfo());
        request.setTenantId("default");
        request.setRole(Role.builder().code("TEST").build());
        request.setActions(List.of(Action.builder().name("action").build()));
        when(roleActionService.checkActionNamesAreExistOrNot(any())).thenReturn(true);
        when(roleActionService.addUniqueValidationForTenantAndRoleAndAction(any())).thenReturn(true);
        when(roleActionService.createRoleActions(any())).thenReturn(List.of());

        assertThat(roleActionController.createRoleActions(request, noRoleActionErrors(request)).getStatusCode())
                .isEqualTo(HttpStatus.OK);
    }

    @Test
    public void actionUpdateValidationUsesUpdateBranch() {
        ActionRequest request = new ActionRequest();
        request.setRequestInfo(new RequestInfo());
        Action action = Action.builder().name("exists").url("/u").build();
        request.setActions(List.of(action));
        when(actionService.checkActionNameExit("exists")).thenReturn(true);
        when(actionService.updateAction(any())).thenReturn(List.of(action));
        assertThat(actionController.updateAction(request, noActionErrors(request)).getStatusCode()).isEqualTo(HttpStatus.OK);
    }

    @Test
    public void roleAndActionControllersHandleEmptyCollections() {
        RoleRequest roleRequest = new RoleRequest();
        roleRequest.setRequestInfo(new RequestInfo());
        roleRequest.setRoles(new ArrayList<>());
        assertThat(roleController.createRole(roleRequest, noErrors(roleRequest)).getStatusCode())
                .isEqualTo(HttpStatus.BAD_REQUEST);

        RoleRequest updateRequest = validRoleRequest();
        when(roleService.checkRoleNameDuplicationValidationErrors(any())).thenReturn(true);
        when(roleService.updateRole(any())).thenReturn(updateRequest.getRoles());
        assertThat(roleController.updateRole(updateRequest, noErrors(updateRequest)).getStatusCode()).isEqualTo(HttpStatus.OK);

        when(roleService.checkRoleNameDuplicationValidationErrors(any())).thenReturn(false);
        when(roleService.createRole(any())).thenReturn(updateRequest.getRoles());
        assertThat(roleController.createRole(updateRequest, noErrors(updateRequest)).getStatusCode()).isEqualTo(HttpStatus.OK);

        ActionRequest actionRequest = new ActionRequest();
        actionRequest.setRequestInfo(new RequestInfo());
        actionRequest.setActions(new ArrayList<>());
        assertThat(actionController.createAction(actionRequest, noActionErrors(actionRequest)).getStatusCode())
                .isEqualTo(HttpStatus.BAD_REQUEST);
    }

    private static RoleRequest validRoleRequest() {
        RoleRequest request = new RoleRequest();
        request.setRequestInfo(new RequestInfo());
        request.setRoles(List.of(Role.builder().name("n").code("c").build()));
        return request;
    }

    private static BeanPropertyBindingResult noErrors(RoleRequest request) {
        return new BeanPropertyBindingResult(request, "roleRequest");
    }

    private static BeanPropertyBindingResult noActionErrors(ActionRequest request) {
        return new BeanPropertyBindingResult(request, "actionRequest");
    }

    private static BeanPropertyBindingResult noRoleActionErrors(RoleActionsRequest request) {
        return new BeanPropertyBindingResult(request, "roleActionsRequest");
    }
}