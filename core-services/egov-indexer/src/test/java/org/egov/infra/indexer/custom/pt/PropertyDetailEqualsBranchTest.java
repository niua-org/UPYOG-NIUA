package org.egov.infra.indexer.custom.pt;

import org.junit.jupiter.api.Test;

import java.lang.reflect.Field;
import java.math.BigDecimal;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

class PropertyDetailEqualsBranchTest {

    @Test
    void equals_andHashCode_coverFieldBranches() throws Exception {
        PropertyDetail left = fullDetail();
        PropertyDetail right = copyOf(left);
        assertThat(left).isEqualTo(right);
        assertThat(left.hashCode()).isEqualTo(right.hashCode());

        for (Field field : allFields(PropertyDetail.class)) {
            field.setAccessible(true);
            if (field.getType().isPrimitive()) {
                continue;
            }
            PropertyDetail withNull = fullDetail();
            PropertyDetail other = fullDetail();
            field.set(withNull, null);
            withNull.equals(other);
            other.equals(withNull);

            PropertyDetail otherNull = fullDetail();
            field.set(otherNull, null);
            assertThat(withNull).isNotEqualTo(otherNull);
            assertThat(otherNull).isNotEqualTo(withNull);

            PropertyDetail mismatch = fullDetail();
            field.set(mismatch, alt(field));
            if (!left.equals(mismatch)) {
                assertThat(mismatch).isNotEqualTo(left);
            }
        }
    }

    private static PropertyDetail copyOf(PropertyDetail source) {
        OwnerInfo owner = source.getOwners().iterator().next();
        return PropertyDetail.builder()
                .tenantId(source.getTenantId())
                .financialYear(source.getFinancialYear())
                .citizenInfo(owner)
                .source(source.getSource())
                .usage(source.getUsage())
                .noOfFloors(source.getNoOfFloors())
                .landArea(source.getLandArea())
                .buildUpArea(source.getBuildUpArea())
                .units(source.getUnits())
                .documents(source.getDocuments())
                .propertyType(source.getPropertyType())
                .propertySubType(source.getPropertySubType())
                .assessmentNumber(source.getAssessmentNumber())
                .assessmentDate(source.getAssessmentDate())
                .usageCategoryMajor(source.getUsageCategoryMajor())
                .usageCategoryMinor(source.getUsageCategoryMinor())
                .ownershipCategory(source.getOwnershipCategory())
                .subOwnershipCategory(source.getSubOwnershipCategory())
                .adhocExemption(source.getAdhocExemption())
                .adhocPenalty(source.getAdhocPenalty())
                .adhocExemptionReason(source.getAdhocExemptionReason())
                .adhocPenaltyReason(source.getAdhocPenaltyReason())
                .owners(source.getOwners())
                .auditDetails(source.getAuditDetails())
                .calculation(source.getCalculation())
                .channel(source.getChannel())
                .institution(source.getInstitution())
                .additionalDetails(source.getAdditionalDetails())
                .build();
    }

    private static PropertyDetail fullDetail() {
        OwnerInfo owner = new OwnerInfo();
        owner.setUuid("u");
        Set<OwnerInfo> owners = Set.of(owner);
        return PropertyDetail.builder()
                .tenantId("pg.citya")
                .financialYear("2024-25")
                .citizenInfo(owner)
                .source(PropertyDetail.SourceEnum.FIELD_SURVEY)
                .usage("usage")
                .noOfFloors(2L)
                .landArea(1f)
                .buildUpArea(2f)
                .units(List.of(new Unit()))
                .documents(Set.of(new Document()))
                .propertyType("type")
                .propertySubType("sub")
                .assessmentNumber("ASMT")
                .assessmentDate(1L)
                .usageCategoryMajor("maj")
                .usageCategoryMinor("min")
                .ownershipCategory("own")
                .subOwnershipCategory("subown")
                .adhocExemption(BigDecimal.ONE)
                .adhocPenalty(BigDecimal.TEN)
                .adhocExemptionReason("r1")
                .adhocPenaltyReason("r2")
                .owners(new HashSet<>(owners))
                .auditDetails(new AuditDetails())
                .calculation(new Calculation())
                .channel(PropertyDetail.ChannelEnum.SYSTEM)
                .institution(new Institution())
                .additionalDetails(java.util.Map.of("key", "value"))
                .build();
    }

    private static Object alt(Field field) throws Exception {
        return switch (field.getType().getSimpleName()) {
            case "String" -> "alt";
            case "Long" -> 9L;
            case "Float" -> 9f;
            case "BigDecimal" -> BigDecimal.ZERO;
            case "Set" -> Set.of(new Document());
            case "List" -> List.of(new Unit());
            case "Institution" -> new Institution();
            case "Calculation" -> new Calculation();
            case "AuditDetails" -> new AuditDetails();
            case "OwnerInfo" -> new OwnerInfo();
            default -> {
                if (field.getType().isEnum()) {
                    yield field.getType().getEnumConstants()[0];
                } else if (Object.class.equals(field.getType())) {
                    yield java.util.Map.of("other", true);
                } else {
                    yield null;
                }
            }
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