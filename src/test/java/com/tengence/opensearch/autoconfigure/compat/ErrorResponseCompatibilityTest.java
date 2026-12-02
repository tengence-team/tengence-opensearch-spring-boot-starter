package com.tengence.opensearch.autoconfigure.compat;

import jakarta.json.Json;
import jakarta.json.JsonObject;
import org.junit.jupiter.api.Test;

import java.io.StringReader;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ErrorResponseCompatibilityTest {

    @Test
    void convertsGatewayErrorToOpenSearchShape() {
        JsonObject body = json("""
                { "code": "API_KEY_INVALID", "message": "Invalid API key, please check and retry", "data": null }
                """);

        JsonObject normalized = ErrorResponseCompatibility.normalize(body, 401);

        assertEquals(401, normalized.getInt("status"));
        assertEquals("API_KEY_INVALID", normalized.getJsonObject("error").getString("type"));
        assertEquals("Invalid API key, please check and retry",
                normalized.getJsonObject("error").getString("reason"));
        assertEquals(1, normalized.getJsonObject("error").getJsonArray("root_cause").size());
    }

    @Test
    void keepsOpenSearchErrorBody() {
        JsonObject body = json("""
                {
                  "error": { "type": "index_not_found_exception", "reason": "missing" },
                  "status": 404
                }
                """);

        JsonObject normalized = ErrorResponseCompatibility.normalize(body, 404);

        assertEquals(body, normalized);
    }

    private static JsonObject json(String value) {
        try (var reader = Json.createReader(new StringReader(value))) {
            return reader.readObject();
        }
    }
}
