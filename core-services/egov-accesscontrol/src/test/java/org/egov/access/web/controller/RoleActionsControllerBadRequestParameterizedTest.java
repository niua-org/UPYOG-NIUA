package org.egov.access.web.controller;

import org.egov.access.Resources;
import org.egov.access.TestConfiguration;
import org.egov.access.domain.model.RoleAction;
import org.egov.access.domain.service.RoleActionService;
import org.egov.access.persistence.repository.RoleActionRepository;
import org.egov.access.web.contract.action.RoleActionsRequest;
import org.egov.access.web.contract.factory.ResponseInfoFactory;
import org.egov.common.contract.request.RequestInfo;
import org.egov.common.contract.response.ResponseInfo;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.junit.jupiter.SpringExtension;
import org.springframework.test.web.servlet.MockMvc;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@ExtendWith(SpringExtension.class)
@WebMvcTest(RoleActionController.class)
@Import(TestConfiguration.class)
class RoleActionsControllerBadRequestParameterizedTest {

    @MockBean
    private RoleActionService roleActionService;

    @MockBean
    private RoleActionRepository roleActionRepository;

    @MockBean
    private ResponseInfoFactory responseInfoFactory;

    @Autowired
    private MockMvc mockMvc;

    static Stream<Arguments> invalidCreatePayloads() {
        return Stream.of(
                Arguments.of("validation error", "roleActionRequest.json", "roleActionResponse.json"),
                Arguments.of("missing tenant", "roleActionRequestWithoutTenant.json",
                        "roleActionResponseWithoutTenant.json"),
                Arguments.of("missing actions", "roleActionRequestWithoutActions.json",
                        "roleActionResponseWithoutActions.json"));
    }

    @ParameterizedTest(name = "create rejects {0}")
    @MethodSource("invalidCreatePayloads")
    void rejectsInvalidRoleActionCreate(String scenario, String requestFile, String responseFile) throws Exception {
        List<RoleAction> roleActionList = new ArrayList<>();
        when(roleActionService.createRoleActions(any(RoleActionsRequest.class))).thenReturn(roleActionList);
        when(roleActionService.addUniqueValidationForTenantAndRoleAndAction(any(RoleActionsRequest.class)))
                .thenReturn(true);
        when(responseInfoFactory.createResponseInfoFromRequestInfo(any(RequestInfo.class), any(Boolean.class)))
                .thenReturn(ResponseInfo.builder().build());

        Resources resources = new Resources();
        mockMvc.perform(post("/v1/role-actions/_create").contentType(MediaType.APPLICATION_JSON)
                .content(resources.getFileContents(requestFile)))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentType(MediaType.APPLICATION_JSON))
                .andExpect(content().json(resources.getFileContents(responseFile)));
    }
}