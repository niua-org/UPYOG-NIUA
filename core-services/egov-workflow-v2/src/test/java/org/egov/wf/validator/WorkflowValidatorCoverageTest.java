package org.egov.wf.validator;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.egov.wf.util.WorkflowConstants.CITIZEN_TYPE;
import static org.egov.wf.util.WorkflowConstants.RATE_ACTION;
import static org.egov.wf.util.WorkflowConstants.SENDBACKTOCITIZEN;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.when;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.egov.common.contract.request.RequestInfo;
import org.egov.common.contract.request.Role;
import org.egov.common.contract.request.User;
import org.egov.tracer.model.CustomException;
import org.egov.wf.util.BusinessUtil;
import org.egov.wf.util.WorkflowUtil;
import org.egov.wf.web.models.Action;
import org.egov.wf.web.models.BusinessService;
import org.egov.wf.web.models.Document;
import org.egov.wf.web.models.ProcessInstance;
import org.egov.wf.web.models.ProcessStateAndAction;
import org.egov.wf.web.models.State;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class WorkflowValidatorCoverageTest {

    private static final String TENANT = "pb.amritsar";
    private static final String STATE_TENANT = "pb";
    private static final String BS_CODE = "TL";
    private static final String USER_UUID = "user-uuid-1";

    @Mock
    private WorkflowUtil workflowUtil;
    @Mock
    private BusinessUtil businessUtil;

    private WorkflowValidator validator;

    @BeforeEach
    void setUp() {
        validator = new WorkflowValidator(workflowUtil, businessUtil);
        lenient().when(businessUtil.getBusinessService(eq(TENANT), eq(BS_CODE)))
                .thenReturn(BusinessService.builder().build());
        lenient().when(workflowUtil.rolesAllowedInService(any(BusinessService.class)))
                .thenReturn(List.of("EMPLOYEE"));
    }

    @Test
    void validateRequest_succeedsForEmployeeTransitionWithDocumentsAndRoles() {
        RequestInfo requestInfo = employeeRequestInfo();
        Map<String, List<String>> tenantRoles = new HashMap<>();
        tenantRoles.put(TENANT, List.of("EMPLOYEE"));
        tenantRoles.put(STATE_TENANT, List.of("STATE_ADMIN"));
        when(workflowUtil.getTenantIdToUserRolesMap(requestInfo)).thenReturn(tenantRoles);
        when(workflowUtil.isRoleAvailable(anyList(), anyList())).thenReturn(true);
        when(workflowUtil.isRoleAvailable(eq(TENANT), anyList(), anyList())).thenReturn(true);

        ProcessStateAndAction psa = transitionPsa("OPEN", "PENDING", "FORWARD", false);
        psa.setResultantState(State.builder()
                .state("PENDING")
                .docUploadRequired(false)
                .actions(List.of(Action.builder().currentState("PENDING").nextState("APPROVED")
                        .roles(List.of("EMPLOYEE")).build()))
                .build());
        psa.getProcessInstanceFromRequest().setDocuments(List.of(new Document()));
        psa.getCurrentState().setActions(List.of(
                Action.builder().currentState("OPEN").nextState("PENDING").roles(List.of("EMPLOYEE")).build(),
                Action.builder().currentState("OPEN").nextState("OPEN").roles(List.of("VIEWER")).build()));

        assertThatCode(() -> validator.validateRequest(requestInfo, List.of(psa))).doesNotThrowAnyException();
    }

    @Test
    void validateRequest_throwsWhenDocumentsRequiredButMissing() {
        RequestInfo requestInfo = employeeRequestInfo();
        when(workflowUtil.getTenantIdToUserRolesMap(requestInfo)).thenReturn(Collections.emptyMap());
        when(workflowUtil.isRoleAvailable(anyList(), anyList())).thenReturn(true);

        ProcessStateAndAction psa = transitionPsa("OPEN", "PENDING", "FORWARD", false);
        psa.setResultantState(State.builder().state("PENDING").docUploadRequired(true).build());
        psa.getProcessInstanceFromRequest().setDocuments(null);

        assertThatThrownBy(() -> validator.validateRequest(requestInfo, List.of(psa)))
                .isInstanceOf(CustomException.class);
    }

    @Test
    void validateRequest_throwsWhenActionMissingOnNonTerminateState() {
        RequestInfo requestInfo = employeeRequestInfo();
        when(workflowUtil.getTenantIdToUserRolesMap(requestInfo)).thenReturn(Collections.emptyMap());

        ProcessStateAndAction psa = basePsa();
        psa.setAction(null);
        psa.setCurrentState(State.builder().isTerminateState(false).businessServiceId("bs-1").build());

        assertThatThrownBy(() -> validator.validateRequest(requestInfo, List.of(psa)))
                .isInstanceOf(CustomException.class)
                .satisfies(ex -> org.assertj.core.api.Assertions.assertThat(((CustomException) ex).getCode())
                        .isEqualTo("INVALID ACTION"));
    }

    @Test
    void validateRequest_throwsWhenRatingProvidedWithoutRateAction() {
        RequestInfo requestInfo = employeeRequestInfo();
        when(workflowUtil.getTenantIdToUserRolesMap(requestInfo)).thenReturn(Collections.emptyMap());

        ProcessStateAndAction psa = transitionPsa("OPEN", "PENDING", "FORWARD", false);
        psa.getProcessInstanceFromRequest().setRating(4);

        assertThatThrownBy(() -> validator.validateRequest(requestInfo, List.of(psa)))
                .isInstanceOf(CustomException.class)
                .satisfies(ex -> org.assertj.core.api.Assertions.assertThat(((CustomException) ex).getCode())
                        .isEqualTo("INVALID_ACTION"));
    }

    @Test
    void validateRequest_allowsRatingWhenRateAction() {
        RequestInfo requestInfo = employeeRequestInfo();
        when(workflowUtil.getTenantIdToUserRolesMap(requestInfo)).thenReturn(Collections.emptyMap());
        when(workflowUtil.isRoleAvailable(anyList(), anyList())).thenReturn(true);

        ProcessStateAndAction psa = transitionPsa("OPEN", "CLOSED", RATE_ACTION, false);
        psa.getProcessInstanceFromRequest().setRating(5);
        psa.setResultantState(State.builder().state("CLOSED").docUploadRequired(false).build());

        assertThatCode(() -> validator.validateRequest(requestInfo, List.of(psa))).doesNotThrowAnyException();
    }

    @Test
    void validateRequest_throwsWhenUserLacksTransitionRole() {
        RequestInfo requestInfo = employeeRequestInfo();
        when(workflowUtil.getTenantIdToUserRolesMap(requestInfo)).thenReturn(Collections.emptyMap());
        when(workflowUtil.isRoleAvailable(anyList(), anyList())).thenReturn(false);

        ProcessStateAndAction psa = transitionPsa("OPEN", "PENDING", "FORWARD", false);
        psa.setResultantState(State.builder().state("PENDING").docUploadRequired(false).build());

        assertThatThrownBy(() -> validator.validateRequest(requestInfo, List.of(psa)))
                .isInstanceOf(CustomException.class)
                .satisfies(ex -> org.assertj.core.api.Assertions.assertThat(((CustomException) ex).getCode())
                        .isEqualTo("INVALID ROLE"));
    }

    @Test
    void validateRequest_throwsWhenUserLacksNonTransitionRole() {
        RequestInfo requestInfo = employeeRequestInfo();
        when(workflowUtil.getTenantIdToUserRolesMap(requestInfo)).thenReturn(Collections.emptyMap());
        when(workflowUtil.isRoleAvailable(anyList(), anyList())).thenReturn(false);
        when(workflowUtil.rolesAllowedInService(any())).thenReturn(List.of("EMPLOYEE"));

        ProcessStateAndAction psa = transitionPsa("OPEN", "OPEN", "EDIT", false);
        psa.setResultantState(State.builder().state("OPEN").docUploadRequired(false).build());

        assertThatThrownBy(() -> validator.validateRequest(requestInfo, List.of(psa)))
                .isInstanceOf(CustomException.class)
                .satisfies(ex -> org.assertj.core.api.Assertions.assertThat(((CustomException) ex).getCode())
                        .isEqualTo("INVALID ROLE"));
    }

    @Test
    void validateRequest_throwsWhenAssigneeLacksNextStateRole() {
        RequestInfo requestInfo = employeeRequestInfo();
        when(workflowUtil.getTenantIdToUserRolesMap(requestInfo)).thenReturn(Collections.emptyMap());
        when(workflowUtil.isRoleAvailable(anyList(), anyList())).thenReturn(true);
        when(workflowUtil.isRoleAvailable(eq(TENANT), anyList(), anyList())).thenReturn(false);

        User assignee = User.builder().uuid("assignee-1").roles(List.of(Role.builder().code("EMPLOYEE").build())).build();
        ProcessStateAndAction psa = transitionPsa("OPEN", "PENDING", "FORWARD", false);
        psa.getProcessInstanceFromRequest().setAssignes(List.of(assignee));
        psa.setResultantState(State.builder().state("PENDING").docUploadRequired(false).build());

        assertThatThrownBy(() -> validator.validateRequest(requestInfo, List.of(psa)))
                .isInstanceOf(CustomException.class)
                .satisfies(ex -> org.assertj.core.api.Assertions.assertThat(((CustomException) ex).getCode())
                        .isEqualTo("INVALID_ASSIGNEE"));
    }

    @Test
    void validateRequest_throwsWhenCitizenSendbackMismatch() {
        RequestInfo requestInfo = citizenRequestInfo("other-citizen");
        when(workflowUtil.getTenantIdToUserRolesMap(requestInfo)).thenReturn(Collections.emptyMap());
        when(workflowUtil.isRoleAvailable(anyList(), anyList())).thenReturn(true);

        User citizenAssignee = User.builder().uuid("owner-1").type(CITIZEN_TYPE).build();
        ProcessInstance fromDb = ProcessInstance.builder()
                .action(SENDBACKTOCITIZEN)
                .assignes(List.of(citizenAssignee))
                .build();

        ProcessStateAndAction psa = transitionPsa("SENDBACK", "OPEN", "RESUBMIT", false);
        psa.setProcessInstanceFromDb(fromDb);
        psa.setResultantState(State.builder().state("OPEN").docUploadRequired(false).build());

        assertThatThrownBy(() -> validator.validateRequest(requestInfo, List.of(psa)))
                .isInstanceOf(CustomException.class)
                .satisfies(ex -> org.assertj.core.api.Assertions.assertThat(((CustomException) ex).getCode())
                        .isEqualTo("INVALID_USER"));
    }

    @Test
    void validateRequest_allowsCitizenSendbackWhenAssigneeMatches() {
        RequestInfo requestInfo = citizenRequestInfo("owner-1");
        when(workflowUtil.getTenantIdToUserRolesMap(requestInfo)).thenReturn(Collections.emptyMap());
        when(workflowUtil.isRoleAvailable(anyList(), anyList())).thenReturn(true);

        User citizenAssignee = User.builder().uuid("owner-1").type(CITIZEN_TYPE).build();
        ProcessInstance fromDb = ProcessInstance.builder()
                .action(SENDBACKTOCITIZEN)
                .assignes(List.of(citizenAssignee))
                .build();

        ProcessStateAndAction psa = transitionPsa("SENDBACK", "OPEN", "RESUBMIT", false);
        psa.setProcessInstanceFromDb(fromDb);
        psa.setResultantState(State.builder().state("OPEN").docUploadRequired(false).build());

        assertThatCode(() -> validator.validateRequest(requestInfo, List.of(psa))).doesNotThrowAnyException();
    }

    @Test
    void validateRequest_throwsWhenCitizenNotAmongCitizenAssignees() {
        RequestInfo requestInfo = citizenRequestInfo(USER_UUID);
        when(workflowUtil.getTenantIdToUserRolesMap(requestInfo)).thenReturn(Collections.emptyMap());
        when(workflowUtil.isRoleAvailable(anyList(), anyList())).thenReturn(true);

        User otherCitizen = User.builder().uuid("other-citizen").type(CITIZEN_TYPE).build();
        User employee = User.builder().uuid("emp-1").type("EMPLOYEE").build();
        ProcessInstance fromDb = ProcessInstance.builder()
                .businessId("BIZ-1")
                .action("EDIT")
                .assignes(List.of(otherCitizen, employee))
                .build();

        ProcessStateAndAction psa = transitionPsa("OPEN", "OPEN", "EDIT", false);
        psa.setProcessInstanceFromDb(fromDb);
        psa.setResultantState(State.builder().state("OPEN").docUploadRequired(false).build());

        assertThatThrownBy(() -> validator.validateRequest(requestInfo, List.of(psa)))
                .isInstanceOf(CustomException.class);
    }

    @Test
    void validateRequest_allowsCitizenWhenListedAmongCitizenAssignees() {
        RequestInfo requestInfo = citizenRequestInfo(USER_UUID);
        when(workflowUtil.getTenantIdToUserRolesMap(requestInfo)).thenReturn(Collections.emptyMap());
        when(workflowUtil.isRoleAvailable(anyList(), anyList())).thenReturn(true);

        User citizenAssignee = User.builder().uuid(USER_UUID).type(CITIZEN_TYPE).build();
        ProcessInstance fromDb = ProcessInstance.builder()
                .businessId("BIZ-1")
                .action("EDIT")
                .assignes(List.of(citizenAssignee))
                .build();

        ProcessStateAndAction psa = transitionPsa("OPEN", "OPEN", "EDIT", false);
        psa.setProcessInstanceFromDb(fromDb);
        psa.setResultantState(State.builder().state("OPEN").docUploadRequired(false).build());

        assertThatCode(() -> validator.validateRequest(requestInfo, List.of(psa))).doesNotThrowAnyException();
    }

    private RequestInfo employeeRequestInfo() {
        RequestInfo requestInfo = new RequestInfo();
        requestInfo.setUserInfo(User.builder().uuid(USER_UUID).type("EMPLOYEE").build());
        return requestInfo;
    }

    private RequestInfo citizenRequestInfo(String uuid) {
        RequestInfo requestInfo = new RequestInfo();
        requestInfo.setUserInfo(User.builder().uuid(uuid).type(CITIZEN_TYPE).build());
        return requestInfo;
    }

    private ProcessStateAndAction basePsa() {
        ProcessInstance request = ProcessInstance.builder()
                .tenantId(TENANT)
                .businessService(BS_CODE)
                .businessId("BIZ-1")
                .build();
        ProcessStateAndAction psa = new ProcessStateAndAction();
        psa.setProcessInstanceFromRequest(request);
        psa.setProcessInstanceFromDb(ProcessInstance.builder().assignes(new ArrayList<>()).build());
        psa.setCurrentState(State.builder().isTerminateState(false).build());
        psa.setResultantState(State.builder().docUploadRequired(false).build());
        return psa;
    }

    private ProcessStateAndAction transitionPsa(String current, String next, String actionName, boolean terminate) {
        ProcessStateAndAction psa = basePsa();
        Action action = Action.builder()
                .currentState(current)
                .nextState(next)
                .action(actionName)
                .roles(List.of("EMPLOYEE"))
                .build();
        psa.setAction(action);
        psa.setCurrentState(State.builder()
                .isTerminateState(terminate)
                .businessServiceId("bs-1")
                .state(current)
                .build());
        return psa;
    }
}
