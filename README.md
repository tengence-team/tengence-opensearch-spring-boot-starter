# Tengence OpenSearch Spring Boot Starter

[English](README.md) | [简体中文](README.zh-CN.md) | [繁體中文](README.zh-TW.md)

Use the official OpenSearch Java client to query **Tengence Search** from a Spring Boot application. The starter creates and configures the client, so you only provide the service URL and API key.

## What this starter does

- Auto-configures an `OpenSearchClient` bean.
- Uses `https://api.tengence.com/v1/search` as the default endpoint.
- Adds the API key as `Authorization: Bearer <key>` on every request.
- Applies the `/v1/search` path prefix expected by the Tengence gateway.
- Applies connection and socket timeouts.
- Reads the standard Tengence properties from `application.yml`.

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
  <version>1.0.0</version>
</dependency>
```

Gradle:

```groovy
implementation 'com.tengence:tengence-opensearch-spring-boot-starter:1.0.0'
```

The starter brings in `opensearch-java` 3.8.0 and its Apache HttpClient 5 transport.

## Configure

`src/main/resources/application.yml`:

```yaml
tengence:
  opensearch:
    uris: https://api.tengence.com/v1/search
    api-key: ${TENGENCE_SEARCH_API_KEY}
    connection-timeout: 5000
    socket-timeout: 30000
```

Set the key from the environment. Never commit it to a repository:

```bash
export TENGENCE_SEARCH_API_KEY="sk-..."
```

| Property | Default | Description |
| --- | --- | --- |
| `tengence.opensearch.uris` | `https://api.tengence.com/v1/search` | Tengence Search gateway URL. The first URI is used. |
| `tengence.opensearch.api-key` | required | Application API key. Sent as a Bearer token. |
| `tengence.opensearch.connection-timeout` | `5000` | TCP connect timeout in milliseconds. |
| `tengence.opensearch.socket-timeout` | `30000` | Socket/response timeout in milliseconds. |

The starter fails at startup when `uris` is empty or `api-key` is missing. This is intentional: a misconfigured client should not start silently.

## First query

Inject the auto-configured `OpenSearchClient` and send an OpenSearch DSL request. This example uses the client's official generic request API:

```java
package com.example.search;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.tengence.opensearch.autoconfigure.OpenSearchProperties;
import org.opensearch.client.opensearch.OpenSearchClient;
import org.opensearch.client.opensearch.generic.Body;
import org.opensearch.client.opensearch.generic.Requests;
import org.opensearch.client.opensearch.generic.Response;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

@Service
public class SearchService {

    private final OpenSearchClient client;
    private final ObjectMapper objectMapper;

    public SearchService(OpenSearchClient client, ObjectMapper objectMapper) {
        this.client = client;
        this.objectMapper = objectMapper;
    }

    public JsonNode search(String keyword) throws Exception {
        Map<String, Object> body = Map.of(
                "query", Map.of("match", Map.of("title.tokens", keyword)),
                "from", 0,
                "size", 10
        );

        String requestJson = objectMapper.writeValueAsString(body);

        var request = Requests.create(
                "POST",
                "/" + OpenSearchProperties.DEFAULT_INDEX + "/_search",
                List.of(),
                Map.of(),
                Body.from(requestJson.getBytes(StandardCharsets.UTF_8), MediaType.APPLICATION_JSON_VALUE)
        );

        try (Response response = client.generic().execute(request)) {
            String responseJson = response.getBody()
                    .map(Body::bodyAsString)
                    .orElse("{}");

            if (response.getStatus() >= 400) {
                throw new IllegalStateException(
                        "Tengence Search returned HTTP " + response.getStatus() + ": " + responseJson);
            }

            return objectMapper.readTree(responseJson);
        }
    }
}
```

Expose it with any HTTP framework you already use:

```java
@RestController
public class SearchController {

    private final SearchService searchService;

    public SearchController(SearchService searchService) {
        this.searchService = searchService;
    }

    @GetMapping(value = "/search", produces = MediaType.APPLICATION_JSON_VALUE)
    public JsonNode search(@RequestParam(defaultValue = "search") String keyword) throws Exception {
        return searchService.search(keyword);
    }
}
```

Run the application and query it:

```bash
curl 'http://localhost:8080/search?keyword=search'
```

## The index name is always `tengence`

The gateway exposes one logical index named `tengence`, regardless of the actual index behind your application. The API key selects the application and its data.

Use the starter constant:

```java
OpenSearchProperties.DEFAULT_INDEX   // "tengence"
```

