package org.egov.id.model;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class ResponseInfoFactoryTest {

	private final ResponseInfoFactory factory = new ResponseInfoFactory();

	@Test
	void createResponseInfoFromRequestInfo_success() {
		RequestInfo requestInfo = new RequestInfo();
		requestInfo.setApiId("api");
		requestInfo.setVer("1.0");
		requestInfo.setTs(42L);
		requestInfo.setMsgId("message-id");

		ResponseInfo responseInfo = factory.createResponseInfoFromRequestInfo(requestInfo, true);

		assertThat(responseInfo.getApiId()).isEqualTo("api");
		assertThat(responseInfo.getVer()).isEqualTo("1.0");
		assertThat(responseInfo.getTs()).isEqualTo(42L);
		assertThat(responseInfo.getMsgId()).isEqualTo("message-id");
		assertThat(responseInfo.getResMsgId()).isEqualTo("uief87324");
		assertThat(responseInfo.getStatus()).isEqualTo(ResponseStatusEnum.SUCCESSFUL);
	}

	@Test
	void createResponseInfoFromRequestInfo_failureStatus() {
		RequestInfo requestInfo = new RequestInfo();
		requestInfo.setMsgId(" ");

		ResponseInfo responseInfo = factory.createResponseInfoFromRequestInfo(requestInfo, false);

		assertThat(responseInfo.getResMsgId()).isEqualTo("uief87324");
		assertThat(responseInfo.getStatus()).isEqualTo(ResponseStatusEnum.FAILED);
	}
}