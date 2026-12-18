package org.egov.id.service;

import org.egov.id.model.IdGenerationRequest;
import org.egov.id.model.IdRequest;
import org.egov.tracer.model.CustomException;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.List;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertThrows;

@ExtendWith(MockitoExtension.class)
class IdGenerationServiceTest {

	@Mock
	private JdbcTemplate jdbcTemplate;

	@Mock
	private MdmsService mdmsService;

	static Stream<IdRequest> emptyFormatRequests() {
		return Stream.of(
				IdGenerationServiceTestSupport.idRequest(null, "pb", null, 1),
				IdGenerationServiceTestSupport.idRequest("id", "pb", null, 1),
				new IdRequest());
	}

	@ParameterizedTest
	@MethodSource("emptyFormatRequests")
	void generateIdResponse_throwsWhenFormatUnavailable(IdRequest idRequest) {
		IdGenerationService service = IdGenerationServiceTestSupport.newService(jdbcTemplate, mdmsService, true, false);
		IdGenerationRequest request = new IdGenerationRequest();
		request.setRequestInfo(IdGenerationServiceTestSupport.sampleRequestInfo());
		request.setIdRequests(List.of(idRequest));

		assertThrows(CustomException.class, () -> service.generateIdResponse(request));
	}
}