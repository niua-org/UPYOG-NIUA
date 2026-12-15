package org.egov.web.controller;

import org.egov.domain.service.MessageService;
import org.egov.persistence.repository.MessageCacheRepository;
import org.egov.persistence.repository.MessageRepository;
import org.egov.domain.model.MessageSearchCriteria;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.mockito.Mock;
import org.mockito.junit.MockitoJUnitRunner;
import org.springframework.http.MediaType;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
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

    private MessageService messageService;

    @Before
    public void setUp() {
        messageService = new MessageService(messageRepository, messageCacheRepository);
        ReflectionTestUtils.setField(messageService, "maxModulesPerRequest", 25);
        ReflectionTestUtils.setField(messageService, "maxModuleNameLength", 255);
        mockMvc = MockMvcBuilders.standaloneSetup(new MessageController(messageService))
                .setControllerAdvice(new CustomControllerAdvice(null))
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

    @Test
    public void test_get_search_missing_module_includes_module_param() throws Exception {
        mockMvc.perform(get("/messages")
                .param("tenantId", TENANT_ID)
                .param("locale", "en_IN"))
                .andExpect(status().isBadRequest())
                .andExpect(content().string(containsString("MODULE_REQUIRED")))
                .andExpect(content().string(containsString("\"module\"")));
    }

    @Test
    public void test_get_search_missing_locale_does_not_use_module_required_code() throws Exception {
        mockMvc.perform(get("/messages")
                .param("tenantId", TENANT_ID)
                .param("module", "rainmaker"))
                .andExpect(status().isBadRequest())
                .andExpect(content().string(not(containsString("MODULE_REQUIRED"))));
    }

    @Test
    public void test_get_search_empty_module_string_returns_module_required() throws Exception {
        mockMvc.perform(get("/messages")
                .param("tenantId", TENANT_ID)
                .param("locale", "en_IN")
                .param("module", ""))
                .andExpect(status().isBadRequest())
                .andExpect(content().string(containsString("MODULE_REQUIRED")));
    }

    @Test
    public void test_search_returns_tracer_errors_shape_for_module_required() throws Exception {
        mockMvc.perform(get("/messages")
                .param("tenantId", TENANT_ID)
                .param("locale", "en_IN"))
                .andExpect(status().isBadRequest())
                .andExpect(content().string(containsString("\"Errors\"")))
                .andExpect(content().string(containsString("MODULE_REQUIRED")));
    }

    @Test
    public void test_search_returns_bad_request_when_too_many_modules() throws Exception {
        ReflectionTestUtils.setField(messageService, "maxModulesPerRequest", 2);
        mockMvc.perform(get("/messages")
                .param("tenantId", TENANT_ID)
                .param("locale", "en_IN")
                .param("module", "a,b,c"))
                .andExpect(status().isBadRequest())
                .andExpect(content().string(containsString("TOO_MANY_MODULES")));
    }

    @Test
    public void test_search_returns_bad_request_when_module_name_too_long() throws Exception {
        ReflectionTestUtils.setField(messageService, "maxModuleNameLength", 4);
        mockMvc.perform(get("/messages")
                .param("tenantId", TENANT_ID)
                .param("locale", "en_IN")
                .param("module", "toolong"))
                .andExpect(status().isBadRequest())
                .andExpect(content().string(containsString("INVALID_MODULE")));
    }

    @Test
    public void test_v2_search_returns_bad_request_when_too_many_modules() throws Exception {
        ReflectionTestUtils.setField(messageService, "maxModulesPerRequest", 1);
        mockMvc.perform(post("/messages/v2/_search")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"messageSearchCriteria\":{\"tenantId\":\"pb\",\"locale\":\"en_IN\",\"module\":\"a,b\"}}"))
                .andExpect(status().isBadRequest())
                .andExpect(content().string(containsString("TOO_MANY_MODULES")));
    }
}