package org.egov.id.model;

import lombok.Getter;

/**
 * <h1>IDSeqNotFoundException</h1>
 *
 * @author Pavan Kumar kamma
 *
 */
@Getter
public class IDSeqNotFoundException extends RuntimeException {

	private static final long serialVersionUID = 1L;

	private final String customMsg;

	private final transient RequestInfo requestInfo;

	public IDSeqNotFoundException(String customMsg, RequestInfo requestInfo) {
		this.customMsg = customMsg;
		this.requestInfo = requestInfo;
	}
}