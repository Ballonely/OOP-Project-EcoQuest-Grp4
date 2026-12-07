package com.ecoquest.net;

import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

class JsonTest {

    @Test
    void writesAndReadsBackNestedValues() {
        Map<String, Object> value = new LinkedHashMap<>();
        value.put("name", "Cleaner \"One\"\n\\ ₱");
        value.put("score", 1200);
        value.put("stars", new int[] {3, 0, -1});
        value.put("owned", List.of("SMALL_BAG", "SHOES"));
        value.put("ok", true);
        value.put("none", null);

        String text = Json.write(value);
        Map<String, Object> back = Json.parseObject(text);

        assertEquals("Cleaner \"One\"\n\\ ₱", back.get("name"));
        assertEquals(1200L, back.get("score"));
        assertEquals(List.of(3L, 0L, -1L), back.get("stars"));
        assertEquals(List.of("SMALL_BAG", "SHOES"), back.get("owned"));
        assertEquals(true, back.get("ok"));
        assertNull(back.get("none"));
    }

    @Test
    void readsEscapesWhitespaceAndFractions() {
        Map<String, Object> m = Json.parseObject(" { \"a\" : \"\\u0041\\t\" , \"b\" : [ 1.5 , -2e3 ] } ");
        assertEquals("A\t", m.get("a"));
        assertEquals(List.of(1.5, -2000.0), m.get("b"));
    }

    @Test
    void typedGettersFallBackOnMissingOrWrongTypes() {
        Map<String, Object> m = Json.parseObject("{\"n\":5,\"big\":99999999999,\"s\":\"x\"}");
        assertEquals(5, Json.integer(m, "n", -1));
        assertEquals(-1, Json.integer(m, "big", -1));   // does not fit in an int
        assertEquals(-1, Json.integer(m, "s", -1));
        assertEquals("x", Json.string(m, "s", ""));
        assertEquals("", Json.string(m, "n", ""));
        assertEquals(List.of(), Json.array(m, "missing"));
        assertEquals(Map.of(), Json.object(m, "missing"));
    }

    @Test
    void rejectsMalformedText() {
        assertThrows(IllegalArgumentException.class, () -> Json.parse("{"));
        assertThrows(IllegalArgumentException.class, () -> Json.parse("{\"a\":1,}"));
        assertThrows(IllegalArgumentException.class, () -> Json.parse("[1] trailing"));
        assertThrows(IllegalArgumentException.class, () -> Json.parse("\"unterminated"));
        assertThrows(IllegalArgumentException.class, () -> Json.parseObject("[1,2]"));
        assertThrows(IllegalArgumentException.class, () -> Json.parse("[".repeat(100)));
    }
}
