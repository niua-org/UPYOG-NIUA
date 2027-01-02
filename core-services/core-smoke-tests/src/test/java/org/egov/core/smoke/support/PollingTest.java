package org.egov.core.smoke.support;

import org.junit.jupiter.api.Test;

import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;

class PollingTest {

    @Test
    void untilCompletesWhenCallableReturnsTrue() {
        AtomicInteger attempts = new AtomicInteger();
        Polling.until(() -> attempts.incrementAndGet() >= 2);
        assertThat(attempts.get()).isGreaterThanOrEqualTo(2);
    }

    @Test
    void exposesConfiguredTimeouts() {
        assertThat(Polling.HEALTH_TIMEOUT.getSeconds()).isEqualTo(90);
        assertThat(Polling.POLL_INTERVAL.getSeconds()).isEqualTo(3);
    }
}