package org.upyog.family.util;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

class FamilyJsonConverterTest {

    @Test
    void convertAndParseRoundTrip() {
        FamilyJsonConverter converter = new FamilyJsonConverter(new ObjectMapper());
        String json = converter.convertToJsonString(Map.of("a", 1));
        assertNotNull(json);
        assertEquals("plain", converter.convertToJsonString("plain"));
        assertNotNull(converter.parseJson(json));
        assertNull(converter.convertToJsonString(null));
        assertNull(converter.parseJson(" "));
        assertNull(converter.parseJson("{bad"));
    }
}