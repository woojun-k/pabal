package com.polarishb.pabal.tenant.integration;

import com.polarishb.pabal.support.PabalSpringBootIntegrationTest;
import com.polarishb.pabal.tenant.application.command.handler.PollTenantDomainVerificationsCommandHandler;
import com.polarishb.pabal.tenant.application.command.handler.RenewTenantRegistrationTokenCommandHandler;
import com.polarishb.pabal.tenant.application.command.handler.RequestTenantRegistrationCommandHandler;
import com.polarishb.pabal.tenant.application.command.handler.VerifyTenantDomainCommandHandler;
import com.polarishb.pabal.tenant.application.command.input.PollTenantDomainVerificationsCommand;
import com.polarishb.pabal.tenant.application.command.input.RenewTenantRegistrationTokenCommand;
import com.polarishb.pabal.tenant.application.command.input.RequestTenantRegistrationCommand;
import com.polarishb.pabal.tenant.application.command.input.VerifyTenantDomainCommand;
import com.polarishb.pabal.tenant.application.command.output.TenantRegistrationResult;
import com.polarishb.pabal.tenant.application.port.out.dns.DnsTxtLookupPort;
import com.polarishb.pabal.tenant.application.port.out.persistence.TenantRegistrationRepository;
import com.polarishb.pabal.tenant.domain.exception.TenantDomainVerificationFailedException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Instant;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@PabalSpringBootIntegrationTest
class TenantDomainVerificationIntegrationTest {

    private static final long ACTIVATION_WINDOW_MS = 604_800_000L;

    @Autowired
    private RequestTenantRegistrationCommandHandler requestRegistration;
    @Autowired
    private RenewTenantRegistrationTokenCommandHandler renewToken;
    @Autowired
    private TenantRegistrationRepository registrations;
    @Autowired
    private PlatformTransactionManager transactionManager;
    @Autowired
    private JdbcTemplate jdbc;

    @BeforeEach
    void expireRegistrationsOfOtherTests() {
        jdbc.update("update tenant_registration set status = 'EXPIRED' where status = 'PENDING_VERIFICATION'");
    }

    @Test
    void unverifiable_old_registrations_do_not_block_later_ones() {
        request();
        request();
        TenantRegistrationResult verifiable = request();
        DnsTxtLookupPort dns = name -> name.equals(verifiable.verificationDnsName())
                ? Set.of(verifiable.verificationTxtValue())
                : Set.of();
        PollTenantDomainVerificationsCommandHandler poll = new PollTenantDomainVerificationsCommandHandler(
                registrations,
                verifyHandler(dns),
                Instant::now
        );

        for (int run = 0; run < 3; run++) {
            poll.handle(new PollTenantDomainVerificationsCommand(1));
        }

        assertThat(status(verifiable.registrationId())).isEqualTo("DOMAIN_VERIFIED");
    }

    @Test
    void concurrent_pollers_claim_disjoint_registrations() {
        Set<UUID> expected = Set.of(
                request().registrationId(),
                request().registrationId(),
                request().registrationId(),
                request().registrationId()
        );

        Set<UUID> claimed = new HashSet<>();
        new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
            List<UUID> first = registrations.claimPendingVerifications(Instant.now(), 2);
            List<UUID> second = CompletableFuture
                    .supplyAsync(() -> registrations.claimPendingVerifications(Instant.now(), 2))
                    .orTimeout(5, TimeUnit.SECONDS)
                    .join();
            assertThat(first).hasSize(2).doesNotContainAnyElementsOf(second);
            claimed.addAll(first);
            claimed.addAll(second);
        });

        assertThat(claimed).isEqualTo(expected);
    }

    @Test
    void dns_lookup_holds_neither_transaction_nor_row_lock_and_stale_txt_is_rejected_after_renewal() {
        TenantRegistrationResult registration = request();
        AtomicBoolean transactionDuringLookup = new AtomicBoolean(true);
        DnsTxtLookupPort dns = name -> {
            transactionDuringLookup.set(TransactionSynchronizationManager.isActualTransactionActive());
            CompletableFuture
                    .runAsync(() -> renewToken.handle(
                            new RenewTenantRegistrationTokenCommand(registration.registrationId())
                    ))
                    .orTimeout(5, TimeUnit.SECONDS)
                    .join();
            return Set.of(registration.verificationTxtValue());
        };

        assertThatThrownBy(() -> verifyHandler(dns).handle(new VerifyTenantDomainCommand(registration.registrationId())))
                .isInstanceOf(TenantDomainVerificationFailedException.class);

        assertThat(transactionDuringLookup).isFalse();
        assertThat(status(registration.registrationId())).isEqualTo("PENDING_VERIFICATION");
    }

    private VerifyTenantDomainCommandHandler verifyHandler(DnsTxtLookupPort dns) {
        return new VerifyTenantDomainCommandHandler(
                registrations,
                dns,
                Instant::now,
                new TransactionTemplate(transactionManager),
                ACTIVATION_WINDOW_MS
        );
    }

    private TenantRegistrationResult request() {
        return requestRegistration.handle(
                new RequestTenantRegistrationCommand("Tenant", UUID.randomUUID() + ".example.com")
        );
    }

    private String status(UUID registrationId) {
        return jdbc.queryForObject("select status from tenant_registration where id = ?", String.class, registrationId);
    }
}
