package org.egov.id.model;

import lombok.Getter;

@Getter
public class CityCodeNotFoundException extends RuntimeException {

	private static final long serialVersionUID = 1L;

	private final String customMsg;

	private final transient RequestInfo requestInfo;

	public CityCodeNotFoundException(String customMsg, RequestInfo requestInfo) {
		this.customMsg = customMsg;
		this.requestInfo = requestInfo;
	}
}