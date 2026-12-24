package org.egov.id.service;

import org.egov.id.model.IdRequest;
import org.egov.id.model.RequestInfo;
import org.egov.mdms.model.MdmsResponse;
import org.egov.mdms.service.MdmsClientService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import net.minidev.json.JSONArray;
import net.minidev.json.JSONObject;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class MdmsServiceSuccessTest {

	@Mock
	private MdmsClientService mdmsClientService;

	@InjectMocks
	private MdmsService mdmsService;

	@Test
	void getCityAndIdFormat_fromSuccessfulMdmsResponse() throws Exception {
		RequestInfo requestInfo = new RequestInfo();
		IdRequest idRequest = new IdRequest("tax.ack", "pb.amritsar", null, 1);

		JSONObject tenantRow = new JSONObject();
		tenantRow.put("city", new JSONObject(Map.of("code", "AMR")));
		JSONArray tenants = new JSONArray();
		tenants.add(tenantRow);
		JSONObject formatRow = new JSONObject();
		formatRow.put("format", "[seq_ack]");
		JSONArray formats = new JSONArray();
		formats.add(formatRow);
		Map<String, Map<String, JSONArray>> mdmsRes = new HashMap<>();
		mdmsRes.put("tenant", Map.of("tenants", tenants));
		mdmsRes.put("common-masters", Map.of("IdFormat", formats));
		MdmsResponse mdmsResponse = new MdmsResponse();
		mdmsResponse.setMdmsRes(mdmsRes);
		when(mdmsClientService.getMaster(any(), eq("pb.amritsar"), any())).thenReturn(mdmsResponse);

		assertThat(mdmsService.getCity(requestInfo, idRequest)).isEqualTo("AMR");
		assertThat(mdmsService.getIdFormat(requestInfo, idRequest)).isEqualTo("[seq_ack]");

		verify(mdmsClientService, org.mockito.Mockito.times(2)).getMaster(any(), eq("pb.amritsar"), any());
	}
}