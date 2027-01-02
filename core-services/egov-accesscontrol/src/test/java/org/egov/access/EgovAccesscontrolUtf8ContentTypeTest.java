package org.egov.access;

import org.egov.access.domain.model.Action;
import org.egov.access.domain.service.ActionService;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.junit4.SpringRunner;
import org.springframework.test.web.servlet.MockMvc;

import java.nio.charset.StandardCharsets;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@RunWith(SpringRunner.class)
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.MOCK)
@AutoConfigureMockMvc
public class EgovAccesscontrolUtf8ContentTypeTest {

    private static final String HINDI_LABEL = "शिकायत";

    @Autowired
    private MockMvc mockMvc;

    @MockBean
    private ActionService actionService;

    @Test
    public void searchResponseUsesApplicationJsonAndPreservesHindiText() throws Exception {
        when(actionService.getAllMDMSActions(any())).thenReturn(
                List.of(Action.builder().name("complaint").displayName(HINDI_LABEL).url("/u").build()));

        String body = new Resources().getFileContents("actionListRequest.json");

        var result = mockMvc.perform(post("/v1/actions/_search").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE))
                .andExpect(jsonPath("$.actions[0].displayName").value(HINDI_LABEL))
                .andReturn();

        String responseBody = result.getResponse().getContentAsString(StandardCharsets.UTF_8);
        assertThat(responseBody).contains(HINDI_LABEL);
    }
}