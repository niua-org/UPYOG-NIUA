package org.upyog.sv.repository;

import java.util.List;

import digit.models.coremodels.user.AddressV2;
import org.upyog.sv.web.models.StreetVendingDetail;

/**
 * Repository for querying and updating legacy street-vending applications during backfill.
 */
public interface StreetVendingBackfillRepository {

	/**
	 * Finds legacy applications missing {@code vendor_uuid} or address IDs.
	 *
	 * @param tenantId optional tenant filter; null/blank fetches across all tenants
	 * @param limit    maximum number of candidate rows to return
	 * @return list of candidate {@link StreetVendingDetail} records
	 */
	List<StreetVendingDetail> findApplicationsNeedingBackfill(String tenantId, int limit);

	/**
	 * Counts legacy applications still missing {@code vendor_uuid} or address IDs.
	 *
	 * @param tenantId optional tenant filter; null/blank counts across all tenants
	 * @return number of pending applications
	 */
	int countApplicationsNeedingBackfill(String tenantId);

	/**
	 * Fetches archived addresses for a legacy {@code eg_sv_vendor_detail.id}.
	 *
	 * @param vendorRowId legacy vendor row ID
	 * @return list of archived {@link AddressV2} records
	 */
	List<AddressV2> findArchiveAddressesByVendorId(String vendorRowId);

	/**
	 * Updates backfilled {@code vendor_uuid} and address IDs on {@code eg_sv_street_vending_detail}.
	 *
	 * @param applicationId           target application ID
	 * @param vendorUuid              resolved {@code egov-user} UUID
	 * @param permanentAddressId      resolved permanent address ID
	 * @param correspondenceAddressId resolved correspondence address ID
	 */
	void updateBackfilledIds(String applicationId, String vendorUuid, Long permanentAddressId,
			Long correspondenceAddressId);
}
