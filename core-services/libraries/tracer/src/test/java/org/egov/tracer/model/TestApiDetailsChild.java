package org.egov.tracer.model;

/** Test-only subtype to exercise Lombok {@code canEqual} rejection branches. */
public class TestApiDetailsChild extends ApiDetails {
    @Override
    protected boolean canEqual(Object other) {
        return other instanceof TestApiDetailsChild;
    }
}