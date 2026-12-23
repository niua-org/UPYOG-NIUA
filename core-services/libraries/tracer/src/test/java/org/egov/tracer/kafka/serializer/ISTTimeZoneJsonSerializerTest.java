package org.egov.tracer.kafka.serializer;

import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class ISTTimeZoneJsonSerializerTest {

    @Test
    void serializesHashMap() {
        ISTTimeZoneJsonSerializer serializer = new ISTTimeZoneJsonSerializer();
        HashMap<String, Object> map = new HashMap<>();
        map.put("k", "v");
        byte[] bytes = serializer.serialize("topic", map);
        assertNotNull(bytes);
        assertTrue(bytes.length > 0);
    }
}