package org.egov.web.controller;

import org.egov.domain.service.MessageService;
import org.egov.persistence.repository.MessageCacheRepository;
import org.egov.persistence.repository.MessageRepository;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.mockito.Mock;
import org.mockito.junit.MockitoJUnitRunner;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@RunWith(MockitoJUnitRunner.class)
public class MessageControllerSearchModuleTest {

    private static final String TENANT_ID = "pb";

    @Mock
    private MessageRepository messageRepository;

    @Mock
    private MessageCacheRepository messageCacheRepository;

    private MockMvc mockMvc;

    @Before
    public void setUp() {
        MessageService messageService = new MessageService(messageRepository, messageCacheRepository);
        mockMvc = MockMvcBuilders.standaloneSetup(new MessageController(messageService))
                .setControllerAdvice(new CustomControllerAdvice())
                .build();
    }

    @Test
    public void test_get_search_returns_bad_request_when_module_missing() throws Exception {
        mockMvc.perform(get("/messages")
                .param("tenantId", TENANT_ID)
                .param("locale", "en_IN"))
                .andExpect(status().isBadRequest())
                .andExpect(content().string(containsString("MODULE_REQUIRED")));
    }

    @Test
    public void test_get_search_returns_bad_request_when_module_blank() throws Exception {
        mockMvc.perform(get("/messages")
                .param("tenantId", TENANT_ID)
                .param("locale", "en_IN")
                .param("module", "  , "))
                .andExpect(status().isBadRequest())
                .andExpect(content().string(containsString("MODULE_REQUIRED")));
    }

    @Test
    public void test_post_v1_search_returns_bad_request_when_module_missing() throws Exception {
        mockMvc.perform(post("/messages/v1/_search")
                .param("tenantId", TENANT_ID)
                .param("locale", "en_IN"))
                .andExpect(status().isBadRequest())
                .andExpect(content().string(containsString("MODULE_REQUIRED")));
    }

    @Test
    public void test_post_v2_search_returns_bad_request_when_module_blank() throws Exception {
        mockMvc.perform(post("/messages/v2/_search")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"messageSearchCriteria\":{\"tenantId\":\"pb\",\"locale\":\"en_IN\",\"module\":\" , \"}}"))
                .andExpect(status().isBadRequest())
                .andExpect(content().string(containsString("MODULE_REQUIRED")));
    }
}