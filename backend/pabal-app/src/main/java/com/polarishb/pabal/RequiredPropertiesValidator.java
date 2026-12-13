package com.polarishb.pabal;

import org.springframework.beans.factory.config.BeanFactoryPostProcessor;
import org.springframework.beans.factory.config.ConfigurableListableBeanFactory;
import org.springframework.context.EnvironmentAware;
import org.springframework.context.annotation.Profile;
import org.springframework.core.env.ConfigurableEnvironment;
import org.springframework.core.env.EnumerablePropertySource;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;
import org.springframework.util.PlaceholderResolutionException;

import java.util.Arrays;
import java.util.Set;
import java.util.TreeSet;

/**
 * 설정 binding은 없는 환경 변수를 오류로 보지 않고 {@code ${NAME}} 문자열을 값으로 넣는다.
 * 운영에서 그 상태로 시작하지 않도록 bean을 만들기 전에 검사한다.
 */
@Component
@Profile("prod")
class RequiredPropertiesValidator implements BeanFactoryPostProcessor, EnvironmentAware {

    private ConfigurableEnvironment environment;

    @Override
    public void setEnvironment(Environment environment) {
        this.environment = (ConfigurableEnvironment) environment;
    }

    @Override
    public void postProcessBeanFactory(ConfigurableListableBeanFactory beanFactory) {
        Set<String> missing = new TreeSet<>();
        environment.getPropertySources().stream()
                .filter(EnumerablePropertySource.class::isInstance)
                .flatMap(source -> Arrays.stream(((EnumerablePropertySource<?>) source).getPropertyNames()))
                .filter(name -> name.startsWith("pabal.") || name.startsWith("spring."))
                .distinct()
                .forEach(name -> {
                    try {
                        environment.getProperty(name);
                    } catch (PlaceholderResolutionException ex) {
                        missing.add(ex.getPlaceholder());
                    }
                });

        if (!missing.isEmpty()) {
            throw new IllegalStateException("Required environment variables are not set: " + String.join(", ", missing));
        }
    }
}
