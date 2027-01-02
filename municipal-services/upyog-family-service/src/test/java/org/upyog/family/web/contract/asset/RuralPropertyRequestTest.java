package org.upyog.family.web.contract.asset;

import org.junit.jupiter.api.Test;
import org.upyog.family.domain.model.asset.UserProperty;
import org.upyog.family.util.AssetConstants;

import static org.junit.jupiter.api.Assertions.assertEquals;

class RuralPropertyRequestTest {

    @Test
    void resolveProperty_defaultsOwnershipWhenBlank() {
        UserProperty resolved = RuralPropertyRequest.builder()
                .userUuid("u1")
                .tenantId("pg.citya")
                .build()
                .resolveProperty();
        assertEquals("u1", resolved.getUserUuid());
        assertEquals("pg.citya", resolved.getTenantId());
        assertEquals(AssetConstants.LOCALITY_TYPE_RURAL, resolved.getLocalityType());
        assertEquals("INDIVIDUAL", resolved.getOwnershipType());
    }

    @Test
    void resolveProperty_keepsExistingOwnershipWhenRequestOmitsIt() {
        UserProperty nested = UserProperty.builder().ownershipType("JOINT").build();
        UserProperty resolved = RuralPropertyRequest.builder()
                .property(nested)
                .build()
                .resolveProperty();
        assertEquals("JOINT", resolved.getOwnershipType());
        assertEquals(AssetConstants.LOCALITY_TYPE_RURAL, resolved.getLocalityType());
    }
}
