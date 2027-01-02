package org.egov.id.service;

import org.egov.id.config.PropertiesManager;
import org.egov.id.model.IdRequest;
import org.egov.id.model.RequestInfo;
import org.egov.id.model.ResponseInfo;
import org.egov.id.model.ResponseInfoFactory;
import org.egov.id.model.ResponseStatusEnum;
import java.time.Clock;

import org.mockito.Mockito;
import org.springframework.jdbc.core.JdbcTemplate;

final class IdGenerationServiceTestSupport {

	private IdGenerationServiceTestSupport() {
	}

	static IdGenerationService newService(JdbcTemplate jdbcTemplate, MdmsService mdmsService, boolean fromMdms,
			boolean autoCreateSeq) {
		return newService(jdbcTemplate, mdmsService, fromMdms, autoCreateSeq, null);
	}

	static IdGenerationService newService(JdbcTemplate jdbcTemplate, MdmsService mdmsService, boolean fromMdms,
			boolean autoCreateSeq, Clock clock) {
		PropertiesManager propertiesManager = Mockito.mock(PropertiesManager.class);
		Mockito.lenient().when(propertiesManager.getTimeZone()).thenReturn("IST");
		ResponseInfoFactory responseInfoFactory = new ResponseInfoFactory();
		return new IdGenerationService(propertiesManager, responseInfoFactory, mdmsService, jdbcTemplate, fromMdms,
				autoCreateSeq, clock);
	}

	static RequestInfo sampleRequestInfo() {
		RequestInfo requestInfo = new RequestInfo();
		requestInfo.setApiId("api");
		requestInfo.setVer("1.0");
		requestInfo.setTs(1L);
		requestInfo.setAction("create");
		requestInfo.setMsgId("msg-1");
		return requestInfo;
	}

	static IdRequest idRequest(String idName, String tenantId, String format, Integer count) {
		IdRequest request = new IdRequest();
		request.setIdName(idName);
		request.setTenantId(tenantId);
		request.setFormat(format);
		request.setCount(count);
		return request;
	}

	static ResponseInfo successfulResponseInfo() {
		return new ResponseInfo("api", "1.0", 1L, "msg-1_res", "msg-1", ResponseStatusEnum.SUCCESSFUL);
	}
}