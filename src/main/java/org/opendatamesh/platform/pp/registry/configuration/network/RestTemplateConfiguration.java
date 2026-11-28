package org.opendatamesh.platform.pp.registry.configuration.network;

import org.apache.hc.client5.http.ConnectionKeepAliveStrategy;
import org.apache.hc.client5.http.config.ConnectionConfig;
import org.apache.hc.client5.http.config.RequestConfig;
import org.apache.hc.client5.http.impl.classic.CloseableHttpClient;
import org.apache.hc.client5.http.impl.classic.HttpClients;
import org.apache.hc.client5.http.impl.io.PoolingHttpClientConnectionManager;
import org.apache.hc.core5.http.HeaderElement;
import org.apache.hc.core5.http.HeaderElements;
import org.apache.hc.core5.http.message.BasicHeaderValueParser;
import org.apache.hc.core5.http.message.ParserCursor;
import org.apache.hc.core5.util.TimeValue;
import org.apache.hc.core5.util.Timeout;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.web.client.RestTemplateBuilder;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.HttpComponentsClientHttpRequestFactory;
import org.springframework.scheduling.annotation.Scheduled;

import java.util.Arrays;
import java.util.Optional;
import java.util.concurrent.TimeUnit;

/*
https://springframework.guru/using-resttemplate-with-apaches-httpclient/
 */
@Configuration
public class RestTemplateConfiguration {

    /**
     * Timeout (connect, connection request, socket/response) applied to every outbound HTTP call
     * made through the shared RestTemplateBuilder (policy service, notification service, git providers).
     * Override with odm.http-client.timeout-seconds or env ODM_HTTPCLIENT_TIMEOUTSECONDS.
     */
    @Value("${odm.http-client.timeout-seconds:60}")
    private int timeoutSeconds;

    /**
     * Maximum number of pooled connections across all routes, shared by every outbound client.
     * Override with odm.http-client.max-connections or env ODM_HTTPCLIENT_MAXCONNECTIONS.
     */
    @Value("${odm.http-client.max-connections:50}")
    private int maxConnections;

    /**
     * Maximum number of pooled connections per route (target host).
     * Override with odm.http-client.max-connections-per-route or env ODM_HTTPCLIENT_MAXCONNECTIONSPERROUTE.
     */
    @Value("${odm.http-client.max-connections-per-route:20}")
    private int maxConnectionsPerRoute;

    @Bean
    public PoolingHttpClientConnectionManager poolingConnectionManager() {
        // Configure connection-level timeouts
        ConnectionConfig connectionConfig = ConnectionConfig.custom()
                .setConnectTimeout(Timeout.ofSeconds(timeoutSeconds)) // time to open a server connection
                .setSocketTimeout(Timeout.ofSeconds(timeoutSeconds)) // socket timeout
                .setTimeToLive(TimeValue.ofMinutes(10)) // connection time to live
                .build();

        PoolingHttpClientConnectionManager poolingConnectionManager = new PoolingHttpClientConnectionManager();
        // set a total amount of connections across all HTTP routes
        poolingConnectionManager.setMaxTotal(maxConnections);
        // set a maximum amount of connections for each HTTP route in pool
        poolingConnectionManager.setDefaultMaxPerRoute(maxConnectionsPerRoute);
        // set default connection configuration
        poolingConnectionManager.setDefaultConnectionConfig(connectionConfig);
        return poolingConnectionManager;
    }

    /*
     * A connection Keep-Alive strategy determines how long a connection may remain unused in the pool until it is closed.
     * This ensures that connections that are no longer needed are closed again promptly.
     * The bean implements the following behavior: If the server does not send a Keep-Alive header in the response,
     * the connections are kept alive for 20 seconds by default.
     * This implementation is a workaround to bypass the Apache Keep-Alive strategy.
     * Apaches strategy assumes that connections should remain alive indefinitely if the server does not send
     * a Keep-Alive header.
     * This standard behavior is now explicitly circumvented by our implementation.
     */
    @Bean
    public ConnectionKeepAliveStrategy connectionKeepAliveStrategy() {
        return (httpResponse, httpContext) -> Optional.ofNullable(httpResponse.getFirstHeader(HeaderElements.KEEP_ALIVE))
                .map(header -> Optional.ofNullable(header.getValue())
                        .map(headerValue -> {
                            ParserCursor cursor = new ParserCursor(0, headerValue.length());
                            HeaderElement[] elements = BasicHeaderValueParser.INSTANCE.parseElements(headerValue, cursor);
                            return Arrays.stream(elements)
                                    .filter(element -> "timeout".equalsIgnoreCase(element.getName()))
                                    .findFirst()
                                    .map(element -> {
                                        try {
                                            long timeoutSeconds = Long.parseLong(element.getValue());
                                            return TimeValue.ofSeconds(timeoutSeconds);
                                        } catch (NumberFormatException e) {
                                            return TimeValue.ofSeconds(20);
                                        }
                                    })
                                    .orElse(TimeValue.ofSeconds(20));
                        })
                        .orElse(TimeValue.ofSeconds(20)))
                .orElse(TimeValue.ofSeconds(20));
    }

    /* Furthermore, we want to configure a connection monitor that runs every 20 seconds
     * and closes outdated connections as well as long waiting connections.
     */
    @Bean
    public Runnable idleConnectionMonitor(PoolingHttpClientConnectionManager pool) {
        return new Runnable() {
            final Logger logger = LoggerFactory.getLogger(getClass());

            @Override
            @Scheduled(fixedDelay = 60000)
            public void run() {
                // only if connection pool is initialised
                if (pool != null) {
                    logger.debug("Cleaning expired and idle connections");
                    pool.closeExpired();
                    pool.closeIdle(TimeValue.ofSeconds(20));
                }
            }
        };
    }

    @Bean
    public RestTemplateBuilder restTemplateBuilder() {
        // Configure request-level timeouts (response timeout)
        RequestConfig requestConfig = RequestConfig.custom()
                .setConnectTimeout(timeoutSeconds * 1000L, TimeUnit.MILLISECONDS) // time to open a server connection
                .setConnectionRequestTimeout(timeoutSeconds * 1000L, TimeUnit.MILLISECONDS) // time to request connection from the pool
                .setResponseTimeout(timeoutSeconds * 1000L, TimeUnit.MILLISECONDS)// Determines the timeout until arrival of a response from the opposite endpoint.
                .build();

        CloseableHttpClient httpClient = HttpClients.custom()
                .setDefaultRequestConfig(requestConfig)
                .setConnectionManager(poolingConnectionManager())
                .setKeepAliveStrategy(connectionKeepAliveStrategy())
                .build();

        HttpComponentsClientHttpRequestFactory requestFactory =
                new HttpComponentsClientHttpRequestFactory(httpClient);

        return new RestTemplateBuilder()
                .requestFactory(() -> requestFactory);
    }
}
