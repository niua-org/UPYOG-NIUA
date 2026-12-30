package org.upyog.sv.service.impl;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import org.apache.commons.lang3.StringUtils;
import org.egov.common.contract.request.RequestInfo;
import org.egov.common.contract.request.Role;
import org.egov.tracer.model.CustomException;
import org.springframework.stereotype.Service;
import org.springframework.util.CollectionUtils;
import org.upyog.sv.config.StreetVendingConfiguration;
import org.upyog.sv.constants.StreetVendingConstants;
import org.upyog.sv.repository.StreetVendingBackfillRepository;
import org.upyog.sv.repository.StreetVendingRepository;
import org.upyog.sv.service.StreetVendingBackfillService;
import org.upyog.sv.service.StreetVendingEncryptionService;
import org.upyog.sv.user.mapper.UserAddressMapper;
import org.upyog.sv.user.service.UserIdentityResolutionService;
import digit.models.coremodels.user.AddressV2;
import org.upyog.sv.web.models.StreetVendingDetail;
import org.upyog.sv.web.models.StreetVendingSearchCriteria;
import org.upyog.sv.web.models.VendorDetail;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Implementation of {@link StreetVendingBackfillService} for backfilling legacy
 * street-vending applications.
 */
@Service
@Slf4j
@RequiredArgsConstructor
public class StreetVendingBackfillServiceImpl implements StreetVendingBackfillService {

	private final StreetVendingConfiguration config;
	private final StreetVendingRepository streetVendingRepository;
	private final StreetVendingBackfillRepository backfillRepository;
	private final StreetVendingEncryptionService encryptionService;
	private final UserIdentityResolutionService userIdentityResolutionService;
	private final UserAddressMapper userAddressMapper;

