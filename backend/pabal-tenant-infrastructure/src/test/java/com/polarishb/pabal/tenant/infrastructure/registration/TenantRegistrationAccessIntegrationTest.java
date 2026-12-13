package com.polarishb.pabal.tenant.infrastructure.registration;

import com.polarishb.pabal.support.AbstractTenantPostgresDataJpaTest;
import com.polarishb.pabal.tenant.application.command.handler.OpenTenantRegistrationCommandHandler;
import com.polarishb.pabal.tenant.application.command.handler.RequestTenantRegistrationCommandHandler;
import com.polarishb.pabal.tenant.application.command.input.RequestTenantRegistrationCommand;
import com.polarishb.pabal.tenant.application.command.output.OpenTenantRegistrationResult;
import com.polarishb.pabal.tenant.application.port.out.time.ClockPort;
import com.polarishb.pabal.tenant.application.service.TenantRegistrationAccessService;
import com.polarishb.pabal.tenant.domain.exception.TenantRegistrationAccessDeniedException;
import com.polarishb.pabal.tenant.infrastructure.persistence.TenantRegistrationAccessRepositoryImpl;
import com.polarishb.pabal.tenant.infrastructure.token.SecureTenantVerificationTokenGenerator;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.TestPropertySource;

import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@Import({
        RequestTenantRegistrationCommandHandler.class,
        OpenTenantRegistrationCommandHandler.class,
        TenantRegistrationAccessService.class,
        TenantRegistrationAccessRepositoryImpl.class,
        SecureTenantVerificationTokenGenerator.class,
        TenantRegistrationAccessIntegrationTest.TestPorts.class
})
@TestPropertySource(properties = "pabal.tenant.registration.verification-window-ms=604800000")
class TenantRegistrationAccessIntegrationTest extends AbstractTenantPostgresDataJpaTest {

    @Autowired
    private OpenTenantRegistrationCommandHandler openHandler;

    @Autowired
    private TenantRegistrationAccessService accessService;

    @Autowired
    private EntityManager entityManager;

    @Test
    void opening_a_registration_persists_only_the_token_hash_and_grants_the_issued_token() {
        OpenTenantRegistrationResult opened = openHandler.handle(
                new RequestTenantRegistrationCommand("Acme", "access-" + UUID.randomUUID() + ".example.com")
        );
        UUID registrationId = opened.registration().registrationId();
        entityManager.flush();
        entityManager.clear();

        Object storedHash = entityManager
                .createNativeQuery("SELECT management_token_hash FROM tenant_registration_access WHERE registration_id = :id")
                .setParameter("id", registrationId)
                .getSingleResult();

        assertThat(storedHash.toString())
                .matches("^[0-9a-f]{64}$")
                .isNotEqualTo(opened.managementToken());
        assertThatCode(() -> accessService.requireAccess(registrationId, opened.managementToken()))
                .doesNotThrowAnyException();
    }

    @Test
    void a_token_issued_for_one_registration_does_not_open_another() {
        OpenTenantRegistrationResult first = openHandler.handle(
                new RequestTenantRegistrationCommand("Acme", "first-" + UUID.randomUUID() + ".example.com")
        );
        OpenTenantRegistrationResult second = openHandler.handle(
                new RequestTenantRegistrationCommand("Other", "second-" + UUID.randomUUID() + ".example.com")
        );
        entityManager.flush();
        entityManager.clear();

        assertThat(first.managementToken()).isNotEqualTo(second.managementToken());
        assertThatThrownBy(() -> accessService.requireAccess(
                second.registration().registrationId(),
                first.managementToken()
        )).isInstanceOf(TenantRegistrationAccessDeniedException.class);
        assertThatThrownBy(() -> accessService.requireAccess(first.registration().registrationId(), null))
                .isInstanceOf(TenantRegistrationAccessDeniedException.class);
        assertThatThrownBy(() -> accessService.requireAccess(UUID.randomUUID(), first.managementToken()))
                .isInstanceOf(TenantRegistrationAccessDeniedException.class);
    }

    @TestConfiguration
    static class TestPorts {

        @Bean
        ClockPort clockPort() {
            return Instant::now;
        }
    }
}
