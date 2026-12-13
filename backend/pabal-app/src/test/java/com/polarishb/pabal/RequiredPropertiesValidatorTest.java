package com.polarishb.pabal;

import org.junit.jupiter.api.Test;
import org.springframework.boot.env.YamlPropertySourceLoader;
import org.springframework.core.env.MapPropertySource;
import org.springframework.core.env.MutablePropertySources;
import org.springframework.core.env.StandardEnvironment;
import org.springframework.core.io.ClassPathResource;

import java.io.IOException;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class RequiredPropertiesValidatorTest {

    private static final List<String> REQUIRED_VARIABLES = List.of(
            "PABAL_DATASOURCE_PASSWORD",
            "PABAL_DATASOURCE_URL",
            "PABAL_DATASOURCE_USERNAME",
            "PABAL_JWT_ISSUER_URI",
            "PABAL_REDIS_HOST",
            "PABAL_STOMP_CLIENT_LOGIN",
            "PABAL_STOMP_CLIENT_PASSCODE",
            "PABAL_STOMP_RELAY_HOST",
            "PABAL_STOMP_SYSTEM_LOGIN",
            "PABAL_STOMP_SYSTEM_PASSCODE",
            "PABAL_WEBSOCKET_ALLOWED_ORIGIN_PATTERNS"
    );

    @Test
    void startup_fails_with_every_missing_variable_name() {
        assertThatThrownBy(() -> validate(Map.of()))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageEndingWith(": " + String.join(", ", REQUIRED_VARIABLES));
    }

    @Test
    void startup_continues_when_every_required_variable_is_set() {
        Map<String, Object> variables = new HashMap<>();
        REQUIRED_VARIABLES.forEach(name -> variables.put(name, "value"));

        assertThatCode(() -> validate(variables)).doesNotThrowAnyException();
    }

    private void validate(Map<String, Object> variables) throws IOException {
        StandardEnvironment environment = new StandardEnvironment();
        MutablePropertySources sources = environment.getPropertySources();
        sources.remove(StandardEnvironment.SYSTEM_ENVIRONMENT_PROPERTY_SOURCE_NAME);
        sources.addFirst(new MapPropertySource("variables", variables));
        for (String file : List.of("application-prod.yaml", "application.yaml")) {
            new YamlPropertySourceLoader().load(file, new ClassPathResource(file)).forEach(sources::addLast);
        }

        RequiredPropertiesValidator validator = new RequiredPropertiesValidator();
        validator.setEnvironment(environment);
        validator.postProcessBeanFactory(null);
    }
}
