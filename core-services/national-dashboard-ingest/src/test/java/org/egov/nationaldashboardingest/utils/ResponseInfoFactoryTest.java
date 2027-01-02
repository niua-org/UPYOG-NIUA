package org.egov.nationaldashboardingest.utils;

import org.egov.common.contract.request.RequestInfo;
import org.egov.common.contract.response.ResponseInfo;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class ResponseInfoFactoryTest {

    @Test
    void buildsResponseFromRequestInfo() {
        RequestInfo requestInfo = RequestInfo.builder().apiId("a").ver("1").msgId("m").ts(10L).build();
        ResponseInfo success = ResponseInfoFactory.createResponseInfoFromRequestInfo(requestInfo, true);
        assertEquals("a", success.getApiId());
        assertEquals("successful", success.getStatus());

        ResponseInfo failed = ResponseInfoFactory.createResponseInfoFromRequestInfo(null, false);
        assertEquals("failed", failed.getStatus());
        assertEquals("", failed.getApiId());
    }
}