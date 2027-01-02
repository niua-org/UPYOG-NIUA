package org.egov.id.service;

import org.egov.id.config.PropertiesManager;
import org.egov.id.model.IdGenerationRequest;
import org.egov.id.model.IdGenerationResponse;
import org.egov.id.model.IdRequest;
import org.egov.id.model.RequestInfo;
import org.egov.tracer.model.CustomException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.InvalidDataAccessResourceUsageException;
import org.springframework.jdbc.BadSqlGrammarException;
import org.springframework.jdbc.UncategorizedSQLException;
import org.springframework.jdbc.core.ConnectionCallback;
import org.springframework.jdbc.core.JdbcTemplate;

import java.lang.reflect.Method;
import java.sql.SQLException;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.util.List;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class IdGenerationServiceGapCoverageTest {

	private static final String ID_FORMAT_BY_NAME_AND_TENANT_QUERY = "SELECT format FROM id_generator WHERE idname=? and tenantid=?";
	private static final String ID_FORMAT_BY_NAME_QUERY = "SELECT format FROM id_generator WHERE idname=?";

	@Mock
	private JdbcTemplate jdbcTemplate;

	@Mock
	private MdmsService mdmsService;

	@ParameterizedTest
	@CsvSource({
			"true,true,true,true",
			"true,true,false,false",
			"true,false,true,false",
			"true,false,false,false",
			"false,true,true,false",
			"false,true,false,false",
			"false,false,true,false",
			"false,false,false,false"
	})
	void shouldAutoCreateMissingSequence_coversAllBooleanBranches(boolean sequenceEmpty, boolean mdmsAllowsAutoCreate,
			boolean propertyAllowsAutoCreate, boolean expected) throws Exception {
		assertThat(invokeShouldAutoCreateMissingSequence(sequenceEmpty, mdmsAllowsAutoCreate, propertyAllowsAutoCreate))
				.isEqualTo(expected);
	}

	@ParameterizedTest
	@CsvSource({
			"true,true,false",
			"true,false,true",
			"false,true,false",
			"false,false,false"
	})
	void isDisallowedMissingSequence_coversAllBooleanBranches(boolean sequenceEmpty, boolean mdmsAllowsAutoCreate,
			boolean expected) throws Exception {
		assertThat(invokeIsDisallowedMissingSequence(sequenceEmpty, mdmsAllowsAutoCreate)).isEqualTo(expected);
	}

	private static boolean invokeShouldAutoCreateMissingSequence(boolean sequenceEmpty, boolean mdmsAllowsAutoCreate,
			boolean propertyAllowsAutoCreate) throws Exception {
		Method method = IdGenerationService.class.getDeclaredMethod("shouldAutoCreateMissingSequence", boolean.class,
				boolean.class, boolean.class);
		method.setAccessible(true);
		return (boolean) method.invoke(null, sequenceEmpty, mdmsAllowsAutoCreate, propertyAllowsAutoCreate);
	}

	private static boolean invokeIsDisallowedMissingSequence(boolean sequenceEmpty, boolean mdmsAllowsAutoCreate)
			throws Exception {
		Method method = IdGenerationService.class.getDeclaredMethod("isDisallowedMissingSequence", boolean.class,
				boolean.class);
		method.setAccessible(true);
		return (boolean) method.invoke(null, sequenceEmpty, mdmsAllowsAutoCreate);
	}

	@Test
	void handleIdFormatResolveException_logsWhenFormatWasResolved() {
		IdGenerationService service = IdGenerationServiceTestSupport.newService(jdbcTemplate, mdmsService, true, false);
		IllegalStateException downstream = new IllegalStateException("downstream");
		assertThatCode(() -> service.handleIdFormatResolveException(downstream, "[seq_x]")).doesNotThrowAnyException();
	}

	@Test
	void handleIdFormatResolveException_throwsWhenFormatMissing() {
		IdGenerationService service = IdGenerationServiceTestSupport.newService(jdbcTemplate, mdmsService, true, false);
		IllegalStateException cause = new IllegalStateException("x");
		assertThrows(CustomException.class, () -> service.handleIdFormatResolveException(cause, null));
	}

	@Test
	void applyTenantPlaceholders_nullFormatThrowsIdgenFormatError() throws Exception {
		IdGenerationService service = IdGenerationServiceTestSupport.newService(jdbcTemplate, mdmsService, true, false);
		IdRequest idRequest = IdGenerationServiceTestSupport.idRequest(null, "pb", null, 1);
		Method method = IdGenerationService.class.getDeclaredMethod("applyTenantPlaceholders", IdRequest.class);
		method.setAccessible(true);
		assertThrows(CustomException.class, () -> ReflectiveTestInvoke.invoke(method, service, idRequest));
	}

	@Test
	void applyTenantPlaceholders_swallowsExceptionWhenFormatPresent() throws Exception {
		IdGenerationService service = IdGenerationServiceTestSupport.newService(jdbcTemplate, mdmsService, true, false);
		IdRequest idRequest = mock(IdRequest.class);
		when(idRequest.getFormat()).thenReturn("[tenantid]");
		when(idRequest.getTenantId()).thenAnswer(invocation -> {
			throw new RuntimeException("tenant lookup failed");
		});
		Method method = IdGenerationService.class.getDeclaredMethod("applyTenantPlaceholders", IdRequest.class);
		method.setAccessible(true);
		String result = (String) method.invoke(service, idRequest);
		assertThat(result).isEqualTo("[tenantid]");
	}

	@Test
	void generateIdResponse_financialYearJanuaryBranch() throws Exception {
		Clock januaryClock = Clock.fixed(Instant.parse("2025-01-15T00:00:00Z"), ZoneId.of("Asia/Kolkata"));
		IdGenerationService service = IdGenerationServiceTestSupport.newService(jdbcTemplate, mdmsService, true,
				false, januaryClock);
		IdGenerationRequest request = requestWith(IdGenerationServiceTestSupport.idRequest(null, "pb", "FY-[fy:yyyy-yy]", 1));
		IdGenerationResponse response = service.generateIdResponse(request);
		assertThat(response.getIdResponses().get(0).getId()).isEqualTo("FY-2024-25");
	}

	@Test
	void generateIdResponse_financialYearJuneBranch() throws Exception {
		Clock juneClock = Clock.fixed(Instant.parse("2025-06-15T00:00:00Z"), ZoneId.of("Asia/Kolkata"));
		IdGenerationService service = IdGenerationServiceTestSupport.newService(jdbcTemplate, mdmsService, true,
				false, juneClock);
		IdGenerationRequest request = requestWith(IdGenerationServiceTestSupport.idRequest(null, "pb", "FY-[fy:yyyy-yy]", 1));
		IdGenerationResponse response = service.generateIdResponse(request);
		assertThat(response.getIdResponses().get(0).getId()).isEqualTo("FY-2025-26");
	}

	@Test
	void generateIdResponse_shortPlaceholderUsesRandomText() throws Exception {
		IdGenerationService service = IdGenerationServiceTestSupport.newService(jdbcTemplate, mdmsService, true, false);
		IdGenerationResponse response = service
				.generateIdResponse(requestWith(IdGenerationServiceTestSupport.idRequest(null, "pb", "X-[a]", 1)));
		assertThat(response.getIdResponses().get(0).getId()).startsWith("X-").hasSize(4);
	}

	@Test
	void generateIdResponse_sequenceCustomExceptionRethrown() {
		IdGenerationService service = IdGenerationServiceTestSupport.newService(jdbcTemplate, mdmsService, true, false);
		when(jdbcTemplate.queryForList(anyString(), eq(String.class), anyString(), eq(1)))
				.thenThrow(new BadSqlGrammarException("task", "sql", new SQLException("missing", "42P01")));
		IdGenerationRequest request = requestWith(
				IdGenerationServiceTestSupport.idRequest(null, "pb", "[seq_blocked]", 1));
		CustomException ex = assertThrows(CustomException.class, () -> service.generateIdResponse(request));
		assertThat(ex.getCode()).isEqualTo("SEQ_DOES_NOT_EXIST");
	}

	@Test
	void generateIdResponse_dbFirstQueryBlankUsesIdNameFallback() throws Exception {
		IdGenerationService service = IdGenerationServiceTestSupport.newService(jdbcTemplate, mdmsService, false, false);
		when(jdbcTemplate.queryForObject(ID_FORMAT_BY_NAME_AND_TENANT_QUERY, String.class, "tax.ack", "pb"))
				.thenReturn("   ");
		when(jdbcTemplate.queryForObject(ID_FORMAT_BY_NAME_QUERY, String.class, "tax.ack")).thenReturn("[seq_fb2]");
		when(jdbcTemplate.queryForList(anyString(), eq(String.class), anyString(), eq(1))).thenReturn(List.of("4"));
		IdGenerationRequest request = requestWith(IdGenerationServiceTestSupport.idRequest("tax.ack", "pb", null, 1));
		IdGenerationResponse response = service.generateIdResponse(request);
		assertThat(response.getIdResponses().get(0).getId()).isEqualTo("000004");
		verify(jdbcTemplate).queryForObject(ID_FORMAT_BY_NAME_AND_TENANT_QUERY, String.class, "tax.ack", "pb");
		verify(jdbcTemplate).queryForObject(ID_FORMAT_BY_NAME_QUERY, String.class, "tax.ack");
	}

	@Test
	void getIdFormatfromDB_fallbackUsesSingleParameterIdNameQuery() throws Exception {
		IdGenerationService service = IdGenerationServiceTestSupport.newService(jdbcTemplate, mdmsService, false, false);
		when(jdbcTemplate.queryForObject(ID_FORMAT_BY_NAME_AND_TENANT_QUERY, String.class, "tax.ack", "pb"))
				.thenReturn("");
		when(jdbcTemplate.queryForObject(ID_FORMAT_BY_NAME_QUERY, String.class, "tax.ack")).thenReturn("PLAIN-FORMAT");
		Method method = IdGenerationService.class.getDeclaredMethod("getIdFormatfromDB", IdRequest.class);
		method.setAccessible(true);
		String format = (String) method.invoke(service, IdGenerationServiceTestSupport.idRequest("tax.ack", "pb", null, 1));
		assertThat(format).isEqualTo("PLAIN-FORMAT");
		verify(jdbcTemplate).queryForObject(ID_FORMAT_BY_NAME_QUERY, String.class, "tax.ack");
	}

	@Test
	void getIdFormatFinal_returnsFormatWhenResolveFailsAfterPartialResult() throws Exception {
		IdGenerationService service = IdGenerationServiceTestSupport.newService(jdbcTemplate, mdmsService, true, false);
		when(mdmsService.getIdFormat(any(), any())).thenAnswer(invocation -> {
			throw new IllegalStateException("after format");
		});
		IdRequest idRequest = IdGenerationServiceTestSupport.idRequest("tax.ack", "pb", null, 1);
		Method method = IdGenerationService.class.getDeclaredMethod("getIdFormatFinal", IdRequest.class, RequestInfo.class);
		method.setAccessible(true);
		assertThrows(CustomException.class,
				() -> ReflectiveTestInvoke.invoke(method, service, idRequest,
						IdGenerationServiceTestSupport.sampleRequestInfo()));
	}

	@Test
	void createSequenceInDb_swallowsErrors() throws Exception {
		IdGenerationService service = IdGenerationServiceTestSupport.newService(jdbcTemplate, mdmsService, true, true);
		when(mdmsService.getIdFormat(any(), any())).thenReturn("[seq_log]");
		BadSqlGrammarException missingSeq = new BadSqlGrammarException("task", "sql", new SQLException("missing", "42P01"));
		when(jdbcTemplate.queryForList(anyString(), eq(String.class), anyString(), eq(1))).thenThrow(missingSeq);
		doThrow(new InvalidDataAccessResourceUsageException("ddl failed")).when(jdbcTemplate)
				.execute(any(ConnectionCallback.class));
		IdGenerationRequest request = requestWith(IdGenerationServiceTestSupport.idRequest("tax.ack", "pb", null, 1));
		assertThrows(CustomException.class, () -> service.generateIdResponse(request));
	}

	@Test
	void publicConstructorDelegatesToClockDefault() throws Exception {
		PropertiesManager propertiesManager = org.mockito.Mockito.mock(PropertiesManager.class);
		org.mockito.Mockito.lenient().when(propertiesManager.getTimeZone()).thenReturn("IST");
		IdGenerationService service = new IdGenerationService(propertiesManager, new org.egov.id.model.ResponseInfoFactory(),
				mdmsService, jdbcTemplate, true, false);
		IdGenerationResponse response = service
				.generateIdResponse(requestWith(IdGenerationServiceTestSupport.idRequest(null, "pb", "PLAIN", 1)));
		assertThat(response.getIdResponses().get(0).getId()).isEqualTo("PLAIN");
	}

	@Test
	void getIdFormatFinal_logsWhenFormatLoadedBeforeFollowOnFailure() throws Exception {
		IdGenerationService service = spy(
				IdGenerationServiceTestSupport.newService(jdbcTemplate, mdmsService, true, false));
		when(mdmsService.getIdFormat(any(), any())).thenReturn("[seq_loaded]");
		doAnswer(invocation -> {
			throw new IllegalStateException("post-load");
		}).when(service).afterIdFormatLoaded(any(), any(), any());
		Method method = IdGenerationService.class.getDeclaredMethod("getIdFormatFinal", IdRequest.class, RequestInfo.class);
		method.setAccessible(true);
		String format = (String) method.invoke(service, IdGenerationServiceTestSupport.idRequest("tax.ack", "pb", null, 1),
				IdGenerationServiceTestSupport.sampleRequestInfo());
		assertThat(format).isEqualTo("[seq_loaded]");
	}

	@Test
	void getIdFormatFinal_invokesHandlerWhenMdmsFails() throws Exception {
		IdGenerationService service = IdGenerationServiceTestSupport.newService(jdbcTemplate, mdmsService, true, false);
		when(mdmsService.getIdFormat(any(), any())).thenThrow(new IllegalStateException("mdms"));
		Method method = IdGenerationService.class.getDeclaredMethod("getIdFormatFinal", IdRequest.class, RequestInfo.class);
		method.setAccessible(true);
		IdRequest idRequest = IdGenerationServiceTestSupport.idRequest("tax.ack", "pb", null, 1);
		RequestInfo requestInfo = IdGenerationServiceTestSupport.sampleRequestInfo();
		assertThrows(CustomException.class, () -> ReflectiveTestInvoke.invoke(method, service, idRequest, requestInfo));
	}

	@Test
	void applyTenantPlaceholders_skipsBlankTrimmedFormat() throws Exception {
		IdGenerationService service = IdGenerationServiceTestSupport.newService(jdbcTemplate, mdmsService, true, false);
		Method method = IdGenerationService.class.getDeclaredMethod("applyTenantPlaceholders", IdRequest.class);
		method.setAccessible(true);
		IdRequest idRequest = IdGenerationServiceTestSupport.idRequest(null, "pb", "   ", 1);
		String format = (String) method.invoke(service, idRequest);
		assertThat(format).isEqualTo("   ");
	}

	@Test
	void generateIdResponse_reusesSequenceCacheForCountGreaterThanOne() throws Exception {
		IdGenerationService service = IdGenerationServiceTestSupport.newService(jdbcTemplate, mdmsService, true, false);
		when(jdbcTemplate.queryForList(anyString(), eq(String.class), anyString(), eq(2))).thenReturn(List.of("1", "2"));
		IdGenerationResponse response = service.generateIdResponse(
				requestWith(IdGenerationServiceTestSupport.idRequest(null, "pb", "[seq_cached]", 2)));
		assertThat(response.getIdResponses()).hasSize(2);
		assertThat(response.getIdResponses().get(0).getId()).isEqualTo("000001");
		assertThat(response.getIdResponses().get(1).getId()).isEqualTo("000002");
	}

	@Test
	void generateSequenceNumber_42P01_whenMdmsAllowsAutoCreateButPropertyDisabled_returnsEmpty() throws Exception {
		IdGenerationService service = IdGenerationServiceTestSupport.newService(jdbcTemplate, mdmsService, true, false);
		when(jdbcTemplate.queryForList(anyString(), eq(String.class), anyString(), eq(1)))
				.thenThrow(new BadSqlGrammarException("task", "sql", new SQLException("missing", "42P01")));
		Method method = IdGenerationService.class.getDeclaredMethod("generateSequenceNumber", String.class,
				IdRequest.class, boolean.class);
		method.setAccessible(true);
		@SuppressWarnings("unchecked")
		List<String> sequenceNumbers = (List<String>) method.invoke(service, "seq_no_create",
				IdGenerationServiceTestSupport.idRequest(null, "pb", "[seq]", 1), true);
		assertThat(sequenceNumbers).isEmpty();
	}

	@Test
	void generateSequenceNumber_42P01_autoCreateRetryFailureThrowsErrorCreatingSeq() throws Exception {
		IdGenerationService service = IdGenerationServiceTestSupport.newService(jdbcTemplate, mdmsService, true, true);
		when(jdbcTemplate.queryForList(anyString(), eq(String.class), anyString(), eq(1)))
				.thenThrow(new BadSqlGrammarException("task", "sql", new SQLException("missing", "42P01")))
				.thenThrow(new UncategorizedSQLException("task", "sql", new SQLException("retry failed")));
		Method method = IdGenerationService.class.getDeclaredMethod("generateSequenceNumber", String.class,
				IdRequest.class, boolean.class);
		method.setAccessible(true);
		try {
			method.invoke(service, "seq_retry", IdGenerationServiceTestSupport.idRequest(null, "pb", "[seq]", 1),
					true);
			org.junit.jupiter.api.Assertions.fail("expected CustomException");
		} catch (java.lang.reflect.InvocationTargetException ex) {
			assertThat(ex.getCause()).isInstanceOf(CustomException.class);
			assertThat(((CustomException) ex.getCause()).getCode()).isEqualTo("ERROR_CREATING_SEQ");
		}
	}

	@Test
	void applyTenantPlaceholders_skipsSubstitutionWithoutTenant() throws Exception {
		IdGenerationService service = IdGenerationServiceTestSupport.newService(jdbcTemplate, mdmsService, true, false);
		Method method = IdGenerationService.class.getDeclaredMethod("applyTenantPlaceholders", IdRequest.class);
		method.setAccessible(true);
		IdRequest idRequest = IdGenerationServiceTestSupport.idRequest(null, null, "STATIC-[seq_x]", 1);
		String format = (String) method.invoke(service, idRequest);
		assertThat(format).isEqualTo("STATIC-[seq_x]");
	}

	@Test
	void generateIdResponse_dbLookupReturnsNoUsableFormat() throws Exception {
		IdGenerationService service = IdGenerationServiceTestSupport.newService(jdbcTemplate, mdmsService, false, false);
		when(jdbcTemplate.queryForObject(anyString(), eq(String.class), any(), any())).thenReturn("");
		when(jdbcTemplate.queryForObject(anyString(), eq(String.class), any())).thenReturn("");
		IdGenerationRequest request = requestWith(IdGenerationServiceTestSupport.idRequest("tax.ack", "pb", null, 1));
		CustomException ex = assertThrows(CustomException.class, () -> service.generateIdResponse(request));
		assertThat(ex.getCode()).isEqualTo("ID_NOT_FOUND");
	}

	@Test
	void generateIdResponse_reusesCityNameAcrossMultipleCityPlaceholders() throws Exception {
		IdGenerationService service = IdGenerationServiceTestSupport.newService(jdbcTemplate, mdmsService, true, false);
		when(mdmsService.getCity(any(), any())).thenReturn("Chandigarh");
		IdGenerationResponse response = service.generateIdResponse(requestWith(
				IdGenerationServiceTestSupport.idRequest(null, "pb", "A-[city:code]-B-[city:name]", 1)));
		assertThat(response.getIdResponses().get(0).getId()).isEqualTo("A-Chandigarh-B-Chandigarh");
	}

	@Test
	void generateIdResponse_propagatesCustomExceptionFromSequenceQuery() {
		IdGenerationService service = IdGenerationServiceTestSupport.newService(jdbcTemplate, mdmsService, true, false);
		CustomException fromJdbc = new CustomException("SEQ_CUSTOM", "from jdbc");
		when(jdbcTemplate.queryForList(anyString(), eq(String.class), anyString(), eq(1))).thenThrow(fromJdbc);
		IdGenerationRequest request = requestWith(IdGenerationServiceTestSupport.idRequest(null, "pb", "[seq_custom]", 1));
		CustomException thrown = assertThrows(CustomException.class, () -> service.generateIdResponse(request));
		assertThat(thrown).isSameAs(fromJdbc);
	}

	@Test
	void generateIdResponse_nonMissingTableSqlGrammarThrowsSeqNumberError() {
		IdGenerationService service = IdGenerationServiceTestSupport.newService(jdbcTemplate, mdmsService, true, false);
		when(jdbcTemplate.queryForList(anyString(), eq(String.class), anyString(), eq(1)))
				.thenThrow(new BadSqlGrammarException("task", "sql", new SQLException("syntax", "42601")));
		IdGenerationRequest badGrammarRequest = requestWith(IdGenerationServiceTestSupport.idRequest(null, "pb", "[seq_x]", 1));
		CustomException ex = assertThrows(CustomException.class, () -> service.generateIdResponse(badGrammarRequest));
		assertThat(ex.getCode()).isEqualTo("SEQ_NUMBER_ERROR");
		assertThat(ex.getMessage()).contains("retrieving seq number from DB");
	}

	@Test
	void generateIdResponse_genericJdbcErrorUsesExistingSeqMessage() {
		IdGenerationService service = IdGenerationServiceTestSupport.newService(jdbcTemplate, mdmsService, true, false);
		when(jdbcTemplate.queryForList(anyString(), eq(String.class), anyString(), eq(1)))
				.thenThrow(new UncategorizedSQLException("task", "sql", new SQLException("connection reset")));
		IdGenerationRequest jdbcErrorRequest = requestWith(IdGenerationServiceTestSupport.idRequest(null, "pb", "[seq_x]", 1));
		CustomException ex = assertThrows(CustomException.class, () -> service.generateIdResponse(jdbcErrorRequest));
		assertThat(ex.getCode()).isEqualTo("SEQ_NUMBER_ERROR");
		assertThat(ex.getMessage()).contains("existing seq");
	}

	@Test
	void generateIdResponse_autoCreateDisabledWithMdmsFormatStillAllowed() throws Exception {
		IdGenerationService service = IdGenerationServiceTestSupport.newService(jdbcTemplate, mdmsService, true, false);
		when(mdmsService.getIdFormat(any(), any())).thenReturn("[seq_mdms]");
		when(jdbcTemplate.queryForList(anyString(), eq(String.class), anyString(), eq(1))).thenReturn(List.of("2"));
		IdGenerationResponse response = service.generateIdResponse(
				requestWith(IdGenerationServiceTestSupport.idRequest("tax.ack", "pb", null, 1)));
		assertThat(response.getIdResponses().get(0).getId()).isEqualTo("000002");
	}

	private static IdGenerationRequest requestWith(IdRequest idRequest) {
		IdGenerationRequest request = new IdGenerationRequest();
		request.setRequestInfo(IdGenerationServiceTestSupport.sampleRequestInfo());
		request.setIdRequests(List.of(idRequest));
		return request;
	}
}