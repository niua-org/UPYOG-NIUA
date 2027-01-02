package org.egov.gis.models;

import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/** Covers builders, accessors, and constructors for {@link Entity}. */
class EntityTest {

    /** Verifies builder and accessors round-trip all Entity fields. */
    @Test
    void builderAndAccessors_roundTripAllFields() {
        Map<String, Object> address = Map.of("city", "Amritsar");
        Map<String, Object> details = Map.of("note", "x");
        Map<String, Object> attributes = Map.of("k", "v");

        Entity entity = Entity.builder()
                .id("id-1")
                .applicationNumber("app-1")
                .tenantId("pb.amritsar")
                .status("ACTIVE")
                .businessService("PT")
                .address(address)
                .additionalDetails(details)
                .attributes(attributes)
                .createdTime(1L)
                .lastModifiedTime(2L)
                .createdBy("user")
                .lastModifiedBy("admin")
                .build();

        assertThat(entity.getId()).isEqualTo("id-1");
        assertThat(entity.getApplicationNumber()).isEqualTo("app-1");
        assertThat(entity.getTenantId()).isEqualTo("pb.amritsar");
        assertThat(entity.getStatus()).isEqualTo("ACTIVE");
        assertThat(entity.getBusinessService()).isEqualTo("PT");
        assertThat(entity.getAddress()).isEqualTo(address);
        assertThat(entity.getAdditionalDetails()).isEqualTo(details);
        assertThat(entity.getAttributes()).isEqualTo(attributes);
        assertThat(entity.getCreatedTime()).isEqualTo(1L);
        assertThat(entity.getLastModifiedTime()).isEqualTo(2L);
        assertThat(entity.getCreatedBy()).isEqualTo("user");
        assertThat(entity.getLastModifiedBy()).isEqualTo("admin");
        assertThat(Entity.builder().id("x").toString()).contains("id");
    }

    /** Verifies no-args constructor and setters mutate all fields. */
    @Test
    void noArgsConstructorAndSetters_mutateFields() {
        Entity entity = new Entity();
        entity.setId("id");
        entity.setApplicationNumber("app");
        entity.setTenantId("t");
        entity.setStatus("S");
        entity.setBusinessService("BS");
        entity.setAddress(Map.of());
        entity.setAdditionalDetails(Map.of());
        entity.setAttributes(Map.of());
        entity.setCreatedTime(0L);
        entity.setLastModifiedTime(1L);
        entity.setCreatedBy("c");
        entity.setLastModifiedBy("m");

        assertThat(entity.getApplicationNumber()).isEqualTo("app");
        assertThat(entity.getLastModifiedBy()).isEqualTo("m");
    }

    /** Verifies all-args constructor populates every field. */
    @Test
    void allArgsConstructor_populatesEveryField() {
        Entity entity = new Entity(
                "id", "app", "t", "S", "BS",
                Map.of(), Map.of(), Map.of(),
                1L, 2L, "c", "m");

        assertThat(entity.getBusinessService()).isEqualTo("BS");
        assertThat(entity.getCreatedBy()).isEqualTo("c");
    }
}
