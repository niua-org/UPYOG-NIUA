package org.upyog.sv.service;

import java.util.List;
import java.util.Map;

import jakarta.validation.Valid;

import org.egov.common.contract.request.RequestInfo;
import org.upyog.sv.web.models.StreetVendingDetail;
import org.upyog.sv.web.models.StreetVendingRequest;
import org.upyog.sv.web.models.StreetVendingSearchCriteria;

import jakarta.validation.constraints.NotNull;

public interface StreetVendingService {

	public StreetVendingDetail createStreetVendingApplication(StreetVendingRequest vendingRequest);

	public List<StreetVendingDetail> getStreetVendingDetails(RequestInfo requestInfo,
			StreetVendingSearchCriteria streetVendingSearchCriteria);

	/**
	 * Fetches a lightweight summary list of street-vending applications for list views
	 * (applicationNo, vendor name, vendingActivity, vendingZone, applicationStatus, validityDate).
	 *
	 * @param requestInfo                 standard UPYOG request metadata
	 * @param streetVendingSearchCriteria search criteria
	 * @return list of summary {@link StreetVendingDetail} records
	 */
	public List<StreetVendingDetail> getStreetVendingSummaryDetails(RequestInfo requestInfo,
			StreetVendingSearchCriteria streetVendingSearchCriteria);

	public StreetVendingDetail updateStreetVendingApplication(StreetVendingRequest vendingRequest);

	public Integer getApplicationsCount(StreetVendingSearchCriteria streetVendingSearchCriteria,
			RequestInfo requestInfo);

	/**
	 * Backfills {@code vendor_uuid}, {@code permanent_address_id}, and {@code correspondence_address_id}
	 * for legacy applications using {@code eg_sv_vendor_detail} and {@code eg_sv_address_detail_archive}.
	 *
	 * @param requestInfo standard UPYOG request metadata
	 * @param tenantId    optional tenant filter
	 * @param limit       maximum number of applications to process
	 * @return summary map with {@code processed}, {@code updated}, and {@code failed} counts
	 */
	public Map<String, Integer> backfillLegacyApplications(RequestInfo requestInfo, String tenantId, int limit);

	public StreetVendingDetail createStreetVendingDraftApplication(StreetVendingRequest vendingRequest);

	public List<StreetVendingDetail> getStreetVendingDraftApplicationDetails(@NotNull RequestInfo requestInfo,
			@Valid StreetVendingSearchCriteria streetVendingSearchCriteria);

	public String deleteStreetVendingDraft(String draftId);

}
