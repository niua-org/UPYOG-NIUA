package org.egov.ptr.repository.builder;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;

import org.egov.ptr.models.PetApplicationSearchCriteria;
import org.junit.jupiter.api.Test;

class PetApplicationQueryBuilderTest {

	private final PetApplicationQueryBuilder builder = new PetApplicationQueryBuilder();

	/** The reference columns are selected for the row mapper. */
	@Test
	void query_selectsUserUuidAndAddressId() {
		String query = builder.getPetApplicationSearchQuery(PetApplicationSearchCriteria.builder().build(),
				new ArrayList<>());

		assertThat(query).contains("ptr.user_uuid as puseruuid").contains("ptr.address_id as paddressid")
				.contains("ptr.alternate_mobile_no as palternatemobileno")
				.contains("ptr.additional_info as padditionalinfo");
	}

	@Test
	void countQuery_doesNotHaveTrailingCommaBeforeFrom() {
		PetApplicationSearchCriteria criteria = PetApplicationSearchCriteria.builder().build();
		criteria.setCountCall(true);

		String query = builder.getPetApplicationSearchQuery(criteria, new ArrayList<>());

		assertThat(query).doesNotContain(", FROM");
		assertThat(query).contains("ptr.lastmodifiedtime as plastmodifiedtime FROM eg_ptr_registration");
	}

	/** Without resolved citizens the mobile filter is the legacy column only. */
	@Test
	void mobileFilter_withoutUuids_usesLegacyColumn() {
		List<Object> params = new ArrayList<>();
		String query = builder.getPetApplicationSearchQuery(
				PetApplicationSearchCriteria.builder().mobileNumber("9876543210").build(), params);

		assertThat(query).contains("ptr.mobilenumber = ?").doesNotContain("user_uuid IN");
		assertThat(params).containsExactly("9876543210");
	}

	/** With resolved citizens the filter matches the legacy column OR the user uuid, parameterized. */
	@Test
	void mobileFilter_withUuids_matchesLegacyOrUserUuid() {
		List<Object> params = new ArrayList<>();
		String query = builder.getPetApplicationSearchQuery(PetApplicationSearchCriteria.builder()
				.mobileNumber("9876543210").userUuids(List.of("u-1", "u-2")).build(), params);

		assertThat(query).contains("(ptr.mobilenumber = ? OR ptr.user_uuid IN (").doesNotContain("u-1");
		assertThat(params).containsExactly("9876543210", "u-1", "u-2");
	}
}
