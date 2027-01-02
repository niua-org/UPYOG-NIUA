package org.egov.tracer.kafka.deserializer;

import org.junit.jupiter.api.Test;

import java.util.HashMap;

import static org.junit.jupiter.api.Assertions.*;

class ISTTimeZoneHashMapDeserializerTest {

    @Test
    void deserializesWithIstMapper() {
        ISTTimeZoneHashMapDeserializer deserializer = new ISTTimeZoneHashMapDeserializer();
        HashMap<String, Object> map = deserializer.deserialize("t", "{\"x\":\"y\"}".getBytes());
        assertEquals("y", map.get("x"));
    }
}