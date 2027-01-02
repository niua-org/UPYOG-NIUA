package org.egov.user.testsupport;

import java.util.Date;

/** Stable timestamps for unit tests (avoids S8692 / system clock dependency). */
public final class FixedTestTime {

    public static final long EPOCH_MILLIS = 1_577_836_800_000L;

    private FixedTestTime() {
    }

    public static Date asDate() {
        return new Date(EPOCH_MILLIS);
    }
}