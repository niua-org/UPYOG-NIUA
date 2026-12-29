package org.egov.ptr.service;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.apache.commons.lang3.StringUtils;
import org.egov.common.contract.request.RequestInfo;
import digit.models.coremodels.user.AddressV2;
import org.egov.ptr.models.Boundary;
import org.egov.ptr.models.PetBackfillResponse;
import org.egov.ptr.models.PetRegistrationApplication;
import org.egov.ptr.repository.builder.PetBackfillQueryBuilder;
import org.egov.ptr.user.mapper.UserAddressMapper;
import org.egov.ptr.user.service.UserIdentityResolutionService;
import org.egov.ptr.util.PTRConstants;
import org.egov.tracer.model.CustomException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import lombok.extern.slf4j.Slf4j;

/**
 * Migrates legacy pet applicant identity and address data to egov-user references.
 */
@Service
@Slf4j
public class PetBackfillService {

	private final JdbcTemplate jdbcTemplate;
	private final UserIdentityResolutionService identityResolutionService;
	private final UserAddressMapper userAddressMapper;

	/**
	 * Creates the backfill service.
	 *
	 * @param jdbcTemplate database access for selecting and updating registrations
	 * @param identityResolutionService egov-user identity and address resolution
	 * @param userAddressMapper maps legacy registration data to egov-user requests
	 */
	public PetBackfillService(JdbcTemplate jdbcTemplate,
			UserIdentityResolutionService identityResolutionService, UserAddressMapper userAddressMapper) {
		this.jdbcTemplate = jdbcTemplate;
		this.identityResolutionService = identityResolutionService;
		this.userAddressMapper = userAddressMapper;
	}

	/**
	 * Processes one keyset-paginated batch of legacy registrations.
	 *
	 * @param requestInfo authenticated employee request metadata
	 * @param batchSize maximum rows to process
	 * @param lastRegistrationId exclusive registration ID cursor, or null to start
	 * @return counts, failed IDs, cursor, and remaining work
	 */
	public PetBackfillResponse backfill(RequestInfo requestInfo, int batchSize, String lastRegistrationId) {
		if (requestInfo == null || requestInfo.getUserInfo() == null) {
			throw new CustomException(PTRConstants.UNAUTHORIZED_BACKFILL, "An authenticated employee is required");
		}
		if (batchSize <= 0) {
			throw new CustomException(PTRConstants.INVALID_BACKFILL_BATCH_SIZE,
					"batchSize must be greater than zero");
		}

		String cursor = StringUtils.defaultString(lastRegistrationId);
		List<Map<String, Object>> rows = jdbcTemplate.queryForList(
				PetBackfillQueryBuilder.SELECT_LEGACY_APPLICATIONS, cursor, batchSize);
		List<String> failedRegistrationIds = new ArrayList<>();
		List<String> failedAddressRegistrationIds = new ArrayList<>();
		int userUuidUpdatedCount = 0;
		int addressIdUpdatedCount = 0;
		String nextCursor = cursor;

		for (Map<String, Object> row : rows) {
			String registrationId = getString(row, "registration_id");
			if (StringUtils.isNotBlank(registrationId)) {
				nextCursor = registrationId;
			}
			try {
				String userUuid = getString(row, "user_uuid");
				boolean userUuidWasMissing = StringUtils.isBlank(userUuid);
				if (StringUtils.isBlank(userUuid)) {
					PetRegistrationApplication application = PetRegistrationApplication.builder()
							.tenantId(getString(row, "tenant_id"))
							.applicantName(getString(row, "applicant_name"))
							.mobileNumber(getString(row, "mobile_number"))
							.emailId(getString(row, "email_id"))
							.build();
					userUuid = identityResolutionService.resolveUserUuid(requestInfo, null, userAddressMapper.toUserInput(application), application.getTenantId());
				}
				if (StringUtils.isBlank(userUuid)) {
					throw new IllegalStateException("User UUID resolution returned no UUID");
				}

				Long addressId = getLong(row, "address_id");
				if (addressId != null) {
					identityResolutionService.resolveOrCreateAddressId(requestInfo, addressId, userUuid, null,
							getString(row, "tenant_id"), true);
				} else if (getString(row, "address_row_id") != null) {
					try {
						AddressV2 legacyAddress = toLegacyAddress(row);
						if (org.apache.commons.lang3.StringUtils.isBlank(legacyAddress.getTenantId())) {
							legacyAddress.setTenantId(getString(row, "tenant_id"));
						}
						addressId = identityResolutionService.resolveOrCreateAddressId(requestInfo, null, userUuid,
								legacyAddress, getString(row, "tenant_id"), true);
						if (addressId == null) {
							throw new IllegalStateException("AddressV2 resolution returned no address ID");
						}
					} catch (RuntimeException ex) {
						failedAddressRegistrationIds.add(registrationId);
						log.warn("AddressV2 backfill failed for registrationId={} ({})", registrationId,
								ex.getClass().getSimpleName());
					}
				}

				int updated = jdbcTemplate.update(PetBackfillQueryBuilder.UPDATE_REFERENCES,
						userUuid, addressId, registrationId, userUuid, addressId);
				if (updated != 1) {
					throw new IllegalStateException("Expected one registration row update, got " + updated);
				}
				if (userUuidWasMissing) {
					userUuidUpdatedCount++;
				}
				if (addressId != null && getLong(row, "address_id") == null) {
					addressIdUpdatedCount++;
				}
			} catch (RuntimeException ex) {
				failedRegistrationIds.add(registrationId);
				log.warn("Identity backfill failed for registrationId={} ({})", registrationId,
						ex.getClass().getSimpleName());
			}
		}

		return new PetBackfillResponse(rows.size(), userUuidUpdatedCount, addressIdUpdatedCount,
				failedRegistrationIds, failedAddressRegistrationIds, nextCursor, countRemaining());
	}

