package org.egov.access.web.controller;

import org.egov.access.Resources;
import org.egov.access.TestConfiguration;
import org.egov.access.domain.model.Action;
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
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@RunWith(SpringRunner.class)
@WebMvcTest(ActionController.class)
@Import(TestConfiguration.class)
public class ActionControllerListMdmsTest {

    @Autowired
    private MockMvc mockMvc;

    @MockBean
    private ActionService actionService;

    @MockBean
    private ResponseInfoFactory responseInfoFactory;

    private final Resources resources = new Resources();

    @Test
    public void listActionsReturnsOk() throws Exception {
        when(actionService.getAllActionsBasedOnRoles(any())).thenReturn(List.of(new Module()));
        when(responseInfoFactory.createResponseInfoFromRequestInfo(any(), any(Boolean.class)))
                .thenReturn(ResponseInfo.builder().status("200").build());

        mockMvc.perform(post("/v1/actions/_list")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(resources.getFileContents("actionListRequest.json")))
                .andExpect(status().isOk());
    }

    @Test
    public void mdmsGetReturnsOk() throws Exception {
        when(actionService.getAllMDMSActions(any())).thenReturn(List.of(Action.builder().name("a").build()));
        when(responseInfoFactory.createResponseInfoFromRequestInfo(any(), any(Boolean.class)))
                .thenReturn(ResponseInfo.builder().status("200").build());

        mockMvc.perform(post("/v1/actions/mdms/_get")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(resources.getFileContents("actionListRequest.json")))
                .andExpect(status().isOk());
    }

    @Test
    public void searchActionsReturnsOk() throws Exception {
        when(actionService.getAllMDMSActions(any())).thenReturn(List.of(Action.builder().name("a").build()));
        mockMvc.perform(post("/v1/actions/_search")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(resources.getFileContents("actionListRequest.json")))
                .andExpect(status().isOk());
    }
}