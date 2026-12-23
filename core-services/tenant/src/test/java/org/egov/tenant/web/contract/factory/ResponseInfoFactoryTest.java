package org.egov.tenant.web.contract.factory;

import org.egov.common.contract.request.RequestInfo;
import org.egov.common.contract.response.ResponseInfo;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class ResponseInfoFactoryTest {

    private final ResponseInfoFactory factory = new ResponseInfoFactory();

    @Test
    void createResponseInfo_whenRequestInfoNull_usesEmptyMetadata() {
        ResponseInfo info = factory.createResponseInfoFromRequestInfo(null, true);

        assertThat(info.getApiId()).isEmpty();
        assertThat(info.getVer()).isEmpty();
        assertThat(info.getMsgId()).isEmpty();
        assertThat(info.getTs()).isNull();
        assertThat(info.getResMsgId()).isEqualTo("uief87324");
        assertThat(info.getStatus()).isEqualTo("successful");
    }

    @Test
    void createResponseInfo_whenRequestInfoWithoutTimestamp() {
        RequestInfo requestInfo = RequestInfo.builder().apiId("tenant").ver("1.0").msgId("msg").build();

        ResponseInfo info = factory.createResponseInfoFromRequestInfo(requestInfo, true);

        assertThat(info.getTs()).isNull();
        assertThat(info.getStatus()).isEqualTo("successful");
    }

    @Test
    void createResponseInfo_whenSuccessFalse_marksFailed() {
        RequestInfo requestInfo = RequestInfo.builder().apiId("tenant").ver("1.0").msgId("msg").ts(42L).build();

        ResponseInfo info = factory.createResponseInfoFromRequestInfo(requestInfo, false);

        assertThat(info.getApiId()).isEqualTo("tenant");
        assertThat(info.getVer()).isEqualTo("1.0");
        assertThat(info.getMsgId()).isEqualTo("msg");
        assertThat(info.getTs()).isEqualTo(42L);
        assertThat(info.getStatus()).isEqualTo("failed");
    }
}