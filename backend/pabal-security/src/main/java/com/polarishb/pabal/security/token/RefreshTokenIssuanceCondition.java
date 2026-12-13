package com.polarishb.pabal.security.token;

import org.springframework.context.annotation.Condition;
import org.springframework.context.annotation.ConditionContext;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.core.type.AnnotatedTypeMetadata;

public class RefreshTokenIssuanceCondition implements Condition {

    public static final String INTERNAL_ISSUER_ENABLED_PROPERTY = "pabal.security.jwt.internal-issuer.enabled";

    @Override
    public boolean matches(ConditionContext context, AnnotatedTypeMetadata metadata) {
        return isIssuanceEnabled(context.getEnvironment());
    }

    public static boolean isIssuanceEnabled(Environment environment) {
        return environment.acceptsProfiles(Profiles.of("local"))
                || environment.getProperty(INTERNAL_ISSUER_ENABLED_PROPERTY, Boolean.class, false);
    }
}
