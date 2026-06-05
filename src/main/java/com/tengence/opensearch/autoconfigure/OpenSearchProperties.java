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
}
