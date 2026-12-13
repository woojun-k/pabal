package com.polarishb.pabal.tenant.application.command.handler;

import com.polarishb.pabal.common.cqrs.CommandHandler;
import com.polarishb.pabal.tenant.application.command.input.VerifyTenantDomainCommand;
import com.polarishb.pabal.tenant.application.command.output.VerifyTenantDomainResult;
import com.polarishb.pabal.tenant.application.port.out.dns.DnsTxtLookupPort;
import com.polarishb.pabal.tenant.application.port.out.persistence.TenantRegistrationRepository;
import com.polarishb.pabal.tenant.application.port.out.time.ClockPort;
import com.polarishb.pabal.tenant.application.service.TenantDomainOwnership;
import com.polarishb.pabal.tenant.contract.persistence.PersistedTenantRegistration;
import com.polarishb.pabal.tenant.domain.exception.TenantRegistrationNotFoundException;
import com.polarishb.pabal.tenant.domain.model.TenantRegistration;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionOperations;

import java.time.Duration;
import java.time.Instant;
import java.util.Set;
import java.util.UUID;

@Component
public class VerifyTenantDomainCommandHandler implements CommandHandler<VerifyTenantDomainCommand, VerifyTenantDomainResult> {

    private final TenantRegistrationRepository tenantRegistrationRepository;
    private final DnsTxtLookupPort dnsTxtLookupPort;
    private final ClockPort clockPort;
    private final TransactionOperations transactions;
    private final long activationWindowMs;

    public VerifyTenantDomainCommandHandler(
            TenantRegistrationRepository tenantRegistrationRepository,
            DnsTxtLookupPort dnsTxtLookupPort,
            ClockPort clockPort,
            TransactionOperations transactions,
            @Value("${pabal.tenant.registration.activation-window-ms:604800000}") long activationWindowMs
    ) {
        this.tenantRegistrationRepository = tenantRegistrationRepository;
        this.dnsTxtLookupPort = dnsTxtLookupPort;
        this.clockPort = clockPort;
        this.transactions = transactions;
        this.activationWindowMs = activationWindowMs;
    }

    @Override
    public VerifyTenantDomainResult handle(VerifyTenantDomainCommand command) {
        TenantRegistration candidate = tenantRegistrationRepository.findById(command.registrationId())
                .orElseThrow(() -> new TenantRegistrationNotFoundException(command.registrationId()))
                .registration();
        candidate.validateVerificationAllowed(clockPort.now());

        // DNS 응답을 기다리는 동안 커넥션과 행 잠금을 잡지 않는다. 그 사이 바뀐 상태와 토큰은 잠금 안에서 다시 검증한다.
        Set<String> txtRecords = dnsTxtLookupPort.lookupTxtRecords(candidate.verificationDnsName());

        return transactions.execute(status -> applyVerification(command.registrationId(), txtRecords));
    }

    private VerifyTenantDomainResult applyVerification(UUID registrationId, Set<String> txtRecords) {
        PersistedTenantRegistration persistedRegistration = tenantRegistrationRepository.findByIdForUpdate(registrationId)
                .orElseThrow(() -> new TenantRegistrationNotFoundException(registrationId));
        TenantRegistration registration = persistedRegistration.registration();
        Instant now = clockPort.now();
        registration.validateVerificationAllowed(now);
        TenantDomainOwnership.requireVerificationRecord(registration, txtRecords);

        TenantRegistration verifiedRegistration = registration.markVerified(now, now.plus(Duration.ofMillis(activationWindowMs)));
        TenantRegistration savedRegistration = tenantRegistrationRepository.update(
                persistedRegistration.withRegistration(verifiedRegistration)
        ).registration();

        return new VerifyTenantDomainResult(
                savedRegistration.getId(),
                savedRegistration.getTenantName().value(),
                savedRegistration.getDomainName().value(),
                savedRegistration.getStatus().name(),
                savedRegistration.getVerifiedAt(),
                savedRegistration.getActivationExpiresAt()
        );
    }
}
