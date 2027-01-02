package org.egov.id.service;

import org.egov.id.model.IdGenerationRequest;
import org.egov.id.model.IdRequest;
import org.egov.tracer.model.CustomException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.jdbc.BadSqlGrammarException;
import org.springframework.jdbc.core.JdbcTemplate;

import java.lang.reflect.Method;
import java.sql.SQLException;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class IdGenerationServiceBranchesTest {

	@Mock
	private JdbcTemplate jdbcTemplate;

	@Mock
	private MdmsService mdmsService;

	@ParameterizedTest
	@CsvSource({
			"pb, ",
			"pb, '   '"
	})
	void generateIdResponse_rejectsMissingFormat(String tenantId, String format) {
		IdGenerationService service = IdGenerationServiceTestSupport.newService(jdbcTemplate, mdmsService, true, false);
		IdRequest idRequest = IdGenerationServiceTestSupport.idRequest("name", tenantId, format, 1);
		IdGenerationRequest request = new IdGenerationRequest();
		request.setRequestInfo(IdGenerationServiceTestSupport.sampleRequestInfo());
		request.setIdRequests(List.of(idRequest));

		CustomException ex = assertThrows(CustomException.class, () -> service.generateIdResponse(request));
		org.assertj.core.api.Assertions.assertThat(ex.getCode()).isEqualTo("ID_NOT_FOUND");
	}

	@Test
	void generateIdResponse_seqDoesNotExistWhenAutoCreateDisallowed() {
		IdGenerationService service = IdGenerationServiceTestSupport.newService(jdbcTemplate, mdmsService, true, false);
		when(jdbcTemplate.queryForList(anyString(), eq(String.class), anyString(), eq(1)))
				.thenThrow(new BadSqlGrammarException("task", "sql", new SQLException("missing", "42P01")));
		IdRequest idRequest = IdGenerationServiceTestSupport.idRequest(null, "pb", "[seq_missing]", 1);
		IdGenerationRequest request = new IdGenerationRequest();
		request.setRequestInfo(IdGenerationServiceTestSupport.sampleRequestInfo());
		request.setIdRequests(List.of(idRequest));

		assertThrows(CustomException.class, () -> service.generateIdResponse(request));
	}

	@Test
	void generateIdResponse_invalidCalendarYearPattern() {
		IdGenerationService service = IdGenerationServiceTestSupport.newService(jdbcTemplate, mdmsService, true, false);
		IdRequest idRequest = IdGenerationServiceTestSupport.idRequest(null, "pb", "[cy:not-a-valid-pattern-###]", 1);
		IdGenerationRequest request = new IdGenerationRequest();
		request.setRequestInfo(IdGenerationServiceTestSupport.sampleRequestInfo());
		request.setIdRequests(List.of(idRequest));

		assertThrows(CustomException.class, () -> service.generateIdResponse(request));
	}

	@Test
	void requireSafeSequenceName_rejectsBlankName() throws NoSuchMethodException {
		Method method = IdGenerationService.class.getDeclaredMethod("requireSafeSequenceName", String.class);
		method.setAccessible(true);
		assertThrows(CustomException.class, () -> ReflectiveTestInvoke.invoke(method, null, "  "));
	}

	@Test
	void generateIdResponse_rejectsUnsafeSequenceNameInFormat() {
		IdGenerationService service = IdGenerationServiceTestSupport.newService(jdbcTemplate, mdmsService, true, false);
		IdRequest idRequest = IdGenerationServiceTestSupport.idRequest(null, "pb", "[seq_bad-name]", 1);
		IdGenerationRequest request = new IdGenerationRequest();
		request.setRequestInfo(IdGenerationServiceTestSupport.sampleRequestInfo());
		request.setIdRequests(List.of(idRequest));

		CustomException ex = assertThrows(CustomException.class, () -> service.generateIdResponse(request));
		org.assertj.core.api.Assertions.assertThat(ex.getCode()).isEqualTo("SEQ_NUMBER_ERROR");
	}

	@Test
	void generateIdResponse_blankFormatAfterTenantSubstitution() {
		IdGenerationService service = IdGenerationServiceTestSupport.newService(jdbcTemplate, mdmsService, true, false);
		IdRequest idRequest = IdGenerationServiceTestSupport.idRequest(null, "pb", "   ", 1);
		IdGenerationRequest request = new IdGenerationRequest();
		request.setRequestInfo(IdGenerationServiceTestSupport.sampleRequestInfo());
		request.setIdRequests(List.of(idRequest));

		assertThrows(CustomException.class, () -> service.generateIdResponse(request));
	}
}