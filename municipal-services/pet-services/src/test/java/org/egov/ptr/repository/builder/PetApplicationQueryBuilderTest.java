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
				.contains("ptr.additional_info as padditionalinfo")
				.contains("LEFT JOIN eg_ptr_address_archive add").doesNotContain("LEFT JOIN eg_ptr_address add");
	}

	@Test
	void countQuery_doesNotHaveTrailingCommaBeforeFrom() {
		PetApplicationSearchCriteria criteria = PetApplicationSearchCriteria.builder().build();
		criteria.setCountCall(true);

		String query = builder.getPetApplicationSearchQuery(criteria, new ArrayList<>());

		assertThat(query).doesNotContain(", FROM");
		assertThat(query).contains("ptr.lastmodifiedtime as plastmodifiedtime FROM eg_ptr_registration");
	}

	@Test
	void countQuery_countsSelectedIdWithFiltersAndNoPagination() {
		PetApplicationSearchCriteria criteria = PetApplicationSearchCriteria.builder()
				.tenantId("pg.test").applicationNumber("PET-1").limit(10).offset(0).build();
		criteria.setCountCall(true);
		List<Object> params = new ArrayList<>();

		String query = builder.getPetApplicationSearchQuery(criteria, params);

		assertThat(query).startsWith(" SELECT COUNT(DISTINCT count_src.pid) FROM (")
				.contains("ptr.id as pid", "ptr.tenantid = ?", "ptr.applicationnumber = ?")
				.endsWith(") count_src").doesNotContain(" LIMIT ", " OFFSET ");
		assertThat(params).containsExactly("pg.test", "PET-1");
	}

	@Test
	void paginatedQuery_pagesDistinctApplicationsBeforeJoiningDocuments() {
		PetApplicationSearchCriteria criteria = PetApplicationSearchCriteria.builder()
				.tenantId("pg.test").petType("Dog").limit(1).offset(1).build();
		List<Object> params = new ArrayList<>();

		String query = builder.getPetApplicationSearchQuery(criteria, params);

		assertThat(query).startsWith(" WITH page_ids AS ( SELECT DISTINCT ptr.id, ptr.createdtime")
				.contains("ORDER BY ptr.createdtime DESC, ptr.id DESC  LIMIT ? OFFSET ? )")
				.contains("JOIN page_ids ON page_ids.id = ptr.id")
				.endsWith(" ORDER BY ptr.createdtime DESC, ptr.id DESC ");
		assertThat(params).containsExactly("pg.test", "Dog", 1, 1, "pg.test", "Dog");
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

	@Test
	void citizenOwnerFilter_matchesLegacyMobileOnlyWhenUserUuidIsNull() {
		List<Object> params = new ArrayList<>();
		String query = builder.getPetApplicationSearchQuery(PetApplicationSearchCriteria.builder()
				.tenantId("pg.test").citizenOwnerUuid("citizen").citizenOwnerMobile("9876543210").build(), params);

		assertThat(query).contains("(ptr.createdby = ? OR ptr.user_uuid = ? OR (ptr.user_uuid IS NULL AND ptr.mobilenumber = ?))");
		assertThat(params).containsExactly("pg.test", "citizen", "citizen", "9876543210");
	}

	@Test
	void citizenOwnerFilter_withoutMobileStillScopesByUuid() {
		List<Object> params = new ArrayList<>();
		String query = builder.getPetApplicationSearchQuery(PetApplicationSearchCriteria.builder()
				.citizenOwnerUuid("citizen").build(), params);

		assertThat(query).contains("(ptr.createdby = ? OR ptr.user_uuid = ?)").doesNotContain("mobilenumber");
		assertThat(params).containsExactly("citizen", "citizen");
	}

	@Test
	void citizenCountWithPaginationRepeatsLegacyMobileFilterOnlyForTheCountPredicate() {
		PetApplicationSearchCriteria criteria = PetApplicationSearchCriteria.builder().tenantId("pg.test")
				.citizenOwnerUuid("citizen").citizenOwnerMobile("9876543210").limit(5).offset(0).build();
		criteria.setCountCall(true);
		List<Object> params = new ArrayList<>();

		String query = builder.getPetApplicationSearchQuery(criteria, params);

		assertThat(query).contains("ptr.user_uuid IS NULL AND ptr.mobilenumber = ?").doesNotContain("LIMIT");
		assertThat(params).containsExactly("pg.test", "citizen", "citizen", "9876543210");
	}

	@Test
	void detailKeysWithoutPaginationDoNotTruncateRequestedMatches() {
		List<Object> params = new ArrayList<>();
		String query = builder.getPetApplicationSearchQuery(PetApplicationSearchCriteria.builder()
				.tenantId("pg.test").listOfApplicationNumbers(List.of("PT-1", "PT-2")).build(), params);

		assertThat(query).contains("ptr.applicationnumber IN ( ?, ?)").doesNotContain("LIMIT", "OFFSET", "page_ids");
		assertThat(params).containsExactly("pg.test", "PT-1", "PT-2");
	}
}
