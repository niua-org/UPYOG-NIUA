package org.egov.access.web.controller;

import org.egov.access.Resources;
import org.egov.access.TestConfiguration;
import org.egov.access.domain.service.RoleActionService;
import org.egov.access.persistence.repository.RoleActionRepository;
import org.egov.access.web.contract.factory.ResponseInfoFactory;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.junit4.SpringRunner;
import org.springframework.test.web.servlet.MockMvc;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@RunWith(SpringRunner.class)
@WebMvcTest(RoleActionController.class)
@Import(TestConfiguration.class)
public class RoleActionControllerBranchCoverageTest {

    @Autowired
    private MockMvc mockMvc;

    @MockBean
    private RoleActionService roleActionService;

    @MockBean
    private RoleActionRepository roleActionRepository;

    @MockBean
    private ResponseInfoFactory responseInfoFactory;

    private final Resources resources = new Resources();

    @Test
    public void createRejectsWhenActionsDoNotExist() throws Exception {
        when(roleActionService.checkActionNamesAreExistOrNot(any())).thenReturn(false);
        when(roleActionService.addUniqueValidationForTenantAndRoleAndAction(any())).thenReturn(true);

        mockMvc.perform(post("/v1/role-actions/_create").contentType(MediaType.APPLICATION_JSON)
                        .content(resources.getFileContents("roleActionRequest.json")))
                .andExpect(status().isBadRequest());
    }

    @Test
    public void createRejectsDuplicateRoleActionCombination() throws Exception {
        when(roleActionService.checkActionNamesAreExistOrNot(any())).thenReturn(true);
        when(roleActionService.addUniqueValidationForTenantAndRoleAndAction(any())).thenReturn(false);

        mockMvc.perform(post("/v1/role-actions/_create").contentType(MediaType.APPLICATION_JSON)
                        .content(resources.getFileContents("roleActionRequest.json")))
                .andExpect(status().isBadRequest());
    }
}