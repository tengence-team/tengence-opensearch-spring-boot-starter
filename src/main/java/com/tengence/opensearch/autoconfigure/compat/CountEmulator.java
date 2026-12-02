package com.tengence.opensearch.autoconfigure.compat;

import org.opensearch.client.json.JsonData;
import org.opensearch.client.opensearch._types.ShardStatistics;
import org.opensearch.client.opensearch.core.CountRequest;
import org.opensearch.client.opensearch.core.CountResponse;
import org.opensearch.client.opensearch.core.SearchRequest;
import org.opensearch.client.opensearch.core.SearchResponse;

import java.util.List;

/**
 * Converts a count request into a search request, because a native
 * {@code _count} route is not available.
 */
public final class CountEmulator {

    private CountEmulator() {
    }

    /**
     * Builds the search request used to obtain the count.
     *
     * @throws UnsupportedOperationException when the count request has no query
     */
    public static SearchRequest toSearchRequest(CountRequest request, String defaultIndex) {
        if (request.q() != null) {
            throw new IllegalArgumentException(QueryParameterSupport.Q_NOT_SUPPORTED_MESSAGE);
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
            // size=0 is ignored, so size=1 is required.
            search.size(1);
            return search;
        });
    }

    /**
     * Builds a count response from the search response.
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
