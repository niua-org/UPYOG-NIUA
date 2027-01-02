package org.egov.user.testsupport;

import java.util.Calendar;
import java.util.Date;
import java.util.GregorianCalendar;
import java.util.TimeZone;

/** Stable timestamps for unit tests (avoids S8692 / system clock dependency). */
public final class FixedTestTime {

    public static final long EPOCH_MILLIS = 1_577_836_800_000L;

    private FixedTestTime() {
    }

    public static Date asDate() {
        return new Date(EPOCH_MILLIS);
    }

    public static Calendar utcCalendar() {
        Calendar calendar = new GregorianCalendar(TimeZone.getTimeZone("UTC"));
        calendar.setTimeInMillis(EPOCH_MILLIS);
        return calendar;
    }

    public static Calendar gmtCalendar() {
        Calendar calendar = new GregorianCalendar(TimeZone.getTimeZone("GMT"));
        calendar.setTimeInMillis(EPOCH_MILLIS);
        return calendar;
    }

    public static Date dateUtc(int year, int month, int day) {
        Calendar calendar = new GregorianCalendar(TimeZone.getTimeZone("UTC"));
        calendar.set(year, month - 1, day, 0, 0, 0);
        calendar.set(Calendar.MILLISECOND, 0);
        return calendar.getTime();
    }
}