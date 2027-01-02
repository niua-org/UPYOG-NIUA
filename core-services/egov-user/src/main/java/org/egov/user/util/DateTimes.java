package org.egov.user.util;

import java.time.Instant;
import java.util.Date;

/** Bridges {@link java.time} with legacy {@link Date} fields used in persistence layers. */
public final class DateTimes {

    private DateTimes() {
    }

  public static Date nowAsLegacyDate() {
        return Date.from(Instant.now());
    }
}