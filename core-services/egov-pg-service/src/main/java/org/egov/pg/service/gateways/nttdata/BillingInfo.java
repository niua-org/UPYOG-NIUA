package org.egov.pg.service.gateways.nttdata;

/** Optional NTT OTS billing nested object; fields added when required by API responses. */
public class BillingInfo {

	private String details;

	public String getBillingInfo() {
		return details;
	}

	public void setBillingInfo(String billingInfo) {
		this.details = billingInfo;
	}
}