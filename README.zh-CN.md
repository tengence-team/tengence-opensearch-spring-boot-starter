# Tengence OpenSearch Spring Boot Starter

[English](README.md) | [简体中文](README.zh-CN.md) | [繁體中文](README.zh-TW.md)

在 Spring Boot 应用中使用官方 OpenSearch Java 客户端查询 **通智搜索（Tengence Search）**。

Starter 负责创建和配置客户端、兼容服务响应，并支持 `_count`。使用方只需要配置服务地址和应用 API Key。

如果使用官方 Elasticsearch Java Client，请参阅 [通智 Elasticsearch Spring Boot Starter](https://github.com/tengence-team/tengence-elasticsearch-spring-boot-starter)。两套 Starter 的能力边界和配置口径一致。

**1.1.1** 只支持只读检索：

- `_search`
- `_count`

`_msearch` 在 1.1.1 中**不支持**，详见[能力边界](#能力边界)。

## Starter 做了什么

- 自动配置 `OpenSearchClient` Bean，底层使用 `opensearch-java` 3.8.0。
- 默认地址为 `https://api.tengence.com/v1/search`。
- 为每个请求添加 `Authorization: Bearer <key>`。
- 使用配置地址中的完整 `/v1/search` 路径作为客户端 path prefix；Starter 不会自动补全。
- 把服务返回的 OpenSearch 1.x 风格 `_search` 响应归一化为 3.x 结构：
  - 数字 `hits.total` 转为 `{ "value": 96, "relation": "eq" }`
  - 缺失的 `took` 补为 `0`
  - 缺失的 `timed_out` 补为 `false`
- 支持 `client.count()`。
- 应用连接超时和 Socket 超时。
- **不提供**写入、删除、索引管理接口。

## 环境要求

- Java 17 或更高版本
- Spring Boot 3.x
- 已创建通智搜索应用并拿到 API Key

在 **通智控制台 → 通智搜索 → 应用** 中创建应用。API Key 按应用隔离：使用该 Key 的请求只能查询该应用的数据。

## 添加依赖

Maven：

```xml
<dependency>
  <groupId>com.tengence</groupId>
  <artifactId>tengence-opensearch-spring-boot-starter</artifactId>
  <version>1.1.1</version>
</dependency>
```

Gradle：

```groovy
implementation 'com.tengence:tengence-opensearch-spring-boot-starter:1.1.1'
```

Starter 会引入 `opensearch-java` 3.8.0、Apache HttpClient 5 和 JSON-P 实现。

## 配置

`src/main/resources/application.yml`：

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

通过环境变量传入 Key，不要提交到代码仓库：

```bash
export TENGENCE_SEARCH_API_KEY="sk-..."
```

| 配置项 | 默认值 | 说明 |
| --- | --- | --- |
| `tengence.opensearch.uris` | `https://api.tengence.com/v1/search` | 通智搜索服务地址，只使用第一个 URI，且必须包含完整的 `/v1/search` 路径。 |
| `tengence.opensearch.api-key` | 必填 | 应用 API Key，以 Bearer Token 发送。 |
| `tengence.opensearch.connection-timeout` | `5000` | TCP 连接超时，毫秒。 |
| `tengence.opensearch.socket-timeout` | `30000` | Socket / 响应超时，毫秒。 |
| `tengence.opensearch.compat.normalize-search-response` | `true` | 是否归一化 `_search` 响应以适配 `opensearch-java` 3.x。 |

以下情况启动失败：`uris` 为空、`api-key` 缺失。

## 第一次查询

注入自动配置的 `OpenSearchClient`，使用标准强类型搜索 API：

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

这与访问标准 OpenSearch 集群时的 `client.search(request, Document.class)` 写法一致。服务响应结构由 Starter 在客户端解析前处理。

## 数量统计

`client.count()` 可直接调用：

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

count 请求可以带 `query`；省略时 Starter 自动发送 `match_all`，与原生 OpenSearch 的无条件计数一致。`q` URL 参数不支持。Starter 返回匹配文档总数。

## 索引名固定为 `tengence`

所有请求都使用逻辑索引 `tengence`：

```java
.index(OpenSearchProperties.DEFAULT_INDEX)
```

API Key 决定查询哪个应用的数据。不要尝试访问物理索引名或其他租户的索引。

## 请求格式

支持：

- 标准 OpenSearch DSL 的 `query`，包括 `match_all`、`exists`、复合查询、script 和 function_score
- `from` 与 `size`
- `sort`
- `_source`
- 聚合与 `post_filter`；Starter 自动携带 `typed_keys=true`，保证官方客户端能解析带类型前缀的聚合键
- `client.search(...)`
- `client.count(...)`

不支持：

- 索引、更新、删除、bulk、索引管理接口
- `_msearch`
- `q` URL 参数（发送前抛出 `IllegalArgumentException`）
- scroll/PIT 等其他高级检索能力

## 响应结构

Starter 向业务代码返回 3.x 兼容的 `SearchResponse`：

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

说明：

- `took` 是补的 `0`，不是服务真实耗时。
- `timed_out` 是补的 `false`，服务不返回该字段。
- 数字形式的 `hits.total` 会补成对象，`relation` 为 `eq`。
- 其他服务字段原样保留。

## 能力边界

### `_msearch` 不支持

1.1.1 **不支持** `_msearch`。

需要批量搜索时，请在业务代码中逐次调用 `client.search(...)`，再自行合并结果。

原生 `_msearch` 不在本 Starter 范围内。

### `_count` 支持

`client.count()` 返回匹配文档总数。请求没有 DSL `query` 时，Starter 自动使用 `match_all`。`terminate_after`、`min_score` 等 count 专属参数不保证生效。

### 只读

本 Starter 只用于搜索，不提供写入、删除、索引管理接口。这些操作不属于通智搜索 API。

## 错误处理

| 情况 | 行为 |
| --- | --- |
| API Key 缺失或无效 | 服务返回 HTTP 401，`opensearch-java` 抛出 `OpenSearchException`。 |
| `_msearch` | 服务返回 HTTP 404，`opensearch-java` 抛出 `OpenSearchException`。 |

## 生产注意事项

- API Key 放在密钥管理或环境变量中，不要进入代码仓库。
- 每个应用使用独立 API Key，便于区分用量。
- `took = 0` 只用于兼容，不是延迟指标。延迟请在自有 HTTP 客户端或服务侧统计。
- 业务代码优先使用 `client.search(...)` 和 `client.count(...)`。`client.generic()` 仍可用，但不会经过强类型响应处理。
- 不要依赖 `_msearch`，本 Starter 不支持。

## 可运行示例

完整示例见 [tengence-opensearch-example](https://github.com/tengence-team/tengence-opensearch-example)，包含 **33 个 `/demo/documents/` 下的接口**，覆盖全文、词项、复合、打分、分页、高亮和聚合查询。这些是示例应用的路由，不是 Elasticsearch/OpenSearch 原生接口。可先从 `/demo/documents/count-all` 和 `/demo/documents/search` 开始。

控制器和服务实现见 [`DocumentSearchController.java`](https://github.com/tengence-team/tengence-opensearch-example/blob/main/src/main/java/com/tengence/example/document/DocumentSearchController.java) 与 [`DocumentSearchService.java`](https://github.com/tengence-team/tengence-opensearch-example/blob/main/src/main/java/com/tengence/example/document/DocumentSearchService.java)，业务代码只使用官方 OpenSearch import。

## 许可证

Apache License 2.0。
