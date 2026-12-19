package org.upyog.chb.user.mapper;

import org.junit.jupiter.api.Test;
import org.upyog.chb.user.model.AddressV2;
import org.upyog.chb.web.models.Address;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Confirms door number stays off the egov-user address payload.
 */
class UserAddressMapperTest {

    private final UserAddressMapper mapper = new UserAddressMapper();

    @Test
    void toAddressV2Input_omitsDoorNo() {
        Address address = Address.builder()
                .doorNo("12A")
                .houseNo("44")
                .streetName("Mall Road")
                .addressLine1("Near clock tower")
                .cityCode("CITYA")
                .localityCode("LOC1")
                .pincode("143001")
                .build();

        AddressV2 mapped = mapper.toAddressV2Input(address, "pg.citya");

        assertThat(mapped.getHouseNumber()).isEqualTo("44");
        assertThat(mapped.getAddress()).isEqualTo("Near clock tower");
        assertThat(mapped.getCity()).isEqualTo("CITYA");
        assertThat(mapped.toString()).doesNotContain("12A");
    }
}
