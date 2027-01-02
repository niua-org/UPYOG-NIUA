package org.egov.tracer.model;

public class TestErrorEntityChild extends ErrorEntity {
    @Override
    protected boolean canEqual(Object other) {
        return other instanceof TestErrorEntityChild;
    }
}