package org.egov.access.testsupport;

import java.time.Instant;
import java.util.Date;

/** Fixed timestamps for tests (Sonar java:S8692 — no system clock). */
public final class FixedTestClock {

	public static final Instant INSTANT = Instant.parse("2026-01-01T00:00:00Z");
	public static final Date DATE = Date.from(INSTANT);
	public static final long EPOCH_MILLIS = 1_700_000_000_000L;

	private FixedTestClock() {
	}
}