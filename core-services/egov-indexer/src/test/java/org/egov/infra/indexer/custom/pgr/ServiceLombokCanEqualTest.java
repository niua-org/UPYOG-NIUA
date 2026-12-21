package org.egov.infra.indexer.custom.pgr;

import org.egov.infra.indexer.testutil.LombokEqualsCoverage;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class ServiceLombokCanEqualTest {

    static final class CanEqualFalse extends Service {
        @Override
        protected boolean canEqual(Object other) {
            return false;
        }
    }

    @Test
    void equals_falseWhenCanEqualReturnsFalse() throws Exception {
        Service left = Service.builder()
                .tenantId("t")
                .serviceCode("SC")
                .phone("9999999999")
                .status(Service.StatusEnum.OPEN)
                .source(Service.SourceEnum.WEB)
                .citizen(new Citizen())
                .build();
        Service same = Service.builder()
                .tenantId("t")
                .serviceCode("SC")
                .phone("9999999999")
                .status(Service.StatusEnum.OPEN)
                .source(Service.SourceEnum.WEB)
                .citizen(left.getCitizen())
                .build();
        assertThat(left).isEqualTo(same);
        Service statusDiff = Service.builder()
                .tenantId("t")
                .serviceCode("SC")
                .phone("9999999999")
                .status(Service.StatusEnum.CLOSED)
                .build();
        assertThat(left).isNotEqualTo(statusDiff);
        CanEqualFalse cannotEqual = new CanEqualFalse();
        assertThat(left.equals(cannotEqual)).isFalse();
        assertThat(cannotEqual.equals(left)).isFalse();
        assertThat(left.hashCode()).isNotZero();

        Service sparse = Service.builder()
                .tenantId("t")
                .serviceCode("SC")
                .phone("1")
                .build();
        Service withCoords = Service.builder()
                .tenantId("t")
                .serviceCode("SC")
                .phone("1")
                .lat(12.5)
                .longitutde(77.5)
                .active(Boolean.TRUE)
                .expectedTime(1L)
                .build();
        sparse.hashCode();
        withCoords.hashCode();

        Service fullyPopulated = Service.builder()
                .citizen(new Citizen())
                .tenantId("t")
                .serviceCode("SC")
                .serviceRequestId("sr")
                .description("desc")
                .lat(1.0)
                .longitutde(2.0)
                .addressId("aid")
                .address("addr")
                .email("e@e.com")
                .deviceId("dev")
                .accountId("acc")
                .firstName("f")
                .lastName("l")
                .phone("9999999999")
                .attributes(java.util.Map.of("k", "v"))
                .addressDetail(new Address())
                .active(Boolean.FALSE)
                .status(Service.StatusEnum.OPEN)
                .source(Service.SourceEnum.WEB)
                .expectedTime(3L)
                .feedback("fb")
                .rating("5")
                .auditDetails(new org.egov.infra.indexer.custom.pgr.AuditDetails())
                .landmark("lm")
                .build();
        fullyPopulated.hashCode();
        LombokEqualsCoverage.exercise(Service.class);
    }
}