package org.egov.id;

import org.egov.PtIdGenerationApplication;
import org.egov.id.model.IdGenerationResponse;
import org.egov.id.model.IdResponse;
import org.egov.id.service.IdGenerationService;
import org.egov.mdms.service.MdmsClientService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(classes = PtIdGenerationApplication.class)
@AutoConfigureMockMvc
@TestPropertySource(properties = {
		"spring.autoconfigure.exclude=org.springframework.boot.autoconfigure.jdbc.DataSourceAutoConfiguration,org.springframework.boot.autoconfigure.flyway.FlywayAutoConfiguration",
		"mdms.service.host=http://localhost/"
})
class EgovIdgenApiSmokeTest {

	@Autowired
	private MockMvc mockMvc;

	@MockBean
	private IdGenerationService idGenerationService;

	@MockBean
	private MdmsClientService mdmsClientService;

	@MockBean
	private JdbcTemplate jdbcTemplate;

	@Test
	void postGenerate_returnsOkWithId() throws Exception {
		IdGenerationResponse response = new IdGenerationResponse();
		IdResponse idResponse = new IdResponse();
		idResponse.setId("SMOKE-001");
		response.setIdResponses(List.of(idResponse));
		when(idGenerationService.generateIdResponse(any())).thenReturn(response);

		String payload = """
				{
				  "RequestInfo": {
				    "apiId": "api",
				    "ver": "1.0",
				    "ts": 1,
				    "action": "create",
				    "msgId": "smoke"
				  },
				  "idRequests": [
				    {
				      "idName": "smoke.id",
				      "tenantId": "pb",
				      "format": "SMOKE"
				    }
				  ]
				}
				""";

		mockMvc.perform(post("/id/_generate").contentType(MediaType.APPLICATION_JSON).content(payload))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.idResponses[0].id").value("SMOKE-001"));
	}
}