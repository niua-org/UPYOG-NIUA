package org.egov.ptr.repository.builder;

import org.springframework.stereotype.Component;

/**
 * SQL statements for selecting and updating legacy PET identity references in bounded batches.
 */
@Component
public class PetBackfillQueryBuilder {

	/** Selects registrations after a cursor, including their most recent legacy address. */
	public static final String SELECT_LEGACY_APPLICATIONS = """
			SELECT ptr.id AS registration_id,
			       ptr.tenantid AS tenant_id,
			       ptr.user_uuid AS user_uuid,
			       ptr.address_id AS address_id,
			       ptr.applicantname AS applicant_name,
			       ptr.mobilenumber AS mobile_number,
			       ptr.emailid AS email_id,
			       addr.id AS address_row_id,
			       addr.tenantid AS address_tenant_id,
			       addr.doorno AS door_no,
			       addr.latitude AS latitude,
			       addr.longitude AS longitude,
			       addr.buildingname AS building_name,
			       addr.addressline1 AS address_line_1,
			       addr.addressline2 AS address_line_2,
			       addr.landmark AS landmark,
			       addr.street AS street,
			       addr.city AS city,
			       addr.locality AS locality,
			       addr.pincode AS pincode
			FROM eg_ptr_registration ptr
			LEFT JOIN LATERAL (
			    SELECT legacy_addr.*
			    FROM eg_ptr_address_archive legacy_addr
			    WHERE ptr.id = legacy_addr.registrationid
			    ORDER BY legacy_addr.lastmodifiedtime DESC NULLS LAST,
			             legacy_addr.createdtime DESC NULLS LAST,
			             legacy_addr.id DESC
			    LIMIT 1
			) addr ON true
			WHERE (NULLIF(BTRIM(ptr.user_uuid), '') IS NULL
			       OR (ptr.address_id IS NULL AND addr.id IS NOT NULL))
			  AND ptr.id > ?
			ORDER BY ptr.id
			LIMIT ?
			""";

	/** Fills missing references without overwriting conflicting concurrent updates. */
	public static final String UPDATE_REFERENCES = """
			UPDATE eg_ptr_registration
			SET user_uuid = COALESCE(NULLIF(BTRIM(user_uuid), ''), ?),
			    address_id = COALESCE(address_id, ?)
			WHERE id = ?
			  AND (NULLIF(BTRIM(user_uuid), '') IS NULL OR user_uuid = ?)
			  AND (address_id IS NULL OR address_id = ?)
			""";

	/** Counts registrations that still require an identity or legacy-address reference. */
	public static final String COUNT_REMAINING = """
			SELECT COUNT(DISTINCT ptr.id)
			FROM eg_ptr_registration ptr
			LEFT JOIN eg_ptr_address_archive addr ON ptr.id = addr.registrationid
			WHERE NULLIF(BTRIM(ptr.user_uuid), '') IS NULL
			   OR (ptr.address_id IS NULL AND addr.id IS NOT NULL)
			""";
}
