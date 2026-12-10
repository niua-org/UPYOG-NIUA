package org.egov.ptr.user.mapper;

import static org.assertj.core.api.Assertions.assertThat;

import org.egov.ptr.models.Address;
import org.egov.ptr.models.Boundary;
import org.egov.ptr.user.model.AddressV2;
import org.junit.jupiter.api.Test;

class UserAddressMapperTest {

	private final UserAddressMapper mapper = new UserAddressMapper();

	/** Door number is not part of the egov-user payload. */
	@Test
	void toAddressV2Input_omitsDoorNoAndMapsFields() {
		Address address = Address.builder().doorNo("12").street("Gandhi road").addressLine1("Line 1").city("Amritsar")
				.pincode("143001").locality(Boundary.builder().code("LOC1").name("Locality 1").build()).build();

		AddressV2 result = mapper.toAddressV2Input(address, "pg.citya");

		assertThat(result.getStreetName()).isEqualTo("Gandhi road");
		assertThat(result.getAddress()).isEqualTo("Line 1");
		assertThat(result.getLocality()).isEqualTo("LOC1");
		assertThat(result.getPinCode()).isEqualTo("143001");
		assertThat(result.getTenantId()).isEqualTo("pg.citya");
		assertThat(result.toString()).doesNotContain("12");
	}

	/** Overlay keeps module-owned fields. */
	@Test
	void overlay_keepsDoorNoAndRowIds() {
		Address target = Address.builder().id("a-1").doorNo("12").latitude(31.6).build();

		Address result = mapper.overlay(AddressV2.builder().address("Line 1").city("Amritsar").build(), target);

		assertThat(result.getId()).isEqualTo("a-1");
		assertThat(result.getDoorNo()).isEqualTo("12");
		assertThat(result.getAddressLine1()).isEqualTo("Line 1");
		assertThat(result.getCity()).isEqualTo("Amritsar");
	}

	@Test
	void toAddressV2Input_nullAddress_returnsNull() {
		assertThat(mapper.toAddressV2Input(null, "pg")).isNull();
	}
}
