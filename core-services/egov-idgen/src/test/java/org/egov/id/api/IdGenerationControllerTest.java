package org.egov.id.api;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.egov.id.model.IdGenerationRequest;
import org.egov.id.model.IdGenerationResponse;
import org.egov.id.model.IdResponse;
import org.egov.id.model.RequestInfo;
import org.egov.id.service.IdGenerationService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@ExtendWith(MockitoExtension.class)
class IdGenerationControllerTest {

	@Mock
	private IdGenerationService idGenerationService;

	@InjectMocks
	private IdGenerationController idGenerationController;

	private MockMvc mockMvc;

	@BeforeEach
	void setUp() {
		mockMvc = MockMvcBuilders.standaloneSetup(idGenerationController).build();
	}

	@Test
	void generateIdResponse_returnsServicePayload() throws Exception {
		IdGenerationResponse serviceResponse = new IdGenerationResponse();
		IdResponse idResponse = new IdResponse();
		idResponse.setId("ID-001");
		serviceResponse.setIdResponses(List.of(idResponse));
		when(idGenerationService.generateIdResponse(any())).thenReturn(serviceResponse);

		IdGenerationRequest body = new IdGenerationRequest();
		RequestInfo requestInfo = new RequestInfo();
		requestInfo.setApiId("api");
		requestInfo.setVer("1.0");
		requestInfo.setTs(1L);
		requestInfo.setAction("create");
		requestInfo.setMsgId("msg");
		body.setRequestInfo(requestInfo);
		body.setIdRequests(List.of());

		mockMvc.perform(post("/id/_generate").contentType(MediaType.APPLICATION_JSON)
				.content(new ObjectMapper().writeValueAsString(body)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.idResponses[0].id").value("ID-001"));
	}
}