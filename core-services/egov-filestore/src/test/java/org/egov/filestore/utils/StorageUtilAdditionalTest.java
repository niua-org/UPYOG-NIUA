package org.egov.filestore.utils;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import org.egov.common.contract.request.RequestInfo;
import org.egov.tracer.model.CustomException;
import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;

class StorageUtilAdditionalTest {

	@Test
	void getRequestInfo_nullReturnsEmptyRequestInfo() {
		StorageUtil util = new StorageUtil(mock(ObjectMapper.class));
		RequestInfo info = util.getRequestInfo(null);
		assertNotNull(info);
	}

	@Test
	void getRequestInfo_deserializationErrorThrows() throws Exception {
		ObjectMapper mapper = mock(ObjectMapper.class);
		when(mapper.readValue(any(String.class), eq(RequestInfo.class)))
				.thenThrow(new JsonProcessingException("bad json") {
					private static final long serialVersionUID = 1L;
				});
		StorageUtil util = new StorageUtil(mapper);
		CustomException ex = assertThrows(CustomException.class, () -> util.getRequestInfo("{"));
		assertEquals("INVALID_REQ_INFO", ex.getCode());
	}
}