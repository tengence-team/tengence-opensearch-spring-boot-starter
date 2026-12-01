# Tengence OpenSearch Spring Boot Starter

[English](README.md) | [简体中文](README.zh-CN.md) | [繁體中文](README.zh-TW.md)

用官方 OpenSearch Java 客戶端，在 Spring Boot 專案裡直接檢索 **通智搜尋（Tengence Search）**。Starter 負責建立並設定客戶端，業務程式碼只需要提供搜尋詞和查詢 DSL。

## Starter 做了什麼

- 自動註冊 `OpenSearchClient` Bean。
- 預設連線 `https://api.tengence.com/v1/search`。
- 為每個請求加上 `Authorization: Bearer <key>`。
- 自動補上通智閘道要求的 `/v1/search` 路徑前綴。
- 設定連線逾時和讀取逾時。
- 從 `application.yml` 讀取統一設定。

## 環境要求

- Java 17 以上
- Spring Boot 3.x
- 一個通智搜尋應用及其 API Key

在 **通智雲控制台 → 通智搜尋 → 應用** 中建立應用。API Key 與應用綁定，用哪個 Key 請求，就查哪個應用的資料。

## 加入相依套件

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

Starter 會自動引入 `opensearch-java` 3.8.0 及其 Apache HttpClient 5 傳輸層。

## 設定

`src/main/resources/application.yml`：

```yaml
tengence:
  opensearch:
    uris: https://api.tengence.com/v1/search
    api-key: ${TENGENCE_SEARCH_API_KEY}
    connection-timeout: 5000
    socket-timeout: 30000
```

透過環境變數注入 Key，不要寫進程式碼庫：

```bash
export TENGENCE_SEARCH_API_KEY="sk-..."
```

| 設定項 | 預設值 | 說明 |
| --- | --- | --- |
| `tengence.opensearch.uris` | `https://api.tengence.com/v1/search` | 通智搜尋閘道位址，多個位址時只使用第一個。 |
| `tengence.opensearch.api-key` | 必填 | 應用 API Key，以 Bearer Token 傳送。 |
| `tengence.opensearch.connection-timeout` | `5000` | TCP 建立連線逾時，單位毫秒。 |
| `tengence.opensearch.socket-timeout` | `30000` | Socket / 回應逾時，單位毫秒。 |

`uris` 為空或缺少 `api-key` 時，應用會在啟動階段直接失敗。這是刻意設計，避免帶著錯誤設定靜默執行。

## 第一次查詢

注入 Starter 建立的 `OpenSearchClient`，提交 OpenSearch DSL。下面使用客戶端官方的通用請求 API：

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

用任意熟悉的 Web 框架暴露介面：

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

啟動後可以直接驗證：

```bash
curl 'http://localhost:8080/search?keyword=搜尋'
```

## 索引名固定為 `tengence`

不管應用背後實際使用哪個索引，閘道對外只暴露一個邏輯索引：`tengence`。API Key 決定查哪個應用的資料。

程式碼中使用 Starter 常數：

```java
OpenSearchProperties.DEFAULT_INDEX   // "tengence"
```

不要換成應用 ID、應用名稱或內部 OpenSearch 索引名。這些值不是該閘道支援的路徑參數。

## 請求格式

把標準 OpenSearch 查詢體發到：

```text
POST /v1/search/tengence/_search
```

Starter 已經處理 `/v1/search` 前綴，因此程式碼裡的 endpoint 只需要：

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

已在生產端點驗證過的能力：

| 能力 | 請求片段 | 結果 |
| --- | --- | --- |
| 全文匹配 | `{"query":{"match":{"title.tokens":"搜尋"}}}` | 回傳命中文件 |
| 多欄位組合 | `{"query":{"bool":{"must":[...]}}}` | 回傳組合命中結果 |
| 分頁 | `"from":3,"size":3` | 回傳第二頁 |
| 欄位裁剪 | `"_source":["title","description"]` | 只回傳指定欄位 |
| 排序 | `"sort":["_score"]` | 依評分排序 |

欄位名必須與控制台裡的索引設定一致。商品目錄常見的主召回欄位是 `title.tokens`，但實際欄位以你在通智控制台設定的索引映射為準。

## 回應結構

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
          "title": "電商搜尋+推薦一體化：從資料打通到協同優化",
          "description": "本文系統介紹電商搜尋與推薦一體化的業務價值……",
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

業務文件從 `hits.hits[]._source` 讀取。可用欄位取決於資料集和索引映射。目前閘道的 `hits.total` 是數字。

## 為什麼範例使用 `client.generic()`

`opensearch-java` 3.x 期望 `hits.total` 是物件：

```json
"total": { "value": 96, "relation": "eq" }
```

目前通智閘道回傳的是 OpenSearch 1.x 形式：

```json
"total": 96
```

因此下面這種強型別呼叫會在反序列化階段失敗：

```java
SearchResponse<JsonData> response = client.search(request, JsonData.class);
```

典型錯誤：

```text
Unexpected JSON event 'VALUE_NUMBER' instead of '[START_OBJECT, KEY_NAME]'
```

`OpenSearchClient.generic()` 是同一個客戶端提供的官方底層請求 API。它透過同一套已設定的傳輸層送出 DSL，直接回傳原始 JSON，因此既能相容目前閘道，也能相容未來回傳 OpenSearch 2.x 標準結構的閘道。在閘道升級前，建議統一使用 `generic()`。

## 錯誤處理

| HTTP | 回應碼 | 含義 | 處理建議 |
| --- | --- | --- | --- |
| `401` | `API_KEY_INVALID` | Key 缺少、失效或不相符 | 檢查 Bearer Token 和 Key 所屬應用。 |
| `400` | `BAD_REQUEST` | JSON 格式錯誤或 DSL 不支援 | 校驗請求體和欄位名。 |
| `404` | `NOT_FOUND` | 路徑或索引名錯誤 | 設定前綴後使用 `/tengence/_search`。 |
| `500` | `RECALL_SEARCH_FAILED` | 查詢執行失敗 | 退避重試，並記錄請求資訊。 |

接入階段務必記錄 HTTP 狀態和回應體，但不要記錄 API Key。

## 生產注意事項

- API Key 只能放在伺服端，不要寫進瀏覽器程式碼、行動端套件、公開倉庫或前端設定。
- 不同環境盡量使用不同的應用 Key；發現洩露後立即在通智控制台輪換。
- 閘道只提供檢索能力，不支援建立索引、寫入文件、刪除文件或叢集管理操作。
- 進階 OpenSearch 能力受閘道能力和應用索引映射限制。依賴某項 DSL 前，先用自己的應用驗證。
- 這裡的逾時是 HTTP 逾時，不是查詢 deadline。控制 `size`，翻頁使用 `from` / `size`。
- 大流量場景請在客戶端外增加快取、熔斷和可觀測性。

## 可執行範例

完整 Spring Boot 範例見 [tengence-opensearch-example](https://github.com/tengence-team/tengence-opensearch-example)：

```bash
git clone https://github.com/tengence-team/tengence-opensearch-example.git
cd tengence-opensearch-example
export TENGENCE_SEARCH_API_KEY="sk-..."
mvn spring-boot:run
curl 'http://localhost:8080/search?keyword=搜尋'
```

## 授權

Apache License 2.0。
