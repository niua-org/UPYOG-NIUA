package org.egov.wf.util;

import static org.assertj.core.api.Assertions.assertThat;

import org.egov.common.contract.request.RequestInfo;
import org.junit.jupiter.api.Test;

class ResponseInfoFactoryTest {

    private final ResponseInfoFactory factory = new ResponseInfoFactory();

    @Test
    void createResponseInfoFromRequestInfoWhenRequestIsNull() {
        assertThat(factory.createResponseInfoFromRequestInfo(null, true).getStatus()).isEqualTo("successful");
        assertThat(factory.createResponseInfoFromRequestInfo(null, false).getStatus()).isEqualTo("failed");
    }

    @Test
    void createResponseInfoFromRequestInfoCopiesMetadata() {
        RequestInfo requestInfo = new RequestInfo();
        requestInfo.setApiId("api");
        requestInfo.setVer("1.0");
        requestInfo.setMsgId("msg");
        requestInfo.setTs(42L);

        var response = factory.createResponseInfoFromRequestInfo(requestInfo, true);

        assertThat(response.getApiId()).isEqualTo("api");
        assertThat(response.getVer()).isEqualTo("1.0");
        assertThat(response.getMsgId()).isEqualTo("msg");
        assertThat(response.getTs()).isEqualTo(42L);
        assertThat(response.getStatus()).isEqualTo("successful");
        assertThat(response.getResMsgId()).isEqualTo("uief87324");
    }
}
