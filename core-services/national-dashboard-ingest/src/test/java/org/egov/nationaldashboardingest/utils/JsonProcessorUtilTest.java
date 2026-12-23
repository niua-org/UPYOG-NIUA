package org.egov.nationaldashboardingest.utils;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class JsonProcessorUtilTest {

    private final JsonProcessorUtil util = new JsonProcessorUtil();
    private final ObjectMapper mapper = new ObjectMapper();

    @Test
    void enrichKeyNamesAndTypes() throws Exception {
        ObjectNode node = mapper.createObjectNode();
        node.put("count", 3);
        node.put("label", "x");
        node.put("ok", true);
        node.put("amount", 2.5);

        List<String> keys = new ArrayList<>();
        util.enrichKeyNamesInList(node, keys);
        assertEquals(List.of("count", "label", "ok", "amount"), keys);

        ObjectNode base = mapper.createObjectNode();
        util.addAppropriateBoxedTypeValueToBaseDocument(base, "count", util.convertJsonNodeToNativeType(node.get("count")));
        util.addAppropriateBoxedTypeValueToBaseDocument(base, "label", util.convertJsonNodeToNativeType(node.get("label")));
        util.addAppropriateBoxedTypeValueToBaseDocument(base, "ok", util.convertJsonNodeToNativeType(node.get("ok")));
        util.addAppropriateBoxedTypeValueToBaseDocument(base, "amount", util.convertJsonNodeToNativeType(node.get("amount")));
        assertEquals(3, base.get("count").asInt());
        assertEquals("x", base.get("label").asText());
        assertEquals(2.5, base.get("amount").asDouble());
        assertEquals(2.5, util.convertJsonNodeToNativeType(mapper.getNodeFactory().numberNode(2.5d)));

        var boolNode = mapper.readTree("{\"flag\":true}");
        assertEquals(Boolean.TRUE, util.convertJsonNodeToNativeType(boolNode.get("flag")));

        var longNode = mapper.getNodeFactory().numberNode(9223372036854775806L);
        assertEquals(9223372036854775806L, util.convertJsonNodeToNativeType(longNode));

        var falseNode = mapper.readTree("{\"flag\":false}");
        assertEquals(Boolean.FALSE, util.convertJsonNodeToNativeType(falseNode.get("flag")));

    }
}