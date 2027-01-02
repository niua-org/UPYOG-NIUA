package org.egov.user.smoke;

import org.egov.user.domain.service.UserService;
import org.egov.user.web.controller.PasswordController;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Lightweight MockMvc smoke for password controller routing (no live stack).
 */
@Tag("offline")
@ExtendWith(MockitoExtension.class)
class EgovUserMockMvcSmokeTest {

    @Mock
    private UserService userService;

    @InjectMocks
    private PasswordController passwordController;

    @Test
    void passwordController_unknownRoute_returns404() throws Exception {
        var mockMvc = MockMvcBuilders.standaloneSetup(passwordController).build();
        mockMvc.perform(get("/password/__smoke_probe__"))
                .andExpect(status().isNotFound());
    }
}