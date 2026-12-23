package org.egov.tracer.constants;

import org.junit.jupiter.api.Test;

import java.lang.reflect.Constructor;
import java.lang.reflect.InvocationTargetException;

import static org.junit.jupiter.api.Assertions.*;

class TracerConstantsTest {

    @Test
    void constantsAreDefined() {
        assertEquals("x-correlation-id", TracerConstants.CORRELATION_ID_HEADER);
        assertEquals("Unable to retrieve request body", TracerConstants.UNABLE_TO_RETRIEVE_REQUEST_BODY_MSG);
        assertNotNull(TracerConstants.EMPTY_BODY);
    }

    @Test
    void privateConstructor() throws Exception {
        Constructor<TracerConstants> ctor = TracerConstants.class.getDeclaredConstructor();
        ctor.setAccessible(true);
        assertNotNull(ctor.newInstance());
    }
}