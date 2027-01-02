package org.egov.access.web.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.egov.access.Resources;
import org.egov.access.TestConfiguration;
import org.egov.access.domain.model.ActionValidation;
import org.egov.access.domain.model.authorize.AuthorizationRequest;
import org.egov.access.domain.model.authorize.AuthorizationRequestWrapper;
import org.egov.access.domain.model.authorize.Role;
import org.egov.access.domain.service.ActionService;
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

import java.util.HashSet;
import java.util.Set;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@RunWith(SpringRunner.class)
@WebMvcTest(ActionController.class)
@Import(TestConfiguration.class)
public class ActionControllerAuthorizationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @MockBean
    private ActionService actionService;

    @MockBean
    private ResponseInfoFactory responseInfoFactory;


    @Test
    public void authorizeReturnsOkWhenAllowed() throws Exception {
        when(actionService.isAuthorized(any(AuthorizationRequest.class))).thenReturn(true);
        mockMvc.perform(post("/v1/actions/_authorize")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(sampleAuthorizeRequest())))
                .andExpect(status().isOk());
    }

    @Test
    public void authorizeReturnsUnauthorizedWhenDenied() throws Exception {
        when(actionService.isAuthorized(any(AuthorizationRequest.class))).thenReturn(false);
        mockMvc.perform(post("/v1/actions/_authorize")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(sampleAuthorizeRequest())))
                .andExpect(status().isUnauthorized());
    }

    @Test
    public void validateActionReturnsOk() throws Exception {
        when(actionService.validate(any())).thenReturn(ActionValidation.builder().allowed(true).build());
        mockMvc.perform(post("/v1/actions/_validate")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(new Resources().getFileContents("validateActionRequest.json")))
                .andExpect(status().isOk());
    }

    private static AuthorizationRequestWrapper sampleAuthorizeRequest() {
        Set<Role> roles = new HashSet<>();
        Role role = new Role();
        role.setCode("CITIZEN");
        role.setTenantId("pb");
        roles.add(role);
        AuthorizationRequest authorizationRequest = new AuthorizationRequest(roles, "/pgr", Set.of("pb.amritsar"));
        AuthorizationRequestWrapper wrapper = new AuthorizationRequestWrapper();
        wrapper.setAuthorizationRequest(authorizationRequest);
        return wrapper;
    }
}