package org.egov.id.service;

import org.egov.id.model.IdGenerationRequest;
import org.egov.id.model.IdGenerationResponse;
import org.egov.id.model.IdRequest;
import org.egov.tracer.model.CustomException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.InvalidDataAccessResourceUsageException;
import org.springframework.dao.EmptyResultDataAccessException;
import org.springframework.jdbc.BadSqlGrammarException;
import org.springframework.jdbc.UncategorizedSQLException;
import org.springframework.jdbc.core.ConnectionCallback;
import org.springframework.jdbc.core.JdbcTemplate;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.util.Collections;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class IdGenerationServiceCoverageTest {

	@Mock
	private JdbcTemplate jdbcTemplate;

	@Mock
	private MdmsService mdmsService;

	@Test
	void generateIdResponse_withStaticFormatAndSequence() {
		IdGenerationService service = IdGenerationServiceTestSupport.newService(jdbcTemplate, mdmsService, true, false);
		when(jdbcTemplate.queryForList(anyString(), eq(String.class), anyString(), eq(1))).thenReturn(List.of("7"));
		IdRequest idRequest = IdGenerationServiceTestSupport.idRequest(null, "pb.amritsar", "[seq_ack]", 1);
		idRequest.setFormat("[seq_ack]");
		IdGenerationRequest request = new IdGenerationRequest();
		request.setRequestInfo(IdGenerationServiceTestSupport.sampleRequestInfo());
		request.setIdRequests(List.of(idRequest));

		IdGenerationResponse response = service.generateIdResponse(request);

		assertThat(response.getIdResponses()).hasSize(1);
		assertThat(response.getIdResponses().get(0).getId()).isEqualTo("000007");
		assertThat(response.getResponseInfo().getResMsgId()).isEqualTo("msg-1_res");
	}

	@Test
	void generateIdResponse_resolvesFormatFromMdms() {
		IdGenerationService service = IdGenerationServiceTestSupport.newService(jdbcTemplate, mdmsService, true, false);
		when(mdmsService.getIdFormat(any(), any())).thenReturn("[seq_mdms]");
		when(jdbcTemplate.queryForList(anyString(), eq(String.class), anyString(), eq(2))).thenReturn(List.of("1", "2"));
		IdRequest idRequest = IdGenerationServiceTestSupport.idRequest("tax.ack", "pb", null, 2);
		IdGenerationRequest request = new IdGenerationRequest();
		request.setRequestInfo(IdGenerationServiceTestSupport.sampleRequestInfo());
		request.setIdRequests(List.of(idRequest));

		IdGenerationResponse response = service.generateIdResponse(request);

		assertThat(response.getIdResponses()).extracting("id").containsExactly("000001", "000002");
		verify(mdmsService).getIdFormat(any(), any());
	}

	@Test
	void throwsWhenFormatMissing() {
		IdGenerationService service = IdGenerationServiceTestSupport.newService(jdbcTemplate, mdmsService, true, false);
		IdGenerationRequest request = requestWith(IdGenerationServiceTestSupport.idRequest(null, "pb", "  ", 1));
		assertThrows(CustomException.class, () -> service.generateIdResponse(request));
	}

	@Test
	void rejectsAutoCreateWhenNotFromMdmsName() {
		IdGenerationService service = IdGenerationServiceTestSupport.newService(jdbcTemplate, mdmsService, true, true);
		when(jdbcTemplate.queryForList(anyString(), eq(String.class), anyString(), eq(1)))
				.thenThrow(new BadSqlGrammarException("task", "sql", new SQLException("missing", "42P01")));
		IdGenerationRequest request = requestWith(
				IdGenerationServiceTestSupport.idRequest(null, "pb", "[seq_plain]", 1));
		CustomException ex = assertThrows(CustomException.class, () -> service.generateIdResponse(request));
		assertThat(ex.getCode()).isEqualTo("SEQ_DOES_NOT_EXIST");
	}

	@Test
	void invalidRegexThrows() {
		IdGenerationService service = IdGenerationServiceTestSupport.newService(jdbcTemplate, mdmsService, true, false);
		IdGenerationRequest request = requestWith(IdGenerationServiceTestSupport.idRequest(null, "pb", "[(a]", 1));
		assertThrows(CustomException.class, () -> service.generateIdResponse(request));
	}

	private IdGenerationRequest requestWith(IdRequest idRequest) {
		IdGenerationRequest request = new IdGenerationRequest();
		request.setRequestInfo(IdGenerationServiceTestSupport.sampleRequestInfo());
		request.setIdRequests(List.of(idRequest));
		return request;
	}

	@Test
	void generateIdResponse_formatFromDatabaseWhenMdmsDisabled() {
		IdGenerationService service = IdGenerationServiceTestSupport.newService(jdbcTemplate, mdmsService, false, false);
		when(jdbcTemplate.queryForObject(anyString(), eq(String.class), any(), any())).thenReturn("[seq_db]");
		when(jdbcTemplate.queryForList(anyString(), eq(String.class), anyString(), eq(1))).thenReturn(List.of("3"));
		IdRequest idRequest = IdGenerationServiceTestSupport.idRequest("tax.ack", "pb", null, 1);
		IdGenerationRequest request = new IdGenerationRequest();
		request.setRequestInfo(IdGenerationServiceTestSupport.sampleRequestInfo());
		request.setIdRequests(List.of(idRequest));

		IdGenerationResponse response = service.generateIdResponse(request);

		assertThat(response.getIdResponses().get(0).getId()).isEqualTo("000003");
	}

	@Test
	void generateIdResponse_autoCreatesSequenceWhenEnabled() throws Exception {
		IdGenerationService service = IdGenerationServiceTestSupport.newService(jdbcTemplate, mdmsService, true, true);
		when(mdmsService.getIdFormat(any(), any())).thenReturn("[seq_new]");
		BadSqlGrammarException missingSeq = new BadSqlGrammarException("task", "sql", new SQLException("missing", "42P01"));
		when(jdbcTemplate.queryForList(anyString(), eq(String.class), anyString(), eq(1)))
				.thenThrow(missingSeq)
				.thenReturn(List.of("9"));
		Connection connection = mock(Connection.class);
		PreparedStatement ddlStatement = mock(PreparedStatement.class);
		when(connection.prepareStatement(contains("CREATE SEQUENCE"))).thenReturn(ddlStatement);
		doAnswer(invocation -> {
			ConnectionCallback<?> callback = invocation.getArgument(0);
			callback.doInConnection(connection);
			return null;
		}).when(jdbcTemplate).execute(any(ConnectionCallback.class));
		IdRequest idRequest = IdGenerationServiceTestSupport.idRequest("tax.ack", "pb", null, 1);
		IdGenerationRequest request = new IdGenerationRequest();
		request.setRequestInfo(IdGenerationServiceTestSupport.sampleRequestInfo());
		request.setIdRequests(List.of(idRequest));

		IdGenerationResponse response = service.generateIdResponse(request);

		assertThat(response.getIdResponses().get(0).getId()).isEqualTo("000009");
		verify(ddlStatement).setString(1, "seq_new");
		verify(ddlStatement).execute();
	}

	@Test
	void generateIdResponse_mdmsCustomExceptionPropagatesWithoutSwallowing() {
		IdGenerationService service = IdGenerationServiceTestSupport.newService(jdbcTemplate, mdmsService, true, false);
		when(mdmsService.getIdFormat(any(), any()))
				.thenThrow(new CustomException("PARSING ERROR", "Failed to get formatid from MDMS"));
		IdGenerationRequest request = requestWith(
				IdGenerationServiceTestSupport.idRequest("tax.ack", "pb", null, 1));
		CustomException ex = assertThrows(CustomException.class, () -> service.generateIdResponse(request));
		assertThat(ex.getCode()).isEqualTo("PARSING ERROR");
	}

	@Test
	void generateIdResponse_substitutesFinancialAndCalendarYear() {
		IdGenerationService service = IdGenerationServiceTestSupport.newService(jdbcTemplate, mdmsService, true, false);
		String format = "FY-[fy:yyyy-yyyy]-CY-[cy:cy:yyyy]";
		IdRequest idRequest = IdGenerationServiceTestSupport.idRequest(null, "pb", format, 1);
		IdGenerationRequest request = new IdGenerationRequest();
		request.setRequestInfo(IdGenerationServiceTestSupport.sampleRequestInfo());
		request.setIdRequests(List.of(idRequest));

		IdGenerationResponse response = service.generateIdResponse(request);

		assertThat(response.getIdResponses().get(0).getId()).contains("FY-").contains("-CY-");
	}

	@Test
	void generateIdResponse_includesCityFromMdms() {
		IdGenerationService service = IdGenerationServiceTestSupport.newService(jdbcTemplate, mdmsService, true, false);
		when(mdmsService.getCity(any(), any())).thenReturn("AMR");
		when(jdbcTemplate.queryForList(anyString(), eq(String.class), anyString(), eq(1))).thenReturn(List.of("1"));
		IdRequest idRequest = IdGenerationServiceTestSupport
				.idRequest(null, "pb.amritsar", "PB-[city]-[seq_c]", 1);
		IdGenerationRequest request = new IdGenerationRequest();
		request.setRequestInfo(IdGenerationServiceTestSupport.sampleRequestInfo());
		request.setIdRequests(List.of(idRequest));

		IdGenerationResponse response = service.generateIdResponse(request);

		assertThat(response.getIdResponses().get(0).getId()).isEqualTo("PB-AMR-000001");
	}

	@Test
	void generateIdResponse_tenantTokenReplacement() {
		IdGenerationService service = IdGenerationServiceTestSupport.newService(jdbcTemplate, mdmsService, true, false);
		when(jdbcTemplate.queryForList(anyString(), eq(String.class), anyString(), eq(1))).thenReturn(List.of("1"));
		IdRequest idRequest = IdGenerationServiceTestSupport.idRequest(null, "pb.amritsar",
				"[tenantid]-[tenant_id]-[TENANT_ID]-[seq_a]", 1);
		IdGenerationRequest request = new IdGenerationRequest();
		request.setRequestInfo(IdGenerationServiceTestSupport.sampleRequestInfo());
		request.setIdRequests(List.of(idRequest));

		IdGenerationResponse response = service.generateIdResponse(request);

		assertThat(response.getIdResponses().get(0).getId())
				.isEqualTo("pb.amritsar-pb_amritsar-PB_AMRITSAR-000001");
	}


	@Test
	void generateIdResponse_mdmsLookupFailureWithoutFormat() {
		IdGenerationService service = IdGenerationServiceTestSupport.newService(jdbcTemplate, mdmsService, true, false);
		when(mdmsService.getIdFormat(any(), any())).thenThrow(new IllegalStateException("mdms down"));
		IdRequest idRequest = IdGenerationServiceTestSupport.idRequest("tax.ack", "pb", null, 1);
		IdGenerationRequest request = new IdGenerationRequest();
		request.setRequestInfo(IdGenerationServiceTestSupport.sampleRequestInfo());
		request.setIdRequests(List.of(idRequest));

		assertThrows(CustomException.class, () -> service.generateIdResponse(request));
	}

	@Test
	void generateIdResponse_sequenceSqlGrammarOtherThanMissingTable() {
		IdGenerationService service = IdGenerationServiceTestSupport.newService(jdbcTemplate, mdmsService, true, false);
		when(jdbcTemplate.queryForList(anyString(), eq(String.class), anyString(), eq(1)))
				.thenThrow(new BadSqlGrammarException("task", "sql", new SQLException("syntax", "42601")));
		IdRequest idRequest = IdGenerationServiceTestSupport.idRequest(null, "pb", "[seq_x]", 1);
		IdGenerationRequest request = new IdGenerationRequest();
		request.setRequestInfo(IdGenerationServiceTestSupport.sampleRequestInfo());
		request.setIdRequests(List.of(idRequest));

		assertThrows(CustomException.class, () -> service.generateIdResponse(request));
	}

	@Test
	void generateIdResponse_dbFormatLookupSwallowsErrors() {
		IdGenerationService service = IdGenerationServiceTestSupport.newService(jdbcTemplate, mdmsService, false, false);
		when(jdbcTemplate.queryForObject(anyString(), eq(String.class), any(), any()))
				.thenThrow(new EmptyResultDataAccessException(1));
		IdRequest idRequest = IdGenerationServiceTestSupport.idRequest("tax.ack", "pb", "STATIC-[d{2}]", 1);
		IdGenerationRequest request = new IdGenerationRequest();
		request.setRequestInfo(IdGenerationServiceTestSupport.sampleRequestInfo());
		request.setIdRequests(List.of(idRequest));

		IdGenerationResponse response = service.generateIdResponse(request);

		assertThat(response.getIdResponses().get(0).getId()).startsWith("STATIC-");
	}

	@Test
	void generateIdResponse_genericJdbcFailure() {
		IdGenerationService service = IdGenerationServiceTestSupport.newService(jdbcTemplate, mdmsService, true, false);
		when(jdbcTemplate.queryForList(anyString(), eq(String.class), anyString(), eq(1)))
				.thenThrow(new UncategorizedSQLException("task", "sql", new SQLException("jdbc")));
		IdRequest idRequest = IdGenerationServiceTestSupport.idRequest(null, "pb", "[seq_x]", 1);
		IdGenerationRequest request = new IdGenerationRequest();
		request.setRequestInfo(IdGenerationServiceTestSupport.sampleRequestInfo());
		request.setIdRequests(List.of(idRequest));

		assertThrows(CustomException.class, () -> service.generateIdResponse(request));
	}

	@Test
	void generateIdResponse_invalidFinancialYearPattern() {
		IdGenerationService service = IdGenerationServiceTestSupport.newService(jdbcTemplate, mdmsService, true, false);
		IdRequest idRequest = IdGenerationServiceTestSupport.idRequest(null, "pb", "[fy:@@@]", 1);
		IdGenerationRequest request = new IdGenerationRequest();
		request.setRequestInfo(IdGenerationServiceTestSupport.sampleRequestInfo());
		request.setIdRequests(List.of(idRequest));

		assertThrows(CustomException.class, () -> service.generateIdResponse(request));
	}

	@Test
	void generateIdResponse_autoCreateFailsAfterMissingSequence() {
		IdGenerationService service = IdGenerationServiceTestSupport.newService(jdbcTemplate, mdmsService, true, true);
		when(mdmsService.getIdFormat(any(), any())).thenReturn("[seq_fail]");
		BadSqlGrammarException missingSeq = new BadSqlGrammarException("task", "sql", new SQLException("missing", "42P01"));
		when(jdbcTemplate.queryForList(anyString(), eq(String.class), anyString(), eq(1))).thenThrow(missingSeq);
		doThrow(new InvalidDataAccessResourceUsageException("create failed")).when(jdbcTemplate)
				.execute(any(ConnectionCallback.class));
		IdRequest idRequest = IdGenerationServiceTestSupport.idRequest("tax.ack", "pb", null, 1);
		IdGenerationRequest request = new IdGenerationRequest();
		request.setRequestInfo(IdGenerationServiceTestSupport.sampleRequestInfo());
		request.setIdRequests(List.of(idRequest));

		assertThrows(CustomException.class, () -> service.generateIdResponse(request));
	}

	@Test
	void generateIdResponse_multipleIdsInOneRequest() {
		IdGenerationService service = IdGenerationServiceTestSupport.newService(jdbcTemplate, mdmsService, true, false);
		when(jdbcTemplate.queryForList(anyString(), eq(String.class), anyString(), eq(1)))
				.thenReturn(List.of("1"))
				.thenReturn(List.of("2"));
		IdRequest first = IdGenerationServiceTestSupport.idRequest(null, "pb", "[seq_a]", 1);
		IdRequest second = IdGenerationServiceTestSupport.idRequest(null, "pb", "[seq_b]", 1);
		IdGenerationRequest request = new IdGenerationRequest();
		request.setRequestInfo(IdGenerationServiceTestSupport.sampleRequestInfo());
		request.setIdRequests(List.of(first, second));

		IdGenerationResponse response = service.generateIdResponse(request);

		assertThat(response.getIdResponses()).hasSize(2);
		assertThat(response.getIdResponses().get(0).getId()).isEqualTo("000001");
		assertThat(response.getIdResponses().get(1).getId()).isEqualTo("000002");
	}

	@Test
	void generateIdResponse_readsFormatFromDbFallbackQuery() {
		IdGenerationService service = IdGenerationServiceTestSupport.newService(jdbcTemplate, mdmsService, false, false);
		when(jdbcTemplate.queryForObject(anyString(), eq(String.class), any(), any())).thenReturn("");
		when(jdbcTemplate.queryForObject(anyString(), eq(String.class), any())).thenReturn("[seq_fb]");
		when(jdbcTemplate.queryForList(anyString(), eq(String.class), anyString(), eq(1))).thenReturn(List.of("2"));
		IdRequest idRequest = IdGenerationServiceTestSupport.idRequest("tax.ack", "pb", null, 1);
		IdGenerationRequest request = new IdGenerationRequest();
		request.setRequestInfo(IdGenerationServiceTestSupport.sampleRequestInfo());
		request.setIdRequests(List.of(idRequest));

		IdGenerationResponse response = service.generateIdResponse(request);

		assertThat(response.getIdResponses().get(0).getId()).isEqualTo("000002");
	}

	@Test
	void generateIdResponse_randomTextWithExplicitLength() {
		IdGenerationService service = IdGenerationServiceTestSupport.newService(jdbcTemplate, mdmsService, true, false);
		IdRequest idRequest = IdGenerationServiceTestSupport.idRequest(null, "pb", "R-[d{4}]", 1);
		IdGenerationRequest request = new IdGenerationRequest();
		request.setRequestInfo(IdGenerationServiceTestSupport.sampleRequestInfo());
		request.setIdRequests(List.of(idRequest));

		IdGenerationResponse response = service.generateIdResponse(request);

		assertThat(response.getIdResponses().get(0).getId()).startsWith("R-").hasSize(6);
	}

	@Test
	void generateIdResponse_defaultCountWhenNull() {
		IdGenerationService service = IdGenerationServiceTestSupport.newService(jdbcTemplate, mdmsService, true, false);
		when(jdbcTemplate.queryForList(anyString(), eq(String.class), anyString(), eq(1))).thenReturn(Collections.singletonList("4"));
		IdRequest idRequest = IdGenerationServiceTestSupport.idRequest(null, "pb", "[seq_default]", null);
		IdGenerationRequest request = new IdGenerationRequest();
		request.setRequestInfo(IdGenerationServiceTestSupport.sampleRequestInfo());
		request.setIdRequests(List.of(idRequest));

		IdGenerationResponse response = service.generateIdResponse(request);

		assertThat(response.getIdResponses().get(0).getId()).isEqualTo("000004");
	}
}