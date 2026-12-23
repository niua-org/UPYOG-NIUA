package org.egov.tracer.model;

public class TestErrorDetailChild extends ErrorDetail {
    @Override
    protected boolean canEqual(Object other) {
        return other instanceof TestErrorDetailChild;
    }
}