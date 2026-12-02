# Tengence OpenSearch Spring Boot Starter

[English](README.md) | [简体中文](README.zh-CN.md) | [繁體中文](README.zh-TW.md)

在 Spring Boot 應用中使用官方 OpenSearch Java 用戶端查詢 **通智搜尋（Tengence Search）**。

Starter 負責建立與設定用戶端、相容服務回應，並支援 `_count`。使用端只需設定服務位址與應用程式 API Key。

如果使用官方 Elasticsearch Java Client，請參閱 [通智 Elasticsearch Spring Boot Starter](https://github.com/tengence-team/tengence-elasticsearch-spring-boot-starter)。兩套 Starter 的能力邊界與設定口徑一致。

**1.1.1** 僅支援唯讀檢索：

- `_search`
- `_count`

`_msearch` 在 1.1.1 中**不支援**，詳見[能力邊界](#能力邊界)。

## Starter 做了什麼

- 自動設定 `OpenSearchClient` Bean，底層使用 `opensearch-java` 3.8.0。
- 預設位址為 `https://api.tengence.com/v1/search`。
- 為每個請求加入 `Authorization: Bearer <key>`。
- 使用設定位址中的完整 `/v1/search` 路徑作為用戶端 path prefix；Starter 不會自動補齊。
- 將服務回傳的 OpenSearch 1.x 風格 `_search` 回應正規化為 3.x 結構：
  - 數字 `hits.total` 轉為 `{ "value": 96, "relation": "eq" }`
  - 缺少的 `took` 補為 `0`
  - 缺少的 `timed_out` 補為 `false`
- 支援 `client.count()`。
- 套用連線逾時與 Socket 逾時。
- **不提供**寫入、刪除、索引管理介面。

## 環境需求

- Java 17 或更新版本
- Spring Boot 3.x
- 已建立通智搜尋應用程式並取得 API Key

在 **通智主控台 → 通智搜尋 → 應用程式** 中建立應用程式。API Key 依應用程式隔離：使用該 Key 的請求只能查詢該應用程式的資料。

## 加入相依套件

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

Starter 會引入 `opensearch-java` 3.8.0、Apache HttpClient 5 與 JSON-P 實作。

## 設定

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

透過環境變數傳入 Key，不要提交到程式碼倉庫：

```bash
export TENGENCE_SEARCH_API_KEY="sk-..."
```

| 設定項 | 預設值 | 說明 |
| --- | --- | --- |
| `tengence.opensearch.uris` | `https://api.tengence.com/v1/search` | 通智搜尋服務位址，只使用第一個 URI，且必須包含完整的 `/v1/search` 路徑。 |
| `tengence.opensearch.api-key` | 必填 | 應用程式 API Key，以 Bearer Token 傳送。 |
| `tengence.opensearch.connection-timeout` | `5000` | TCP 連線逾時，毫秒。 |
| `tengence.opensearch.socket-timeout` | `30000` | Socket / 回應逾時，毫秒。 |
| `tengence.opensearch.compat.normalize-search-response` | `true` | 是否正規化 `_search` 回應以相容 `opensearch-java` 3.x。 |

以下情況會啟動失敗：`uris` 為空、`api-key` 缺少。

## 第一次查詢

注入自動設定的 `OpenSearchClient`，使用標準強型別搜尋 API：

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

這與存取標準 OpenSearch 叢集時的 `client.search(request, Document.class)` 寫法一致。服務回應結構由 Starter 在用戶端解析前處理。

## 數量統計

`client.count()` 可直接呼叫：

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

count 請求可以帶 `query`；省略時 Starter 自動送出 `match_all`，與原生 OpenSearch 的無條件計數一致。`q` URL 參數不支援。Starter 回傳符合文件總數。

## 索引名稱固定為 `tengence`

所有請求都使用邏輯索引 `tengence`：

```java
.index(OpenSearchProperties.DEFAULT_INDEX)
```

API Key 決定查詢哪個應用程式的資料。不要嘗試存取實體索引名稱或其他租戶的索引。

## 請求格式

支援：

- 標準 OpenSearch DSL 的 `query`，包括 `match_all`、`exists`、複合查詢、script 與 function_score
- `from` 與 `size`
- `sort`
- `_source`
- 聚合與 `post_filter`；Starter 自動攜帶 `typed_keys=true`，確保官方用戶端能解析帶類型前綴的聚合鍵
- `client.search(...)`
- `client.count(...)`

不支援：

- 索引、更新、刪除、bulk、索引管理介面
- `_msearch`
- `q` URL 參數（送出前拋出 `IllegalArgumentException`）
- scroll/PIT 等其他進階檢索能力

## 回應結構

Starter 向業務程式碼回傳 3.x 相容的 `SearchResponse`：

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

說明：

- `took` 是補上的 `0`，不是服務真實耗時。
- `timed_out` 是補上的 `false`，服務不回傳該欄位。
- 數字形式的 `hits.total` 會補成物件，`relation` 為 `eq`。
- 其他服務欄位原樣保留。

## 能力邊界

### `_msearch` 不支援

1.1.1 **不支援** `_msearch`。

需要批次搜尋時，請在業務程式碼中逐次呼叫 `client.search(...)`，再自行合併結果。

原生 `_msearch` 不在本 Starter 範圍內。

### `_count` 支援

`client.count()` 回傳符合文件總數。請求沒有 DSL `query` 時，Starter 自動使用 `match_all`。`terminate_after`、`min_score` 等 count 專屬參數不保證生效。

### 唯讀

本 Starter 只用於搜尋，不提供寫入、刪除、索引管理介面。這些操作不屬於通智搜尋 API。

## 錯誤處理

| 情況 | 行為 |
| --- | --- |
| API Key 缺少或無效 | 服務回傳 HTTP 401，`opensearch-java` 拋出 `OpenSearchException`。 |
| `_msearch` | 服務回傳 HTTP 404，`opensearch-java` 拋出 `OpenSearchException`。 |

## 生產注意事項

- API Key 放在金鑰管理或環境變數中，不要進入程式碼倉庫。
- 每個應用程式使用獨立 API Key，便於區分用量。
- `took = 0` 只用於相容，不是延遲指標。延遲請在自有 HTTP 用戶端或服務側統計。
- 業務程式碼優先使用 `client.search(...)` 和 `client.count(...)`。`client.generic()` 仍可用，但不會經過強型別回應處理。
- 不要依賴 `_msearch`，本 Starter 不支援。

## 可執行範例

完整範例見 [tengence-opensearch-example](https://github.com/tengence-team/tengence-opensearch-example)，包含 **33 個 `/demo/documents/` 下的介面**，涵蓋全文、詞項、複合、評分、分頁、高亮和聚合查詢。這些是範例應用的路由，不是 Elasticsearch/OpenSearch 原生介面。可先從 `/demo/documents/count-all` 和 `/demo/documents/search` 開始。

控制器與服務實作見 [`DocumentSearchController.java`](https://github.com/tengence-team/tengence-opensearch-example/blob/main/src/main/java/com/tengence/example/document/DocumentSearchController.java) 與 [`DocumentSearchService.java`](https://github.com/tengence-team/tengence-opensearch-example/blob/main/src/main/java/com/tengence/example/document/DocumentSearchService.java)，業務程式碼只使用官方 OpenSearch import。

## 授權

Apache License 2.0。
