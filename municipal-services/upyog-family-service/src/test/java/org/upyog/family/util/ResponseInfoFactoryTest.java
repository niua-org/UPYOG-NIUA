package org.upyog.family.util;

import org.egov.common.contract.request.RequestInfo;
import org.egov.common.contract.response.ResponseInfo;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ResponseInfoFactoryTest {

  private final ResponseInfoFactory factory = new ResponseInfoFactory();

  @Test
  void createResponseInfoFromRequestInfo_successStatus() {
    RequestInfo requestInfo = RequestInfo.builder()
        .apiId("rainmaker")
        .ver("1.0")
        .ts(1_700_000_000_000L)
        .msgId("req-1")
        .build();

    ResponseInfo response = factory.createResponseInfoFromRequestInfo(requestInfo, true);

    assertEquals("rainmaker", response.getApiId());
    assertEquals("1.0", response.getVer());
    assertEquals(1_700_000_000_000L, response.getTs());
    assertEquals("req-1", response.getMsgId());
    assertEquals("successful", response.getStatus());
    assertNotNull(response.getResMsgId());
    assertTrue(response.getResMsgId().startsWith("uief-family-res-"));
  }

  @Test
  void createResponseInfoFromRequestInfo_failedStatusWhenRequestMissing() {
    ResponseInfo response = factory.createResponseInfoFromRequestInfo(null, false);
    assertEquals("", response.getApiId());
    assertEquals("", response.getVer());
    assertEquals("", response.getMsgId());
    assertEquals("failed", response.getStatus());
    assertNotNull(response.getTs());
  }
}