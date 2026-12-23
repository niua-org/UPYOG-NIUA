package org.egov.ptr.repository.builder;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class PetBackfillQueryBuilderTest {

	@Test
	void selectUsesStableKeysetAndReadsLegacyAddressTable() {
		assertThat(PetBackfillQueryBuilder.SELECT_LEGACY_APPLICATIONS)
				.contains("FROM eg_ptr_address_archive legacy_addr")
				.contains("AND ptr.id > ?")
				.contains("ORDER BY ptr.id")
				.contains("LIMIT ?");
	}

	@Test
	void countIncludesMissingUsersAndAddressesWithLegacyRows() {
		assertThat(PetBackfillQueryBuilder.COUNT_REMAINING)
				.contains("NULLIF(BTRIM(ptr.user_uuid), '') IS NULL")
				.contains("ptr.address_id IS NULL AND addr.id IS NOT NULL")
				.contains("LEFT JOIN eg_ptr_address_archive addr")
				.contains("COUNT(DISTINCT ptr.id)");
	}
}
