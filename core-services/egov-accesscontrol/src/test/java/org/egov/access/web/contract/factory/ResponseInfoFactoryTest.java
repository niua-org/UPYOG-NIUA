package org.egov.access.web.contract.factory;

import org.egov.common.contract.request.RequestInfo;
import org.egov.common.contract.response.ResponseInfo;
import org.junit.Test;

import static org.egov.access.testsupport.FixedTestClock.DATE;

import static org.assertj.core.api.Assertions.assertThat;

public class ResponseInfoFactoryTest {

    @Test
    public void buildsResponseInfoFromRequestInfo() {
        RequestInfo requestInfo = new RequestInfo();
        requestInfo.setVer("1.0");
        requestInfo.setTs(DATE);
        requestInfo.setMsgId("m1");

        ResponseInfo responseInfo = new ResponseInfoFactory().createResponseInfoFromRequestInfo(requestInfo, true);
        assertThat(responseInfo.getStatus()).isEqualTo("successful");
        assertThat(responseInfo.getApiId()).isEqualTo("org.egov.accesscontrol");
    }

    @Test
    public void buildsFailedResponseWhenRequestMissing() {
        ResponseInfo responseInfo = new ResponseInfoFactory().createResponseInfoFromRequestInfo(null, false);
        assertThat(responseInfo.getStatus()).isEqualTo("failed");
    }
}