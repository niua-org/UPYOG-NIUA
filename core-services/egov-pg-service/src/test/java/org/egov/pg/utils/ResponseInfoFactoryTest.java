package org.egov.pg.utils;

import org.egov.common.contract.request.RequestInfo;
import org.egov.pg.web.models.ResponseInfo;
import org.junit.Test;

import static junit.framework.TestCase.assertEquals;

public class ResponseInfoFactoryTest {

    @Test
    public void createResponseInfoFromRequestInfoSuccessTest() {
        RequestInfo requestInfo = new RequestInfo();
        requestInfo.setApiId("org.egov.pg");
        requestInfo.setVer("1.0");
        requestInfo.setMsgId("123");

        ResponseInfo info = ResponseInfoFactory.createResponseInfoFromRequestInfo(requestInfo, true);
        assertEquals("org.egov.pg", info.getApiId());
        assertEquals("1.0", info.getVer());
        assertEquals("123", info.getMsgId());
        assertEquals(ResponseInfo.StatusEnum.SUCCESSFUL, info.getStatus());
    }

    @Test
    public void createResponseInfoFromRequestInfoFailedWhenRequestInfoNullTest() {
        ResponseInfo info = ResponseInfoFactory.createResponseInfoFromRequestInfo(null, false);
        assertEquals("", info.getApiId());
        assertEquals("", info.getVer());
        assertEquals(ResponseInfo.StatusEnum.FAILED, info.getStatus());
    }
}