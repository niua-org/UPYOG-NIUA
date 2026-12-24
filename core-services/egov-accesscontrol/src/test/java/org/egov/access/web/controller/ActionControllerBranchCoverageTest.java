package org.egov.access.web.controller;

import org.egov.access.Resources;
import org.egov.access.TestConfiguration;
import org.egov.access.domain.model.Action;
import org.egov.access.domain.model.ActionValidation;
import org.egov.access.domain.service.ActionService;
import org.egov.access.web.contract.action.Module;
import org.egov.access.web.contract.factory.ResponseInfoFactory;
import org.egov.common.contract.response.ResponseInfo;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.junit4.SpringRunner;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@RunWith(SpringRunner.class)
@WebMvcTest(ActionController.class)
@Import(TestConfiguration.class)
public class ActionControllerBranchCoverageTest {

    @Autowired
    private MockMvc mockMvc;

    @MockBean
    private ActionService actionService;

    @MockBean
    private ResponseInfoFactory responseInfoFactory;

    private final Resources resources = new Resources();

    @Test
    public void createRejectsDuplicateActionNames() throws Exception {
        when(actionService.checkActionNameExit(anyString())).thenReturn(true);
        when(responseInfoFactory.createResponseInfoFromRequestInfo(any(), any(Boolean.class)))
                .thenReturn(ResponseInfo.builder().build());

        mockMvc.perform(post("/v1/actions/_create").contentType(MediaType.APPLICATION_JSON)
                        .content(resources.getFileContents("actionCreateRequest.json")))
                .andExpect(status().isBadRequest());
    }

    @Test
    public void createRejectsDuplicateUrlAndQueryParams() throws Exception {
        when(actionService.checkActionNameExit(anyString())).thenReturn(false);
        when(actionService.checkCombinationOfUrlAndqueryparamsExist(anyString(), any())).thenReturn(true);
        when(responseInfoFactory.createResponseInfoFromRequestInfo(any(), any(Boolean.class)))
                .thenReturn(ResponseInfo.builder().build());

        mockMvc.perform(post("/v1/actions/_create").contentType(MediaType.APPLICATION_JSON)
                        .content(resources.getFileContents("actionCreateRequest.json")))
                .andExpect(status().isBadRequest());
    }

    @Test
    public void listRejectsMissingRoleCodes() throws Exception {
        mockMvc.perform(post("/v1/actions/_list").contentType(MediaType.APPLICATION_JSON)
                        .content(resources.getFileContents("actionListRequestWithoutRoleCode.json")))
                .andExpect(status().isBadRequest())
                .andExpect(content().json(resources.getFileContents("actionListResponseWithoutRoleCode.json")));
    }

    @Test
    public void mdmsGetRejectsMissingTenant() throws Exception {
        mockMvc.perform(post("/v1/actions/mdms/_get").contentType(MediaType.APPLICATION_JSON)
                        .content(resources.getFileContents("actionListRequestWithoutTenant.json")))
                .andExpect(status().isBadRequest());
    }

    @Test
    public void validateActionReturnsFalseLabel() throws Exception {
        when(actionService.validate(any())).thenReturn(ActionValidation.builder().allowed(false).build());
        mockMvc.perform(post("/v1/actions/_validate").contentType(MediaType.APPLICATION_JSON)
                        .content(resources.getFileContents("validateActionRequest.json")))
                .andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("\"allowed\":\"FALSE\"")));
    }

    @Test
    public void listActionsSuccessPath() throws Exception {
        when(actionService.getAllActionsBasedOnRoles(any())).thenReturn(List.of(new Module()));
        when(responseInfoFactory.createResponseInfoFromRequestInfo(any(), any(Boolean.class)))
                .thenReturn(ResponseInfo.builder().status("200").build());

        mockMvc.perform(post("/v1/actions/_list").contentType(MediaType.APPLICATION_JSON)
                        .content(resources.getFileContents("actionListRequest.json")))
                .andExpect(status().isOk());
    }

    @Test
    public void searchReturnsMappedActions() throws Exception {
        when(actionService.getAllMDMSActions(any())).thenReturn(List.of(Action.builder().name("n").build()));
        mockMvc.perform(post("/v1/actions/_search").contentType(MediaType.APPLICATION_JSON)
                        .content(resources.getFileContents("actionListRequest.json")))
                .andExpect(status().isOk());
    }
}