Do not replace it with your application ID, application name, or an internal OpenSearch index name. Those values are not valid path segments for this gateway.

## Supported request shape

Send a standard OpenSearch search body to:

```text
POST /v1/search/tengence/_search
```

The starter already applies `/v1/search`, so your request endpoint is only:

```text
/tengence/_search
```

Commonly used DSL features:

```json
{
  "query": {
    "bool": {
      "must": [
        { "match": { "title.tokens": "sofa" } },
        { "match": { "description": "linen cover" } }
      ]
    }
  },
  "from": 0,
  "size": 10,
  "_source": ["title", "description", "language"],
  "sort": ["_score"]
}
```

Working examples verified against the production endpoint:

| Feature | Request fragment | Result |
| --- | --- | --- |
| Full-text match | `{"query":{"match":{"title.tokens":"搜索"}}}` | Returns matching documents |
| Multi-field bool | `{"query":{"bool":{"must":[...]}}}` | Returns combined matches |
| Pagination | `"from":3,"size":3` | Returns the second page |
| Field filtering | `"_source":["title","description"]` | Returns only selected fields |
| Sort | `"sort":["_score"]` | Returns score-ordered results |

Use the exact field names defined in your application's index configuration. For a product catalog this is often `title.tokens`, but the field list is controlled by the index mapping in Tengence Console.

## Response shape

```json
{
  "hits": {
    "total": 96,
    "hits": [
      {
        "_id": "302",
        "_score": 0.651,
        "_index": "tengence",
        "_type": "_doc",
        "_source": {
          "title": "电商搜索+推荐一体化：从数据打通到协同优化",
          "description": "本文系统介绍电商搜索与推荐一体化的业务价值……",
          "language": "zh-hans"
        }
      }
    ]
  },
  "_shards": {
    "total": 16,
    "successful": 16,
    "skipped": 0,
    "failed": 0
  }
}
```

Read the documents from `hits.hits[]._source`. The available fields depend on the dataset and index mapping. `hits.total` is a number on the current Tengence gateway.

## Why the example uses `client.generic()`

`opensearch-java` 3.x expects `hits.total` to be an object:

```json
"total": { "value": 96, "relation": "eq" }
```

The current Tengence gateway returns the OpenSearch 1.x form:

```json
"total": 96
```

As a result, the typed call below fails during response deserialization:

```java
SearchResponse<JsonData> response = client.search(request, JsonData.class);
```

Typical error:

```text
Unexpected JSON event 'VALUE_NUMBER' instead of '[START_OBJECT, KEY_NAME]'
```

`OpenSearchClient.generic()` is the official low-level request API of the same client. It sends the same DSL through the same configured transport and returns the raw JSON body, so it works with both the current gateway and a future OpenSearch 2.x-compatible response. Use `generic()` until the gateway returns the standard `total` object.

## Error handling

| HTTP | Response code | Meaning | Action |
| --- | --- | --- | --- |
| `401` | `API_KEY_INVALID` | Missing, revoked, or wrong API key | Check the Bearer token and the application that owns it. |
| `400` | `BAD_REQUEST` | Malformed JSON or unsupported DSL | Validate the request body and field names. |
| `404` | `NOT_FOUND` | Wrong path or index name | Use `/tengence/_search` after the configured prefix. |
| `500` | `RECALL_SEARCH_FAILED` | Query execution failed | Retry with backoff; log the request ID if available. |

Always log the HTTP status and response body during integration. Do not log the API key.

## Production notes

- Keep the API key on the server. Never expose it in browser code, mobile packages, public repositories, or client-side configuration.
- Use one application key per environment when possible, and rotate the key in Tengence Console if it leaks.
- The gateway is read-only for search. It does not support index creation, document writes, deletes, or cluster administration.
- Advanced OpenSearch features are limited by the gateway and the application's index mapping. Test every DSL feature you depend on against your own application.
- Timeouts are HTTP timeouts, not query deadlines. Keep `size` reasonable and paginate with `from`/`size`.
- For high-volume traffic, add your own cache, circuit breaker, and observability around the client.

## Runnable example

See [tengence-opensearch-example](https://github.com/tengence-team/tengence-opensearch-example) for a complete Spring Boot application:

```bash
git clone https://github.com/tengence-team/tengence-opensearch-example.git
cd tengence-opensearch-example
export TENGENCE_SEARCH_API_KEY="sk-..."
mvn spring-boot:run
curl 'http://localhost:8080/search?keyword=search'
```

## License

Apache License 2.0.
