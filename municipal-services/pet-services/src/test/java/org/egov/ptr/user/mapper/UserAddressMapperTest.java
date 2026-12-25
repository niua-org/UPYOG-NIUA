package org.egov.ptr.user.mapper;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.egov.ptr.models.Address;
import org.egov.ptr.models.Boundary;
import org.egov.ptr.user.model.AddressV2;
import org.junit.jupiter.api.Test;

class UserAddressMapperTest {

	private final UserAddressMapper mapper = new UserAddressMapper();

	@Test
	void toAddressV2Input_mapsHouseNoFromRequestJson() throws Exception {
		Address address = new ObjectMapper().readValue("{\"houseNo\":\"111\",\"doorNo\":\"12\"}", Address.class);

		assertThat(mapper.toAddressV2Input(address, "pg.citya").getHouseNumber()).isEqualTo("111");
	}

	/** Door number is stored in egov-user address metadata. */
	@Test
	void toAddressV2Input_mapsDoorNoAndCoordinates() {
		Address address = Address.builder().doorNo("12").houseNo("45").street("Gandhi road").addressLine1("Line 1").city("Amritsar")
				.pincode("143001").latitude(31.6).longitude(74.8)
				.locality(Boundary.builder().code("LOC1").name("Locality 1").build()).build();

		AddressV2 result = mapper.toAddressV2Input(address, "pg.citya");

		assertThat(result.getHouseNumber()).isEqualTo("45");
		assertThat(result.getStreetName()).isEqualTo("Gandhi road");
		assertThat(result.getAddress()).isEqualTo("Line 1");
		assertThat(result.getLocality()).isEqualTo("LOC1");
		assertThat(result.getPinCode()).isEqualTo("143001");
		assertThat(result.getTenantId()).isEqualTo("pg.citya");
		assertThat(result.getLatitude()).isEqualTo(31.6);
		assertThat(result.getLongitude()).isEqualTo(74.8);
		assertThat(result.getAdditionalInfo()).containsEntry("doorNo", "12");
	}

	/** Overlay keeps row ids and resolves module address data from egov-user. */
	@Test
	void overlay_keepsRowIdsAndResolvesDoorNoAndCoordinates() {
		Address target = Address.builder().id("a-1").doorNo("legacy").latitude(1.0).build();

		Address result = mapper.overlay(AddressV2.builder().houseNumber("45").address("Line 1").city("Amritsar")
				.latitude(31.6).longitude(74.8).additionalInfo(java.util.Map.of("doorNo", "12")).build(), target);

		assertThat(result.getId()).isEqualTo("a-1");
		assertThat(result.getDoorNo()).isEqualTo("12");
		assertThat(result.getLatitude()).isEqualTo(31.6);
		assertThat(result.getLongitude()).isEqualTo(74.8);
		assertThat(result.getHouseNo()).isEqualTo("45");
		assertThat(result.getAddressLine1()).isEqualTo("Line 1");
		assertThat(result.getCity()).isEqualTo("Amritsar");
	}

	@Test
	void toAddressV2Input_nullAddress_returnsNull() {
		assertThat(mapper.toAddressV2Input(null, "pg")).isNull();
	}

	@Test
	void addressWithoutMetadataDoesNotClearLegacyValues() {
		Address target = Address.builder().doorNo("legacy").latitude(31.6).longitude(74.8).build();

		Address result = mapper.overlay(AddressV2.builder().build(), target);

		assertThat(result.getDoorNo()).isEqualTo("legacy");
		assertThat(result.getLatitude()).isEqualTo(31.6);
		assertThat(result.getLongitude()).isEqualTo(74.8);
	}
}
