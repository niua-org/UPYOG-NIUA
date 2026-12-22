package org.egov.access.smoke;

import org.egov.access.domain.model.ActionValidation;
import org.egov.access.domain.service.ActionService;
import org.egov.access.web.controller.ActionController;
import org.egov.access.web.contract.factory.ResponseInfoFactory;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.MockitoJUnitRunner;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Offline MockMvc smoke checks (no BASE_URL / deploy required).
 */
@RunWith(MockitoJUnitRunner.class)
public class EgovAccesscontrolOfflineMockMvcSmokeTest {

    @Mock
    private ActionService actionService;

    @Mock
    private ResponseInfoFactory responseInfoFactory;

    @InjectMocks
    private ActionController actionController;

    private MockMvc mockMvc;

    @org.junit.Before
    public void setUp() {
        mockMvc = MockMvcBuilders.standaloneSetup(actionController).build();
    }

    @Test
    public void validateActionEndpointReturnsOk() throws Exception {
        when(actionService.validate(any())).thenReturn(ActionValidation.builder().allowed(true).build());
        String body = """
                {"requestInfo":{"apiId":"a","ver":"1","action":"a","msgId":"m","authToken":"t"},
                "validateAction":{"tenantRole":{"tenantId":"pb","roles":[{"name":"CITIZEN"}]},"actionUrl":"/pgr/_statuses"}}
                """;
        mockMvc.perform(post("/v1/actions/_validate").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk());
    }

    @Test
    public void authorizeEndpointReturnsUnauthorizedWhenDenied() throws Exception {
        when(actionService.isAuthorized(any())).thenReturn(false);
        mockMvc.perform(post("/v1/actions/_authorize")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"authorizationRequest\":{\"roles\":[{\"code\":\"CITIZEN\",\"tenantId\":\"pb\"}],\"uri\":\"/x\",\"tenantIds\":[\"pb\"]}}"))
                .andExpect(status().isUnauthorized());
    }
}