package org.egov.id.service;

import org.egov.id.model.IdRequest;
import org.egov.id.model.RequestInfo;
import org.egov.mdms.model.MdmsResponse;
import org.egov.mdms.service.MdmsClientService;
import org.egov.tracer.model.CustomException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.HashMap;
import java.util.Map;

import net.minidev.json.JSONArray;
import net.minidev.json.JSONObject;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class MdmsServiceTest {

	@Mock
	private MdmsClientService mdmsClientService;

	@InjectMocks
	private MdmsService mdmsService;

	@Test
	void getMasterData_returnsResponseFromClient() {
		MdmsResponse mdmsResponse = new MdmsResponse();
		when(mdmsClientService.getMaster(any(), eq("42"), any())).thenReturn(mdmsResponse);

		RequestInfo requestInfo = new RequestInfo();
		assertThat(mdmsService.getMasterData(requestInfo, "42", new HashMap<>())).isSameAs(mdmsResponse);
		verify(mdmsClientService).getMaster(any(), eq("42"), any());
	}

	@ParameterizedTest
	@NullSource
	void getCity_throwsWhenMdmsResponseMissingTenantData(MdmsResponse mdmsResponse) {
		when(mdmsClientService.getMaster(any(), any(), any())).thenReturn(mdmsResponse);

		RequestInfo requestInfo = new RequestInfo();
		IdRequest idRequest = new IdRequest();
		assertThrows(CustomException.class, () -> mdmsService.getCity(requestInfo, idRequest));
	}

	@Test
	void getCity_throwsWhenResponseHasNoTenantPayload() {
		when(mdmsClientService.getMaster(any(), any(), any())).thenReturn(new MdmsResponse());

		RequestInfo requestInfo = new RequestInfo();
		IdRequest idRequest = new IdRequest();
		assertThrows(CustomException.class, () -> mdmsService.getCity(requestInfo, idRequest));
	}

	@Test
	void getCity_rethrowsCustomExceptionFromClient() {
		when(mdmsClientService.getMaster(any(), any(), any())).thenThrow(new CustomException("tenants", "error"));

		RequestInfo requestInfo = new RequestInfo();
		IdRequest idRequest = new IdRequest();
		assertThrows(CustomException.class, () -> mdmsService.getCity(requestInfo, idRequest));
	}

	@Test
	void getIdFormat_returnsNullForEmptyResponse() {
		when(mdmsClientService.getMaster(any(), any(), any())).thenReturn(new MdmsResponse());

		RequestInfo requestInfo = new RequestInfo();
		IdRequest idRequest = new IdRequest();
		assertNull(mdmsService.getIdFormat(requestInfo, idRequest));
	}

	@Test
	void getIdFormat_returnsNullWhenMdmsClientReturnsNull() {
		when(mdmsClientService.getMaster(any(), any(), any())).thenReturn(null);

		RequestInfo requestInfo = new RequestInfo();
		IdRequest idRequest = new IdRequest();
		assertNull(mdmsService.getIdFormat(requestInfo, idRequest));
	}

	@Test
	void getIdFormat_clientCustomExceptionBubblesAsParsingError() {
		when(mdmsClientService.getMaster(any(), any(), any())).thenThrow(new CustomException("tenants", "error"));

		RequestInfo requestInfo = new RequestInfo();
		IdRequest idRequest = new IdRequest();
		assertThrows(CustomException.class, () -> mdmsService.getIdFormat(requestInfo, idRequest));
	}

	@Test
	void getMasterData_acceptsNullRequestInfo() {
		MdmsResponse mdmsResponse = new MdmsResponse();
		when(mdmsClientService.getMaster(any(), eq("42"), any())).thenReturn(mdmsResponse);

		assertThat(mdmsService.getMasterData(null, "42", new HashMap<>())).isSameAs(mdmsResponse);
	}

	@Test
	void getIdFormat_acceptsNullRequestInfo() {
		when(mdmsClientService.getMaster(any(), any(), any())).thenReturn(new MdmsResponse());

		IdRequest idRequest = new IdRequest();
		assertNull(mdmsService.getIdFormat(null, idRequest));
	}

	@Test
	void getMasterData_throwsWhenRequestInfoConversionFails() {
		RequestInfo requestInfo = new RequestInfo();
		try (var mocked = org.mockito.Mockito.mockStatic(RequestInfo.class)) {
			mocked.when(() -> RequestInfo.toCommonRequestInfo(requestInfo))
					.thenThrow(new java.io.IOException("io"));
			org.egov.tracer.model.CustomException ex = org.junit.jupiter.api.Assertions
					.assertThrows(org.egov.tracer.model.CustomException.class,
							() -> mdmsService.getMasterData(requestInfo, "42", null));
			org.assertj.core.api.Assertions.assertThat(ex.getCode()).isEqualTo("PARSING ERROR");
		}
	}

	@Test
	void getCity_throwsParsingErrorWhenMdmsCallFails() {
		JSONObject tenantRow = new JSONObject();
		tenantRow.put("city", "not-a-map");
		JSONArray tenants = new JSONArray();
		tenants.add(tenantRow);
		Map<String, Map<String, JSONArray>> mdmsRes = new HashMap<>();
		mdmsRes.put("tenant", Map.of("tenants", tenants));
		MdmsResponse mdmsResponse = new MdmsResponse();
		mdmsResponse.setMdmsRes(mdmsRes);
		when(mdmsClientService.getMaster(any(), any(), any())).thenReturn(mdmsResponse);

		RequestInfo requestInfo = new RequestInfo();
		IdRequest idRequest = new IdRequest();
		assertThrows(CustomException.class, () -> mdmsService.getCity(requestInfo, idRequest));
	}
}