package org.egov.tracer.kafka.deserializer;

import org.junit.jupiter.api.Test;

import java.util.HashMap;

import static org.junit.jupiter.api.Assertions.*;

class HashMapDeserializerTest {

    @Test
    void deserializesJsonBytes() {
        HashMapDeserializer deserializer = new HashMapDeserializer();
        HashMap<String, Object> map = deserializer.deserialize("t", "{\"a\":1}".getBytes());
        assertEquals(1, map.get("a"));
    }
}