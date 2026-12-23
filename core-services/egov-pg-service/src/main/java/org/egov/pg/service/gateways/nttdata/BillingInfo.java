package org.egov.pg.service.gateways.nttdata;

/** Optional NTT OTS billing nested object; fields added when required by API responses. */
public class BillingInfo {

	private String billingInfo;

	public String getBillingInfo() {
		return billingInfo;
	}

	public void setBillingInfo(String billingInfo) {
		this.billingInfo = billingInfo;
	}
}