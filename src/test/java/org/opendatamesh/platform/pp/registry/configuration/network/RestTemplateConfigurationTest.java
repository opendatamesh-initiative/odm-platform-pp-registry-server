package org.opendatamesh.platform.pp.registry.configuration.network;

import org.apache.hc.client5.http.impl.io.PoolingHttpClientConnectionManager;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

import static org.assertj.core.api.Assertions.assertThat;

class RestTemplateConfigurationTest {

    private final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
            .withUserConfiguration(RestTemplateConfiguration.class);

    @Test
    void whenNoPropertiesAreSetThenDefaultPoolSizesAreUsed() {
        contextRunner.run(context -> {
            PoolingHttpClientConnectionManager pool = context.getBean(PoolingHttpClientConnectionManager.class);
            assertThat(pool.getMaxTotal()).isEqualTo(50);
            assertThat(pool.getDefaultMaxPerRoute()).isEqualTo(20);
        });
    }

    @Test
    void whenPoolPropertiesAreSetThenTheyAreUsed() {
        contextRunner
                .withPropertyValues(
                        "odm.http-client.max-connections=120",
                        "odm.http-client.max-connections-per-route=30")
                .run(context -> {
                    PoolingHttpClientConnectionManager pool = context.getBean(PoolingHttpClientConnectionManager.class);
                    assertThat(pool.getMaxTotal()).isEqualTo(120);
                    assertThat(pool.getDefaultMaxPerRoute()).isEqualTo(30);
                });
    }
}
