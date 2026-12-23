package org.egov.infra.indexer.custom.pgr;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class LombokCanEqualGapTest {

    static final class ServiceCanEqualFalse extends Service {
        @Override
        protected boolean canEqual(Object other) {
            return false;
        }
    }

    static final class CitizenCanEqualFalse extends Citizen {
        @Override
        protected boolean canEqual(Object other) {
            return false;
        }
    }

    static final class AddressCanEqualFalse extends Address {
        @Override
        protected boolean canEqual(Object other) {
            return false;
        }
    }

    static final class ServiceIndexObjectCanEqualFalse extends ServiceIndexObject {
        @Override
        protected boolean canEqual(Object other) {
            return false;
        }
    }

    static final class ServiceResponseCanEqualFalse extends ServiceResponse {
        @Override
        protected boolean canEqual(Object other) {
            return false;
        }
    }

    static final class PGRIndexObjectCanEqualFalse extends PGRIndexObject {
        @Override
        protected boolean canEqual(Object other) {
            return false;
        }
    }

    static final class RoleCanEqualFalse extends Role {
        @Override
        protected boolean canEqual(Object other) {
            return false;
        }
    }

    @Test
    void canEqualFalseBranch_isExercised() {
        assertThat(new Service().equals(new ServiceCanEqualFalse())).isFalse();
        assertThat(new Citizen().equals(new CitizenCanEqualFalse())).isFalse();
        assertThat(new Address().equals(new AddressCanEqualFalse())).isFalse();
        assertThat(new ServiceIndexObject().equals(new ServiceIndexObjectCanEqualFalse())).isFalse();
        assertThat(new ServiceResponse().equals(new ServiceResponseCanEqualFalse())).isFalse();
        assertThat(new PGRIndexObject().equals(new PGRIndexObjectCanEqualFalse())).isFalse();
        assertThat(new Role().equals(new RoleCanEqualFalse())).isFalse();
    }
}