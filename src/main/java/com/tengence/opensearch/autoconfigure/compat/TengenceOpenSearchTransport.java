package com.tengence.opensearch.autoconfigure.compat;

import org.opensearch.client.json.JsonData;
import org.opensearch.client.json.JsonpDeserializer;
import org.opensearch.client.json.JsonpMapper;
import org.opensearch.client.opensearch.core.CountRequest;
import org.opensearch.client.opensearch.core.CountResponse;
import org.opensearch.client.opensearch.core.SearchRequest;
import org.opensearch.client.opensearch.core.SearchResponse;
import org.opensearch.client.transport.Endpoint;
import org.opensearch.client.transport.JsonEndpoint;
import org.opensearch.client.transport.OpenSearchTransport;
import org.opensearch.client.transport.TransportOptions;
import org.opensearch.client.transport.endpoints.DelegatingJsonEndpoint;

import java.io.IOException;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.CompletableFuture;

/**
 * Transport decorator that adapts Tengence Search responses to opensearch-java 3.x.
 *
 * <ul>
 *   <li>Normalizes {@code _search} responses: numeric {@code hits.total}, missing
 *       {@code took} and missing {@code timed_out}.</li>
 *   <li>Supports {@code _count}.</li>
 * </ul>
 *
 * <p>{@code _msearch} is not supported. It is not supported,
 * and a client-side fan-out would change its single-request, atomic semantics.</p>
 */
public final class TengenceOpenSearchTransport implements OpenSearchTransport {

    private final OpenSearchTransport delegate;
    private final String defaultIndex;
    private final boolean normalizeSearchResponse;
    private final boolean emulateCount;

    public TengenceOpenSearchTransport(OpenSearchTransport delegate,
                                       String defaultIndex,
                                       boolean normalizeSearchResponse,
                                       boolean emulateCount) {
        this.delegate = Objects.requireNonNull(delegate, "delegate");
        this.defaultIndex = Objects.requireNonNull(defaultIndex, "defaultIndex");
        this.normalizeSearchResponse = normalizeSearchResponse;
        this.emulateCount = emulateCount;
    }

    @Override
    public <RequestT, ResponseT, ErrorT> ResponseT performRequest(
            RequestT request,
            Endpoint<RequestT, ResponseT, ErrorT> endpoint,
            TransportOptions options) throws IOException {

        QueryParameterSupport.rejectQ(endpoint.queryParameters(request));
        if (emulateCount && request instanceof CountRequest countRequest) {
            return cast(performCount(countRequest, options));
        }
        return delegate.performRequest(request, normalizeEndpoint(request, endpoint), options);
    }

    @Override
    public <RequestT, ResponseT, ErrorT> CompletableFuture<ResponseT> performRequestAsync(
            RequestT request,
            Endpoint<RequestT, ResponseT, ErrorT> endpoint,
            TransportOptions options) {

        QueryParameterSupport.rejectQ(endpoint.queryParameters(request));
        if (emulateCount && request instanceof CountRequest countRequest) {
            SearchRequest searchRequest = CountEmulator.toSearchRequest(countRequest, defaultIndex);
            CompletableFuture<SearchResponse<JsonData>> future = performRequestAsync(
                    searchRequest,
                    SearchRequest.createSearchEndpoint(JsonpDeserializer.of(JsonData.class)),
                    options);
            return cast(future.thenApply(CountEmulator::toCountResponse));
        }
        return delegate.performRequestAsync(request, normalizeEndpoint(request, endpoint), options);
    }

    @Override
    public JsonpMapper jsonpMapper() {
        return delegate.jsonpMapper();
    }

    @Override
    public TransportOptions options() {
        return delegate.options();
    }

    @Override
    public void close() throws IOException {
        delegate.close();
    }

    private CountResponse performCount(CountRequest request, TransportOptions options) throws IOException {
        SearchRequest searchRequest = CountEmulator.toSearchRequest(request, defaultIndex);
        SearchResponse<JsonData> response = performRequest(
                searchRequest,
                SearchRequest.createSearchEndpoint(JsonpDeserializer.of(JsonData.class)),
                options);
        return CountEmulator.toCountResponse(response);
    }

    private <RequestT, ResponseT, ErrorT> Endpoint<RequestT, ResponseT, ErrorT> normalizeEndpoint(
            RequestT request,
            Endpoint<RequestT, ResponseT, ErrorT> endpoint) {

        if (!normalizeSearchResponse || !(endpoint instanceof JsonEndpoint<?, ?, ?>)) {
            return endpoint;
        }
        @SuppressWarnings("unchecked")
        JsonEndpoint<RequestT, ResponseT, ErrorT> jsonEndpoint =
                (JsonEndpoint<RequestT, ResponseT, ErrorT>) endpoint;
        if (!endpoint.requestUrl(request).endsWith("/_search")) {
            return endpoint;
        }

        return new DelegatingJsonEndpoint<>(jsonEndpoint) {
            @Override
            public Map<String, String> queryParameters(RequestT request) {
                Map<String, String> parameters = new HashMap<>(jsonEndpoint.queryParameters(request));
                parameters.put("typed_keys", "true");
                return parameters;
            }

            @Override
            public JsonpDeserializer<ResponseT> responseDeserializer() {
                JsonpDeserializer<ResponseT> original = jsonEndpoint.responseDeserializer();
                return original == null ? null : new CompatibleJsonpDeserializer<>(original);
            }

            @Override
            public JsonpDeserializer<ErrorT> errorDeserializer(int status) {
                JsonpDeserializer<ErrorT> original = jsonEndpoint.errorDeserializer(status);
                return original == null ? null : new ErrorResponseCompatibility.Deserializer<>(original, status);
            }
        };
    }

    @SuppressWarnings("unchecked")
    private static <T> T cast(Object value) {
        return (T) value;
    }
}
