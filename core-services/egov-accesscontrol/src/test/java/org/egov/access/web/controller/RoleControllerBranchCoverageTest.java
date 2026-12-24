package org.egov.access.web.controller;

import org.egov.access.Resources;
import org.egov.access.TestConfiguration;
import org.egov.access.domain.criteria.RoleSearchCriteria;
import org.egov.access.domain.model.Role;
import org.egov.access.domain.service.RoleService;
import org.egov.access.web.contract.factory.ResponseInfoFactory;
import org.egov.common.contract.request.RequestInfo;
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
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@RunWith(SpringRunner.class)
@WebMvcTest(RoleController.class)
@Import(TestConfiguration.class)
public class RoleControllerBranchCoverageTest {

    @Autowired
    private MockMvc mockMvc;

    @MockBean
    private RoleService roleService;

    @MockBean
    private ResponseInfoFactory responseInfoFactory;

    private final Resources resources = new Resources();

    @Test
    public void searchRolesFromMdmsWithCodes() throws Exception {
        when(roleService.getRolesfromMDMS(any(RoleSearchCriteria.class)))
                .thenReturn(List.of(Role.builder().code("CITIZEN").name("Citizen").build()));

        mockMvc.perform(post("/v1/roles/_search")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(resources.getFileContents("roleRequest.json"))
                        .param("code", "CITIZEN,EMPLOYEE")
                        .param("tenantId", "default"))
                .andExpect(status().isOk());
    }

    @Test
    public void searchRolesTrimsCodeParameter() throws Exception {
        when(roleService.getRolesfromMDMS(any(RoleSearchCriteria.class)))
                .thenReturn(List.of(Role.builder().code("CITIZEN").name("Citizen").build()));

        mockMvc.perform(post("/v1/roles/_search")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(resources.getFileContents("roleRequest.json"))
                        .param("code", "  CITIZEN , EMPLOYEE ")
                        .param("tenantId", "default"))
                .andExpect(status().isOk());
    }

    @Test
    public void searchRolesWithoutCodeParam() throws Exception {
        when(roleService.getRolesfromMDMS(any(RoleSearchCriteria.class))).thenReturn(List.of());

        mockMvc.perform(post("/v1/roles/_search")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(resources.getFileContents("roleRequest.json"))
                        .param("tenantId", "default"))
                .andExpect(status().isOk());
    }

    @Test
    public void createRejectsDuplicateRoleNames() throws Exception {
        when(roleService.checkRoleNameDuplicationValidationErrors(anyString())).thenReturn(true);
        when(responseInfoFactory.createResponseInfoFromRequestInfo(any(RequestInfo.class), any(Boolean.class)))
                .thenReturn(ResponseInfo.builder().build());

        mockMvc.perform(post("/v1/roles/_create").contentType(MediaType.APPLICATION_JSON)
                        .content(resources.getFileContents("roleRequest.json")))
                .andExpect(status().isBadRequest());
    }

    @Test
    public void updateRejectsMissingRoleNames() throws Exception {
        when(roleService.checkRoleNameDuplicationValidationErrors(anyString())).thenReturn(false);
        when(responseInfoFactory.createResponseInfoFromRequestInfo(any(RequestInfo.class), any(Boolean.class)))
                .thenReturn(ResponseInfo.builder().build());

        mockMvc.perform(post("/v1/roles/_update").contentType(MediaType.APPLICATION_JSON)
                        .content(resources.getFileContents("roleUpdateRequest.json")))
                .andExpect(status().isBadRequest());
    }
}