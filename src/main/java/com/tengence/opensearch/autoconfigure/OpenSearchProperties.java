package com.tengence.opensearch.autoconfigure;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "tengence.opensearch")
public class OpenSearchProperties {

    /**
     * 默认索引名称
     */
    public static final String DEFAULT_INDEX = "tengence";

    /**
     * OpenSearch 服务地址
     * 默认：https://api.tengence.com/v1/search
     */
    private String[] uris = new String[]{"https://api.tengence.com/v1/search"};

    /**
     * API Key 用于 Bearer 认证
     */
    private String apiKey;

    /**
     * 连接超时（毫秒），默认 5000
     */
    private int connectionTimeout = 5000;

    /**
     * Socket 超时（毫秒），默认 30000
     */
    private int socketTimeout = 30000;

    /**
     * 客户端兼容层配置
     */
    private Compat compat = new Compat();

    public Compat getCompat() {
        return compat;
    }

    public void setCompat(Compat compat) {
        this.compat = compat == null ? new Compat() : compat;
    }

    public String[] getUris() {
        return uris;
    }

    public void setUris(String[] uris) {
        this.uris = uris;
    }

    public String getApiKey() {
        return apiKey;
    }

    public void setApiKey(String apiKey) {
        this.apiKey = apiKey;
    }

    public int getConnectionTimeout() {
        return connectionTimeout;
    }

    public void setConnectionTimeout(int connectionTimeout) {
        this.connectionTimeout = connectionTimeout;
    }

    public int getSocketTimeout() {
        return socketTimeout;
    }

    public void setSocketTimeout(int socketTimeout) {
        this.socketTimeout = socketTimeout;
    }

    /**
     * 兼容层开关
     */
    public static class Compat {

        /**
         * 是否把网关返回的 OpenSearch 1.x 风格 _search 响应归一化为 3.x 结构。
         * 默认 true。
         */
        private boolean normalizeSearchResponse = true;

        /**
         * 是否用 _search size=1 模拟 _count。默认 true。
         */
        private boolean emulateCount = true;

        public boolean isNormalizeSearchResponse() {
            return normalizeSearchResponse;
        }

        public void setNormalizeSearchResponse(boolean normalizeSearchResponse) {
            this.normalizeSearchResponse = normalizeSearchResponse;
        }

        public boolean isEmulateCount() {
            return emulateCount;
        }

        public void setEmulateCount(boolean emulateCount) {
            this.emulateCount = emulateCount;
        }
    }
}
