package org.egov.ptr.models;

import java.util.List;

/**
 * Result of one bounded batch of legacy PET identity backfill.
 *
 * @param processedCount registrations examined in this batch
 * @param userUuidUpdatedCount registrations whose user reference was filled
 * @param addressIdUpdatedCount registrations whose address reference was filled
 * @param failedRegistrationIds registrations whose identity backfill failed
 * @param failedAddressRegistrationIds registrations whose address backfill failed
 * @param lastRegistrationId exclusive cursor for the next batch
 * @param remainingCount registrations still requiring backfill
 */
public record PetBackfillResponse(
		int processedCount,
		int userUuidUpdatedCount,
		int addressIdUpdatedCount,
		List<String> failedRegistrationIds,
		List<String> failedAddressRegistrationIds,
		String lastRegistrationId,
		int remainingCount) {
}
