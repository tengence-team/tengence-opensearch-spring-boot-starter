# Tengence OpenSearch Spring Boot Starter

[English](README.md) | [简体中文](README.zh-CN.md) | [繁體中文](README.zh-TW.md)

Use the official OpenSearch Java client with **Tengence Search** in a Spring Boot application.

If you use the official Elasticsearch Java client, see the [Tengence Elasticsearch Spring Boot Starter](https://github.com/tengence-team/tengence-elasticsearch-spring-boot-starter). Both starters share the same capability boundary and configuration conventions.

The starter configures the client, adapts the gateway response to the 3.x client, and supports `_count`. You provide the service URL and an application API key.

Version **1.1.1** supports read-only search:

- `_search`
- `_count`

`_msearch` is **not supported** in 1.1.1. See [Limits](#limits).

## What this starter does

- Auto-configures an `OpenSearchClient` bean using `opensearch-java` 3.8.0.
- Uses `https://api.tengence.com/v1/search` as the default endpoint.
- Adds the API key as `Authorization: Bearer <key>` on every request.
- Uses the complete `/v1/search` path in the configured URL as the client path prefix. The starter does not append it.
- Normalizes `_search` responses returned in OpenSearch 1.x style:
  - numeric `hits.total` becomes `{ "value": 96, "relation": "eq" }`
  - missing `took` is filled with `0`
  - missing `timed_out` is filled with `false`
- Supports `client.count()`.
- Applies connection and socket timeouts.
- Does **not** add write, delete, or index-management APIs.

## Requirements

- Java 17 or newer
- Spring Boot 3.x
- A Tengence Search application and its API key

Create the application in **Tengence Console → Tengence Search → Applications**. The API key is application-scoped: requests made with the key query that application's index.

## Install

Maven:

```xml
<dependency>
  <groupId>com.tengence</groupId>
  <artifactId>tengence-opensearch-spring-boot-starter</artifactId>
  <version>1.1.1</version>
</dependency>
```

Gradle:

```groovy
implementation 'com.tengence:tengence-opensearch-spring-boot-starter:1.1.1'
```

The starter brings in `opensearch-java` 3.8.0, Apache HttpClient 5, and a JSON-P implementation.

## Configure

`src/main/resources/application.yml`:

```yaml
tengence:
  opensearch:
    uris: https://api.tengence.com/v1/search
    api-key: ${TENGENCE_SEARCH_API_KEY}
    connection-timeout: 5000
    socket-timeout: 30000
    compat:
      normalize-search-response: true
```

Set the key from the environment. Never commit it to a repository:

```bash
export TENGENCE_SEARCH_API_KEY="sk-..."
```

| Property | Default | Description |
| --- | --- | --- |
| `tengence.opensearch.uris` | `https://api.tengence.com/v1/search` | Tengence Search gateway URL. The first URI is used, and it must include the complete `/v1/search` path. |
| `tengence.opensearch.api-key` | required | Application API key. Sent as a Bearer token. |
| `tengence.opensearch.connection-timeout` | `5000` | TCP connect timeout in milliseconds. |
| `tengence.opensearch.socket-timeout` | `30000` | Socket/response timeout in milliseconds. |
| `tengence.opensearch.compat.normalize-search-response` | `true` | Normalize `_search` responses for `opensearch-java` 3.x. |

The starter fails at startup when `uris` is empty or `api-key` is missing.

## First query

Inject the auto-configured `OpenSearchClient` and use the normal typed search API:

```java
package com.example.search;

import com.tengence.opensearch.autoconfigure.OpenSearchProperties;
import org.opensearch.client.json.JsonData;
import org.opensearch.client.opensearch.OpenSearchClient;
import org.opensearch.client.opensearch._types.FieldValue;
import org.opensearch.client.opensearch.core.SearchRequest;
import org.opensearch.client.opensearch.core.SearchResponse;
import org.springframework.stereotype.Service;

@Service
public class SearchService {

    private final OpenSearchClient client;

    public SearchService(OpenSearchClient client) {
        this.client = client;
    }

    public SearchResponse<JsonData> search(String keyword) throws Exception {
        SearchRequest request = SearchRequest.of(search -> search
                .index(OpenSearchProperties.DEFAULT_INDEX)
                .query(query -> query.match(match -> match
                        .field("title.tokens")
                        .query(FieldValue.of(keyword))))
                .from(0)
                .size(10));

        return client.search(request, JsonData.class);
    }
}
```

This is the same `client.search(request, Document.class)` call you would use against a standard OpenSearch cluster. The starter handles the gateway response shape before the client parses it.

## Count

`client.count()` is supported directly:

```java
import org.opensearch.client.opensearch.core.CountRequest;
import org.opensearch.client.opensearch.core.CountResponse;

CountRequest request = CountRequest.of(count -> count
        .index(OpenSearchProperties.DEFAULT_INDEX)
        .query(query -> query.match(match -> match
                .field("title.tokens")
                .query(FieldValue.of(keyword)))));

CountResponse response = client.count(request);
long total = response.count();
```

A count request may contain a `query`. When it is omitted, the starter sends `match_all`, so an unscoped count works the same way as it does against OpenSearch. The `q` parameter is not supported. The starter returns the total number of matching documents.

## The index name is always `tengence`

All requests use the logical index `tengence`:

```java
.index(OpenSearchProperties.DEFAULT_INDEX)
```

The API key determines which application's data is queried. Do not try to address a physical index name or another tenant index.

## Supported request shape

Supported:

- `query` with the standard OpenSearch DSL, including `match_all`, `exists`, compound, script and function-score queries
- `from` and `size`
- `sort`
- `_source`
- aggregations and `post_filter`; the starter sends `typed_keys=true` so the official client can parse typed aggregation keys
- `client.search(...)`
- `client.count(...)`

Not supported:

- index, update, delete, bulk, and index-management APIs
- `_msearch`
- the `q` URL parameter
- scroll/PIT and other advanced search features

## Response shape

The starter presents a 3.x-compatible `SearchResponse`:

```json
{
  "took": 0,
  "timed_out": false,
  "hits": {
    "total": {
      "value": 96,
      "relation": "eq"
    },
    "hits": []
  },
  "_shards": {
    "total": 16,
    "successful": 16,
    "skipped": 0,
    "failed": 0
  }
}
```

Notes:

- `took` is synthesized as `0`; it is not the gateway's real execution time.
- `timed_out` is synthesized as `false`; the gateway does not return this field.
- Numeric `hits.total` is converted to an object with `"relation": "eq"`.
- Other gateway fields are passed through.

## Limits

### `_msearch` is not supported

The gateway does not expose `POST /tengence/_msearch`; it returns HTTP 404. Starter 1.1.1 does **not** provide `_msearch` because the gateway has no route for it.

If you need multiple searches, call `client.search(...)` once per query and combine the results in your application.

Native `_msearch` requires a gateway route and is outside this starter's scope.

### `_count` support

`client.count()` returns the total number of matching documents. If the request has no DSL `query`, the starter sends `match_all`. The `q` URL parameter is not supported. Count-specific options such as `terminate_after` and `min_score` are not guaranteed to take effect.

### Read-only

This starter is for search. It does not add write, delete, or index-management endpoints. Those operations are outside the Tengence Search API.

## Error handling

| Situation | Behavior |
| --- | --- |
| Missing or invalid API key | Gateway returns HTTP 401; `opensearch-java` throws `OpenSearchException`. |
| `_msearch` | Gateway returns HTTP 404; `opensearch-java` throws `OpenSearchException`. |

## Production notes

- Keep the API key in a secret manager or environment variable. Do not put it in source control.
- Use one API key per application so usage can be attributed correctly.
- Treat `took = 0` as a compatibility value, not as a latency metric. Measure latency at your own HTTP client or gateway.
- Prefer `client.search(...)` and `client.count(...)` in business code. `client.generic()` still works but bypasses typed response handling.
- Do not depend on `_msearch` until a native gateway route is available.

## Runnable example

See [tengence-opensearch-example](https://github.com/tengence-team/tengence-opensearch-example) for a complete Spring Boot application with **33 endpoints under `/documents/`**, covering full-text, term-level, compound, scoring, pagination, highlighting and aggregation queries. Start with `/documents/count-all` and `/documents/search`.

The controller and service are in [`DocumentSearchController.java`](https://github.com/tengence-team/tengence-opensearch-example/blob/main/src/main/java/com/tengence/example/document/DocumentSearchController.java) and [`DocumentSearchService.java`](https://github.com/tengence-team/tengence-opensearch-example/blob/main/src/main/java/com/tengence/example/document/DocumentSearchService.java). The business code uses only official OpenSearch imports.

## License

Apache License 2.0.
