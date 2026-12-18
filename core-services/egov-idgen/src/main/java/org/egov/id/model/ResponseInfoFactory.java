package org.egov.id.model;

import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

/**
 * <h1>ResponseInfoFactory</h1>
 *
 * @author Narendra
 *
 */
@Service
public class ResponseInfoFactory {

	public ResponseInfo createResponseInfoFromRequestInfo(RequestInfo requestInfo, boolean success) {
		String apiId = requestInfo.getApiId();
		String ver = requestInfo.getVer();
		Long ts = requestInfo.getTs();
		String msgId = requestInfo.getMsgId();
		String resMsgId = StringUtils.hasText(msgId) ? msgId + "_res" : "_res";
		ResponseStatusEnum responseStatus = success ? ResponseStatusEnum.SUCCESSFUL : ResponseStatusEnum.FAILED;
		return new ResponseInfo(apiId, ver, ts, resMsgId, msgId, responseStatus);
	}
}