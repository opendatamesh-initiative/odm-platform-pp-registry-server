package org.opendatamesh.platform.pp.registry.client.notification;

import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.source.ConfigurationPropertySources;
import org.springframework.core.env.MapPropertySource;
import org.springframework.core.env.StandardEnvironment;
import org.springframework.core.env.SystemEnvironmentPropertySource;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class NotificationClientConfigTest {

    private static final String PACKAGED_DEFAULT = "http://packaged-default:8080";
    private static final String OVERRIDE = "https://registry.example.com";

    @Test
    void whenNothingIsSetThenDefaultIsUsed() {
        assertThat(resolve(environment(null, Map.of()))).isEqualTo("http://localhost:8080");
    }

    @Test
    void whenApplicationYamlUsesCanonicalNameThenItIsUsed() {
        assertThat(resolve(environment(null, Map.of("server.base-url", PACKAGED_DEFAULT)))).isEqualTo(PACKAGED_DEFAULT);
    }

    @Test
    void whenEnvVarServerBaseUrlIsSetThenItOverridesApplicationYaml() {
        StandardEnvironment env = environment(
                Map.of("SERVER_BASE_URL", OVERRIDE),
                Map.of("server.base-url", PACKAGED_DEFAULT));
        assertThat(resolve(env)).isEqualTo(OVERRIDE);
    }

    @Test
    void whenEnvVarServerBaseurlIsSetThenItOverridesApplicationYaml() {
        StandardEnvironment env = environment(
                Map.of("SERVER_BASEURL", OVERRIDE),
                Map.of("server.base-url", PACKAGED_DEFAULT));
        assertThat(resolve(env)).isEqualTo(OVERRIDE);
    }

    @Test
    void whenLegacyCamelCaseKeyIsSetInHigherPrioritySourceThenItOverridesApplicationYaml() {
        StandardEnvironment env = new StandardEnvironment();
        env.getPropertySources().addLast(new MapPropertySource("deployment", Map.of("server.baseUrl", OVERRIDE)));
        env.getPropertySources().addLast(new MapPropertySource("application.yml", Map.of("server.base-url", PACKAGED_DEFAULT)));
        ConfigurationPropertySources.attach(env);
        assertThat(resolve(env)).isEqualTo(OVERRIDE);
    }

    private static StandardEnvironment environment(Map<String, Object> envVars, Map<String, Object> applicationYaml) {
        StandardEnvironment env = new StandardEnvironment();
        env.getPropertySources().remove(StandardEnvironment.SYSTEM_ENVIRONMENT_PROPERTY_SOURCE_NAME);
        if (envVars != null) {
            env.getPropertySources().addLast(new SystemEnvironmentPropertySource(
                    StandardEnvironment.SYSTEM_ENVIRONMENT_PROPERTY_SOURCE_NAME, envVars));
        }
        env.getPropertySources().addLast(new MapPropertySource("application.yml", applicationYaml));
        ConfigurationPropertySources.attach(env);
        return env;
    }

    private static String resolve(StandardEnvironment env) {
        return env.resolveRequiredPlaceholders(NotificationClientConfig.BASE_URL_PLACEHOLDER);
    }
}