	/** {@inheritDoc} */
	@Override
	public Map<String, Integer> backfillLegacyApplications(RequestInfo requestInfo, String tenantId, int limit,
			boolean autoCreate) {
		if (!config.isBackfillEnabled()) {
			throw new CustomException(StreetVendingConstants.UNAUTHORIZED_ROLE, "Backfill endpoint is disabled");
		}
		if (!hasAdminOrSystemRole(requestInfo)) {
			throw new CustomException(StreetVendingConstants.UNAUTHORIZED_ROLE,
					"Caller requires SUPERUSER or SYSTEM role to run backfill");
		}
		int batchSize = config.getBackfillBatchSize();
		if (batchSize <= 0) {
			throw new CustomException(StreetVendingConstants.INVALID_APPLICATION,
					"sv.backfill.batch.size must be greater than 0");
		}
		if (limit > batchSize) {
			throw new CustomException(StreetVendingConstants.INVALID_APPLICATION,
					"limit exceeds configured sv.backfill.batch.size (" + batchSize + ")");
		}
		int effectiveLimit = limit > 0 ? limit : batchSize;
		List<StreetVendingDetail> candidates = backfillRepository.findApplicationsNeedingBackfill(
				tenantId, effectiveLimit);
		int updated = 0;
		int failed = 0;

		for (StreetVendingDetail candidate : candidates) {
			try {
				List<StreetVendingDetail> fullApps = streetVendingRepository.getStreetVendingApplications(
						StreetVendingSearchCriteria.builder()
								.tenantId(candidate.getTenantId())
								.applicationNumber(candidate.getApplicationNo())
								.build());
				if (CollectionUtils.isEmpty(fullApps)) {
					continue;
				}
				StreetVendingDetail app = fullApps.get(0);
				encryptionService.decryptObject(app, requestInfo);

				VendorDetail primaryVendor = CollectionUtils.isEmpty(app.getVendorDetail()) ? null
						: app.getVendorDetail().stream()
								.filter(v -> StreetVendingConstants.RELATIONSHIP_TYPE_VENDOR
										.equalsIgnoreCase(v.getRelationshipType()))
								.findFirst()
								.orElse(null);

				String vendorUuid = candidate.getVendorUuid();
				if (StringUtils.isBlank(vendorUuid) && primaryVendor != null) {
					vendorUuid = userIdentityResolutionService.resolveOrCreateUserUuid(
							requestInfo,
							primaryVendor.getUserUuid(),
							userAddressMapper.toUserInput(primaryVendor),
							app.getTenantId(),
							autoCreate);
				}
				if (StringUtils.isBlank(vendorUuid)) {
					failed++;
					continue;
				}

				Long permId = candidate.getPermanentAddressId();
				Long corrId = candidate.getCorrespondenceAddressId();
				if ((permId == null || corrId == null) && primaryVendor != null) {
					List<AddressV2> archived = backfillRepository.findArchiveAddressesByVendorId(primaryVendor.getId());
					for (AddressV2 addr : archived) {
						if (permId == null && StreetVendingConstants.ADDRESS_TYPE_PERMANENT
								.equalsIgnoreCase(addr.getAddressType())) {
							permId = userIdentityResolutionService.createAddress(requestInfo, vendorUuid,
									userAddressMapper.toAddressV2Input(addr,
											StreetVendingConstants.ADDRESS_TYPE_PERMANENT, app.getTenantId()));
						} else if (corrId == null && StreetVendingConstants.ADDRESS_TYPE_CORRESPONDENCE
								.equalsIgnoreCase(addr.getAddressType())) {
							corrId = userIdentityResolutionService.createAddress(requestInfo, vendorUuid,
									userAddressMapper.toAddressV2Input(addr,
											StreetVendingConstants.ADDRESS_TYPE_CORRESPONDENCE, app.getTenantId()));
						}
					}
				}

				backfillRepository.updateBackfilledIds(app.getApplicationId(), vendorUuid, permId, corrId);
				updated++;
			} catch (Exception ex) {
				log.error("Failed to backfill application {}: {}", candidate.getApplicationNo(), ex.getMessage());
				failed++;
			}
		}

		log.info("Backfill summary (tenant={}, autoCreate={}): processed={}, updated={}, failed={}",
				StringUtils.isBlank(tenantId) ? "ALL" : tenantId, autoCreate, candidates.size(), updated, failed);
		Map<String, Integer> summary = new HashMap<>();
		summary.put("processed", candidates.size());
		summary.put("updated", updated);
		summary.put("failed", failed);
		return summary;
	}

	/** {@inheritDoc} */
	@Override
	public int getPendingBackfillCount(RequestInfo requestInfo, String tenantId) {
		if (!config.isBackfillEnabled()) {
			throw new CustomException(StreetVendingConstants.UNAUTHORIZED_ROLE, "Backfill endpoint is disabled");
		}
		if (!hasAdminOrSystemRole(requestInfo)) {
			throw new CustomException(StreetVendingConstants.UNAUTHORIZED_ROLE,
					"Caller requires SUPERUSER or SYSTEM role to query backfill count");
		}
		return backfillRepository.countApplicationsNeedingBackfill(tenantId);
	}

	/**
	 * Checks whether the caller holds {@code SUPERUSER} or {@code SYSTEM} role.
	 *
	 * @param requestInfo caller request metadata
	 * @return {@code true} if the caller has an admin or system role
	 */
	private boolean hasAdminOrSystemRole(RequestInfo requestInfo) {
		if (requestInfo == null || requestInfo.getUserInfo() == null
				|| CollectionUtils.isEmpty(requestInfo.getUserInfo().getRoles())) {
			return false;
		}
		return requestInfo.getUserInfo().getRoles().stream()
				.filter(Objects::nonNull)
				.map(Role::getCode)
				.filter(StringUtils::isNotBlank)
				.anyMatch(code -> "SUPERUSER".equalsIgnoreCase(code) || "SYSTEM".equalsIgnoreCase(code));
	}
}
