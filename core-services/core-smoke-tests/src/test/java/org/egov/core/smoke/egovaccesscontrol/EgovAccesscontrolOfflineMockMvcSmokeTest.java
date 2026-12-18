package org.egov.core.smoke.egovaccesscontrol;

import org.egov.access.domain.model.ActionValidation;
import org.egov.access.domain.service.ActionService;
import org.egov.access.web.controller.ActionController;
import org.egov.access.web.contract.factory.ResponseInfoFactory;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Offline MockMvc smoke checks for egov-accesscontrol (no BASE_URL / deploy required).
 */
@Tag("smoke")
@Tag("offline")
@ExtendWith(MockitoExtension.class)
class EgovAccesscontrolOfflineMockMvcSmokeTest {

    @Mock
    private ActionService actionService;

    @Mock
    private ResponseInfoFactory responseInfoFactory;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.standaloneSetup(new ActionController(actionService, responseInfoFactory)).build();
    }

    @Test
    void validateActionEndpointReturnsOk() throws Exception {
        when(actionService.validate(any())).thenReturn(ActionValidation.builder().allowed(true).build());
        String body = """
                {"requestInfo":{"apiId":"a","ver":"1","action":"a","msgId":"m","authToken":"t"},
                "validateAction":{"tenantRole":{"tenantId":"pb","roles":[{"name":"CITIZEN"}]},"actionUrl":"/pgr/_statuses"}}
                """;
        mockMvc.perform(post("/v1/actions/_validate").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk());
    }

    @Test
    void authorizeEndpointReturnsUnauthorizedWhenDenied() throws Exception {
        when(actionService.isAuthorized(any())).thenReturn(false);
        mockMvc.perform(post("/v1/actions/_authorize")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"authorizationRequest\":{\"roles\":[{\"code\":\"CITIZEN\",\"tenantId\":\"pb\"}],\"uri\":\"/x\",\"tenantIds\":[\"pb\"]}}"))
                .andExpect(status().isUnauthorized());
    }
}