package com.tengence.opensearch.autoconfigure;

import com.tengence.opensearch.autoconfigure.compat.TengenceOpenSearchTransport;
import org.apache.hc.client5.http.config.ConnectionConfig;
import org.apache.hc.client5.http.config.RequestConfig;
import org.apache.hc.client5.http.impl.nio.PoolingAsyncClientConnectionManager;
import org.apache.hc.client5.http.impl.nio.PoolingAsyncClientConnectionManagerBuilder;
import org.apache.hc.client5.http.ssl.ClientTlsStrategyBuilder;
import org.apache.hc.core5.http.HttpHost;
import org.apache.hc.core5.http.message.BasicHeader;
import org.apache.hc.core5.http.nio.ssl.TlsStrategy;
import org.apache.hc.core5.reactor.ssl.TlsDetails;
import org.apache.hc.core5.ssl.SSLContextBuilder;
import org.apache.hc.core5.util.Timeout;
import org.opensearch.client.opensearch.OpenSearchClient;
import org.opensearch.client.transport.OpenSearchTransport;
import org.opensearch.client.transport.httpclient5.ApacheHttpClient5TransportBuilder;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import javax.net.ssl.SSLContext;
import java.net.URL;
import java.util.Collections;

/**
 * OpenSearch 自动配置
 */
@Configuration
@ConditionalOnClass({OpenSearchClient.class, ApacheHttpClient5TransportBuilder.class})
@EnableConfigurationProperties(OpenSearchProperties.class)
public class OpenSearchAutoConfiguration {

    private final OpenSearchProperties properties;

    public OpenSearchAutoConfiguration(OpenSearchProperties properties) {
        this.properties = properties;
    }

    /**
     * 创建 OpenSearchClient Bean
     */
    @Bean
    @ConditionalOnMissingBean
    public OpenSearchClient openSearchClient() {
        try {
            validateProperties();

            URL url = new URL(properties.getUris()[0]);
            String hostname = url.getHost();
            int port = url.getPort() == -1 ? (url.getProtocol().equals("https") ? 443 : 80) : url.getPort();
            String scheme = url.getProtocol();
            String path = url.getPath();

            HttpHost httpHost = new HttpHost(scheme, hostname, port);

            ApacheHttpClient5TransportBuilder builder = ApacheHttpClient5TransportBuilder.builder(httpHost);

            // 设置路径前缀（如 /v1/search）
            if (path != null && !path.isEmpty() && !path.equals("/")) {
                builder.setPathPrefix(path);
            }

            Timeout timeoutConnection = Timeout.ofMilliseconds(properties.getConnectionTimeout());
            Timeout timeoutSocket = Timeout.ofMilliseconds(properties.getSocketTimeout());

            ConnectionConfig connectionConfig = ConnectionConfig.custom()
                    .setConnectTimeout(timeoutConnection)
                    .setSocketTimeout(timeoutSocket)
                    .build();

            RequestConfig requestConfig = RequestConfig.custom()
                    .setResponseTimeout(timeoutSocket)
                    .build();

            builder.setHttpClientConfigCallback(httpClientBuilder -> {
                try {
                    // 创建 SSL Context（跳过证书验证）
                    SSLContext sslContext = SSLContextBuilder.create()
                            .loadTrustMaterial(null, (chains, authType) -> true)
                            .build();

                    TlsStrategy tlsStrategy = ClientTlsStrategyBuilder.create()
                            .setSslContext(sslContext)
                            .setTlsDetailsFactory(sslEngine -> new TlsDetails(sslEngine.getSession(), sslEngine.getApplicationProtocol()))
                            .build();

                    PoolingAsyncClientConnectionManager connectionManager = PoolingAsyncClientConnectionManagerBuilder.create()
                            .setTlsStrategy(tlsStrategy)
                            .setDefaultConnectionConfig(connectionConfig)
                            .build();

                    return httpClientBuilder
                            .setConnectionManager(connectionManager)
                            .setDefaultRequestConfig(requestConfig)
                            .setDefaultHeaders(Collections.singletonList(
                                    new BasicHeader("Authorization", "Bearer " + properties.getApiKey())
                            ));
                } catch (Exception e) {
                    throw new RuntimeException("OpenSearch Client HttpClient 配置失败", e);
                }
            });

            OpenSearchTransport transport = builder.build();
            OpenSearchProperties.Compat compat = properties.getCompat();
            transport = new TengenceOpenSearchTransport(
                    transport,
                    OpenSearchProperties.DEFAULT_INDEX,
                    compat.isNormalizeSearchResponse(),
                    compat.isEmulateCount()
            );
            return new OpenSearchClient(transport);

        } catch (Exception e) {
            throw new RuntimeException("OpenSearch Client 创建失败", e);
        }
    }

    /**
     * 验证配置参数
     */
    private void validateProperties() {
        if (properties.getUris() == null || properties.getUris().length == 0) {
            throw new IllegalArgumentException("tengence.opensearch.uris 不能为空");
        }
        if (properties.getApiKey() == null || properties.getApiKey().trim().isEmpty()) {
            throw new IllegalArgumentException("tengence.opensearch.api-key 不能为空");
        }
        OpenSearchProperties.Compat compat = properties.getCompat();
        if (compat.isEmulateCount() && !compat.isNormalizeSearchResponse()) {
            throw new IllegalArgumentException(
                    "tengence.opensearch.compat.emulate-count 需要 normalize-search-response=true");
        }
    }
}
