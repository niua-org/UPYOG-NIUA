package org.upyog.rs.service;

import org.egov.common.contract.request.RequestInfo;
import org.upyog.rs.web.models.waterTanker.WaterTankerBookingDetail;
import org.upyog.rs.web.models.waterTanker.WaterTankerBookingRequest;
import org.upyog.rs.web.models.waterTanker.WaterTankerBookingSearchCriteria;

import digit.models.coremodels.PaymentRequest;

import java.util.List;

public interface WaterTankerService {
	
	public WaterTankerBookingDetail createNewWaterTankerBookingRequest(WaterTankerBookingRequest waterTankerRequest);

	/**
	 * Searches water tanker bookings (summary view).
	 *
	 * @param requestInfo                      the request metadata
	 * @param waterTankerBookingSearchCriteria the search criteria
	 * @return list of matching {@link WaterTankerBookingDetail}
	 */
	public List<WaterTankerBookingDetail> getWaterTankerBookingDetails(RequestInfo requestInfo, WaterTankerBookingSearchCriteria waterTankerBookingSearchCriteria);

	/**
	 * Searches water tanker bookings, optionally enriching full address and decrypted details.
	 *
	 * @param requestInfo                     the request metadata
	 * @param waterTankerBookingSearchCriteria the search criteria
	 * @param detailSearch                    true for {@code /_detailsearch}, false for summary {@code /_search}
	 * @return list of matching {@link WaterTankerBookingDetail}
	 */
	default List<WaterTankerBookingDetail> getWaterTankerBookingDetails(RequestInfo requestInfo,
			WaterTankerBookingSearchCriteria waterTankerBookingSearchCriteria, boolean detailSearch) {
		return getWaterTankerBookingDetails(requestInfo, waterTankerBookingSearchCriteria);
	}

	public Integer getApplicationsCount(WaterTankerBookingSearchCriteria waterTankerBookingSearchCriteria, RequestInfo requestInfo);

	public void updateWaterTankerBooking(PaymentRequest paymentRequest, String applicationStatus);

	public WaterTankerBookingDetail updateWaterTankerBooking(WaterTankerBookingRequest waterTankerRequest, String applicationStatus);


}
