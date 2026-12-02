package com.tengence.opensearch.autoconfigure.compat;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.Map;

import org.junit.jupiter.api.Test;
import org.opensearch.client.json.JsonData;
import org.opensearch.client.json.JsonpDeserializer;
import org.opensearch.client.opensearch.core.SearchRequest;

class QueryParameterSupportTest {

    @Test
    void rejectsQParameter() {
        IllegalArgumentException exception = assertThrows(
                IllegalArgumentException.class,
                () -> QueryParameterSupport.rejectQ(Map.of("q", "sofa")));

        assertEquals(QueryParameterSupport.Q_NOT_SUPPORTED_MESSAGE, exception.getMessage());
    }

    @Test
    void detectsQOnSearchEndpoint() {
        SearchRequest request = SearchRequest.of(search -> search
                .index("tengence")
                .q("sofa"));

        assertThrows(
                IllegalArgumentException.class,
                () -> QueryParameterSupport.rejectQ(
                        SearchRequest.createSearchEndpoint(JsonpDeserializer.of(JsonData.class))
                                .queryParameters(request)));
    }

    @Test
    void allowsOtherParameters() {
        QueryParameterSupport.rejectQ(Map.of("pretty", "true"));
    }

    @Test
    void allowsMissingParameters() {
        QueryParameterSupport.rejectQ(null);
        QueryParameterSupport.rejectQ(Map.of());
    }
}
