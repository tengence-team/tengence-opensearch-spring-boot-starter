package com.tengence.opensearch.autoconfigure.compat;

import org.junit.jupiter.api.Test;
import org.opensearch.client.opensearch._types.FieldValue;
import org.opensearch.client.opensearch.core.CountRequest;
import org.opensearch.client.opensearch.core.SearchRequest;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CountEmulatorTest {

    @Test
    void buildsSearchRequestWithSizeOne() {
        CountRequest request = CountRequest.of(count -> count
                .index("tengence")
                .query(query -> query.match(match -> match
                        .field("title.tokens")
                        .query(FieldValue.of("搜索")))));

        SearchRequest search = CountEmulator.toSearchRequest(request, "tengence");

        assertEquals(List.of("tengence"), search.index());
        assertEquals(1, search.size());
        assertTrue(search.query().isMatch());
        assertEquals("title.tokens", search.query().match().field());
    }

    @Test
    void usesDefaultIndexWhenRequestHasNoIndex() {
        CountRequest request = CountRequest.of(count -> count
                .query(query -> query.match(match -> match
                        .field("title.tokens")
                        .query(FieldValue.of("search")))));

        SearchRequest search = CountEmulator.toSearchRequest(request, "tengence");

        assertEquals(List.of("tengence"), search.index());
    }

    @Test
    void rejectsQueryStringParameter() {
        CountRequest request = CountRequest.of(count -> count.q("title.tokens:search"));

        UnsupportedOperationException exception = assertThrows(
                UnsupportedOperationException.class,
                () -> CountEmulator.toSearchRequest(request, "tengence"));

        assertEquals(CountEmulator.Q_NOT_SUPPORTED_MESSAGE, exception.getMessage());
    }

    @Test
    void rejectsCountWithoutQuery() {
        CountRequest request = CountRequest.of(count -> count.index("tengence"));

        UnsupportedOperationException exception = assertThrows(
                UnsupportedOperationException.class,
                () -> CountEmulator.toSearchRequest(request, "tengence"));

        assertEquals(CountEmulator.NO_QUERY_MESSAGE, exception.getMessage());
    }
}
