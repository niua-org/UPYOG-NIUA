package org.egov.nationaldashboardingest.utils;

import org.egov.common.contract.request.RequestInfo;
import org.egov.common.contract.response.ResponseInfo;

public final class ResponseInfoFactory {

    private static final String DEFAULT_RES_MSG_ID = "uief87324";

    private ResponseInfoFactory() {
    }

    public static ResponseInfo createResponseInfoFromRequestInfo(final RequestInfo requestInfo, final boolean success) {

        final String apiId = requestInfo != null ? requestInfo.getApiId() : "";
        final String ver = requestInfo != null ? requestInfo.getVer() : "";
        Long ts = null;
        if (requestInfo != null) {
            ts = requestInfo.getTs();
        }
        final String msgId = requestInfo != null ? requestInfo.getMsgId() : "";

        return ResponseInfo.builder()
                .apiId(apiId)
                .ver(ver)
                .ts(ts)
                .resMsgId(DEFAULT_RES_MSG_ID)
                .msgId(msgId)
                .status(success ? "successful" : "failed")
                .build();
    }
}