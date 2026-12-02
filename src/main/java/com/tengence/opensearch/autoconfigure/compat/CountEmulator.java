package com.tengence.opensearch.autoconfigure.compat;

import org.opensearch.client.json.JsonData;
import org.opensearch.client.opensearch._types.ShardStatistics;
import org.opensearch.client.opensearch.core.CountRequest;
import org.opensearch.client.opensearch.core.CountResponse;
import org.opensearch.client.opensearch.core.SearchRequest;
import org.opensearch.client.opensearch.core.SearchResponse;

import java.util.List;

/**
 * Converts a count request into a search request, because the Tengence gateway
 * does not expose a native {@code _count} route.
 */
public final class CountEmulator {

    public static final String Q_NOT_SUPPORTED_MESSAGE =
            "Tengence Search does not support the [q] parameter for count; use a DSL query.";

    private CountEmulator() {
    }

    /**
     * Builds the search request used to obtain the count.
     *
     * @throws UnsupportedOperationException when the count request has no query
     */
    public static SearchRequest toSearchRequest(CountRequest request, String defaultIndex) {
        if (request.q() != null) {
            throw new UnsupportedOperationException(Q_NOT_SUPPORTED_MESSAGE);
        }

        List<String> indices = request.index().isEmpty()
                ? List.of(defaultIndex)
                : request.index();

        return SearchRequest.of(search -> {
            search.index(indices);
            if (request.query() != null) {
                search.query(request.query());
            } else {
                search.query(query -> query.matchAll(matchAll -> matchAll));
            }
            // The gateway ignores size=0, so size=1 is required.
            search.size(1);
            return search;
        });
    }

    /**
     * Builds a count response from the search response returned by the gateway.
     */
    public static CountResponse toCountResponse(SearchResponse<JsonData> response) {
        long count = response.hits().total().value();
        ShardStatistics shards = response.shards();

        return CountResponse.of(builder -> {
            builder.count(count);
            if (shards != null) {
                builder.shards(shards);
            }
            if (response.terminatedEarly() != null) {
                builder.terminatedEarly(response.terminatedEarly());
            }
            return builder;
        });
    }
}
