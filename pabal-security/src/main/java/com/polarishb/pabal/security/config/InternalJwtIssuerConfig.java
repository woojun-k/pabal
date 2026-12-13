package com.polarishb.pabal.security.config;

import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.jwk.JWK;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.source.ImmutableJWKSet;
import com.nimbusds.jose.proc.JWSVerificationKeySelector;
import com.nimbusds.jose.proc.SecurityContext;
import com.nimbusds.jwt.proc.DefaultJWTProcessor;
import com.polarishb.pabal.security.properties.JwtSecurityProperties;
import com.polarishb.pabal.security.time.ClockPort;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtIssuerValidator;
import org.springframework.security.oauth2.jwt.JwtTimestampValidator;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.List;

@Configuration
@RequiredArgsConstructor
@Profile("!local")
@ConditionalOnProperty(prefix = "pabal.security.jwt.internal-issuer", name = "enabled", havingValue = "true")
@EnableConfigurationProperties(InternalJwtIssuerProperties.class)
public class InternalJwtIssuerConfig {

    private final JwtSecurityProperties jwtProperties;
    private final InternalJwtIssuerProperties internalIssuerProperties;
    private final ClockPort clockPort;

    @Bean
    InternalJwtSigningKeys internalJwtSigningKeys() {
        return InternalJwtSigningKeys.from(internalIssuerProperties);
    }

    @Bean
    JwtEncoder jwtEncoder(InternalJwtSigningKeys internalJwtSigningKeys) {
        return new NimbusJwtEncoder(new ImmutableJWKSet<>(new JWKSet(internalJwtSigningKeys.signingKey())));
    }

    @Bean
    JwtDecoder jwtDecoder(InternalJwtSigningKeys internalJwtSigningKeys) {
        List<JWK> verificationKeys = List.copyOf(internalJwtSigningKeys.verificationKeys());
        DefaultJWTProcessor<SecurityContext> jwtProcessor = new DefaultJWTProcessor<>();
        jwtProcessor.setJWSKeySelector(new JWSVerificationKeySelector<>(
                JWSAlgorithm.HS256,
                new ImmutableJWKSet<>(new JWKSet(verificationKeys))
        ));
        jwtProcessor.setJWTClaimsSetVerifier((claims, context) -> {
        });
        NimbusJwtDecoder decoder = new NimbusJwtDecoder(jwtProcessor);

        JwtTimestampValidator withTimestamp = new JwtTimestampValidator(jwtProperties.clockSkew());
        withTimestamp.setClock(jwtValidationClock());
        OAuth2TokenValidator<Jwt> withIssuer = new JwtIssuerValidator(jwtProperties.issuerUri());
        OAuth2TokenValidator<Jwt> withAudience = JwtClaimValidators.audience(jwtProperties.audience());
        OAuth2TokenValidator<Jwt> withRequiredClaims = JwtClaimValidators.requiredClaims(
                List.of(jwtProperties.userIdClaim(), jwtProperties.tenantIdClaim(), jwtProperties.principalClaim())
        );

        decoder.setJwtValidator(new DelegatingOAuth2TokenValidator<>(withTimestamp, withIssuer, withAudience, withRequiredClaims));
        return decoder;
    }

    private Clock jwtValidationClock() {
        return new Clock() {
            @Override
            public ZoneId getZone() {
                return ZoneOffset.UTC;
            }

            @Override
            public Clock withZone(ZoneId zone) {
                return this;
            }

            @Override
            public Instant instant() {
                return clockPort.now();
            }
        };
    }
}
