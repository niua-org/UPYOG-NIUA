package org.upyog.sv.repository.querybuilder;

import org.springframework.stereotype.Component;

/**
 * SQL query definitions for backfilling legacy street-vending applications
 * from {@code eg_sv_vendor_detail} and {@code eg_sv_address_detail_archive}.
 */
@Component
public class StreetVendingBackfillQueryBuilder {

	/** Query to fetch legacy applications missing {@code vendor_uuid} or address IDs (all tenants). */
	public static final String BACKFILL_APPLICATIONS_QUERY = "SELECT application_id, tenant_id, application_no, vendor_uuid, permanent_address_id, correspondence_address_id "
			+ "FROM eg_sv_street_vending_detail "
			+ "WHERE (vendor_uuid IS NULL OR permanent_address_id IS NULL OR correspondence_address_id IS NULL) "
			+ "ORDER BY createdtime ASC, application_id ASC LIMIT ?";

	/** Query to fetch legacy applications missing {@code vendor_uuid} or address IDs (filtered by tenant). */
	public static final String BACKFILL_APPLICATIONS_WITH_TENANT_QUERY = "SELECT application_id, tenant_id, application_no, vendor_uuid, permanent_address_id, correspondence_address_id "
			+ "FROM eg_sv_street_vending_detail "
			+ "WHERE (vendor_uuid IS NULL OR permanent_address_id IS NULL OR correspondence_address_id IS NULL) "
			+ "AND tenant_id = ? "
			+ "ORDER BY createdtime ASC, application_id ASC LIMIT ?";

	/** Query to count legacy applications still needing backfill (all tenants). */
	public static final String BACKFILL_COUNT_QUERY = "SELECT COUNT(*) "
			+ "FROM eg_sv_street_vending_detail "
			+ "WHERE (vendor_uuid IS NULL OR permanent_address_id IS NULL OR correspondence_address_id IS NULL)";

	/** Query to count legacy applications still needing backfill (filtered by tenant). */
	public static final String BACKFILL_COUNT_WITH_TENANT_QUERY = "SELECT COUNT(*) "
			+ "FROM eg_sv_street_vending_detail "
			+ "WHERE (vendor_uuid IS NULL OR permanent_address_id IS NULL OR correspondence_address_id IS NULL) "
			+ "AND tenant_id = ?";

	/** Query to fetch archived addresses for a legacy {@code eg_sv_vendor_detail.id}. */
	public static final String ARCHIVE_ADDRESSES_BY_VENDOR_ID_QUERY = "SELECT address_id, address_type, vendor_id, house_no, address_line_1, address_line_2, "
			+ "landmark, city, city_code, locality, locality_code, pincode "
			+ "FROM eg_sv_address_detail_archive WHERE vendor_id = ?";

	/** Query to update backfilled {@code vendor_uuid} and address IDs on {@code eg_sv_street_vending_detail}. */
	public static final String UPDATE_BACKFILLED_IDS_QUERY = "UPDATE eg_sv_street_vending_detail "
			+ "SET vendor_uuid = ?, permanent_address_id = ?, correspondence_address_id = ? "
			+ "WHERE application_id = ?";
}
