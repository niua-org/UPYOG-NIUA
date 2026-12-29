package org.upyog.sv.repository.impl;

import java.util.List;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import org.upyog.sv.repository.StreetVendingBackfillRepository;
import org.upyog.sv.repository.querybuilder.StreetVendingBackfillQueryBuilder;
import digit.models.coremodels.user.AddressV2;
import org.upyog.sv.web.models.StreetVendingDetail;

import lombok.RequiredArgsConstructor;

/**
 * JDBC implementation of {@link StreetVendingBackfillRepository}.
 */
@Repository
@RequiredArgsConstructor
public class StreetVendingBackfillRepositoryImpl implements StreetVendingBackfillRepository {

	private final JdbcTemplate jdbcTemplate;

	/** {@inheritDoc} */
	@Override
	public List<StreetVendingDetail> findApplicationsNeedingBackfill(String tenantId, int limit) {
		boolean hasTenant = tenantId != null && !tenantId.isBlank();
		String sql = hasTenant
				? StreetVendingBackfillQueryBuilder.BACKFILL_APPLICATIONS_WITH_TENANT_QUERY
				: StreetVendingBackfillQueryBuilder.BACKFILL_APPLICATIONS_QUERY;
		Object[] params = hasTenant ? new Object[] { tenantId, limit } : new Object[] { limit };
		return jdbcTemplate.query(sql, params, (rs, rowNum) -> StreetVendingDetail.builder()
				.applicationId(rs.getString("application_id"))
				.tenantId(rs.getString("tenant_id"))
				.applicationNo(rs.getString("application_no"))
				.vendorUuid(rs.getString("vendor_uuid"))
				.permanentAddressId(rs.getObject("permanent_address_id", Long.class))
				.correspondenceAddressId(rs.getObject("correspondence_address_id", Long.class))
				.build());
	}

	/** {@inheritDoc} */
	@Override
	public int countApplicationsNeedingBackfill(String tenantId) {
		boolean hasTenant = tenantId != null && !tenantId.isBlank();
		String sql = hasTenant
				? StreetVendingBackfillQueryBuilder.BACKFILL_COUNT_WITH_TENANT_QUERY
				: StreetVendingBackfillQueryBuilder.BACKFILL_COUNT_QUERY;
		Integer count = hasTenant
				? jdbcTemplate.queryForObject(sql, Integer.class, tenantId)
				: jdbcTemplate.queryForObject(sql, Integer.class);
		return count != null ? count : 0;
	}

	/** {@inheritDoc} */
	@Override
	public List<AddressV2> findArchiveAddressesByVendorId(String vendorRowId) {
		return jdbcTemplate.query(StreetVendingBackfillQueryBuilder.ARCHIVE_ADDRESSES_BY_VENDOR_ID_QUERY,
				new Object[] { vendorRowId }, (rs, rowNum) -> {
					String rawId = rs.getString("address_id");
					Long parsedId = null;
					if (rawId != null) {
						try {
							parsedId = Long.valueOf(rawId);
						} catch (NumberFormatException ignored) {
							parsedId = null;
						}
					}
					String cityCode = rs.getString("city_code");
					String city = org.apache.commons.lang3.StringUtils.isNotBlank(cityCode) ? cityCode : rs.getString("city");
					String localityCode = rs.getString("locality_code");
					String locality = org.apache.commons.lang3.StringUtils.isNotBlank(localityCode) ? localityCode : rs.getString("locality");
					return AddressV2.builder()
							.id(parsedId)
							.addressType(rs.getString("address_type"))
							.uuid(rs.getString("vendor_id"))
							.houseNumber(rs.getString("house_no"))
							.address(rs.getString("address_line_1"))
							.address2(rs.getString("address_line_2"))
							.landmark(rs.getString("landmark"))
							.city(city)
							.locality(locality)
							.pinCode(rs.getString("pincode"))
							.build();
				});
	}

	/** {@inheritDoc} */
	@Override
	public void updateBackfilledIds(String applicationId, String vendorUuid, Long permanentAddressId,
			Long correspondenceAddressId) {
		jdbcTemplate.update(StreetVendingBackfillQueryBuilder.UPDATE_BACKFILLED_IDS_QUERY,
				vendorUuid, permanentAddressId, correspondenceAddressId, applicationId);
	}
}
