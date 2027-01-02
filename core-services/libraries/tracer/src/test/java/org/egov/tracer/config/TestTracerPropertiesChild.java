package org.egov.tracer.config;

public class TestTracerPropertiesChild extends TracerProperties {
    @Override
    protected boolean canEqual(Object other) {
        return other instanceof TestTracerPropertiesChild;
    }
}