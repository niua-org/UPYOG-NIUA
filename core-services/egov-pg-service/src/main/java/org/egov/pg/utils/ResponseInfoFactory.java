package org.egov.pg.utils;

import org.egov.common.contract.request.RequestInfo;
import org.egov.pg.web.models.ResponseInfo;

public final class ResponseInfoFactory {

    private ResponseInfoFactory() {
    }

    public static ResponseInfo createResponseInfoFromRequestInfo(final RequestInfo requestInfo, final boolean success) {

        final String apiId = requestInfo != null ? requestInfo.getApiId() : "";
        final String ver = requestInfo != null ? requestInfo.getVer() : "";
        Long ts = null;
        if (requestInfo != null) {
            ts = requestInfo.getTs();
        }
        final String resMsgId = requestInfo != null && requestInfo.getMsgId() != null
                ? requestInfo.getMsgId()
                : "";
        final String msgId = requestInfo != null ? requestInfo.getMsgId() : "";
        final ResponseInfo.StatusEnum responseStatus = success ? ResponseInfo.StatusEnum.SUCCESSFUL
                : ResponseInfo.StatusEnum.FAILED;

        return ResponseInfo.builder().apiId(apiId).ver(ver).ts(ts).resMsgId(resMsgId).msgId(msgId)
                .status(responseStatus).build();
    }

}