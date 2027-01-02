package org.egov.tracer.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;

import static org.junit.jupiter.api.Assertions.*;

class ObjectMapperFactoryTest {

    @Test
    void createsMapperWithTimezoneFromEnvironment() {
        MockEnvironment env = new MockEnvironment();
        env.setProperty("app.timezone", "Asia/Kolkata");
        TracerProperties props = new TracerProperties();

        ObjectMapperFactory factory = new ObjectMapperFactory(props, env);
        ObjectMapper mapper = factory.getObjectMapper();

        assertNotNull(mapper);
        assertEquals("Asia/Kolkata", mapper.getSerializationConfig().getTimeZone().getID());
    }

    @Test
    void defaultUtcWhenPropertyMissing() {
        ObjectMapperFactory factory = new ObjectMapperFactory(new TracerProperties(), new MockEnvironment());
        assertEquals("UTC", factory.getObjectMapper().getSerializationConfig().getTimeZone().getID());
    }
}