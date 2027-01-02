package org.egov.id.service;

import org.egov.id.model.IdRequest;
import org.egov.id.model.RequestInfo;
import org.egov.mdms.model.MdmsResponse;
import org.egov.mdms.service.MdmsClientService;
import org.egov.tracer.model.CustomException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.io.IOException;
import java.lang.reflect.Method;
import java.util.HashMap;
import java.util.Map;

import net.minidev.json.JSONArray;
import net.minidev.json.JSONObject;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class MdmsServiceGapCoverageTest {

	@Mock
	private MdmsClientService mdmsClientService;

	@InjectMocks
	private MdmsService mdmsService;

	@Test
	void getMasterData_throwsWhenSerializationFails() {
		RequestInfo requestInfo = new RequestInfo();
		try (var mocked = mockStatic(RequestInfo.class)) {
			mocked.when(() -> RequestInfo.toCommonRequestInfo(requestInfo)).thenThrow(new IOException("io"));
			CustomException ex = assertThrows(CustomException.class,
					() -> mdmsService.getMasterData(requestInfo, "pb", new HashMap<>()));
			assertThat(ex.getCode()).isEqualTo("PARSING ERROR");
		}
	}

	@Test
	void resolveCityCode_throwsWhenMapAccessFails() {
		Map<String, String> throwingMap = new HashMap<>() {
			@Override
			public String get(Object key) {
				throw new IllegalStateException("boom");
			}
		};
		assertThrows(CustomException.class, () -> mdmsService.resolveCityCode(throwingMap));
	}

	@Test
	void resolveCityCode_throwsWhenCityMissing() {
		assertThrows(CustomException.class, () -> mdmsService.resolveCityCode(Map.of()));
	}

	@Test
	void resolveCityCode_throwsWhenMdmsMapNull() {
		assertThrows(CustomException.class, () -> mdmsService.resolveCityCode(null));
	}

	@Test
	void resolveIdFormat_throwsWhenMapAccessFails() {
		Map<String, String> throwingMap = new HashMap<>() {
			@Override
			public String get(Object key) {
				throw new IllegalStateException("boom");
			}
		};
		assertThrows(CustomException.class, () -> mdmsService.resolveIdFormat(throwingMap));
	}

	@Test
	void resolveIdFormat_returnsNullWhenValuesMissing() {
		assertNull(mdmsService.resolveIdFormat(null));
		assertNull(mdmsService.resolveIdFormat(new HashMap<>()));
	}

	@Test
	void hasTenantCityData_coversNegativeBranches() {
		MdmsResponse emptyRes = new MdmsResponse();
		emptyRes.setMdmsRes(new HashMap<>());
		assertFalse(MdmsService.hasTenantCityData(emptyRes));

		Map<String, Map<String, JSONArray>> mdmsRes = new HashMap<>();
		mdmsRes.put("tenant", new HashMap<>());
		emptyRes.setMdmsRes(mdmsRes);
		assertFalse(MdmsService.hasTenantCityData(emptyRes));

		mdmsRes.get("tenant").put("tenants", new JSONArray());
		assertFalse(MdmsService.hasTenantCityData(emptyRes));

		JSONArray withNull = new JSONArray();
		withNull.add(null);
		mdmsRes.get("tenant").put("tenants", withNull);
		assertFalse(MdmsService.hasTenantCityData(emptyRes));
	}

	@Test
	void hasFormatData_coversNegativeBranches() {
		MdmsResponse response = new MdmsResponse();
		response.setMdmsRes(new HashMap<>());
		assertFalse(MdmsService.hasFormatData(response));

		Map<String, Map<String, JSONArray>> mdmsRes = new HashMap<>();
		mdmsRes.put("common-masters", new HashMap<>());
		response.setMdmsRes(mdmsRes);
		assertFalse(MdmsService.hasFormatData(response));

		mdmsRes.get("common-masters").put("IdFormat", new JSONArray());
		assertFalse(MdmsService.hasFormatData(response));

		JSONArray withNull = new JSONArray();
		withNull.add(null);
		mdmsRes.get("common-masters").put("IdFormat", withNull);
		assertFalse(MdmsService.hasFormatData(response));
	}

	@Test
	void doMdmsServiceCall_throwsWhenMasterDataUnavailable() {
		RequestInfo requestInfo = new RequestInfo();
		IdRequest idRequest = new IdRequest("tax.ack", "pb", null, 1);
		try (var mocked = mockStatic(RequestInfo.class)) {
			mocked.when(() -> RequestInfo.toCommonRequestInfo(requestInfo)).thenThrow(new IOException("io"));
			CustomException thrown = assertThrows(CustomException.class, () -> invokeDoMdms(requestInfo, idRequest));
			assertThat(thrown.getCode()).isEqualTo("PARSING ERROR");
		}
	}

	@Test
	void doMdmsServiceCall_returnsEmptyMapWhenMasterDataMissing() {
		when(mdmsClientService.getMaster(any(), any(), any())).thenReturn(null);

		RequestInfo requestInfo = new RequestInfo();
		IdRequest idRequest = new IdRequest("tax.ack", "pb", null, 1);
		Map<String, String> result = invokeDoMdms(requestInfo, idRequest);
		assertThat(result).isEmpty();
	}

	@Test
	void doMdmsServiceCall_returnsPartialMapWhenOnlyFormatPresent() {
		JSONObject formatRow = new JSONObject();
		formatRow.put("format", "[seq_x]");
		JSONArray formats = new JSONArray();
		formats.add(formatRow);
		Map<String, Map<String, JSONArray>> mdmsRes = new HashMap<>();
		mdmsRes.put("common-masters", Map.of("IdFormat", formats));
		MdmsResponse mdmsResponse = new MdmsResponse();
		mdmsResponse.setMdmsRes(mdmsRes);
		when(mdmsClientService.getMaster(any(), any(), any())).thenReturn(mdmsResponse);

		RequestInfo requestInfo = new RequestInfo();
		IdRequest idRequest = new IdRequest("tax.ack", "pb", null, 1);
		Map<String, String> result = invokeDoMdms(requestInfo, idRequest);
		assertThat(result).containsEntry("IdFormat", "[seq_x]").containsEntry("tenants", null);
	}

	@SuppressWarnings("unchecked")
	private Map<String, String> invokeDoMdms(RequestInfo requestInfo, IdRequest idRequest) {
		Method method;
		try {
			method = MdmsService.class.getDeclaredMethod("doMdmsServiceCall", RequestInfo.class, IdRequest.class);
		} catch (NoSuchMethodException ex) {
			throw new IllegalStateException(ex);
		}
		method.setAccessible(true);
		return (Map<String, String>) ReflectiveTestInvoke.invoke(method, mdmsService, requestInfo, idRequest);
	}
}