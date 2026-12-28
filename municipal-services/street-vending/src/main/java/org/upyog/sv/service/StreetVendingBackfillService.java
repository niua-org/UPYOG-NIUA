package org.upyog.sv.service;

import java.util.Map;

import org.egov.common.contract.request.RequestInfo;

/**
 * Service for backfilling {@code vendor_uuid}, {@code permanent_address_id}, and
 * {@code correspondence_address_id} on legacy street-vending applications.
 */
public interface StreetVendingBackfillService {

	/**
	 * Backfills legacy street-vending applications from {@code eg_sv_vendor_detail}
	 * and {@code eg_sv_address_detail_archive}.
	 *
	 * @param requestInfo request metadata
	 * @param tenantId    optional tenant filter (null/blank processes all tenants)
	 * @param limit       maximum number of applications to process
	 * @param autoCreate  whether to auto-create missing users in {@code egov-user}
	 * @return summary counts ({@code processed}, {@code updated}, {@code failed})
	 */
	Map<String, Integer> backfillLegacyApplications(RequestInfo requestInfo, String tenantId, int limit,
			boolean autoCreate);

	/**
	 * Returns the count of legacy street-vending applications still needing backfill.
	 *
	 * @param requestInfo request metadata
	 * @param tenantId    optional tenant filter (null/blank counts across all tenants)
	 * @return count of pending applications
	 */
	int getPendingBackfillCount(RequestInfo requestInfo, String tenantId);
}
