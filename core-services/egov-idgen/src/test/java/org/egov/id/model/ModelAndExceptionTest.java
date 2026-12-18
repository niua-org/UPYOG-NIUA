package org.egov.id.model;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class ModelAndExceptionTest {

	@Test
	void requestInfo_toCommonRequestInfo_roundTrip() throws Exception {
		RequestInfo requestInfo = new RequestInfo();
		requestInfo.setApiId("api");
		requestInfo.setVer("1.0");
		requestInfo.setTs(1L);
		requestInfo.setAction("create");
		requestInfo.setMsgId("msg");

		org.egov.common.contract.request.RequestInfo common = RequestInfo.toCommonRequestInfo(requestInfo);

		assertThat(common.getApiId()).isEqualTo("api");
		assertThat(common.getMsgId()).isEqualTo("msg");
	}

	@Test
	void exceptionModels_exposeValues() {
		RequestInfo requestInfo = new RequestInfo();
		InvalidIDFormatException invalid = new InvalidIDFormatException("invalid", requestInfo);
		IDSeqOverflowException overflow = new IDSeqOverflowException("overflow", requestInfo);
		IDSeqNotFoundException notFound = new IDSeqNotFoundException("missing", requestInfo);
		CityCodeNotFoundException city = new CityCodeNotFoundException("city", requestInfo);

		assertThat(invalid.getCustomMsg()).isEqualTo("invalid");
		assertThat(overflow.getRequestInfo()).isSameAs(requestInfo);
		assertThat(notFound.getCustomMsg()).isEqualTo("missing");
		assertThat(city.getRequestInfo()).isSameAs(requestInfo);
	}

	@Test
	void responseStatusEnum_values() {
		assertThat(ResponseStatusEnum.SUCCESSFUL).isNotNull();
		assertThat(ResponseStatusEnum.FAILED).isNotNull();
		assertThat(ResponseStatusEnum.valueOf("SUCCESSFUL")).isEqualTo(ResponseStatusEnum.SUCCESSFUL);
		assertThat(ResponseStatusEnum.fromValue("SUCCESSFUL")).isEqualTo(ResponseStatusEnum.SUCCESSFUL);
		assertThat(ResponseStatusEnum.fromValue("UNKNOWN")).isNull();
		assertThat(ResponseStatusEnum.SUCCESSFUL.toString()).isEqualTo("SUCCESSFUL");
		assertThat(ResponseStatusEnum.FAILED.toString()).isEqualTo("FAILED");
	}

	@Test
	void errorResAndTenantRole_defaults() {
		ErrorRes errorRes = new ErrorRes();
		errorRes.setErrors(new java.util.ArrayList<>());
		TenantRole tenantRole = new TenantRole();
		tenantRole.setTenantId("pb");
		tenantRole.setRoles(new java.util.ArrayList<>());

		assertThat(errorRes.getErrors()).isEmpty();
		assertThat(tenantRole.getRoles()).isEmpty();
	}
}