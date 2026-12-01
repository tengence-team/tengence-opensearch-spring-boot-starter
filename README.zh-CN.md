# Tengence OpenSearch Spring Boot Starter

[English](README.md) | [简体中文](README.zh-CN.md) | [繁體中文](README.zh-TW.md)

用官方 OpenSearch Java 客户端，在 Spring Boot 项目里直接检索 **通智搜索（Tengence Search）**。Starter 负责创建并配置客户端，业务代码只需要提供搜索词和查询 DSL。

## Starter 做了什么

- 自动注册 `OpenSearchClient` Bean。
- 默认连接 `https://api.tengence.com/v1/search`。
- 为每个请求加上 `Authorization: Bearer <key>`。
- 自动补上通智网关要求的 `/v1/search` 路径前缀。
- 设置连接超时和读取超时。
- 从 `application.yml` 读取统一配置。

## 环境要求

- Java 17 及以上
- Spring Boot 3.x
- 一个通智搜索应用及其 API Key

在 **通智云控制台 → 通智搜索 → 应用** 中创建应用。API Key 与应用绑定，用哪个 Key 请求，就查哪个应用的数据。

## 添加依赖

Maven：

```xml
<dependency>
  <groupId>com.tengence</groupId>
  <artifactId>tengence-opensearch-spring-boot-starter</artifactId>
  <version>1.0.0</version>
</dependency>
```

Gradle：

```groovy
implementation 'com.tengence:tengence-opensearch-spring-boot-starter:1.0.0'
```

Starter 会自动引入 `opensearch-java` 3.8.0 及其 Apache HttpClient 5 传输层。

## 配置

`src/main/resources/application.yml`：

```yaml
tengence:
  opensearch:
    uris: https://api.tengence.com/v1/search
    api-key: ${TENGENCE_SEARCH_API_KEY}
    connection-timeout: 5000
    socket-timeout: 30000
```

通过环境变量注入 Key，不要写进代码库：

```bash
export TENGENCE_SEARCH_API_KEY="sk-..."
```

| 配置项 | 默认值 | 说明 |
| --- | --- | --- |
| `tengence.opensearch.uris` | `https://api.tengence.com/v1/search` | 通智搜索网关地址，多个地址时只使用第一个。 |
| `tengence.opensearch.api-key` | 必填 | 应用 API Key，以 Bearer Token 发送。 |
| `tengence.opensearch.connection-timeout` | `5000` | TCP 建连超时，单位毫秒。 |
| `tengence.opensearch.socket-timeout` | `30000` | Socket / 响应超时，单位毫秒。 |

`uris` 为空或缺少 `api-key` 时，应用会在启动阶段直接失败。这是刻意设计，避免带着错误配置静默运行。

## 第一次查询

注入 Starter 创建的 `OpenSearchClient`，提交 OpenSearch DSL。下面使用客户端官方的通用请求 API：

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

用任意熟悉的 Web 框架暴露接口：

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

启动后可以直接验证：

```bash
curl 'http://localhost:8080/search?keyword=搜索'
```

## 索引名固定为 `tengence`

不管应用背后实际使用哪个索引，网关对外只暴露一个逻辑索引：`tengence`。API Key 决定查哪个应用的数据。

代码中使用 Starter 常量：

```java
OpenSearchProperties.DEFAULT_INDEX   // "tengence"
```

不要换成应用 ID、应用名称或内部 OpenSearch 索引名。这些值不是该网关支持的路径参数。

## 请求格式

把标准 OpenSearch 查询体发到：

```text
POST /v1/search/tengence/_search
```

Starter 已经处理 `/v1/search` 前缀，因此代码里的 endpoint 只需要：

```text
/tengence/_search
```

常用 DSL：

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

已在生产端点验证过的能力：

| 能力 | 请求片段 | 结果 |
| --- | --- | --- |
| 全文匹配 | `{"query":{"match":{"title.tokens":"搜索"}}}` | 返回命中文档 |
| 多字段组合 | `{"query":{"bool":{"must":[...]}}}` | 返回组合命中结果 |
| 分页 | `"from":3,"size":3` | 返回第二页 |
| 字段裁剪 | `"_source":["title","description"]` | 只返回指定字段 |
| 排序 | `"sort":["_score"]` | 按评分排序 |

字段名必须与控制台里的索引配置一致。商品目录常见的主召回字段是 `title.tokens`，但实际字段以你在通智控制台配置的索引映射为准。

## 响应结构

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

业务文档从 `hits.hits[]._source` 读取。可用字段取决于数据集和索引映射。当前网关的 `hits.total` 是数字。

## 为什么示例使用 `client.generic()`

`opensearch-java` 3.x 期望 `hits.total` 是对象：

```json
"total": { "value": 96, "relation": "eq" }
```

当前通智网关返回的是 OpenSearch 1.x 形式：

```json
"total": 96
```

因此下面这种强类型调用会在反序列化阶段失败：

```java
SearchResponse<JsonData> response = client.search(request, JsonData.class);
```

典型报错：

```text
Unexpected JSON event 'VALUE_NUMBER' instead of '[START_OBJECT, KEY_NAME]'
```

`OpenSearchClient.generic()` 是同一个客户端提供的官方底层请求 API。它通过同一套已配置的传输层发送 DSL，直接返回原始 JSON，因此既能兼容当前网关，也能兼容未来返回 OpenSearch 2.x 标准结构的网关。在网关升级前，推荐统一使用 `generic()`。

## 错误处理

| HTTP | 响应码 | 含义 | 处理建议 |
| --- | --- | --- | --- |
| `401` | `API_KEY_INVALID` | Key 缺失、失效或不匹配 | 检查 Bearer Token 和 Key 所属应用。 |
| `400` | `BAD_REQUEST` | JSON 格式错误或 DSL 不支持 | 校验请求体和字段名。 |
| `404` | `NOT_FOUND` | 路径或索引名错误 | 配置前缀后使用 `/tengence/_search`。 |
| `500` | `RECALL_SEARCH_FAILED` | 查询执行失败 | 退避重试，并记录请求信息。 |

接入阶段务必记录 HTTP 状态和响应体，但不要记录 API Key。

## 生产注意事项

- API Key 只能放在服务端，不要写进浏览器代码、移动端包、公开仓库或前端配置。
- 不同环境尽量使用不同的应用 Key；发现泄露后立即在通智控制台轮换。
- 网关只提供检索能力，不支持创建索引、写入文档、删除文档或集群管理操作。
- 高级 OpenSearch 能力受网关能力和应用索引映射限制。依赖某项 DSL 前，先用自己的应用验证。
- 这里的超时是 HTTP 超时，不是查询 deadline。控制 `size`，翻页使用 `from` / `size`。
- 大流量场景请在客户端外增加缓存、熔断和可观测性。

## 可运行示例

完整 Spring Boot 示例见 [tengence-opensearch-example](https://github.com/tengence-team/tengence-opensearch-example)：

```bash
git clone https://github.com/tengence-team/tengence-opensearch-example.git
cd tengence-opensearch-example
export TENGENCE_SEARCH_API_KEY="sk-..."
mvn spring-boot:run
curl 'http://localhost:8080/search?keyword=搜索'
```

## 许可证

Apache License 2.0。