	/**
	 * Counts registrations that still lack an identity or address reference.
	 *
	 * @return number of registrations remaining
	 */
	public int countRemaining() {
		Integer count = jdbcTemplate.queryForObject(PetBackfillQueryBuilder.COUNT_REMAINING, Integer.class);
		return count == null ? 0 : count;
	}

	/**
	 * Maps the selected legacy address columns into the module address model.
	 *
	 * @param row selected registration and legacy-address values
	 * @return mapped legacy address
	 */
	private AddressV2 toLegacyAddress(Map<String, Object> row) {
		String doorNo = getString(row, "door_no");
		Object additionalInfo = org.apache.commons.lang3.StringUtils.isNotBlank(doorNo)
				? java.util.Collections.singletonMap("doorNo", doorNo)
				: null;
		String typeStr = getString(row, "type");
		return AddressV2.builder()
				.tenantId(getString(row, "address_tenant_id"))
				.houseNumber(getString(row, "addressnumber"))
				.latitude(getDouble(row, "latitude"))
				.longitude(getDouble(row, "longitude"))
				.houseName(getString(row, "building_name"))
				.address(getString(row, "address_line_1"))
				.address2(getString(row, "address_line_2"))
				.landmark(getString(row, "landmark"))
				.streetName(getString(row, "street"))
				.city(getString(row, "city"))
				.locality(getString(row, "locality"))
				.pinCode(getString(row, "pincode"))
				.type(typeStr != null ? digit.models.coremodels.user.enums.AddressType.fromValue(typeStr) : null)
				.addressType(typeStr)
				.additionalInfo(additionalInfo)
				.build();
	}

	/**
	 * Reads a selected value as a string without converting null.
	 *
	 * @param row selected database row
	 * @param column selected column alias
	 * @return string value or null
	 */
	private String getString(Map<String, Object> row, String column) {
		Object value = row.get(column);
		return value == null ? null : value.toString();
	}

	/**
	 * Reads a selected value as a long without converting null.
	 *
	 * @param row selected database row
	 * @param column selected column alias
	 * @return long value or null
	 */
	private Long getLong(Map<String, Object> row, String column) {
		Object value = row.get(column);
		if (value instanceof Number number) {
			return number.longValue();
		}
		return value == null ? null : Long.valueOf(value.toString());
	}

	/**
	 * Reads a selected value as a double without converting null.
	 *
	 * @param row selected database row
	 * @param column selected column alias
	 * @return double value or null
	 */
	private Double getDouble(Map<String, Object> row, String column) {
		Object value = row.get(column);
		if (value instanceof Number number) {
			return number.doubleValue();
		}
		return value == null ? null : Double.valueOf(value.toString());
	}
}
