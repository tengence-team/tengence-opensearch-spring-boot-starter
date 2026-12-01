package com.tengence.opensearch.autoconfigure.compat;

import jakarta.json.Json;
import jakarta.json.JsonObject;
import jakarta.json.JsonValue;
import org.junit.jupiter.api.Test;

import java.io.StringReader;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SearchResponseCompatibilityTest {

    @Test
    void normalizesNumericTotalAndAddsRequiredFields() {
        JsonObject response = json("""
                {
                  "hits": {
                    "total": 96,
                    "hits": []
                  },
                  "_shards": {
                    "total": 16,
                    "successful": 16,
                    "skipped": 0,
                    "failed": 0
                  }
                }
                """);

        JsonObject normalized = SearchResponseCompatibility.normalize(response);

        assertEquals(JsonValue.ValueType.OBJECT, normalized.get("hits").getValueType());
        JsonObject hits = normalized.getJsonObject("hits");
        assertEquals(JsonValue.ValueType.OBJECT, hits.get("total").getValueType());
        assertEquals(96, hits.getJsonObject("total").getInt("value"));
        assertEquals("eq", hits.getJsonObject("total").getString("relation"));
        assertEquals(0, normalized.getInt("took"));
        assertFalse(normalized.getBoolean("timed_out"));
        assertEquals(16, normalized.getJsonObject("_shards").getInt("total"));
    }

    @Test
    void keepsExistingObjectTotalAndRequiredFields() {
        JsonObject response = json("""
                {
                  "took": 12,
                  "timed_out": true,
                  "hits": {
                    "total": { "value": 5, "relation": "eq" },
                    "hits": []
                  },
                  "_shards": { "total": 1, "successful": 1, "skipped": 0, "failed": 0 }
                }
                """);

        JsonObject normalized = SearchResponseCompatibility.normalize(response);

        assertEquals(12, normalized.getInt("took"));
        assertTrue(normalized.getBoolean("timed_out"));
        assertEquals(5, normalized.getJsonObject("hits").getJsonObject("total").getInt("value"));
    }

    @Test
    void isIdempotent() {
        JsonObject response = json("""
                {
                  "hits": { "total": 3, "hits": [] },
                  "_shards": { "total": 1, "successful": 1, "skipped": 0, "failed": 0 }
                }
                """);

        JsonObject once = SearchResponseCompatibility.normalize(response);
        JsonObject twice = SearchResponseCompatibility.normalize(once);

        assertEquals(once, twice);
    }

    @Test
    void leavesNonSearchObjectsUntouched() {
        JsonObject response = json("""
                { "count": 3, "total": 7 }
                """);

        JsonObject normalized = SearchResponseCompatibility.normalize(response);

        assertEquals(response, normalized);
    }

    private static JsonObject json(String value) {
        try (var reader = Json.createReader(new StringReader(value))) {
            return reader.readObject();
        }
    }
}
