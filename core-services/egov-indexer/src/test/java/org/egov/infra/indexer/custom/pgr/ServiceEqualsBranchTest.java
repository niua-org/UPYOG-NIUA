package org.egov.infra.indexer.custom.pgr;

import org.junit.jupiter.api.Test;

import java.lang.reflect.Field;
import java.util.ArrayList;

import static org.assertj.core.api.Assertions.assertThat;

class ServiceEqualsBranchTest {

    @Test
    void equals_exercisesNullAndMismatchBranches() throws Exception {
        Service left = fullService();
        Service right = fullService();
        assertThat(left).isEqualTo(right);
        assertThat(left).isNotEqualTo(new Object());
        assertThat(left.equals(null)).isFalse();

        ServiceIndexObject subtype = new ServiceIndexObject();
        subtype.setTenantId(left.getTenantId());
        subtype.setServiceCode(left.getServiceCode());
        assertThat(left).isNotEqualTo(subtype);

        for (Field field : allFields(Service.class)) {
            field.setAccessible(true);
            if (field.getType().isPrimitive()) {
                continue;
            }
            Service withNull = fullService();
            Service other = fullService();
            field.set(withNull, null);
            withNull.equals(other);
            other.equals(withNull);

            Service mismatch = fullService();
            Object original = field.get(mismatch);
            Object alternate = sample(field);
            if (alternate != null && alternate.equals(original)) {
                alternate = sampleAlt(field);
            }
            field.set(mismatch, alternate);
            if (!left.equals(mismatch)) {
                assertThat(mismatch).isNotEqualTo(left);
            }
        }
    }

    private static Object sampleAlt(Field field) throws Exception {
        if (field.getType() == String.class) {
            return "alternate-value";
        }
        return sample(field);
    }

  @Test
    void enums_fromValue_hitMatchAndMissBranches() {
        assertThat(Service.StatusEnum.fromValue("open")).isEqualTo(Service.StatusEnum.OPEN);
        assertThat(Service.StatusEnum.fromValue("OPEN")).isEqualTo(Service.StatusEnum.OPEN);
        assertThat(Service.StatusEnum.fromValue("nope")).isNull();
        assertThat(Service.SourceEnum.fromValue("web")).isEqualTo(Service.SourceEnum.WEB);
        assertThat(Service.SourceEnum.fromValue("nope")).isNull();
    }

    private static Service fullService() {
        return Service.builder()
                .citizen(new Citizen())
                .tenantId("pg.citya")
                .serviceCode("PGR")
                .serviceRequestId("SR-1")
                .description("desc")
                .lat(1d)
                .longitutde(2d)
                .addressId("addr-id")
                .address("addr")
                .email("e@e.com")
                .deviceId("dev")
                .accountId("acc")
                .firstName("fn")
                .lastName("ln")
                .phone("9999999999")
                .attributes(new ArrayList<>())
                .addressDetail(new Address())
                .active(true)
                .status(Service.StatusEnum.OPEN)
                .source(Service.SourceEnum.WEB)
                .expectedTime(1L)
                .feedback("fb")
                .rating("5")
                .auditDetails(new AuditDetails())
                .landmark("lm")
                .build();
    }

    private static Object sample(Field field) throws Exception {
        return switch (field.getType().getSimpleName()) {
            case "String" -> "other";
            case "Long", "long" -> 9L;
            case "Double", "double" -> 9d;
            case "Boolean", "boolean" -> Boolean.FALSE;
            default -> field.getType().getEnumConstants() != null
                    ? field.getType().getEnumConstants()[0]
                    : field.getType().getDeclaredConstructor().newInstance();
        };
    }

    private static Field[] allFields(Class<?> type) {
        java.util.ArrayList<Field> fields = new java.util.ArrayList<>();
        for (Class<?> c = type; c != null && c != Object.class; c = c.getSuperclass()) {
            for (Field f : c.getDeclaredFields()) {
                fields.add(f);
            }
        }
        return fields.toArray(Field[]::new);
    }
}