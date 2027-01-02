package org.egov.tracer.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.core.env.Environment;

import java.util.Objects;
import java.util.TimeZone;

import static org.egov.tracer.constants.TracerConstants.TIME_ZONE_PROPERTY;

public class ObjectMapperFactory {

    private final ObjectMapper objectMapper;

    @SuppressWarnings("java:S1172")
    public ObjectMapperFactory(TracerProperties tracerProperties, Environment environment) {
        Objects.requireNonNull(tracerProperties, "tracerProperties");
        this.objectMapper = new ObjectMapper();
        objectMapper.setTimeZone(TimeZone.getTimeZone(environment.getProperty(TIME_ZONE_PROPERTY, "UTC")));
    }

    public ObjectMapper getObjectMapper() {
        return objectMapper;
    }
}
