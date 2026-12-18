package org.egov.ptr.models;

import java.util.List;

public record PetBackfillResponse(
		int processedCount,
		int userUuidUpdatedCount,
		int addressIdUpdatedCount,
		List<String> failedRegistrationIds,
		List<String> failedAddressRegistrationIds,
		String lastRegistrationId,
		int remainingCount) {
}
