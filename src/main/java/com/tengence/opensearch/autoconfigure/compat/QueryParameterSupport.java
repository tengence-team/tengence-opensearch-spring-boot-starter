package com.tengence.opensearch.autoconfigure.compat;

import java.util.Map;

/**
 * Validates query parameters that the starter does not support.
 */
public final class QueryParameterSupport {

    public static final String Q_NOT_SUPPORTED_MESSAGE =
            "Tengence Search does not support the [q] parameter; put the query in the request body.";

    private QueryParameterSupport() {
    }

    /**
     * Rejects the {@code q} URI parameter before a request is sent.
     *
     * @param queryParameters request query parameters
     */
    public static void rejectQ(Map<String, String> queryParameters) {
        if (queryParameters != null && queryParameters.containsKey("q")) {
            throw new IllegalArgumentException(Q_NOT_SUPPORTED_MESSAGE);
        }
    }
}
